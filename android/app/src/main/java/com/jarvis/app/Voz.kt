package com.jarvis.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.google.mediapipe.tasks.audio.texttospeech.SynthesisOptions
import com.google.mediapipe.tasks.audio.texttospeech.TextToSpeechOptions
import com.google.mediapipe.tasks.core.BaseOptions
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import com.google.mediapipe.tasks.audio.texttospeech.TextToSpeech as TtsNeuronal

/** La voz de Jarvis: la del sistema siempre funciona; la neuronal es opcional y suena más natural. */
class Voz(private val ctx: Context) {
    private var tts: TextToSpeech? = null
    private val sistemaListo = CompletableDeferred<Boolean>()
    private var neuronal: TtsNeuronal? = null
    private var pista: AudioTrack? = null
    @Volatile private var callado = false
    var vozSistemaNombre = ""; private set

    init {
        tts = TextToSpeech(ctx) { s ->
            if (s == TextToSpeech.SUCCESS) { elegirMejorVoz(); sistemaListo.complete(true) } else sistemaListo.complete(false)
        }
    }

    /** Voces conocidas de Google por género (si no se reconoce, se usa la de mejor calidad). */
    private val FEMENINAS = Regex("esc|esf|sfb|eea|eec|eee|iob|iog|sfg|tpf|gbb|gbc|gbg|dfc|ptb|pfc|frc|frd|itb|itc|deb|dea")
    private val MASCULINAS = Regex("esd|eed|eef|iol|iom|tpd|rjs|gbd|ptd|frb|itd|deg|ded")

    private fun hayInternet(): Boolean = try {
        val cm = ctx.getSystemService(android.net.ConnectivityManager::class.java)
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    } catch (_: Exception) { false }

    /** Todas las voces del idioma elegido, de mejor a peor. */
    fun vocesDelIdioma(): List<Voice> {
        val t = tts ?: return emptyList()
        val idioma = Ajustes.idioma.substringBefore('-')
        val region = Ajustes.idioma.substringAfter('-', "").lowercase()
        val todas: List<Voice> = try { t.voices?.toList() ?: emptyList() } catch (e: Exception) { emptyList() }
        return todas.filter { it.locale.language == idioma && !it.features.contains("notInstalled") }
            .sortedWith(compareByDescending<Voice> { it.quality }
                .thenBy { if (it.locale.country.lowercase() == region) 0 else 1 }
                .thenBy { if (it.isNetworkConnectionRequired) 0 else 1 }
                .thenBy { it.name })
    }

    /** Elige la voz para la IA actual: la que eligió el usuario, o una automática según su género. */
    private fun elegirVoz(p: Personalidad) {
        val t = tts ?: return
        val voces = vocesDelIdioma()
        val elegida = Ajustes.vozSistemaDe(p.id).takeIf { it.isNotBlank() }?.let { n -> voces.firstOrNull { it.name == n } }
        val red = hayInternet()
        val candidatas = voces.filter { red || !it.isNetworkConnectionRequired }
        val porGenero = candidatas.filter { (if (p.femenina) FEMENINAS else MASCULINAS).containsMatchIn(it.name.lowercase()) }
        // J.A.R.V.I.S. en inglés suena británico
        val britanica = if (p.id == "jarvis" && Ajustes.idioma.startsWith("en"))
            candidatas.firstOrNull { it.locale.country == "GB" && MASCULINAS.containsMatchIn(it.name.lowercase()) } else null
        val v = elegida ?: britanica ?: porGenero.firstOrNull() ?: candidatas.firstOrNull()
        if (v != null) { if (t.voice?.name != v.name) t.voice = v; vozSistemaNombre = v.name }
        else { t.language = Locale.forLanguageTag(Ajustes.idioma); vozSistemaNombre = Ajustes.idioma }
    }

    private fun elegirMejorVoz() { elegirVoz(Personalidades.actual()) }

    fun neuronalDisponible() = Rutas.vozNeuronal.exists() && Rutas.vozNeuronal.length() > 1_000_000

    private fun cargarNeuronal(): TtsNeuronal? {
        if (neuronal != null) return neuronal
        if (!neuronalDisponible()) return null
        return try {
            val base = BaseOptions.builder().setModelAssetPath(Rutas.vozNeuronal.absolutePath).build()
            TtsNeuronal.create(TextToSpeechOptions(base, Personalidades.actual().vozNeuronal, "es", 1.0f, 0, ctx.cacheDir.absolutePath))
                .also { neuronal = it }
        } catch (e: Throwable) {
            Log.e("Voz", "No cargó la voz neuronal", e); null
        }
    }

    fun vocesNeuronales(): List<String> = try {
        cargarNeuronal()?.listVoices()?.filter { it.locale.startsWith("es") }?.map { it.voiceId } ?: emptyList()
    } catch (e: Throwable) { emptyList() }

    /** Habla y regresa cuando termina (o cuando la callan). */
    suspend fun decir(texto: String, idioma: String? = null) {
        val limpio = limpiar(texto)
        if (limpio.isBlank()) return
        callado = false
        val otroIdioma = idioma != null && idioma.take(2) != Ajustes.idioma.take(2)
        val usarNeuronal = !otroIdioma && Ajustes.tipoVoz == "neuronal" && neuronalDisponible()
        if (usarNeuronal && decirNeuronal(limpio)) return
        decirSistema(limpio, if (otroIdioma) idioma else null)
    }

