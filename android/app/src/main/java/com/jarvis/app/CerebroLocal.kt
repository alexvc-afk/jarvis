package com.jarvis.app

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.RepetitionPenaltyConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * IA que vive dentro del teléfono (gratis, sin internet), con el motor LiteRT-LM de Google.
 * Usa el GPU del teléfono cuando puede (S22 en adelante: respuestas en menos de un segundo) y, si no, el CPU.
 * La conversación se mantiene abierta entre mensajes, así no vuelve a leer todo el historial cada vez.
 */
class CerebroLocal(private val ctx: Context) {
    private var motor: Engine? = null
    private var archivoCargado: String? = null
    private var conversacion: Conversation? = null
    private var claveConversacion = ""
    private var turnos = 0
    @Volatile var cargando = false; private set
    var ultimoError: String? = null; private set
    var procesador = ""; private set          // "GPU" o "CPU"

    fun disponible() = Rutas.cerebroActual() != null
    fun cargado() = motor != null

    // En teléfonos con poca memoria el cerebro se suelta si no lo usas en 3 minutos (se vuelve a cargar solo)
    private val reloj = java.util.concurrent.Executors.newSingleThreadScheduledExecutor()
    @Volatile private var ultimoUso = 0L
    private fun programarDescanso() {
        if (!Ajustes.soltarEfectivo()) return
        ultimoUso = System.currentTimeMillis()
        reloj.schedule({ if (System.currentTimeMillis() - ultimoUso >= 175_000 && !cargando && motor != null) { Log.i("JarvisTiempo", "Cerebro suelto para liberar memoria"); liberar() } },
            180, java.util.concurrent.TimeUnit.SECONDS)
    }

    @Synchronized
    private fun asegurarMotor(): Engine? {
        val archivo = Rutas.cerebroActual() ?: return null
        val claveMotor = "${archivo.absolutePath}|${Ajustes.hilosEfectivos()}"
        if (motor != null && archivoCargado == claveMotor) return motor
        liberar()
        cargando = true
        try {
            // Primero el GPU (mucho más rápido); si este teléfono no puede, el CPU
            val intentos = when {
                Ajustes.procesador == "cpu" -> listOf("CPU")
                Ajustes.procesador == "gpu" -> listOf("GPU", "CPU")
                Ajustes.gpuFalla -> listOf("CPU")
                Ajustes.perfil().procesador == "cpu" -> listOf("CPU", "GPU")      // en 4 GB la gráfica comparte la memoria y todo se pone lento
                else -> listOf("GPU", "CPU")
            }
            for (tipo in intentos) {
                try {
                    val t0 = System.currentTimeMillis()
                    val e = Engine(EngineConfig(
                        modelPath = archivo.absolutePath,
                        backend = if (tipo == "GPU") Backend.GPU() else Backend.CPU(numOfThreads = Ajustes.hilosEfectivos().takeIf { it > 0 }),
                        cacheDir = ctx.cacheDir.absolutePath,
                    ))
                    e.initialize()
                    motor = e; archivoCargado = claveMotor; procesador = tipo; ultimoError = null
                    Log.i("JarvisTiempo", "Cerebro cargado en $tipo en ${System.currentTimeMillis() - t0}ms: ${archivo.name}")
                    return e
                } catch (e: Throwable) {
                    Log.w("CerebroLocal", "No pude cargar en $tipo", e)
                    ultimoError = e.message ?: e.javaClass.simpleName
                    if (tipo == "GPU" && Ajustes.procesador == "auto") Ajustes.gpuFalla = true
                }
            }
            return null
        } finally { cargando = false }
    }

    /** Precarga el modelo para que la primera respuesta no tarde tanto. */
    fun precargar() { try { asegurarMotor()?.let { synchronized(this) { conversacionPara(Personalidades.actual(), it) } } } catch (_: Throwable) {} }

