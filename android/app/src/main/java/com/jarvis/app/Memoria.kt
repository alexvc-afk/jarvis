package com.jarvis.app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lo que Jarvis guarda de tu día a día, solo en este teléfono: recordatorios, temporizadores, listas, notas,
 * recuerdos, gastos, lugares y rutinas. (Nada sale del teléfono.)
 */
object Memoria {
    private var p: SharedPreferences? = null
    fun iniciar(c: Context) { p = c.getSharedPreferences("jarvis_diario", Context.MODE_PRIVATE) }
    private fun leer(k: String, d: String) = p?.getString(k, d) ?: d
    private fun poner(k: String, v: String) { p?.edit()?.putString(k, v)?.apply() }

    // ── Recordatorios y temporizadores ──
    data class Aviso(val id: Int, val tipo: String, val texto: String, val cuando: Long, val creado: Long = System.currentTimeMillis())

    @Synchronized fun avisos(): List<Aviso> = try {
        val a = JSONArray(leer("avisos", "[]"))
        (0 until a.length()).map { a.getJSONObject(it) }.map { Aviso(it.getInt("id"), it.getString("tipo"), it.optString("texto"), it.getLong("cuando"), it.optLong("creado")) }
            .sortedBy { it.cuando }
    } catch (_: Exception) { emptyList() }

    @Synchronized private fun guardarAvisos(l: List<Aviso>) = poner("avisos", JSONArray().apply {
        l.forEach { put(JSONObject().put("id", it.id).put("tipo", it.tipo).put("texto", it.texto).put("cuando", it.cuando).put("creado", it.creado)) }
    }.toString())

    @Synchronized fun agregarAviso(tipo: String, texto: String, cuando: Long): Aviso {
        val id = (p?.getInt("sigId", 100) ?: 100) + 1
        p?.edit()?.putInt("sigId", id)?.apply()
        val a = Aviso(id, tipo, texto, cuando)
        guardarAvisos(avisos() + a)
        return a
    }
    @Synchronized fun quitarAviso(id: Int) = guardarAvisos(avisos().filter { it.id != id })
    fun aviso(id: Int) = avisos().firstOrNull { it.id == id }

    // ── Listas ──
    fun listas(): LinkedHashMap<String, MutableList<String>> = try {
        val o = JSONObject(leer("listas", "{}"))
        LinkedHashMap<String, MutableList<String>>().also { m ->
            o.keys().forEach { k -> val a = o.getJSONArray(k); m[k] = (0 until a.length()).map { a.getString(it) }.toMutableList() }
        }
    } catch (_: Exception) { LinkedHashMap() }
    fun guardarListas(m: Map<String, List<String>>) = poner("listas", JSONObject().apply { m.forEach { (k, v) -> put(k, JSONArray(v)) } }.toString())

    // ── Notas, recuerdos y gastos ──
    data class Apunte(val texto: String, val t: Long, val monto: Double = 0.0)
    private fun apuntes(k: String): List<Apunte> = try {
        val a = JSONArray(leer(k, "[]"))
        (0 until a.length()).map { a.getJSONObject(it) }.map { Apunte(it.optString("texto"), it.optLong("t"), it.optDouble("monto", 0.0)) }
    } catch (_: Exception) { emptyList() }
    private fun guardarApuntes(k: String, l: List<Apunte>) = poner(k, JSONArray().apply {
        l.takeLast(500).forEach { put(JSONObject().put("texto", it.texto).put("t", it.t).put("monto", it.monto)) }
    }.toString())

    fun notas() = apuntes("notas")
    fun guardarNotas(l: List<Apunte>) = guardarApuntes("notas", l)
    fun recuerdos() = apuntes("recuerdos")
    fun guardarRecuerdos(l: List<Apunte>) = guardarApuntes("recuerdos", l)
    fun gastos() = apuntes("gastos")
    fun guardarGastos(l: List<Apunte>) = guardarApuntes("gastos", l)

    private val VACIAS = setOf("de", "del", "la", "el", "los", "las", "lo", "que", "en", "y", "a", "al", "un", "una", "unos", "unas", "mi", "mis", "me", "te", "tu", "su",
        "se", "es", "son", "esta", "donde", "cual", "cuales", "como", "cuando", "quien", "dije", "dijiste", "sobre", "acuerdas", "recuerdas", "por", "para", "con", "o",
        "what", "where", "did", "i", "the", "my", "a", "an", "is", "are", "of", "to", "in", "on", "you", "tell", "told", "about", "remember", "do", "it", "that")
    private fun raices(t: String) = Intenciones.normalizar(t).split(" ").filter { it.length > 1 && it !in VACIAS }.map { if (it.length > 5) it.take(5) else it }.toSet()

    /** El recuerdo que más palabras comparte con la pregunta (y cuántas comparte). */
    fun buscarRecuerdo(pregunta: String): Pair<Apunte, Int>? {
        val q = raices(pregunta); if (q.isEmpty()) return null
        return recuerdos().mapIndexed { i, r -> Triple(r, raices(r.texto).count { it in q }, i) }
            .filter { it.second > 0 }.maxWithOrNull(compareBy({ it.second }, { it.third }))?.let { it.first to it.second }
    }