    private suspend fun decirSistema(texto: String, idioma: String? = null) {
        if (withTimeoutOrNull(5000) { sistemaListo.await() } != true) return
        val t = tts ?: return
        val p = Personalidades.actual()
        if (idioma != null) {
            // Traducciones: la voz del otro idioma (mejor calidad disponible)
            val loc = Locale.forLanguageTag(idioma)
            val v = try { t.voices?.filter { it.locale.language == loc.language && !it.features.contains("notInstalled") }
                ?.sortedWith(compareByDescending<Voice> { it.quality }.thenBy { if (it.locale.country == loc.country) 0 else 1 })?.firstOrNull() } catch (_: Exception) { null }
            if (v != null) t.voice = v else t.language = loc
        } else elegirVoz(p)
        t.setPitch(p.tono)
        t.setSpeechRate(p.ritmo * Ajustes.velocidad)
        val id = UUID.randomUUID().toString()
        withTimeoutOrNull(15_000L + texto.length * 120L) {
            suspendCancellableCoroutine { cont ->
                t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(u: String?) { Tiempo.marca("empieza a sonar (voz del sistema)") }
                    override fun onDone(u: String?) { if (u == id && cont.isActive) cont.resume(Unit) }
                    @Deprecated("") override fun onError(u: String?) { if (u == id && cont.isActive) cont.resume(Unit) }
                    override fun onStop(u: String?, interrupted: Boolean) { if (u == id && cont.isActive) cont.resume(Unit) }
                })
                t.speak(texto, TextToSpeech.QUEUE_FLUSH, null, id)
                cont.invokeOnCancellation { t.stop() }
            }
        }
    }

    /** Devuelve false si la voz neuronal falló (entonces se usa la del sistema). */
    private suspend fun decirNeuronal(texto: String): Boolean = withContext(Dispatchers.Default) {
        val motor = cargarNeuronal() ?: return@withContext false
        val p = Personalidades.actual()
        val ingles = Ajustes.idioma.startsWith("en")
        val voz = Ajustes.vozNeuronalId.ifBlank { if (ingles) p.vozNeuronalEn else p.vozNeuronal }
        val opciones = SynthesisOptions(voz, if (ingles) "en-US" else "es")
        try {
            // La primera frase, si es larga, se parte en la primera coma para que empiece a sonar antes
            val partes = frases(texto).flatMapIndexed { i, f ->
                val c = f.indexOf(',')
                if (i == 0 && f.length > 60 && c in 12..(f.length - 12)) listOf(f.substring(0, c + 1), f.substring(c + 1).trim()) else listOf(f)
            }
            var siguiente = async { motor.synthesize(partes[0], opciones) }
            for (i in partes.indices) {
                if (callado || !isActive) break
                val r = siguiente.await()
                if (i + 1 < partes.size) siguiente = async { motor.synthesize(partes[i + 1], opciones) }   // calcula la próxima mientras suena esta
                if (i == 0) Tiempo.marca("empieza a sonar (voz neuronal)")
                reproducir(r.samples, r.sampleRateHz)
                esperarFin(r.samples.size, (r.durationSeconds * 1000).toLong())
            }
            true
        } catch (e: Throwable) {
            Log.e("Voz", "Falló la voz neuronal", e); false
        }
    }

    /** Espera hasta que el altavoz de verdad terminó (no solo el cálculo), así el micrófono no oye la cola de su voz. */
    private suspend fun esperarFin(cuadros: Int, ms: Long) {
        val limite = System.currentTimeMillis() + ms + 1500
        delay((ms - 150).coerceAtLeast(0))
        while (!callado && System.currentTimeMillis() < limite) {
            val pos = try { pista?.playbackHeadPosition ?: cuadros } catch (_: Throwable) { cuadros }
            if (pos >= cuadros - 32) break
            delay(25)
        }
        delay(120)
    }

    private fun reproducir(muestras: FloatArray, hz: Int) {
        pista?.release()
        val tasa = hz
        pista = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                .setSampleRate(tasa).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(muestras.size * 4)
            .setTransferMode(AudioTrack.MODE_STATIC).build().apply {
                write(muestras, 0, muestras.size, AudioTrack.WRITE_BLOCKING)
                play()
            }
    }

    /** Mide si la voz neuronal es lo bastante rápida en este teléfono. Devuelve segundos de cálculo por segundo de audio. */
    suspend fun medirNeuronal(): Float? = withContext(Dispatchers.Default) {
        val motor = cargarNeuronal() ?: return@withContext null
        try {
            val t0 = System.nanoTime()
            val r = motor.synthesize("Hola, todos los sistemas están en línea.", SynthesisOptions(Personalidades.actual().vozNeuronal, "es"))
            val seg = (System.nanoTime() - t0) / 1e9f
            seg / r.durationSeconds.coerceAtLeast(0.1f)
        } catch (e: Throwable) { null }
    }

    /** Carga la voz neuronal antes de que haga falta (la primera vez tarda varios segundos). */
    fun precalentar() {
        if (Ajustes.tipoVoz != "neuronal") return
        try { cargarNeuronal()?.synthesize("Hola.", SynthesisOptions(Personalidades.actual().vozNeuronal, "es")) } catch (_: Throwable) {}
    }

    fun recargarNeuronal() { try { neuronal?.close() } catch (_: Throwable) {}; neuronal = null }

    fun callar() {
        callado = true
        tts?.stop()
        try { pista?.pause(); pista?.flush() } catch (_: Throwable) {}
    }

    companion object {
        fun limpiar(t: String) = t.replace(Regex("```[\\s\\S]*?```"), " ")
            .replace(Regex("https?://\\S+"), "el enlace")
            .replace(Regex("[*_#`>|~]"), "").replace(Regex("\\s+"), " ").trim()

        fun frases(t: String): List<String> =
            Regex("[^.!?¡¿]+[.!?]*").findAll(t).map { it.value.trim() }.filter { it.isNotBlank() }.toList().ifEmpty { listOf(t) }
    }
}