    private fun sistema(p: Personalidad): String {
        val idioma = when { Ajustes.idioma.startsWith("en") -> "inglés"; Ajustes.idioma.startsWith("pt") -> "portugués"
            Ajustes.idioma.startsWith("fr") -> "francés"; Ajustes.idioma.startsWith("it") -> "italiano"; Ajustes.idioma.startsWith("de") -> "alemán"; else -> "español" }
        val ahora = LocalDateTime.now().format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", Locale("es")))
        val ya = java.time.LocalTime.now()
        val parte = when (ya.hour) { in 5..11 -> "la mañana"; in 12..18 -> "la tarde"; else -> "la noche" }
        return "${p.instrucciones} Te llamas ${p.nombre}. Eres un asistente de voz dentro de un teléfono Android. Hoy es $ahora. " +
            "Responde en el idioma en que te hablen (normalmente $idioma), " + (when (Ajustes.largoRespuesta) { "corta" -> "en una sola frase corta"; "larga" -> "en 3 a 6 frases"; else -> "en 1 a 3 frases cortas" }) + " y naturales para decirse en voz alta: " +
            "sin listas, sin emojis, sin markdown. No digas tu propio nombre al final. " +
            "No puedes ver la pantalla ni la cámara, ni crear imágenes: si te lo piden, dilo. " +
            "Si no sabes algo, dilo con honestidad; no inventes datos." +
            (if (Ajustes.nombre.isNotBlank()) " El usuario se llama ${Ajustes.nombre}; llámalo así de vez en cuando."
             else " No sabes cómo se llama el usuario: no le inventes un nombre.") +
            " Ahora es de $parte (son las ${ya.format(DateTimeFormatter.ofPattern("H:mm"))}). Si saludas, saluda según eso."
    }

    /** Una conversación por personalidad e idioma; se renueva cada tantos turnos para no llenar la memoria. */
    private fun conversacionPara(p: Personalidad, m: Engine): Conversation {
        val franja = java.time.LocalTime.now().hour.let { when (it) { in 5..11 -> 0; in 12..18 -> 1; else -> 2 } }
        val largo = Equipos.largo(Ajustes.largoRespuesta)
        val clave = "${p.id}|${Ajustes.idioma}|${Ajustes.nombre}|$franja|${Ajustes.largoRespuesta}"
        conversacion?.let { c -> if (clave == claveConversacion && turnos < Equipos.turnos(Ajustes.memoriaCharla) && c.isAlive) return c }
        try { conversacion?.close() } catch (_: Throwable) {}
        val c = m.createConversation(ConversationConfig(
            systemInstruction = Contents.of(sistema(p)),
            // El modelo chico (0.6B) se va por las ramas con mucha creatividad: más centrado da respuestas más coherentes
            samplerConfig = if (archivoCargado?.contains("0.6b", ignoreCase = true) == true) SamplerConfig(20, 0.8, 0.35, 0) else SamplerConfig(40, 0.9, 0.7, 0),
            extraContext = mapOf("enable_thinking" to false),     // Qwen3: responde directo, sin "pensar en voz alta"
            maxOutputToken = largo.tokens,
            thinkingConfig = ThinkingConfig(false),
        ))
        conversacion = c; claveConversacion = clave; turnos = 0
        return c
    }

    /**
     * Piensa la respuesta. Cada frase completa se entrega en alFrase en cuanto existe, así la voz empieza
     * a hablar mientras el resto se sigue calculando. Se corta solo al llegar a ~3 frases.
     */
    @Synchronized
    fun responder(texto: String, p: Personalidad, alFrase: ((String) -> Unit)? = null): String? {
        val m = asegurarMotor() ?: return null
        for (intento in 0..1) {
            val c = try { conversacionPara(p, m) } catch (e: Throwable) {
                Log.e("CerebroLocal", "No pude abrir la conversación", e); ultimoError = e.message; return null
            }
            // La pregunta va limpia: el modelo chico se confunde si le pegas la hora a cada mensaje
            val r = generar(c, texto, p, alFrase)
            if (r != null) { turnos++; programarDescanso(); return r }
            // Falló (por ejemplo, memoria de la conversación llena): empieza una nueva y reintenta una vez
            try { c.close() } catch (_: Throwable) {}
            conversacion = null
            if (intento == 1) return null
        }
        return null
    }

