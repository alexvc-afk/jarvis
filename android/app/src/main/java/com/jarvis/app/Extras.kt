package com.jarvis.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Traductor sin internet (ML Kit). Cada idioma se descarga una vez (~30 MB) y luego funciona offline. */
object Traductor {
    fun codigo(c: String): String? = TranslateLanguage.fromLanguageTag(c)

    /** Traduce; si falta el idioma, lo descarga primero. null si no se pudo. */
    fun traducir(texto: String, de: String, a: String): String? {
        val d = codigo(de) ?: return null; val h = codigo(a) ?: return null
        if (d == h) return texto
        val t = Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(d).setTargetLanguage(h).build())
        return try {
            Tasks.await(t.downloadModelIfNeeded(DownloadConditions.Builder().build()), 120, TimeUnit.SECONDS)
            Tasks.await(t.translate(texto), 20, TimeUnit.SECONDS)
        } catch (e: Exception) { android.util.Log.w("Traductor", "No pude traducir", e); null } finally { t.close() }
    }

    fun descargados(): Set<String> = try {
        Tasks.await(RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel::class.java), 10, TimeUnit.SECONDS).map { it.language }.toSet()
    } catch (_: Exception) { emptySet() }

    fun descargar(idioma: String): Boolean = try {
        val m = TranslateRemoteModel.Builder(codigo(idioma) ?: idioma).build()
        Tasks.await(RemoteModelManager.getInstance().download(m, DownloadConditions.Builder().build()), 180, TimeUnit.SECONDS); true
    } catch (_: Exception) { false }

    fun borrar(idioma: String) = try {
        Tasks.await(RemoteModelManager.getInstance().deleteDownloadedModel(TranslateRemoteModel.Builder(codigo(idioma) ?: idioma).build()), 20, TimeUnit.SECONDS); true
    } catch (_: Exception) { false }

    /** Idioma del teléfono para la voz: "en" → en-US, etc. */
    fun etiquetaVoz(c: String) = when (c) { "en" -> "en-US"; "es" -> "es-US"; "pt" -> "pt-BR"; "fr" -> "fr-FR"; "it" -> "it-IT"; "de" -> "de-DE"
        "ja" -> "ja-JP"; "zh" -> "zh-CN"; "ko" -> "ko-KR"; "ru" -> "ru-RU"; "ar" -> "ar"; else -> c }
    fun nombre(c: String, en: Boolean) = if (en) when (c) { "en" -> "English"; "es" -> "Spanish"; "fr" -> "French"; "pt" -> "Portuguese"; "it" -> "Italian"; "de" -> "German"
        "ja" -> "Japanese"; "zh" -> "Chinese"; "ko" -> "Korean"; "ru" -> "Russian"; "ar" -> "Arabic"; else -> c }
        else when (c) { "en" -> "inglés"; "es" -> "español"; "fr" -> "francés"; "pt" -> "portugués"; "it" -> "italiano"; "de" -> "alemán"
        "ja" -> "japonés"; "zh" -> "chino"; "ko" -> "coreano"; "ru" -> "ruso"; "ar" -> "árabe"; else -> c }
}

/** Lee el texto de una foto (ML Kit, dentro del teléfono). */
object LectorTexto {
    fun leer(ctx: Context, uri: Uri): String? = try {
        val r = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val v = Tasks.await(r.process(InputImage.fromFilePath(ctx, uri)), 30, TimeUnit.SECONDS)
        r.close()
        v.textBlocks.joinToString("\n") { it.text }.trim()
    } catch (e: Exception) { android.util.Log.w("LectorTexto", "No pude leer la foto", e); null }
}

/** Ubicación aproximada del teléfono (la última conocida). */
object Ubicacion {
    fun permitida(c: Context) = c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    @Suppress("MissingPermission")
    fun ultima(c: Context): Location? {
        if (!permitida(c)) return null
        val lm = c.getSystemService(LocationManager::class.java)
        return try { lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time } } catch (_: Exception) { null }
    }
}

