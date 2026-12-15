package com.jarvis.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.File

class JarvisApp : Application() {
    override fun onCreate() {
        super.onCreate()
        app = this
        Ajustes.iniciar(this)
        Ajustes.medirMemoria(this)
        Ajustes.estrenarHud()
        Memoria.iniciar(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CANAL_ESCUCHA, "Jarvis escuchando", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CANAL_AVISOS, "Avisos de Jarvis", NotificationManager.IMPORTANCE_HIGH))
        Avisos.crearCanal(this)
        asistente = Asistente(this)
        Avisos.reprogramarTodos(this)
        // Los cerebros viejos (.task, de la versión 0.2) ya no sirven con el motor nuevo: libera ese espacio
        Thread { Rutas.cerebros.listFiles()?.filter { it.name.endsWith(".task") || it.name.endsWith(".parte") }?.forEach { it.delete() } }.start()
    }

    companion object {
        lateinit var app: JarvisApp
        lateinit var asistente: Asistente
        const val CANAL_ESCUCHA = "escucha"
        const val CANAL_AVISOS = "avisos"
    }
}

/** Preferencias guardadas en el teléfono. */
object Ajustes {
    private lateinit var p: SharedPreferences
    fun iniciar(c: Context) { p = c.getSharedPreferences("jarvis", Context.MODE_PRIVATE) }

    var personalidad: String
        get() = p.getString("personalidad", "jarvis")!!
        set(v) = p.edit().putString("personalidad", v).apply()
    var siempre: Boolean
        get() = p.getBoolean("siempre", true)
        set(v) = p.edit().putBoolean("siempre", v).apply()
    /** Nombre con el que se le habla: el propio del usuario, o el de la IA elegida. */
    val palabra: String get() = palabraPropia.ifBlank { Personalidades.actual().nombre.replace(".", "").lowercase().replace("ó", "o") }
    var tipoVoz: String          // "sistema" | "neuronal"
        get() = p.getString("tipoVoz", "sistema")!!
        set(v) = p.edit().putString("tipoVoz", v).apply()
    var velocidad: Float
        get() = p.getFloat("velocidad", 1.0f)
        set(v) = p.edit().putFloat("velocidad", v.coerceIn(0.6f, 1.8f)).apply()
    var burbuja: Boolean
        get() = p.getBoolean("burbuja", false)
        set(v) = p.edit().putBoolean("burbuja", v).apply()
    var comandos: String          // JSON de Comandos personalizados
        get() = p.getString("comandos", "[]")!!
        set(v) = p.edit().putString("comandos", v).apply()
    var estilo: String            // "hud" | "clasico" | "stark"
        get() = p.getString("estilo", "hud")!!
        set(v) = p.edit().putString("estilo", v).apply()
    /** El Visor HUD y el Holograma Stark siempre van con fondo oscuro. */
    val siempreOscuro get() = estilo == "stark" || estilo == "hud"
    /** Con la 0.9 el Visor HUD pasa a ser el estilo de todos (una sola vez; luego cada quien elige). */
    fun estrenarHud() { if (!p.getBoolean("hud_estrenado", false)) p.edit().putString("estilo", "hud").putBoolean("hud_estrenado", true).apply() }
    var appMusica: String         // "auto" | "spotify" | "applemusic" | "youtubemusic"
        get() = p.getString("appMusica", "auto")!!
        set(v) = p.edit().putString("appMusica", v).apply()
    var appMensajes: String       // "auto" | "whatsapp" | "sms" | "telegram"
        get() = p.getString("appMensajes", "auto")!!
        set(v) = p.edit().putString("appMensajes", v).apply()
    var desbloqueadas: Set<String>
        get() = p.getStringSet("desbloqueadas", emptySet())!!.toSet()
        set(v) = p.edit().putStringSet("desbloqueadas", v).apply()
    var tema: String              // "auto" | "oscuro" | "claro"
        get() = p.getString("tema", "auto")!!
        set(v) = p.edit().putString("tema", v).apply()
    var gpuFalla: Boolean
        get() = p.getBoolean("gpuFalla", false)
        set(v) = p.edit().putBoolean("gpuFalla", v).apply()
    var cerebroArchivo: String
        get() = p.getString("cerebroArchivo", "")!!
        set(v) = p.edit().putString("cerebroArchivo", v).apply()
    var vozNeuronalId: String
        get() = p.getString("vozNeuronalId", "")!!
        set(v) = p.edit().putString("vozNeuronalId", v).apply()
    /** Idioma para escuchar y hablar: es-US, es-ES, en-US, pt-BR, fr-FR, it-IT, de-DE */
    var idioma: String
        get() = p.getString("idioma", "es-US")!!
        set(v) = p.edit().putString("idioma", v).apply()
    /** auto = Google si está disponible (más preciso); offline = solo Vosk */
    var reconocimiento: String
        get() = p.getString("reconocimiento", "auto")!!
        set(v) = p.edit().putString("reconocimiento", v).apply()
    /** Palabra de activación personalizada; vacía = el nombre de la IA elegida */
    var palabraPropia: String
        get() = p.getString("palabraPropia", "")!!
        set(v) = p.edit().putString("palabraPropia", v.lowercase().trim()).apply()
    // ── v0.8: tú y el día a día ──
    var nombre: String            // cómo te llama la IA
        get() = p.getString("nombre", "")!!
        set(v) = p.edit().putString("nombre", v.trim().take(30)).apply()
    var avatar: Boolean           // avatar tierno para KAREN, E.D.I.T.H. y F.R.I.D.A.Y.
        get() = p.getBoolean("avatar", false)
        set(v) = p.edit().putBoolean("avatar", v).apply()
    var sencillo: Boolean         // modo sencillo: letra grande y menos opciones
        get() = p.getBoolean("sencillo", false)
        set(v) = p.edit().putBoolean("sencillo", v).apply()
    var anunciarLlamadas: Boolean
        get() = p.getBoolean("anunciarLlamadas", true)
        set(v) = p.edit().putBoolean("anunciarLlamadas", v).apply()
    var leerMensajes: Boolean     // lee en voz alta los mensajes que llegan (modo carro)
        get() = p.getBoolean("leerMensajes", false)
        set(v) = p.edit().putBoolean("leerMensajes", v).apply()
    var avisosBateria: Boolean
        get() = p.getBoolean("avisosBateria", true)
        set(v) = p.edit().putBoolean("avisosBateria", v).apply()
    var sonidoIA: Boolean         // cada IA con su sonido al despertar
        get() = p.getBoolean("sonidoIA", true)
        set(v) = p.edit().putBoolean("sonidoIA", v).apply()
    var emergenciaNumero: String
        get() = p.getString("emergenciaNumero", "911")!!
        set(v) = p.edit().putString("emergenciaNumero", v.filter { it.isDigit() || it == '+' }.ifBlank { "911" }).apply()
    var contactoConfianza: String
        get() = p.getString("contactoConfianza", "")!!
        set(v) = p.edit().putString("contactoConfianza", v.trim()).apply()
    var clima: Boolean            // usa internet para el clima
        get() = p.getBoolean("clima", false)
        set(v) = p.edit().putBoolean("clima", v).apply()
    var ciudad: String            // vacía = la ubicación del teléfono
        get() = p.getString("ciudad", "")!!
        set(v) = p.edit().putString("ciudad", v.trim()).apply()
    /** Procesador del cerebro: auto | gpu | cpu. En auto, los teléfonos con poca memoria usan el CPU. */
    var procesador: String
        get() = p.getString("procesador", "auto")!!
        set(v) = p.edit().putString("procesador", v).putBoolean("gpuFalla", false).apply()
    /** Teléfonos de 4 GB o menos (como el A50): menos memoria para el cerebro y animación más ligera. */
    var pocaMemoria = false; private set
    var ramGb = 0.0; private set
    var nucleos = Runtime.getRuntime().availableProcessors(); private set
    fun medirMemoria(c: android.content.Context) {
        val mi = android.app.ActivityManager.MemoryInfo()
        c.getSystemService(android.app.ActivityManager::class.java).getMemoryInfo(mi)
        pocaMemoria = mi.totalMem < 5_500_000_000L
        ramGb = mi.totalMem / 1_073_741_824.0
        nucleos = Runtime.getRuntime().availableProcessors()
    }
    /** Lo recomendado para este teléfono (gama, cerebro, procesador, hilos). */
    fun perfil() = Equipos.perfil(ramGb, nucleos)

