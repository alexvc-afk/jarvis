package com.jarvis.app

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sqrt

/** Cuentas, porcentajes, propinas y conversiones de unidades. Sin internet y sin el cerebro (no se equivoca). */
object Calculos {

    /** Número para decirse en voz alta: hasta 2 decimales, coma decimal en español. */
    fun fmt(v: Double, en: Boolean): String {
        if (v.isNaN() || v.isInfinite()) return if (en) "undefined" else "indefinido"
        val r = round(v * 100) / 100
        val s = if (abs(r - round(r)) < 1e-9) round(r).toLong().toString() else "%.2f".format(java.util.Locale.US, r).trimEnd('0').trimEnd('.')
        return if (en) s else s.replace('.', ',')
    }
    private fun dinero(v: Double, en: Boolean) = fmt(v, en).let { s -> if (s.contains(if (en) '.' else ',') && s.substringAfter(if (en) '.' else ',').length == 1) s + "0" else s }

    private fun num(s: String): Double? = Diario.monto(s)

    /** (respuesta en español, respuesta en inglés) o null si no es una cuenta. */
    fun resolver(original: String): Pair<String, String>? {
        val t = Diario.normNum(original).replace("¿", "")
        return propina(t) ?: dividirCuenta(t) ?: porcentaje(t) ?: conversion(t) ?: expresion(t)
    }

    private const val N = "(\\d+(?:[.,]\\d+)?|[a-z]+)"

    private fun propina(t: String): Pair<String, String>? {
        val m = Regex("propina (?:del?|de un) $N ?(?:%|por ?ciento)? (?:de|sobre|para|en|a) \\$? ?$N").find(t)
            ?: Regex("$N ?(?:%|percent) tip (?:on|for|of) \\$? ?$N").find(t)
            ?: Regex("tip (?:of )?$N ?(?:%|percent)? (?:on|for) \\$? ?$N").find(t)
        if (m != null) {
            val p = num(m.groupValues[1]) ?: return null; val b = num(m.groupValues[2]) ?: return null
            val tip = b * p / 100
            return "La propina del ${fmt(p, false)} por ciento es ${dinero(tip, false)}, y el total queda en ${dinero(b + tip, false)}." to
                "A ${fmt(p, true)} percent tip is ${dinero(tip, true)}, for a total of ${dinero(b + tip, true)}."
        }
        val m2 = Regex("(?:cuanto (?:dejo|doy|pongo) de propina|cuanta propina (?:dejo|doy)|how much (?:should i )?tip|how much tip) (?:de|sobre|para|en|a|on|for) \\$? ?$N").find(t) ?: return null
        val b = num(m2.groupValues[1]) ?: return null
        return "Sobre ${dinero(b, false)}: con 15 por ciento son ${dinero(b * .15, false)}, con 18 son ${dinero(b * .18, false)} y con 20 son ${dinero(b * .20, false)}." to
            "On ${dinero(b, true)}: 15 percent is ${dinero(b * .15, true)}, 18 is ${dinero(b * .18, true)} and 20 is ${dinero(b * .20, true)}."
    }

    private fun dividirCuenta(t: String): Pair<String, String>? {
        val m = Regex("^(?:divide|dividir|reparte|repartir|split) \\$? ?$N (?:entre|en|between|among|by|for) $N(?: personas| people| amigos)?$").find(t) ?: return null
        val a = num(m.groupValues[1]) ?: return null; val b = num(m.groupValues[2]) ?: return null
        if (b == 0.0) return null
        return "Son ${dinero(a / b, false)} para cada uno." to "That's ${dinero(a / b, true)} each."
    }

    private fun porcentaje(t: String): Pair<String, String>? {
        val m = Regex("(?:el )?$N ?(?:%|por ?ciento|percent) (?:de|of) \\$? ?$N").find(t) ?: return null
        val p = num(m.groupValues[1]) ?: return null; val b = num(m.groupValues[2]) ?: return null
        val r = b * p / 100
        return "El ${fmt(p, false)} por ciento de ${fmt(b, false)} es ${fmt(r, false)}." to "${fmt(p, true)} percent of ${fmt(b, true)} is ${fmt(r, true)}."
    }