/** El clima con Open-Meteo (gratis, sin cuenta). Solo si lo activas en el Panel, porque usa internet. */
object Clima {
    private fun get(url: String): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000; c.setRequestProperty("User-Agent", "Jarvis-Android")
        return c.inputStream.bufferedReader().use { JSONObject(it.readText()) }.also { c.disconnect() }
    }

    private fun lugar(ctx: Context): Triple<Double, Double, String>? {
        if (Ajustes.ciudad.isNotBlank()) {
            val pref = ctx.getSharedPreferences("jarvis", Context.MODE_PRIVATE)
            if (pref.getString("ciudadCache", "") == Ajustes.ciudad) return Triple(pref.getFloat("ciudadLat", 0f).toDouble(), pref.getFloat("ciudadLon", 0f).toDouble(), pref.getString("ciudadNombre", Ajustes.ciudad)!!)
            val r = get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=${if (Ajustes.idioma.startsWith("en")) "en" else "es"}&name=" + URLEncoder.encode(Ajustes.ciudad, "UTF-8"))
            val o = r.optJSONArray("results")?.optJSONObject(0) ?: return null
            pref.edit().putString("ciudadCache", Ajustes.ciudad).putFloat("ciudadLat", o.getDouble("latitude").toFloat()).putFloat("ciudadLon", o.getDouble("longitude").toFloat()).putString("ciudadNombre", o.optString("name")).apply()
            return Triple(o.getDouble("latitude"), o.getDouble("longitude"), o.optString("name"))
        }
        val l = Ubicacion.ultima(ctx) ?: return null
        return Triple(l.latitude, l.longitude, "")
    }

    private fun fahrenheit(ctx: Context): Boolean = when (Ajustes.unidades) {
        "f" -> true; "c" -> false
        else -> { val tm = ctx.getSystemService(android.telephony.TelephonyManager::class.java)
            (tm?.networkCountryIso?.ifBlank { null } ?: tm?.simCountryIso ?: java.util.Locale.getDefault().country).lowercase() in setOf("us", "lr", "mm", "bs", "bz", "ky", "pw") }
    }

    private fun cielo(code: Int, en: Boolean): String = when (code) {
        0 -> if (en) "clear skies" else "cielo despejado"
        1, 2 -> if (en) "partly cloudy" else "algo nublado"
        3 -> if (en) "overcast" else "nublado"
        45, 48 -> if (en) "foggy" else "con neblina"
        51, 53, 55, 56, 57 -> if (en) "drizzle" else "llovizna"
        61, 63, 65, 66, 67, 80, 81, 82 -> if (en) "rain" else "lluvia"
        71, 73, 75, 77, 85, 86 -> if (en) "snow" else "nieve"
        95, 96, 99 -> if (en) "thunderstorms" else "tormentas"
        else -> if (en) "mixed weather" else "tiempo variable"
    }

    /** dia: 0 hoy, 1 mañana, 2 pasado mañana. */
    fun decir(ctx: Context, dia: Int, lluvia: Boolean): String {
        val en = Ajustes.idioma.startsWith("en")
        if (!Ajustes.clima) return tr("El clima usa internet, por eso viene apagado. Actívalo en Panel › Tú y tu día › Clima.", "Weather uses the internet, so it's off by default. Turn it on in Panel › You & your day › Weather.")
        val lg = try { lugar(ctx) } catch (_: Exception) { null }
            ?: return tr("No sé dónde estás. Escribe tu ciudad en Panel › Tú y tu día, o dame permiso de ubicación.", "I don't know where you are. Type your city in Panel › You & your day, or allow location.")
        val f = fahrenheit(ctx)
        return try {
            val r = get("https://api.open-meteo.com/v1/forecast?latitude=${lg.first}&longitude=${lg.second}&current=temperature_2m,weather_code&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=3" + (if (f) "&temperature_unit=fahrenheit" else ""))
            val d = r.getJSONObject("daily")
            val max = d.getJSONArray("temperature_2m_max").getDouble(dia).toInt(); val min = d.getJSONArray("temperature_2m_min").getDouble(dia).toInt()
            val prob = d.optJSONArray("precipitation_probability_max")?.optInt(dia, 0) ?: 0
            val code = d.getJSONArray("weather_code").getInt(dia)
            val donde = if (lg.third.isNotBlank()) tr(" en ${lg.third}", " in ${lg.third}") else ""
            val cuando = when (dia) { 0 -> tr("Hoy", "Today"); 1 -> tr("Mañana", "Tomorrow"); else -> tr("Pasado mañana", "The day after tomorrow") }
            val u = if (f) "°F" else "°C"
            val ahora = if (dia == 0) r.optJSONObject("current")?.let { tr(" Ahora hace ${it.getDouble("temperature_2m").toInt()} grados.", " It's ${it.getDouble("temperature_2m").toInt()} degrees right now.") } ?: "" else ""
            val lluviaTxt = when {
                prob >= 60 -> tr(" Probabilidad de lluvia de $prob por ciento: lleva paraguas.", " $prob percent chance of rain: take an umbrella.")
                prob >= 30 -> tr(" Puede llover, $prob por ciento.", " It might rain, $prob percent.")
                lluvia -> tr(" No parece que vaya a llover.", " It doesn't look like rain.")
                else -> ""
            }
            "$cuando$donde: ${cielo(code, en)}, máxima de $max y mínima de $min$u.".let { if (en) "$cuando$donde: ${cielo(code, en)}, high of $max and low of $min$u." else it } + ahora + lluviaTxt
        } catch (e: Exception) { tr("No pude consultar el clima. Revisa tu internet.", "I couldn't get the weather. Check your internet.") }
    }
}