    /** Hilos del CPU para el cerebro: -1 = automático (según el teléfono), 0 = los que decida el motor, o 2/4/6/8. */
    var cerebroHilos: Int
        get() = p.getInt("cerebroHilos", -1)
        set(v) = p.edit().putInt("cerebroHilos", v).apply()
    fun hilosEfectivos(): Int = cerebroHilos.takeIf { it >= 0 } ?: perfil().hilos
    /** Largo de las respuestas del cerebro: corta | normal | larga. */
    var largoRespuesta: String
        get() = p.getString("largoRespuesta", "normal")!!
        set(v) = p.edit().putString("largoRespuesta", v).apply()
    /** Cuánto recuerda de la charla: poca | normal | mucha. */
    var memoriaCharla: String
        get() = p.getString("memoriaCharla", "normal")!!
        set(v) = p.edit().putString("memoriaCharla", v).apply()
    /** Soltar el cerebro de la memoria tras 3 minutos sin usarlo: auto | si | no. */
    var soltarCerebro: String
        get() = p.getString("soltarCerebro", "auto")!!
        set(v) = p.edit().putString("soltarCerebro", v).apply()
    fun soltarEfectivo(): Boolean = when (soltarCerebro) { "si" -> true; "no" -> false; else -> perfil().soltar }
    /** Términos y Privacidad: sube TERMINOS_VERSION cuando cambien de forma importante y la app los volverá a pedir. */
    const val TERMINOS_VERSION = 1
    val terminosAceptados: Int get() = p.getInt("terminos", 0)
    fun terminosOk() = terminosAceptados >= TERMINOS_VERSION
    fun aceptarTerminos() = p.edit().putInt("terminos", TERMINOS_VERSION).putLong("terminosFecha", System.currentTimeMillis()).apply()
    /** Deja el cerebro como se recomienda para este teléfono. */
    fun aplicarRecomendado() {
        val r = perfil()
        p.edit().putString("procesador", r.procesador).putBoolean("gpuFalla", false).putInt("cerebroHilos", -1)
            .putString("soltarCerebro", "auto").putString("memoriaCharla", if (r.gama == Equipos.Gama.BASICA) "poca" else "normal").apply()
    }
    var unidades: String          // auto | c | f
        get() = p.getString("unidades", "auto")!!
        set(v) = p.edit().putString("unidades", v).apply()

