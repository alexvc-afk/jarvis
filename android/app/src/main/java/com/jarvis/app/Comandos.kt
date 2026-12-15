package com.jarvis.app

import org.json.JSONArray
import org.json.JSONObject

/**
 * Comandos personalizados que el usuario escribe en el Panel:
 *  - "contacto": un apodo para un contacto ("la Viuda Negra" → "Mamá"). Sirve para llamar y para mensajes.
 *  - "frase": una frase exacta que hace otra cosa ("modo fiesta" → "pon música").
 * Se revisan ANTES que los contactos normales y que los demás comandos.
 */
object Comandos {
    data class Item(val tipo: String, val frase: String, val destino: String)

    /** Quita artículos y "a/al" del principio: "a la Viuda Negra" y "viuda negra" son lo mismo. */
    fun base(t: String) = Intenciones.normalizar(t)
        .replace(Regex("^((a|al|a la|a el|la|el|los|las|mi|mis|el senor|la senora|don|dona) )+"), "").trim()

    fun leer(json: String): List<Item> = try {
        val a = JSONArray(json)
        (0 until a.length()).mapNotNull { i ->
            val o = a.getJSONObject(i)
            val tipo = o.optString("tipo"); val frase = o.optString("frase").trim(); val destino = o.optString("destino").trim()
            if (tipo in listOf("contacto", "frase") && frase.isNotBlank() && destino.isNotBlank()) Item(tipo, frase, destino) else null
        }
    } catch (_: Throwable) { emptyList() }

    fun escribir(l: List<Item>): String = JSONArray().apply {
        l.forEach { put(JSONObject().put("tipo", it.tipo).put("frase", it.frase).put("destino", it.destino)) }
    }.toString()

    private fun lista(): List<Item> = try { leer(Ajustes.comandos) } catch (_: Throwable) { emptyList() }

    /** Si "quien" es un apodo guardado, devuelve el contacto real. */
    fun contactoDe(quien: String, l: List<Item> = lista()): String? =
        l.firstOrNull { it.tipo == "contacto" && base(it.frase) == base(quien) && base(quien).isNotBlank() }?.destino

    /** Si lo que dijiste es exactamente una de tus frases, devuelve la orden que la reemplaza. */
    fun frase(texto: String, l: List<Item> = lista()): String? {
        val n = Intenciones.normalizar(texto)
        return l.firstOrNull { it.tipo == "frase" && Intenciones.normalizar(it.frase) == n && n.isNotBlank() }?.destino
    }
}
