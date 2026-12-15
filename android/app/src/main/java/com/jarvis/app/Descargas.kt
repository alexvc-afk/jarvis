package com.jarvis.app

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream

/** Descarga los módulos grandes la primera vez: oídos, cerebro y voz neuronal. */
object Descargas {
    data class Modulo(val id: String, val nombre: String, val mb: Int, val detalle: String = "")

    val MODULOS = listOf(
        Modulo("oidos", "Oídos", 40, "Reconocimiento de voz sin internet"),
        Modulo("cerebro_ligero", "Cerebro rápido", 331, "Qwen3 0.6B · para cualquier teléfono"),
        Modulo("cerebro_mejor", "Cerebro listo", 932, "Qwen3 1.7B · para 8 GB de RAM o más"),
        Modulo("cerebro_experto", "Cerebro experto", 2168, "Qwen3 4B · para 12 GB de RAM o más"),
        Modulo("voz", "Voz neuronal", 100, "Kokoro · voz más natural"),
    )
    private const val URL_OIDOS = "https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip"
    private val REPOS = mapOf("cerebro_ligero" to "litert-community/Qwen3-0.6B-int4",
                              "cerebro_mejor" to "litert-community/Qwen3-1.7B",
                              "cerebro_experto" to "litert-community/Qwen3-4B")
    // Archivo preferido de cada uno (si Hugging Face cambia los nombres, se busca otro .litertlm compatible)
    private val PREFERIDOS = mapOf("cerebro_ligero" to "qwen3_0.6b_nothink_q4_block32_ekv1280.litertlm",
                                   "cerebro_mejor" to "Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm",
                                   "cerebro_experto" to "qwen3_4b_mixed_int4.litertlm")
    private const val URL_VOZ = "https://huggingface.co/litert-community/Kokoro-82M/resolve/main/kokoro_int8_gpu_fp16.litertlm"

    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val trabajos = ConcurrentHashMap<String, Job>()
    val progreso = ConcurrentHashMap<String, Int>()

    fun enCurso(id: String) = trabajos[id]?.isActive == true

    fun estado(): JSONObject = JSONObject().apply {
        for (m in MODULOS) put(m.id, JSONObject().apply {
            put("nombre", m.nombre); put("mb", m.mb); put("detalle", m.detalle)
            put("listo", listo(m.id)); put("descargando", enCurso(m.id)); put("progreso", progreso[m.id] ?: 0)
        })
    }

    fun listo(id: String): Boolean = when (id) {
        "oidos" -> Rutas.oidosListos()
        "voz" -> Rutas.vozNeuronal.exists() && Rutas.vozNeuronal.length() > 1_000_000
        else -> Rutas.cerebroActual()?.name?.let { n -> archivoDe(id)?.let { it.name == n } ?: false } ?: false
    }

    private fun archivoDe(id: String): File? = Rutas.cerebros.listFiles()?.firstOrNull { it.name.startsWith("$id--") }

    fun iniciar(id: String, alTerminar: (Boolean, String) -> Unit = { _, _ -> }) {
        if (enCurso(id)) return
        trabajos[id] = alcance.launch {
            val (ok, msg) = try {
                when (id) {
                    "oidos" -> bajarOidos()
                    "voz" -> bajarArchivo(URL_VOZ, Rutas.vozNeuronal, id).let { true to "Voz neuronal lista." }
                    in REPOS.keys -> bajarCerebro(id)
                    else -> false to "Módulo desconocido."
                }
            } catch (e: Throwable) {
                Log.e("Descargas", "Falló $id", e)
                false to "No se pudo descargar: ${e.message ?: "error de red"}"
            }
            progreso.remove(id)
            Bus.emitir("descarga", JSONObject().put("modulo", id).put("listo", ok).put("mensaje", msg).put("fin", true))
            alTerminar(ok, msg)
        }
    }

    fun cancelar(id: String) { trabajos[id]?.cancel() }

    fun borrar(id: String) {
        when (id) {
            "oidos" -> Rutas.oidos.parentFile?.deleteRecursively()
            "voz" -> Rutas.vozNeuronal.delete()
            else -> archivoDe(id)?.let { f ->
                if (Rutas.cerebroActual()?.absolutePath == f.absolutePath) { JarvisApp.asistente.cerebro.local.liberar(); Ajustes.cerebroArchivo = "" }
                f.delete()
            }
        }
    }