    fun vozSistemaDe(ia: String): String = p.getString("voz_$ia", "")!!
    fun ponerVozSistema(ia: String, nombre: String) = p.edit().putString("voz_$ia", nombre).apply()

    fun json() = JSONObject().apply {
        put("personalidad", personalidad); put("siempre", siempre); put("palabra", palabra)
        put("tipoVoz", tipoVoz); put("velocidad", velocidad.toDouble()); put("burbuja", burbuja)
        put("vozNeuronalId", vozNeuronalId); put("idioma", idioma); put("reconocimiento", reconocimiento)
        put("palabraPropia", palabraPropia); put("vozSistema", vozSistemaDe(personalidad))
        put("personalidad", Personalidades.actual().id); put("tema", tema); put("appMensajes", appMensajes); put("appMusica", appMusica); put("estilo", estilo)
        put("desbloqueadas", org.json.JSONArray(desbloqueadas.toList())); put("secretas", Personalidades.bloqueadas().size)
        put("nombre", nombre); put("avatar", avatar); put("sencillo", sencillo); put("anunciarLlamadas", anunciarLlamadas); put("leerMensajes", leerMensajes)
        put("avisosBateria", avisosBateria); put("sonidoIA", sonidoIA); put("emergenciaNumero", emergenciaNumero); put("contactoConfianza", contactoConfianza)
        put("clima", clima); put("ciudad", ciudad); put("unidades", unidades)
        put("procesador", procesador); put("pocaMemoria", pocaMemoria)
        put("terminosOk", terminosOk()); put("terminosVersion", TERMINOS_VERSION)
        put("cerebroHilos", cerebroHilos); put("largoRespuesta", largoRespuesta); put("memoriaCharla", memoriaCharla); put("soltarCerebro", soltarCerebro)
        val r = perfil()
        put("equipo", JSONObject().put("ram", ramGb).put("nucleos", nucleos).put("gama", r.gama.id)
            .put("gamaNombre", tr(r.gama.es, r.gama.en)).put("cerebro", r.cerebro).put("procesador", r.procesador)
            .put("hilos", r.hilos).put("soltar", r.soltar).put("hilosUsados", hilosEfectivos()).put("soltando", soltarEfectivo())
            .put("modelo", android.os.Build.MODEL ?: "").put("chip", if (android.os.Build.VERSION.SDK_INT >= 31) android.os.Build.SOC_MODEL ?: "" else android.os.Build.HARDWARE ?: ""))
    }
}

/** Carpetas donde viven los modelos descargados. */
object Rutas {
    private val base get() = JarvisApp.app.filesDir
    val oidos get() = File(base, "oidos/vosk-model-small-es-0.42")
    val cerebros get() = File(base, "cerebros").apply { mkdirs() }
    val voces get() = File(base, "voces").apply { mkdirs() }
    val vozNeuronal get() = File(voces, "kokoro_int8_gpu_fp16.litertlm")
    fun oidosListos() = File(oidos, "am/final.mdl").exists() || File(oidos, "final.mdl").exists() || File(oidos, "conf/model.conf").exists()
    fun cerebroActual(): File? = Ajustes.cerebroArchivo.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.length() > 1_000_000 && it.name.endsWith(".litertlm") }
}

/** Canal de eventos hacia la interfaz (la pantalla los recibe como JSON). */
object Bus {
    @Volatile var oyente: ((String) -> Unit)? = null
    private val principal = Handler(Looper.getMainLooper())
    var estadoActual = "reposo"; private set

    fun emitir(tipo: String, datos: JSONObject = JSONObject()) {
        datos.put("tipo", tipo)
        val s = datos.toString()
        principal.post { oyente?.invoke(s) }
    }
    fun estado(e: String, detalle: String = "") {
        estadoActual = e
        emitir("estado", JSONObject().put("estado", e).put("detalle", detalle))
    }
}

/** Registro de tiempos para medir el retraso (se ve con: adb logcat -s JarvisTiempo). */
object Tiempo {
    @Volatile private var t0 = 0L
    fun inicio(que: String) { t0 = System.currentTimeMillis(); android.util.Log.i("JarvisTiempo", "▶ $que") }
    fun marca(que: String) { val d = if (t0 > 0) System.currentTimeMillis() - t0 else -1; android.util.Log.i("JarvisTiempo", "+${d}ms  $que") }
}