/** Cada IA con su propio sonido al despertar (sintetizado aquí mismo, sin archivos). */
object Sonidos {
    private const val HZ = 44100
    private val cache = HashMap<String, ShortArray>()

    private fun tono(freqs: List<Triple<Double, Double, Double>>, forma: String, dur: Double, vol: Double = 0.42): ShortArray {
        val n = (HZ * dur).toInt(); val out = ShortArray(n)
        for ((f, ini, larg) in freqs) {
            val i0 = (ini * HZ).toInt(); val m = (larg * HZ).toInt()
            for (k in 0 until m) { val i = i0 + k; if (i >= n) break
                val t = k.toDouble() / HZ
                val env = minOf(1.0, t / 0.006) * exp(-3.2 * t / larg)
                val fase = 2 * PI * f * t
                val s = when (forma) {
                    "cuadrada" -> if (sin(fase) >= 0) 0.55 else -0.55
                    "campana" -> sin(fase) * 0.8 + sin(fase * 2.76) * 0.25 * exp(-9 * t)
                    "marimba" -> sin(fase) * 0.85 + sin(fase * 4.0) * 0.18 * exp(-14 * t)
                    else -> sin(fase)
                }
                out[i] = (out[i] + (s * env * vol * Short.MAX_VALUE)).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
        return out
    }

    private fun muestra(id: String): ShortArray = cache.getOrPut(id) {
        when (id) {
            "jarvis" -> tono(listOf(Triple(784.0, 0.0, .12), Triple(1175.0, .07, .16)), "seno", .25)
            "friday" -> tono(listOf(Triple(1047.0, 0.0, .06), Triple(1319.0, .055, .06), Triple(1568.0, .11, .1)), "seno", .23)
            "ultron" -> tono(listOf(Triple(392.0, 0.0, .1), Triple(277.0, .08, .17)), "cuadrada", .26, .3)
            "karen" -> tono(listOf(Triple(1319.0, 0.0, .22), Triple(1760.0, .06, .22)), "campana", .3)
            "edith" -> tono(listOf(Triple(1480.0, 0.0, .05), Triple(1480.0, .08, .05)), "cuadrada", .15, .28)
            "doom" -> tono(listOf(Triple(110.0, 0.0, .3), Triple(165.0, 0.0, .3), Triple(220.0, .1, .22)), "cuadrada", .34, .26)
            "pana", "parcero" -> tono(listOf(Triple(659.0, 0.0, .12), Triple(880.0, .07, .12), Triple(1109.0, .14, .14)), "marimba", .3)
            else -> tono(listOf(Triple(880.0, 0.0, .12)), "seno", .14)
        }
    }

    fun despertar(id: String) {
        Thread {
            try {
                val s = muestra(id)
                val t = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(HZ).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(s.size * 2).setTransferMode(AudioTrack.MODE_STATIC).build()
                t.write(s, 0, s.size); t.play()
                Thread.sleep((s.size * 1000L / HZ) + 80); t.release()
            } catch (_: Exception) {}
        }.start()
    }

    /** "¿Dónde estás?": suena fuerte (volumen de alarma) aunque el teléfono esté en silencio. */
    fun alarmaBuscar(ctx: Context, segundos: Int = 8) {
        Thread {
            try {
                val am = ctx.getSystemService(android.media.AudioManager::class.java)
                val antes = am.getStreamVolume(android.media.AudioManager.STREAM_ALARM)
                am.setStreamVolume(android.media.AudioManager.STREAM_ALARM, am.getStreamMaxVolume(android.media.AudioManager.STREAM_ALARM), 0)
                val un = tono(listOf(Triple(1568.0, 0.0, .12), Triple(2093.0, .14, .12), Triple(1568.0, .28, .12), Triple(2093.0, .42, .14)), "cuadrada", .7, .5)
                val t = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(HZ).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(un.size * 2).setTransferMode(AudioTrack.MODE_STATIC).build()
                t.write(un, 0, un.size)
                val fin = System.currentTimeMillis() + segundos * 1000L
                while (System.currentTimeMillis() < fin) { t.stop(); t.reloadStaticData(); t.play(); Thread.sleep(900) }
                t.release()
                am.setStreamVolume(android.media.AudioManager.STREAM_ALARM, antes, 0)
            } catch (_: Exception) {}
        }.start()
    }
}