    private fun bajarOidos(): Pair<Boolean, String> {
        val zip = File(JarvisApp.app.cacheDir, "oidos.zip")
        bajarArchivo(URL_OIDOS, zip, "oidos")
        val destino = Rutas.oidos.parentFile!!
        destino.deleteRecursively(); destino.mkdirs()
        ZipInputStream(zip.inputStream().buffered()).use { z ->
            var e = z.nextEntry
            while (e != null) {
                val f = File(destino, e.name)
                if (!f.canonicalPath.startsWith(destino.canonicalPath)) throw SecurityException("zip inválido")
                if (e.isDirectory) f.mkdirs() else { f.parentFile?.mkdirs(); FileOutputStream(f).use { z.copyTo(it) } }
                e = z.nextEntry
            }
        }
        zip.delete()
        return if (Rutas.oidosListos()) true to "Oídos listos." else false to "El modelo de voz se descargó incompleto."
    }

    private fun bajarCerebro(id: String): Pair<Boolean, String> {
        val repo = REPOS.getValue(id)
        val archivo = (try { elegirArchivo(id, repo) } catch (e: Throwable) { PREFERIDOS[id] })
            ?: return false to "No encontré un modelo compatible en $repo."
        val destino = File(Rutas.cerebros, "$id--${archivo.substringAfterLast('/')}")
        val mb = MODULOS.first { it.id == id }.mb.toLong()
        val libre = Rutas.cerebros.usableSpace / 1_048_576 + (archivoDe(id)?.length() ?: 0) / 1_048_576
        if (libre < mb + 200) return false to "No hay espacio: necesito ${mb + 200} MB libres y hay $libre MB."
        Rutas.cerebros.listFiles()?.filter { it.name.startsWith("$id--") && it.name != destino.name }?.forEach { it.delete() }
        bajarArchivo("https://huggingface.co/$repo/resolve/main/$archivo", destino, id)
        Ajustes.cerebroArchivo = destino.absolutePath
        JarvisApp.asistente.cerebro.local.liberar()
        return true to "Cerebro listo."
    }

    /** Pregunta a Hugging Face qué archivos tiene el modelo y elige uno compatible (.litertlm). */
    private fun elegirArchivo(id: String, repo: String): String? {
        val c = abrir("https://huggingface.co/api/models/$repo")
        val texto = c.inputStream.bufferedReader().use { it.readText() }
        val sib: JSONArray = JSONObject(texto).optJSONArray("siblings") ?: return PREFERIDOS[id]
        val nombres = (0 until sib.length()).map { sib.getJSONObject(it).getString("rfilename") }.filter { it.endsWith(".litertlm") }
        PREFERIDOS[id]?.let { p -> nombres.firstOrNull { it == p }?.let { return it } }
        return when (id) {
            "cerebro_ligero" -> nombres.firstOrNull { it.contains("nothink", true) } ?: nombres.firstOrNull()
            else -> nombres.firstOrNull { it.contains("wi4", true) } ?: nombres.firstOrNull { it.contains("int4", true) || it.contains("q4", true) } ?: nombres.firstOrNull()
        }
    }

    private fun abrir(url: String): HttpURLConnection {
        var u = url
        repeat(6) {
            val c = (URL(u).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false; connectTimeout = 20000; readTimeout = 30000
                setRequestProperty("User-Agent", "JarvisApp/0.1")
            }
            val code = c.responseCode
            if (code in 300..399) { u = URL(URL(u), c.getHeaderField("Location")).toString(); c.disconnect(); return@repeat }
            if (code >= 400) throw RuntimeException("el servidor respondió $code")
            return c
        }
        throw RuntimeException("demasiadas redirecciones")
    }

    private fun bajarArchivo(url: String, destino: File, id: String) {
        val tmp = File(destino.parentFile, destino.name + ".parte")
        val c = abrir(url)
        val total = c.contentLengthLong
        var leido = 0L
        var ultimo = -1
        c.inputStream.use { ent ->
            FileOutputStream(tmp).use { sal ->
                val buf = ByteArray(1 shl 16)
                while (true) {
                    if (trabajos[id]?.isActive == false) throw InterruptedException("cancelado")
                    val n = ent.read(buf); if (n < 0) break
                    sal.write(buf, 0, n); leido += n
                    val pct = if (total > 0) (leido * 100 / total).toInt() else -1
                    if (pct != ultimo) {
                        ultimo = pct; progreso[id] = pct
                        Bus.emitir("descarga", JSONObject().put("modulo", id).put("progreso", pct).put("mb", leido / 1_048_576))
                    }
                }
            }
        }
        if (total > 0 && leido < total) throw RuntimeException("descarga incompleta")
        destino.delete(); tmp.renameTo(destino)
    }
}