    // ── Unidades: factor hacia la unidad base de su tipo ──
    private data class U(val tipo: String, val f: Double, val es: String, val en: String)
    private val UNIDADES: Map<String, U> = buildMap {
        fun u(tipo: String, f: Double, es: String, en: String, vararg nombres: String) { val x = U(tipo, f, es, en); nombres.forEach { put(it, x) } }
        u("masa", 1.0, "kilos", "kilograms", "kilos", "kilo", "kilogramos", "kilogramo", "kg", "kilograms", "kilogram", "kgs")
        u("masa", 0.001, "gramos", "grams", "gramos", "gramo", "g", "gr", "grams", "gram")
        u("masa", 0.45359237, "libras", "pounds", "libras", "libra", "lb", "lbs", "pounds", "pound")
        u("masa", 0.028349523125, "onzas", "ounces", "onzas", "onza", "oz", "ounces", "ounce")
        u("largo", 1000.0, "kilómetros", "kilometers", "kilometros", "kilometro", "km", "kms", "kilometers", "kilometer", "kilometres")
        u("largo", 1.0, "metros", "meters", "metros", "metro", "m", "meters", "meter", "metres")
        u("largo", 0.01, "centímetros", "centimeters", "centimetros", "centimetro", "cm", "centimeters", "centimeter")
        u("largo", 0.001, "milímetros", "millimeters", "milimetros", "milimetro", "mm", "millimeters", "millimeter")
        u("largo", 1609.344, "millas", "miles", "millas", "milla", "mi", "miles", "mile")
        u("largo", 0.3048, "pies", "feet", "pies", "pie", "ft", "feet", "foot")
        u("largo", 0.0254, "pulgadas", "inches", "pulgadas", "pulgada", "in", "inches", "inch")
        u("largo", 0.9144, "yardas", "yards", "yardas", "yarda", "yd", "yards", "yard")
        u("volumen", 1.0, "litros", "liters", "litros", "litro", "l", "liters", "liter", "litres")
        u("volumen", 0.001, "mililitros", "milliliters", "mililitros", "mililitro", "ml", "milliliters", "milliliter")
        u("volumen", 3.785411784, "galones", "gallons", "galones", "galon", "gal", "gallons", "gallon")
        u("volumen", 0.2365882365, "tazas", "cups", "tazas", "taza", "cups", "cup")
        u("volumen", 0.0295735295625, "onzas líquidas", "fluid ounces", "onzas liquidas", "fl oz", "fluid ounces")
        u("velocidad", 1.0, "kilómetros por hora", "kilometers per hour", "kilometros por hora", "km/h", "kmh", "kph", "kilometers per hour")
        u("velocidad", 1.609344, "millas por hora", "miles per hour", "millas por hora", "mph", "miles per hour")
        u("temp", 0.0, "grados Celsius", "degrees Celsius", "celsius", "centigrados", "grados centigrados", "grados celsius", "c", "degrees celsius")
        u("temp", 1.0, "grados Fahrenheit", "degrees Fahrenheit", "fahrenheit", "grados fahrenheit", "f", "degrees fahrenheit", "farenheit", "farenheit")
    }
    private val RX_U = UNIDADES.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }

    private fun conversion(t: String): Pair<String, String>? {
        val a = Regex("(?:cuant[oa]s|how many) ($RX_U) (?:son|hay en|tiene|caben en|equivalen a|is|are|in|make) $N (?:de )?($RX_U)\\b").find(t)
        val b = Regex("(?:^|convierte |convertir |pasa |pasame |cuanto es |cuanto son |cuantos son |cuantas son |convert |whats |what is |how much is )$N (?:de )?($RX_U) (?:a|en|to|in|into|son cuantos|son cuantas) ($RX_U)$").find(t)
        val (v, de, a2) = when {
            a != null -> Triple(num(a.groupValues[2]) ?: return null, a.groupValues[3], a.groupValues[1])
            b != null -> Triple(num(b.groupValues[1]) ?: return null, b.groupValues[2], b.groupValues[3])
            else -> return null
        }
        val u1 = UNIDADES[de] ?: return null; val u2 = UNIDADES[a2] ?: return null
        if (u1.tipo != u2.tipo || u1 == u2) return null
        val r = if (u1.tipo == "temp") {
            if (u1.f == 1.0) (v - 32) * 5 / 9 else v * 9 / 5 + 32
        } else v * u1.f / u2.f
        return "${fmt(v, false)} ${u1.es} son ${fmt(r, false)} ${u2.es}." to "${fmt(v, true)} ${u1.en} is ${fmt(r, true)} ${u2.en}."
    }

    // ── Expresiones: "cuánto es 15 por 8", "raíz de 81", "2 a la 10", "what is 12 times 7" ──
    private fun expresion(t: String): Pair<String, String>? {
        val m = Regex("^(?:cuanto es|cuanto son|cuanto da|cuanto seria|calcula(?:me)?|calcular|haz la cuenta de|what is|whats|how much is|calculate|compute)\\s+(.+)$").find(t)
        val cuerpo = m?.groupValues?.get(1)?.replace(Regex("^(el|la|los|las|the)\\s+"), "") ?: t.takeIf { Regex("^(raiz|square root)").containsMatchIn(it) }
            ?: t.takeIf { Regex("^[\\d.,]+( (mas|menos|por|entre|x|a la|elevado a|dividido entre|plus|minus|times|divided by|to the power of) [\\d.,]+)+$").matches(it) } ?: t.takeIf { Regex("^[\\d\\s.,+\\-*/x×÷^()]+$").matches(it) && Regex("\\d\\s*[+\\-*/x×÷^]\\s*\\d").containsMatchIn(it) } ?: return null
        var e = " " + cuerpo.replace(Regex("\\s+(?:dolares|pesos|bucks|dollars)\\b"), "") + " "
        val reemplazos = listOf(
            "raiz cuadrada de" to " sqrt ", "raiz de" to " sqrt ", "square root of" to " sqrt ",
            "multiplicado por" to " * ", "dividido entre" to " / ", "dividido por" to " / ", "divided by" to " / ",
            "elevado a la" to " ^ ", "elevado a" to " ^ ", "a la potencia" to " ^ ", "to the power of" to " ^ ",
            "al cuadrado" to " ^ 2 ", "squared" to " ^ 2 ", "al cubo" to " ^ 3 ", "cubed" to " ^ 3 ",
            " mas " to " + ", " plus " to " + ", " menos " to " - ", " minus " to " - ",
            " por " to " * ", " times " to " * ", " x " to " * ", "×" to " * ", " entre " to " / ", " sobre " to " / ", "÷" to " / ", " over " to " / ",
            " a la " to " ^ ")
        for ((a, b) in reemplazos) e = e.replace(a, b)
        // "2 a la 10" queda "2 ^ 10"; "décima/segunda..." no se admite
        val tokens = Regex("sqrt|\\d+(?:[.,]\\d+)?|[a-z]+|[+\\-*/^()]").findAll(e).map { it.value }.toList()
        if (tokens.isEmpty()) return null
        val nums = tokens.map { tk -> when { tk == "sqrt" || tk.length == 1 && tk in "+-*/^()" -> tk; else -> num(tk)?.toString() ?: return null } }
        if (nums.none { it.toDoubleOrNull() != null }) return null
        if (nums.size < 2 && !nums.contains("sqrt")) return null
        val v = try { Evaluador(nums).evaluar() } catch (_: Exception) { return null } ?: return null
        val dicho = cuerpo.trim().replace(Regex("\\bmas\\b"), "más").replace(Regex("\\braiz\\b"), "raíz")
        return "${dicho.replace('.', ',').replace("*", "por").replace("/", "entre")} es ${fmt(v, false)}." to "${dicho.replace("*", "times").replace("/", "divided by")} is ${fmt(v, true)}."
    }

    /** Analizador recursivo con prioridad de operaciones. */
    private class Evaluador(private val t: List<String>) {
        private var i = 0
        fun evaluar(): Double? { val v = suma(); return if (i == t.size) v else null }
        private fun suma(): Double { var v = producto(); while (i < t.size && (t[i] == "+" || t[i] == "-")) { val op = t[i++]; val d = producto(); v = if (op == "+") v + d else v - d }; return v }
        private fun producto(): Double { var v = potencia(); while (i < t.size && (t[i] == "*" || t[i] == "/")) { val op = t[i++]; val d = potencia(); v = if (op == "*") v * d else v / d }; return v }
        private fun potencia(): Double { val b = unario(); if (i < t.size && t[i] == "^") { i++; return b.pow(potencia()) }; return b }
        private fun unario(): Double {
            if (i < t.size && t[i] == "-") { i++; return -unario() }
            if (i < t.size && t[i] == "sqrt") { i++; return sqrt(unario()) }
            if (i < t.size && t[i] == "(") { i++; val v = suma(); if (i < t.size && t[i] == ")") i++; return v }
            return t.getOrNull(i++)?.toDoubleOrNull() ?: throw IllegalArgumentException()
        }
    }
}