    // ── Lugares ──
    data class Lugar(val nombre: String, val direccion: String)
    fun lugares(): List<Lugar> = try {
        val a = JSONArray(leer("lugares", "[]"))
        (0 until a.length()).map { a.getJSONObject(it) }.map { Lugar(it.optString("nombre"), it.optString("direccion")) }.filter { it.nombre.isNotBlank() && it.direccion.isNotBlank() }
    } catch (_: Exception) { emptyList() }
    fun guardarLugares(json: String) = poner("lugares", JSONArray().apply {
        try { val a = JSONArray(json); for (i in 0 until a.length()) { val o = a.getJSONObject(i)
            if (o.optString("nombre").isNotBlank() && o.optString("direccion").isNotBlank()) put(JSONObject().put("nombre", o.optString("nombre").trim()).put("direccion", o.optString("direccion").trim())) } } catch (_: Exception) {}
    }.toString())
    private fun baseLugar(t: String) = Intenciones.normalizar(t).replace(Regex("^((a|al|a la|a el|la|el|mi|my|the|to|hasta|hacia) )+"), "").trim()
    fun lugar(dicho: String): Lugar? { val b = baseLugar(dicho); if (b.isBlank()) return null
        return lugares().firstOrNull { baseLugar(it.nombre) == b } ?: lugares().firstOrNull { val n = baseLugar(it.nombre); n.length >= 3 && (b == "$n de $n" || b.startsWith("$n ") && b.split(" ").size <= 2) } }

    // ── Rutinas ──
    data class Rutina(val frase: String, val pasos: List<String>, val bt: String = "", val activa: Boolean = true)
    private fun rutinasPorDefecto(en: Boolean) = if (en) listOf(
        Rutina("good morning", listOf("saluda", "what time is it", "daily briefing", "weather today", "how much battery do i have")),
        Rutina("good night", listOf("saluda", "what do i have tomorrow", "turn on do not disturb")),
        Rutina("car mode", listOf("read my messages out loud", "volume to 80", "open maps"))
    ) else listOf(
        Rutina("buenos días", listOf("saluda", "qué hora es", "resumen del día", "clima de hoy", "cuánta batería tengo")),
        Rutina("buenas noches", listOf("saluda", "qué tengo mañana", "activa no molestar")),
        Rutina("modo carro", listOf("activa la lectura de mensajes", "sube el volumen al 80", "abre maps")))

    fun rutinas(): List<Rutina> {
        val s = p?.getString("rutinas", null) ?: return rutinasPorDefecto(try { Ajustes.idioma.startsWith("en") } catch (_: Throwable) { false })
        return try {
            val a = JSONArray(s)
            (0 until a.length()).map { a.getJSONObject(it) }.map { o ->
                val pa = o.optJSONArray("pasos") ?: JSONArray()
                Rutina(o.optString("frase"), (0 until pa.length()).map { pa.getString(it) }.filter { it.isNotBlank() }, o.optString("bt"), o.optBoolean("activa", true))
            }.filter { it.frase.isNotBlank() }
        } catch (_: Exception) { emptyList() }
    }
    fun guardarRutinas(json: String) { try { JSONArray(json); poner("rutinas", json) } catch (_: Exception) {} }
    fun rutinasJson(): JSONArray = JSONArray().apply { rutinas().forEach { r -> put(JSONObject().put("frase", r.frase).put("pasos", JSONArray(r.pasos)).put("bt", r.bt).put("activa", r.activa)) } }

    /** Si lo que dijiste es exactamente la frase de una rutina activa. */
    fun rutinaDe(texto: String): Rutina? {
        val n = Intenciones.normalizar(texto).replace(Regex("^(activa |inicia |pon |empieza |start |run )?(la |el |mi )?(rutina )?"), "").trim()
        if (n.isBlank()) return null
        return rutinas().firstOrNull { it.activa && it.pasos.isNotEmpty() && Intenciones.normalizar(it.frase) == n }
    }

    /** Todo junto para el Panel. */
    fun json(): JSONObject = JSONObject().apply {
        val ahora = System.currentTimeMillis()
        put("ahora", ahora)
        put("avisos", JSONArray().apply { avisos().forEach { put(JSONObject().put("id", it.id).put("tipo", it.tipo).put("texto", it.texto).put("cuando", it.cuando).put("creado", it.creado)) } })
        put("listas", JSONObject().apply { listas().forEach { (k, v) -> put(k, JSONArray(v)) } })
        put("notas", JSONArray().apply { notas().reversed().forEach { put(JSONObject().put("texto", it.texto).put("t", it.t)) } })
        put("recuerdos", JSONArray().apply { recuerdos().reversed().forEach { put(JSONObject().put("texto", it.texto).put("t", it.t)) } })
        put("gastos", JSONArray().apply { gastos().reversed().take(100).forEach { put(JSONObject().put("texto", it.texto).put("t", it.t).put("monto", it.monto)) } })
        put("lugares", JSONArray().apply { lugares().forEach { put(JSONObject().put("nombre", it.nombre).put("direccion", it.direccion)) } })
        put("rutinas", rutinasJson())
    }

    /** El Panel edita una sección entera (listas, notas, recuerdos, gastos). */
    fun guardarDesdePanel(clave: String, json: String) {
        try {
            when (clave) {
                "listas" -> { val o = JSONObject(json); guardarListas(o.keys().asSequence().associateWith { k -> val a = o.getJSONArray(k); (0 until a.length()).map { a.getString(it) } }) }
                "notas", "recuerdos", "gastos" -> { val a = JSONArray(json)
                    guardarApuntes(clave, (0 until a.length()).map { a.getJSONObject(it) }.map { Apunte(it.optString("texto"), it.optLong("t"), it.optDouble("monto", 0.0)) }.sortedBy { it.t }) }
                "lugares" -> guardarLugares(json)
                "rutinas" -> guardarRutinas(json)
            }
        } catch (_: Exception) {}
    }
}
