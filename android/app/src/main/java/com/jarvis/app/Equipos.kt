package com.jarvis.app

/**
 * Perfil del teléfono para elegir el cerebro adecuado. Es Kotlin puro (se prueba en EquiposTest):
 * con la RAM y los núcleos del teléfono decide la gama y recomienda modelo, procesador e hilos.
 * La RAM que reporta Android es un poco menor que la de la caja (un teléfono de 4 GB dice ~3.6 GB).
 */
object Equipos {
    enum class Gama(val id: String, val es: String, val en: String) {
        BASICA("basica", "gama básica", "entry level"),
        MEDIA("media", "gama media", "mid range"),
        ALTA("alta", "gama alta", "high end"),
        TOPE("tope", "tope de gama", "flagship"),
    }

    data class Perfil(
        val gama: Gama,
        val cerebro: String,        // módulo recomendado (id de Descargas)
        val procesador: String,     // auto | gpu | cpu
        val hilos: Int,             // hilos del CPU para el cerebro (0 = los que decida el motor)
        val soltar: Boolean,        // soltar el cerebro de la memoria cuando no se usa
    )

    fun gama(ramGb: Double): Gama = when {
        ramGb < 5.0 -> Gama.BASICA       // 3 y 4 GB (Moto G, Galaxy A50…)
        ramGb < 7.0 -> Gama.MEDIA        // 6 GB
        ramGb < 11.0 -> Gama.ALTA        // 8 GB (Galaxy S22…)
        else -> Gama.TOPE                // 12 GB o más
    }

    fun perfil(ramGb: Double, nucleos: Int): Perfil {
        val g = gama(ramGb)
        // En los de 8 núcleos (4 grandes + 4 chicos) usar 4 hilos rinde más que usar todos; en los chicos, uno menos que todos
        val hilos = when { nucleos >= 8 -> 4; nucleos >= 4 -> nucleos - 1; else -> 0 }.coerceAtLeast(0)
        return when (g) {
            Gama.BASICA -> Perfil(g, "cerebro_ligero", "cpu", hilos, soltar = true)
            Gama.MEDIA -> Perfil(g, "cerebro_ligero", "auto", hilos, soltar = false)
            Gama.ALTA -> Perfil(g, "cerebro_mejor", "auto", 0, soltar = false)
            Gama.TOPE -> Perfil(g, "cerebro_experto", "auto", 0, soltar = false)
        }
    }

    /** RAM mínima (GB reportados por Android) con la que cada cerebro va bien; con menos se avisa antes de bajarlo. */
    fun ramMinima(cerebro: String): Double = when (cerebro) {
        "cerebro_mejor" -> 5.0
        "cerebro_experto" -> 7.0
        else -> 0.0
    }

    /** Largo de respuesta: cuántas frases dice como máximo, cuántos tokens genera y cuántas letras deja pasar. */
    data class Largo(val frases: Int, val tokens: Int, val letras: Int)
    fun largo(id: String): Largo = when (id) {
        "corta" -> Largo(1, 120, 220)
        "larga" -> Largo(6, 640, 900)
        else -> Largo(3, 320, 420)
    }

    /** Cuántos turnos recuerda la charla antes de empezar una nueva (menos = menos memoria y más rápido). */
    fun turnos(id: String): Int = when (id) { "poca" -> 4; "mucha" -> 24; else -> 12 }
}