    private fun generar(c: Conversation, texto: String, p: Personalidad, alFrase: ((String) -> Unit)?): String? {
        val acumulado = StringBuilder()
        var entregado = 0
        var frasesDichas = 0
        val largo = Equipos.largo(Ajustes.largoRespuesta)
        val yaDichas = HashSet<String>()
        val cortado = AtomicBoolean(false)
        val fallo = arrayOfNulls<Throwable>(1)
        val hecho = CountDownLatch(1)

        fun repartir(final: Boolean) {
            val limpio = limpiar(acumulado.toString(), p, cortar = false)
            var resto = limpio.substring(entregado.coerceAtMost(limpio.length))
            while (frasesDichas < largo.frases) {
                val fin = Regex("[.!?…]+[\"»)]?(\\s|$)").find(resto)
                    ?.takeIf { final || it.range.last < resto.length - 1 || it.value.endsWith(" ") }
                    ?: Regex("\n").find(resto)
                val frase: String
                if (fin != null) { frase = resto.substring(0, fin.range.last + 1); resto = resto.substring(fin.range.last + 1) }
                else if (final && resto.isNotBlank()) { frase = resto; resto = "" }
                else break
                entregado += frase.length
                val f = frase.trim().trimStart(',', ';', ':', '-', '—').trim()
                if (f.isNotBlank() && !esSoloNombre(f, p)) {
                    if (!yaDichas.add(Intenciones.normalizar(f))) { cortado.set(true); break }   // se puso a repetir: corta ahí
                    alFrase?.invoke(f); frasesDichas++
                }
            }
            if (frasesDichas >= largo.frases || entregado > largo.letras) cortado.set(true)
        }

        try {
            c.sendMessageAsync(texto, object : MessageCallback {
                override fun onMessage(message: Message) {
                    if (cortado.get()) return
                    if (acumulado.isEmpty()) Tiempo.marca("cerebro: primera palabra (${procesador})")
                    synchronized(acumulado) {
                        acumulado.append(textoDe(message))
                        repartir(false)
                    }
                }
                override fun onDone() { hecho.countDown() }
                override fun onError(throwable: Throwable) { fallo[0] = throwable; hecho.countDown() }
            }, emptyMap(), RepetitionPenaltyConfig(1.15f, 0.3f))
        } catch (e: Throwable) {
            Log.e("CerebroLocal", "Falló al enviar", e); ultimoError = e.message; return null
        }

        // Espera a que termine; si ya tiene suficientes frases, lo detiene
        val limite = System.currentTimeMillis() + 60_000
        var cortadoEn = 0L
        while (!hecho.await(50, TimeUnit.MILLISECONDS)) {
            if (cortado.get() && cortadoEn == 0L) {
                cortadoEn = System.currentTimeMillis()
                try { c.cancelProcess() } catch (_: Throwable) {}
            }
            if (cortadoEn > 0 && System.currentTimeMillis() - cortadoEn > 3000) break
            if (System.currentTimeMillis() > limite) { try { c.cancelProcess() } catch (_: Throwable) {}; break }
        }

        val total = synchronized(acumulado) {
            if (!cortado.get()) repartir(true)
            limpiar(acumulado.toString(), p, cortar = false)
        }
        if (fallo[0] != null && total.isBlank() && !cortado.get()) {
            Log.e("CerebroLocal", "Falló al generar", fallo[0]); ultimoError = fallo[0]?.message; return null
        }
        if (frasesDichas == 0 && alFrase != null && total.isNotBlank()) alFrase(total)
        return if (cortado.get()) total.substring(0, entregado.coerceAtMost(total.length)).trim() else total
    }

    private fun textoDe(m: Message): String =
        m.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }

    /** Empieza una charla nueva. En otro hilo: si está pensando, no congela la pantalla esperando. */
    fun olvidar() { Thread { synchronized(this) { try { conversacion?.close() } catch (_: Throwable) {}; conversacion = null } }.start() }

    /** El modelo pequeño a veces se niega en inglés sin razón ("I can't assist…"). */
    private fun pareceNegativa(t: String): Boolean = !Ajustes.idioma.startsWith("en") &&
        Regex("^(i('|’)?m sorry|i can('|’)?t|i cannot|sorry, (but )?i|as an ai)", RegexOption.IGNORE_CASE).containsMatchIn(t.trim())

    private fun esSoloNombre(f: String, p: Personalidad) =
        Intenciones.normalizar(f).replace(" ", "") == Intenciones.normalizar(nombreHablado(p)).replace(" ", "")

    /** "J.A.R.V.I.S." -> "Jarvis" (para que la voz no lo deletree ni lo corte en frases). */
    private fun nombreHablado(p: Personalidad) = p.nombre.replace(".", "").lowercase().replaceFirstChar { it.uppercase() }

    private fun limpiar(t: String, p: Personalidad, cortar: Boolean = true): String {
        var s = arreglarCodificacion(t)
            .replace(Regex("<think>.*?(</think>|$)", RegexOption.DOT_MATCHES_ALL), "")   // por si el modelo "piensa"
            .replace(Regex("<\\|im_end\\|>.*", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("<end_of_turn>.*", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("<[^>]{1,20}>"), "")
            .replace(Regex("[*_#`]"), "")
            .replace("\\n", " ").replace("\\t", " ")                                   // "\n" escrito tal cual
            .replace(Regex("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{2B00}-\\x{2BFF}\\x{FE0F}\\x{200D}]"), "")   // sin emojis
            .replace(Regex("[ \\t]{2,}"), " ")
        // Su nombre con puntos ("J.A.R.V.I.S.") se dice como palabra, y si lo pone de firma al final, se quita
        val letras = p.nombre.filter { it.isLetter() }
        if (letras.length >= 3) {
            val patron = letras.map { Regex.escape(it.toString()) }.joinToString("\\.?\\s?") + "\\.?"
            s = s.replace(Regex(patron, RegexOption.IGNORE_CASE), nombreHablado(p))
            s = s.replace(Regex("(?<=[.!?])\\s*[,—-]?\\s*" + Regex.escape(nombreHablado(p)) + "[.!]?\\s*$"), "")
        }
        s = s.trim()
        if (pareceNegativa(s)) s = p.noSeT()
        if (cortar && s.length > 480) {
            val corte = s.substring(0, 480).lastIndexOfAny(charArrayOf('.', '!', '?'))
            s = if (corte > 80) s.substring(0, corte + 1) else s.substring(0, 480) + "…"
        }
        return s
    }

    companion object {
        /** Arregla letras rotas del modelo: "Â¡Hola" -> "¡Hola", "Ã©" -> "é". */
        fun arreglarCodificacion(t: String): String {
            if (t.none { it == 'Â' || it == 'Ã' }) return t
            return Regex("[\\u00C2-\\u00C3][\\u0080-\\u00BF]").replace(t) { m ->
                try { String(m.value.toByteArray(Charsets.ISO_8859_1), Charsets.UTF_8) } catch (_: Throwable) { m.value }
            }
        }
    }

    @Synchronized
    fun liberar() {
        try { conversacion?.close() } catch (_: Throwable) {}
        conversacion = null
        try { motor?.close() } catch (_: Throwable) {}
        motor = null; archivoCargado = null
    }
}
