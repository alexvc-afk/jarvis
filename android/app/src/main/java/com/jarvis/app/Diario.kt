package com.jarvis.app

import java.text.Normalizer
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Un día dicho: "mañana" (relativo = 1), "el viernes" (semana = 5, como java DayOfWeek). */
data class Dia(val relativo: Int? = null, val semana: Int? = null, val diaMes: Int? = null, val mes: Int? = null) {
    /** La fecha más próxima que corresponde (el mismo día de la semana cuenta como hoy). */
    fun fecha(hoy: LocalDate): LocalDate = when {
        relativo != null -> hoy.plusDays(relativo.toLong())
        semana != null -> { var d = hoy; while (d.dayOfWeek.value != semana) d = d.plusDays(1); d }
        diaMes != null -> {
            // "el 20" = el próximo día 20; "el 3 de enero" = el próximo 3 de enero
            val dm: Int = diaMes; val ms: Int = mes ?: hoy.monthValue
            var d = runCatching { hoy.withMonth(ms).withDayOfMonth(dm.coerceAtMost(java.time.YearMonth.of(hoy.year, ms).lengthOfMonth())) }.getOrDefault(hoy)
            if (d.isBefore(hoy)) d = if (mes != null) d.plusYears(1) else d.plusMonths(1).let { x -> x.withDayOfMonth(dm.coerceAtMost(x.lengthOfMonth())) }
            d
        }
        else -> hoy
    }
}

/** Cuándo avisar: dentro de X segundos, o un día y/o una hora. */
data class Cuando(val segundos: Int? = null, val dia: Dia? = null, val hora: Int? = null, val minuto: Int = 0, val tarde: Boolean = false, val parteDicha: Boolean = true) {
    /** Momento exacto. "A las 5" dicho a las 3 de la tarde = 5 de la tarde; si ya pasó, mañana. */
    fun momento(ahora: LocalDateTime): LocalDateTime {
        segundos?.let { return ahora.plusSeconds(it.toLong()) }
        val h0 = hora ?: 9
        if (dia == null) {
            var t = ahora.toLocalDate().atTime(h0, minuto)
            if (!t.isAfter(ahora) && h0 < 12 && !tarde && ahora.toLocalDate().atTime(h0 + 12, minuto).isAfter(ahora)) return ahora.toLocalDate().atTime(h0 + 12, minuto)
            if (!t.isAfter(ahora)) t = t.plusDays(1)
            return t
        }
        // "el viernes a las 3" sin decir mañana/tarde: casi siempre es de la tarde
        val h1 = if (hora != null && !parteDicha && hora in 1..6) hora + 12 else h0
        var t = dia.fecha(ahora.toLocalDate()).atTime(h1, minuto)
        if (!t.isAfter(ahora)) t = when { dia.semana != null -> t.plusDays(7); dia.diaMes != null -> t.plusMonths(1); else -> t.plusDays(1) }
        return t
    }
}

/**
 * Las órdenes del día a día: recordatorios, temporizadores con nombre, listas, notas, memoria, gastos,
 * calendario, ajustes, juegos, traductor, clima, mensajes recibidos y llamadas. Kotlin puro: se prueba sin teléfono.
 */
object Diario {

    /** Minúsculas y sin tildes; las comas se quedan como " , " (sirven para separar cosas de una lista). */
    fun n(t: String): String {
        val sin = Normalizer.normalize(t.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        return sin.replace(Regex("['’]"), "").replace(Regex("[¿?¡!.;:\"«»“”]"), " ").replace(",", " , ").replace(Regex("\\s+"), " ").trim()
    }
    private fun sinComas(t: String) = t.replace(" , ", " ").replace(",", " ").replace(Regex("\\s+"), " ").trim()

    /** Recupera las tildes y mayúsculas del texto original para un pedazo ya normalizado ("llamar a mama" → "llamar a mamá"). */
    fun restaurar(pedazo: String, original: String): String {
        val p = pedazo.trim(); if (p.isBlank()) return p
        val ow = original.split(Regex("\\s+")).map { it.trim('¿', '?', '¡', '!', '.', ',', ';', ':', '"', '«', '»', '“', '”', '\'') }.filter { it.isNotBlank() }
        val nw = ow.map { Intenciones.normalizar(it) }
        val cw = p.split(" ").filter { it.isNotBlank() && it != "," }
        if (cw.isEmpty()) return p
        for (i in 0..(nw.size - cw.size)) {
            if ((cw.indices).all { nw[i + it] == cw[it] }) return ow.subList(i, i + cw.size).joinToString(" ")
        }
        return p
    }

    // ── Días y horas ──
    private val SEMANA = mapOf("lunes" to 1, "martes" to 2, "miercoles" to 3, "jueves" to 4, "viernes" to 5, "sabado" to 6, "domingo" to 7,
        "monday" to 1, "tuesday" to 2, "wednesday" to 3, "thursday" to 4, "friday" to 5, "saturday" to 6, "sunday" to 7)
    private val RX_DIA = Regex("\\b(pasado manana|day after tomorrow)\\b|(?<!de la |por la |en la |la )\\b(manana|tomorrow)\\b|\\b(hoy|today|esta noche|esta tarde|tonight|this evening)\\b|" +
        "\\b(?:(?:el|este|el proximo|este proximo|on|next|this) )?(lunes|martes|miercoles|jueves|viernes|sabado|domingo|monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b")

    private val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
    private val MESES_EN = listOf("january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december")
    private val RX_DIA_MES = Regex("\\b(?:el|para el|on the|the) (\\d{1,2})(?:ro|st|nd|rd|th)?(?: de ([a-z]+)| of ([a-z]+))?\\b(?! (?:minutos?|horas?|segundos?|por ciento|de la (?:manana|tarde|noche)|dolares|minutes?|hours?))|\\b(?:el |on )?(\\d{1,2}) de (" + "enero|febrero|marzo|abril|mayo|junio|julio|agosto|septiembre|octubre|noviembre|diciembre" + ")\\b")

    fun dia(t: String): Pair<Dia, IntRange>? {
        RX_DIA_MES.find(t)?.let { m ->
            val g = m.groupValues
            val num = (g[1].ifBlank { g[4] }).toIntOrNull()
            val mesTxt = g[2].ifBlank { g[3] }.ifBlank { g[5] }
            val mes = (MESES.indexOf(mesTxt).takeIf { it >= 0 } ?: MESES_EN.indexOf(mesTxt).takeIf { it >= 0 })?.plus(1)
            if (num != null && num in 1..31 && (mesTxt.isBlank() || mes != null) && RX_DIA.find(t) == null) return Dia(diaMes = num, mes = mes) to m.range
        }
        val m = RX_DIA.find(t) ?: return null
        val d = when {
            m.groups[1] != null -> Dia(2)
            m.groups[2] != null -> Dia(1)
            m.groups[3] != null -> Dia(0)
            else -> Dia(semana = SEMANA.getValue(m.groupValues[4]))
        }
        return d to m.range
    }

    private val RX_HORA = Regex("\\b(?:a|para) las? (\\d{1,2})(?:[: ](\\d{2}))?(?: (?:y (media|cuarto)|(?:y )?(\\d{1,2})(?! (?:minutos|horas))))?|\\b(?:a|para) las? ([a-z]+)(?: y (media|cuarto|[a-z]+(?: y [a-z]+)?|\\d{1,2}))?|\\b(?:at|by) (\\d{1,2})(?:[: ](\\d{2}))?|\\b(?:at|by) ([a-z]+)(?: ([a-z]+))?(?= (?:am|pm|a m|p m|o ?clock))|\\b(al mediodia|at noon|a medianoche|at midnight)\\b")
    private val RX_PARTE = Regex("^ ?(?:(?:de|en|por) la (manana|tarde|noche|madrugada)|(am|pm|a m|p m)|in the (morning|afternoon|evening)|at night|o ?clock)\\b")

    /** ¿La última hora leída decía mañana/tarde/am/pm? */
    @Volatile var parteDicha = true
    /** (hora, minuto, era de tarde/noche, rango a quitar del texto). */
    fun hora(t: String): Triple<Pair<Int, Int>, Boolean, IntRange>? {
        parteDicha = false
        val m = RX_HORA.find(t) ?: return null
        var h: Int; var min = 0
        val g = m.groupValues
        when {
            g[1].isNotEmpty() -> { h = g[1].toInt(); min = when { g[2].isNotEmpty() -> g[2].toInt(); g[3] == "media" -> 30; g[3] == "cuarto" -> 15; g[4].isNotEmpty() -> g[4].toInt(); else -> 0 } }
            g[5].isNotEmpty() -> { h = Intenciones.numero(g[5]) ?: Ingles.numero(g[5]) ?: return null
                min = when (g[6]) { "" -> 0; "media" -> 30; "cuarto" -> 15; else -> Intenciones.numero(g[6]) ?: 0 } }
            g[7].isNotEmpty() -> { h = g[7].toInt(); if (g[8].isNotEmpty()) min = g[8].toInt() }
            g[9].isNotEmpty() -> { h = Ingles.numero(g[9]) ?: return null; if (g[10].isNotEmpty()) min = Ingles.numero(g[10]) ?: 0 }
            else -> { h = if (g[11].contains("noche") || g[11].contains("midnight")) 0 else 12; parteDicha = true }
        }
        var fin = m.range.last
        var tarde = false
        RX_PARTE.find(t.substring(fin + 1))?.let { p ->
            val parte = p.groupValues[1] + p.groupValues[2] + p.groupValues[3] + p.value
            if (Regex("tarde|noche|pm|p m|afternoon|evening|night").containsMatchIn(parte) && h in 1..11) { h += 12; tarde = true }
            if (Regex("manana|madrugada|am|a m|morning").containsMatchIn(parte) && h == 12) h = 0
            fin += p.value.length
            parteDicha = true
        }
        if (h >= 12) { tarde = true; parteDicha = true }
        if (h !in 0..23 || min !in 0..59) return null
        return Triple(h to min, tarde, m.range.first..fin)
    }

    private const val NUM = "(?:\\d+|[a-z]+(?: y [a-z]+)?)"
    private val RX_EN = Regex("\\b(?:en|dentro de|in|within) (?:(?:una|1|$NUM) horas? y media|media hora|half an hour|un cuarto de hora|(?:$NUM) (?:horas?|hours?|minutos?|minutes?|mins?|segundos?|seconds?|segs?)(?: y (?:$NUM) (?:minutos?|segundos?))?|an hour and a half|an hour)\\b")

    /** Saca el "cuándo" de una frase y devuelve lo que sobra (el qué). */
    fun cuandoYResto(t: String): Pair<Cuando?, String> {
        var resto = t
        RX_EN.find(resto)?.let { m ->
            val v = m.value.replace(Regex("^(en|dentro de|in|within) "), "")
            val ymedia = Regex("^(.+?) horas? y media$").find(v)?.let { (Intenciones.numero(it.groupValues[1]) ?: it.groupValues[1].toIntOrNull())?.let { n -> n * 3600 + 1800 } }
            val seg = ymedia ?: (if (v == "an hour and a half") 5400 else null) ?: Intenciones.duracion(v) ?: Ingles.duracion(m.value) ?: if (m.value.endsWith("an hour")) 3600 else null
            if (seg != null) return Cuando(segundos = seg) to limpiar(resto.removeRange(m.range))
        }
        var d: Dia? = null; var h: Pair<Int, Int>? = null; var tarde = false
        hora(resto)?.let { (hm, tt, r) -> h = hm; tarde = tt; resto = resto.removeRange(r) }
        dia(resto)?.let { (dd, r) -> d = dd; resto = resto.removeRange(r)
            if (Regex("esta (tarde|noche)|tonight|this evening").containsMatchIn(t) && h == null) { h = 19 to 0; tarde = true } }
        if (d == null && h == null) return null to t
        return Cuando(dia = d, hora = h?.first, minuto = h?.second ?: 0, tarde = tarde, parteDicha = h == null || parteDicha) to limpiar(resto)
    }

    private fun limpiar(s: String) = s.replace(Regex("\\s+"), " ").trim()
        .replace(Regex("^(que|de que|de|para|to|that|about|sobre|el|la)\\s+"), "")
        .replace(Regex("\\s+(por favor|please|porfa)$"), "").trim()

    // ── Listas ──
    private fun nombreLista(raw: String?): String {
        val r = (raw ?: "").trim().replace(Regex("^(de |del |de la |de los |de las |the |my |la |mi )+"), "").trim()
        return when {
            r.isBlank() || Regex("^(super|supermercado|mercado|mandado|compras?|despensa|shopping|grocery|groceries|la compra)$").matches(r) -> "compras"
            Regex("^(pendientes|tareas|cosas por hacer|to ?do|todo|tasks)$").matches(r) -> "pendientes"
            else -> r
        }
    }
    private val LISTA = "(?:(?:la|mi|my|the) )?(?:lista(?: (?:de|del|de la|de los|de las) ([a-z ]+?))?|([a-z ]+?) list|list)"
    private val RX_L_AGREGAR = Regex("^(?:agrega(?:le|me)?|agregar|anade|anademe|anadir|pon(?:me)?|apunta(?:me)?|mete|incluye|suma|add|put)\\s+(.+?)\\s+(?:a|en|al|to|on|in)\\s+$LISTA$")
    private val RX_L_QUITAR = Regex("^(?:quita(?:le)?|borra|elimina|saca|tacha|remove|delete|take|cross)(?: off)?\\s+(.+?)\\s+(?:de|del|from|off)\\s+$LISTA$")
    private val RX_L_VER = Regex("^(?:(?:que|q) (?:hay|tengo|falta|llevo) (?:en|de) $LISTA|(?:leeme|lee|dime|muestrame|ensename|repasa|read|show|tell me|whats on|what is on|whats in) $LISTA|$LISTA)$")
    private val RX_L_BORRAR = Regex("^(?:borra|vacia|limpia|elimina|clear|empty|delete)(?: toda)? $LISTA(?: completa| entera| toda)?$")

    private fun cosas(s: String): List<String> = s.split(Regex(" , | y | e | and |,")).map { it.trim().replace(Regex("^(un|una|unos|unas|el|la|los|las|a|an|some|the|de|del)\\s+"), "") }
        .filter { it.isNotBlank() }

    // ── Gastos y números ──
    fun normNum(t: String): String {
        val sin = Normalizer.normalize(t.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        return sin.replace(Regex("[¿?¡!;:\"«»]"), " ").replace(Regex("(?<!\\d)[.,]|[.,](?!\\d)"), " ").replace(Regex("\\s+"), " ").trim()
    }
    fun monto(s: String): Double? {
        val m = s.trim().removePrefix("$").trim()
        if (Regex("^\\d{1,3}(,\\d{3})+(\\.\\d+)?$").matches(m)) return m.replace(",", "").toDoubleOrNull()
        m.replace(",", ".").toDoubleOrNull()?.let { return it }
        return Intenciones.numero(m)?.toDouble() ?: Ingles.numero(m)?.toDouble()
    }
    private const val MONTO = "\\$? ?(\\d+(?:[.,]\\d{1,3})*|[a-z]+(?: y [a-z]+)?)"
    private val RX_GASTO = Regex("^(?:(?:hoy |ayer )?(?:gaste|me gaste|pague|he gastado|compre)|i (?:spent|paid))\\s+$MONTO(?: (?:dolares|dolar|pesos|bucks|dollars|usd|euros|soles|bolivares|lucas|varos))?\\s+(?:en|de|para|por|on|for)\\s+(.+)$")
    private val RX_GASTO2 = Regex("^(?:anota|apunta|registra|agrega|log|add)(?: un)? (?:gasto|expense)(?: de| of)? $MONTO(?: (?:dolares|dolar|pesos|bucks|dollars|usd))?(?:\\s+(?:en|de|para|por|on|for)\\s+(.+))?$")

    fun analizar(original: String): Intencion? {
        val c = n(original)                 // con comas
        val t = sinComas(c)                 // sin comas
        if (t.isBlank()) return null
        val r = { s: String -> restaurar(s, original) }

        // ── Llamadas entrantes ──
        if (Regex("^(contesta(la|le)?|contestar|responde la llamada|atiende(la)?|answer( the call| it)?|pick up|pick it up)$").matches(t)) return Intencion.Contestar
        if (Regex("^(cuelga(la)?|colgar|rechaza(la)?( la llamada)?|ignora la llamada|corta la llamada|hang up|decline( the call)?|reject( the call)?|end the call)$").matches(t)) return Intencion.Colgar

        // ── Tu nombre ──
        Regex("^(?:llamame|puedes llamarme|quiero que me llames|dime|mi nombre es|me llamo|call me|my name is)\\s+([a-z]+(?: [a-z]+)?)$").find(t)?.let { m ->
            val nom = m.groupValues[1]
            val primera = nom.substringBefore(" ")
            val noNombre = setOf("a", "al", "la", "el", "un", "una", "que", "como", "cuando", "algo", "the", "hora", "otra", "mas", "un chiste", "chiste", "lo", "tu", "si", "no", "mi")
            if (!(t.startsWith("dime") ) && primera !in noNombre && nom.split(" ").size <= 2) return Intencion.CambiarNombre(r(nom).replaceFirstChar { it.uppercase() })
        }

        // ── Recordatorios ──
        Regex("^(?:oye |por favor )?(?:recuerdame|recordarme|recordame|acuerdame|hazme acordar|avisame|avisarme|remind me|ponme un recordatorio|pon un recordatorio|crea un recordatorio|set a reminder|add a reminder)\\b(.*)$").find(t)?.let { m ->
            val (cuando, resto) = cuandoYResto(m.groupValues[1].trim())
            if (cuando != null) {
                val que = r(resto.replace(Regex("^(para|de|que|to|about)\\s+"), ""))
                return Intencion.Recordatorio(que.ifBlank { "" }, cuando)
            }
            val que = m.groupValues[1].trim().replace(Regex("^(que|de que|de|para|to|that|about)\\s+"), "")
            if (que.isNotBlank()) return Intencion.PedirCuando(r(que))
        }
        if (Regex("^(?:que|cuales) recordatorios tengo|^(?:mis|my) recordatorios|^(?:leeme|dime|lee) (?:mis )?recordatorios|^(?:what are )?my reminders|^what reminders do i have|^recordatorios$").containsMatchIn(t)) return Intencion.VerRecordatorios
        Regex("^(?:borra|cancela|quita|elimina|delete|cancel|remove)(?: todos los| todos mis| el| los| mis| the| all| all my| my)? (?:recordatorios?|reminders?)(?: (?:de|del|para|sobre|about|to|for) (.+))?$").find(t)?.let {
            return Intencion.CancelarRecordatorio(r(it.groupValues[1]))
        }

        // ── Temporizadores con nombre ──
        if (Regex("\\b(temporizador(es)?|timers?|cuenta regresiva|countdown)\\b").containsMatchIn(t)) {
            Regex("^(?:cancela|quita|para|deten|borra|elimina|apaga|cancel|stop|delete|remove)(?: el| los| todos los| the| all| my)? (?:temporizador(?:es)?|timers?)(?: (?:del|de la|de|para el|para la|para|for the|for))?(.*)$").find(t)?.let {
                return Intencion.CancelarTemporizador(r(it.groupValues[1].trim().replace(Regex("^(el|la|los|las|the) "), "")))
            }
            if (Regex("^(?:cuanto|cuanto tiempo|how much time|how long)").containsMatchIn(t)) return Intencion.CuantoFalta(nombreTemporizador(t, r))
            val seg = Intenciones.duracion(t) ?: Ingles.duracion(t)
            if (seg != null) return Intencion.Temporizador(seg, nombreTemporizador(t, r))
            if (Regex("^(?:que|cuales|mis|my|what) ").containsMatchIn(t)) return Intencion.CuantoFalta("")
        }
        Regex("^(?:cuanto|cuanto tiempo) (?:le )?(?:falta|queda)(?: (?:al|a la|del|de la|para el|para la|para que (?:este|esten) (?:el|la|los|las))? ?(.*))?$").find(t)?.let {
            val nom = it.groupValues[1].trim().replace(Regex("^(el|la|los|las) "), "").replace(Regex("\\b(temporizador(es)?|timers?)\\b( (del|de la|de))?"), "").trim()
            return Intencion.CuantoFalta(r(nom))
        }
        Regex("^how (?:much time|long) (?:is )?left(?: (?:on|for) (?:the )?(.+?))?(?: timer)?$").find(t)?.let { return Intencion.CuantoFalta(r(it.groupValues[1])) }

        // ── Listas ──
        RX_L_BORRAR.find(c)?.let { return Intencion.ListaBorrar(nombreLista(it.groupValues[1].ifBlank { it.groupValues[2] })) }
        RX_L_AGREGAR.find(c)?.let { m -> val l = cosas(m.groupValues[1]).map(r); if (l.isNotEmpty()) return Intencion.ListaAgregar(nombreLista(m.groupValues[2].ifBlank { m.groupValues[3] }), l) }
        RX_L_QUITAR.find(c)?.let { m -> val l = cosas(m.groupValues[1]).map(r); if (l.isNotEmpty()) return Intencion.ListaQuitar(nombreLista(m.groupValues[2].ifBlank { m.groupValues[3] }), l) }
        RX_L_VER.find(t)?.let { m ->
            val g = (1 until m.groupValues.size).map { m.groupValues[it] }.firstOrNull { it.isNotBlank() }
            return Intencion.ListaVer(nombreLista(g))
        }
        if (Regex("^(?:que listas tengo|mis listas|my lists|what lists do i have)$").matches(t)) return Intencion.ListaVer("*")

        // ── Notas ──
        Regex("^(?:anota(?:me)?|apunta(?:me)?|toma (?:una )?nota|haz una nota|crea una nota|guarda una nota|take a note|make a note|note|write down)(?: (?:de )?que| that)?\\s+(.+)$").find(t)?.let { m ->
            if (!Regex("\\b(lista|list|gasto|expense|calendario|calendar|agenda)\\b").containsMatchIn(m.groupValues[1])) return Intencion.Nota(r(m.groupValues[1]))
        }
        if (Regex("^(?:leeme|lee|dime|muestrame|read|show)(?: me)? (?:mis |las |my )?notas|^(?:que notas tengo|mis notas|my notes|read my notes)$").containsMatchIn(t)) return Intencion.VerNotas
        if (Regex("^(?:borra|elimina|limpia|delete|clear)(?: todas)? (?:mis |las |my )?notas|^delete (?:all )?(?:my )?notes$").containsMatchIn(t)) return Intencion.BorrarNotas

        // ── Memoria rápida ──
        Regex("^(?:recuerda|recordar|acuerdate|no olvides|remember|guarda|memoriza)(?: (?:de )?que| that)\\s+(.+)$").find(t)?.let { return Intencion.Recordar(r(it.groupValues[1])) }
        Regex("^(?:recuerda|memoriza|guarda en tu memoria|remember)[\\s:]+(.{6,})$").find(t)?.let { m ->
            if (!Regex("^(me|que me|a las|en \\d|in \\d)").containsMatchIn(m.groupValues[1])) return Intencion.Recordar(r(m.groupValues[1]))
        }
        if (Regex("^(?:donde|en donde|where) (?:deje|estacione|puse|guarde|parquee|aparque|did i (?:leave|park|put))\\b").containsMatchIn(t) ||
            Regex("^(?:que te dije (?:de|sobre)|te acuerdas (?:de|que)|que recuerdas (?:de|sobre)|what did i tell you about|do you remember)\\b").containsMatchIn(t))
            return Intencion.BuscarRecuerdo(t)
        if (Regex("^(?:que recuerdas|que te acuerdas|que sabes de mi|what do you remember)$").matches(t)) return Intencion.BuscarRecuerdo("*")
        Regex("^(?:olvida|borra|forget)(?: (?:lo|eso) (?:de|que)| que| about| lo de| el recuerdo de)\\s+(.+)$").find(t)?.let { return Intencion.OlvidarRecuerdo(it.groupValues[1]) }
        if (Regex("^(?:olvida|borra) (?:todo lo que te dije|todos tus recuerdos|tu memoria)|^forget everything i told you$").containsMatchIn(t)) return Intencion.OlvidarRecuerdo("*")

        // ── Gastos ──
        val nn = normNum(original)
        RX_GASTO.find(nn)?.let { m -> monto(m.groupValues[1])?.let { v -> return Intencion.Gasto(v, r(m.groupValues[2].replace(Regex("^(el|la|los|las|un|una|the|a)\\s+"), ""))) } }
        RX_GASTO2.find(nn)?.let { m -> monto(m.groupValues[1])?.let { v -> return Intencion.Gasto(v, r(m.groupValues[2])) } }
        Regex("^(?:cuanto|how much) (?:he gastado|gaste|llevo gastado|me he gastado|did i spend|have i spent)(.*)$").find(t)?.let { m ->
            val rr = m.groupValues[1]
            val periodo = when { Regex("\\b(hoy|today)\\b").containsMatchIn(rr) -> "hoy"; Regex("\\b(semana|week)\\b").containsMatchIn(rr) -> "semana"
                Regex("\\b(ano|year)\\b").containsMatchIn(rr) -> "ano"; else -> "mes" }
            val en = Regex("\\b(?:en|on) (?!este|esta|el mes|la semana|this|today|hoy)(.+?)(?: (?:este|esta|this|hoy|today|en el|en la).*)?$").find(rr)?.groupValues?.get(1) ?: ""
            return Intencion.VerGastos(periodo, r(en.replace(Regex("^(el|la|los|las|the) "), "")))
        }
        if (Regex("^(?:mis gastos|my expenses|resumen de gastos|leeme mis gastos)$").matches(t)) return Intencion.VerGastos("mes", "")
        if (Regex("^(?:borra|elimina|clear|delete)(?: todos)? (?:mis |los |my )?gastos|^delete my expenses$").containsMatchIn(t)) return Intencion.BorrarGastos

        // ── Calendario ──
        Regex("^(?:agenda(?:me)?|agendar|anota en (?:el|mi) calendario|pon en (?:el|mi) calendario|apunta en (?:el|mi) calendario|crea un evento|crea una cita|add to (?:my )?calendar|schedule|put on my calendar)\\s+(.+)$").find(t)?.let { m ->
            val (cuando, resto) = cuandoYResto(m.groupValues[1])
            val titulo = r(resto.replace(Regex("\\b(en|a|al) (el|mi) calendario\\b|\\bon my calendar\\b"), "").trim())
            if (cuando != null && titulo.isNotBlank()) {
                val h = cuando.hora?.let { if (!cuando.parteDicha && it in 1..6) it + 12 else it }    // "a las 3" en la agenda = de la tarde
                return Intencion.AgendarEvento(titulo, cuando.dia ?: Dia(0), h, cuando.minuto)
            }
        }
        if (Regex("^(?:que|q) (?:tengo|hay) (?:hoy|manana|pasado manana|el|este|para|en (?:mi|el) calendario|en (?:mi|la) agenda)|^(?:mi|la) agenda|^(?:mi|el) calendario|^what(?:s| is| do i have)? (?:on )?(?:my )?(?:calendar|schedule|agenda|today|tomorrow|on)").containsMatchIn(t) ||
            Regex("^(?:tengo algo|tengo citas?|tengo eventos?|do i have anything)\\b").containsMatchIn(t)) {
            return Intencion.Agenda(dia(t)?.first ?: Dia(0))
        }
        if (Regex("^(?:resumen del dia|como viene (?:mi|el) dia|que me espera hoy|daily briefing|brief me|plan del dia)$").matches(t)) return Intencion.ResumenDia

        // ── Ajustes del sistema ──
        val prender = !Regex("\\b(apaga|desactiva|quita|disable|turn off|off|sin)\\b").containsMatchIn(t)
        if (Regex("\\b(no molestar|do not disturb|modo silencio total|dnd)\\b").containsMatchIn(t)) return Intencion.AjusteSistema("nomolestar", prender)
        if (Regex("\\b(wifi|wi fi|internet inalambrico)\\b").containsMatchIn(t) && Regex("\\b(activa|prende|enciende|apaga|desactiva|conecta|turn|abre|open|ajustes)\\b").containsMatchIn(t)) return Intencion.AjusteSistema("wifi", prender)
        if (Regex("\\b(bluetooth|blutu)\\b").containsMatchIn(t)) return Intencion.AjusteSistema("bluetooth", prender)
        if (Regex("\\b(modo avion|airplane mode|modo vuelo)\\b").containsMatchIn(t)) return Intencion.AjusteSistema("avion", prender)
        if (Regex("^(?:activa|prende|enciende|apaga|desactiva|turn (?:on|off)) (?:la |el )?(?:ubicacion|gps|location)$").matches(t)) return Intencion.AjusteSistema("ubicacion", prender)

        // ── Emergencia y "¿dónde estás?" ──
        if (Regex("^(?:emergencia|es una emergencia|modo emergencia|ayuda emergencia|necesito ayuda urgente|llama a emergencias|emergency|its an emergency|call emergency)$").matches(t)) return Intencion.Emergencia
        if (Regex("^(?:donde estas|en donde estas|donde te metiste|where are you|find (?:my )?phone|encuentra (?:mi )?(?:telefono|celular)|busca (?:mi )?(?:telefono|celular))$").matches(t)) return Intencion.DondeEstas

        // ── Lectura en voz alta de mensajes (modo carro) ──
        if (Regex("^(?:activa|prende|enciende|empieza|lee|leeme) (?:la )?(?:lectura de mensajes|mis mensajes en voz alta|los mensajes en voz alta|mensajes en voz alta)$|^(?:read (?:my )?messages (?:out loud|aloud)|turn on message reading)$|^(?:activa |entra (?:en|al) |pon(?:me)? )?(?:el )?modo (?:carro|auto|coche|manejo)$|^(?:car mode|driving mode)$").matches(t))
            return Intencion.LeerMensajesEnVoz(true)
        if (Regex("^(?:desactiva|apaga|para) (?:la )?(?:lectura de mensajes|los mensajes en voz alta|mensajes en voz alta|de leer mis mensajes)$|^(?:deja de|ya no) (?:leer|leerme|me leas) (?:mis |los )?mensajes(?: en voz alta)?$|^(?:stop reading (?:my )?messages|turn off message reading)$|^(?:sal|salir|salte) (?:del|de) modo (?:carro|auto|coche|manejo)$|^(?:desactiva|apaga|quita) (?:el )?modo (?:carro|auto|coche|manejo)$|^(?:exit|stop) (?:car|driving) mode$").matches(t))
            return Intencion.LeerMensajesEnVoz(false)

        // ── Mensajes recibidos ──
        Regex("^(?:que (?:me )?(?:escribio|dijo|mando|puso|contesto|respondio)|que dice(?: el mensaje de)?|lee(?:me)? (?:el )?(?:ultimo )?mensaje de|leeme lo (?:que me mando|de)|what did|read (?:me )?(?:the )?(?:last )?message from|read (?:me )?(?:the )?message from)\\s+(?:a |al |el |la )?(.+?)(?: (?:say|write|send|text))?$").find(t)?.let { m ->
            val q = m.groupValues[1].replace(Regex("\\b(en|por) (whatsapp|telegram|mensajes|sms)$"), "").trim()
            if (Regex("^(aqui|aca|esto|eso|ahi|este (letrero|papel|cartel|texto)|el letrero|el papel|this|that|it|here)$").matches(q)) return Intencion.LeerCamara(null)
            if (q.isNotBlank() && q.split(" ").size <= 4) return Intencion.LeerMensajeDe(r(q))
        }
        Regex("^(?:respondele|responde(?:le)?|contestale|contesta(?:le)?|reply|answer|respond)(?: a| al| to)?(?: (.+?))? (?:que|diciendo que|diciendo|that|saying)\\s+(.+)$").find(t)?.let { m ->
            return Intencion.Responder(r(m.groupValues[1]), r(m.groupValues[2]))
        }

        // ── Cálculos y conversiones ──
        Calculos.resolver(original)?.let { return Intencion.Calculo(it.first, it.second) }

        // ── Traductor ──
        traduccion(original, t)?.let { return it }

        // ── Cámara: leer texto ──
        if (Regex("^(?:lee|leeme|escanea|escanear|read|scan)(?: me)? (?:este|el|ese|un|this|the|that)? ?(?:texto|letrero|papel|documento|cartel|menu|text|sign|document|paper)(?: con la camara| with the camera)?$|^(?:que dice (?:aqui|este letrero|este papel|esto)|lee lo que dice(?: aqui)?|what does (?:this|it) say)$").matches(t))
            return Intencion.LeerCamara(null)
        Regex("^(?:traduce|traduceme|translate) (?:este|el|ese|this|the) (?:texto|letrero|papel|cartel|menu|text|sign)(?: (?:con la camara|with the camera))?(?: (?:al|a|to|en) (.+))?$").find(t)?.let {
            return Intencion.LeerCamara(IDIOMAS_TRAD[it.groupValues[1].trim()] ?: (if (Ajustes_es()) "es" else "en"))
        }
        if (Regex("^(?:resumelo|resume(?:lo)? (?:el|ese|este) texto|haz(?:me)? un resumen|resumen|summarize(?: it)?|give me a summary)$").matches(t)) return Intencion.Resumir

        // ── Clima ──
        if (Regex("\\b(clima|tiempo hace|que tiempo va a hacer|como esta el tiempo|temperatura afuera|pronostico|llover|llovera|lloviendo|lluvia|va a nevar|hace frio|hace calor|weather|forecast|rain|umbrella|paraguas|sombrilla)\\b").containsMatchIn(t) &&
            !Regex("\\b(cambio climatico|temporizador|timer|cuanto tiempo|que tiempo tardo|tarda|tardo)\\b").containsMatchIn(t)) {
            val d = when { Regex("\\b(pasado manana)\\b").containsMatchIn(t) -> 2; Regex("(?<!de la )\\b(manana|tomorrow)\\b").containsMatchIn(t) -> 1; else -> 0 }
            return Intencion.Clima(d, Regex("\\b(llover|llovera|lloviendo|lluvia|rain|umbrella|paraguas|sombrilla|nevar)\\b").containsMatchIn(t))
        }

        // ── Juegos ──
        juego(t)?.let { return it }

        return null
    }

    private fun Ajustes_es() = try { !Ajustes.idioma.startsWith("en") } catch (_: Throwable) { true }

    private fun nombreTemporizador(t: String, r: (String) -> String): String {
        val m = Regex("\\b(?:temporizador|timer)(?: (?:de|for))? (?:del|de la|de los|de las|para el|para la|para los|para las|para|for the|for)? ?([a-z]+(?: [a-z]+)?)").find(t)
        val m2 = Regex("\\b(?:para|for)(?: (?:el|la|los|las|the))? ([a-z]+(?: [a-z]+)?)$").find(t)
        val m3 = Regex("^(?:pon|ponme|start|set)? ?(?:un |a )?([a-z]+) (?:timer)").find(t)
        val cand = listOfNotNull(m2?.groupValues?.get(1), m?.groupValues?.get(1), m3?.groupValues?.get(1))
            .map { it.trim().replace(Regex("\\s+(de|del|para|por|for|of)$"), "").trim() }
            .firstOrNull { c -> c.isNotBlank() && !Regex("^(\\d|(un|una|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|quince|veinte|treinta|cuarenta|media|minutos?|segundos?|horas?|me|mi|el|la|a|an|one|two|five|ten|fifteen|twenty|thirty|minutes?|seconds?|hours?|cuanto|how|de|del|para|por|for|of|temporizador(es)?|timers?)\\b)").containsMatchIn(c) }
        return cand?.let { r(it) } ?: ""
    }

    val IDIOMAS_TRAD = mapOf("ingles" to "en", "english" to "en", "espanol" to "es", "spanish" to "es", "castellano" to "es", "frances" to "fr", "french" to "fr",
        "portugues" to "pt", "portuguese" to "pt", "italiano" to "it", "italian" to "it", "aleman" to "de", "german" to "de", "japones" to "ja", "japanese" to "ja",
        "chino" to "zh", "chinese" to "zh", "coreano" to "ko", "korean" to "ko", "ruso" to "ru", "russian" to "ru", "arabe" to "ar", "arabic" to "ar")
    private val NOMBRES_IDIOMA = IDIOMAS_TRAD.keys.joinToString("|")

    /** "¿Cómo se dice tengo hambre en inglés?", "traduce buenos días al francés", "how do you say thank you in spanish". */
    private fun traduccion(original: String, t: String): Intencion? {
        val rx = listOf(
            Regex("^(?:como se dice|como digo|como se escribe|como se diria) (.+?) (?:en|al) ($NOMBRES_IDIOMA)$"),
            Regex("^(?:traduce(?:me)?|traducir|translate|dime) (.+?) (?:al|a|en|to|into) ($NOMBRES_IDIOMA)$"),
            Regex("^(?:how do you say|how do i say|how to say|whats|what is) (.+?) in ($NOMBRES_IDIOMA)$"),
            Regex("^(?:en|in) ($NOMBRES_IDIOMA) (?:como se dice|how do you say) (.+)$"))
        for ((i, x) in rx.withIndex()) {
            val m = x.find(t) ?: continue
            val (texto, idioma) = if (i == 3) m.groupValues[2] to m.groupValues[1] else m.groupValues[1] to m.groupValues[2]
            if (texto.isBlank() || Regex("^(este|el|ese|this|the) (texto|letrero|papel|cartel|menu|text|sign)$").matches(texto)) continue
            // Texto entre comillas en el original: úsalo tal cual
            val citado = Regex("[\"«“']([^\"»”']+)[\"»”']").find(original)?.groupValues?.get(1)
            return Intencion.Traducir(citado ?: restaurar(texto, original), IDIOMAS_TRAD.getValue(idioma))
        }
        return null
    }

    private fun juego(t: String): Intencion? {
        if (Regex("\\b(lanza|tira|echa|flip|toss)\\b.*\\b(moneda|coin)\\b|^(cara o (cruz|sello)|heads or tails)$").containsMatchIn(t)) return Intencion.Juego("moneda")
        Regex("\\b(?:lanza|tira|echa|roll|throw)\\b.*\\b(?:dados?|dice|die)\\b(?: (?:de|of) (\\d+)(?: caras| sides)?)?|\\b(?:dado|die) de (\\d+)\\b").find(t)?.let {
            return Intencion.Juego("dado", it.groupValues[1].ifBlank { it.groupValues[2] }.ifBlank { "6" })
        }
        if (Regex("\\b(piedra,? papel|piedra papel|rock,? paper|rock paper)\\b").containsMatchIn(t)) return Intencion.Juego("ppt")
        if (Regex("\\b(trivia|preguntame algo|hazme una pregunta|pregunta de cultura|quiz me|ask me a question)\\b").containsMatchIn(t)) return Intencion.Juego("trivia")
        if (Regex("\\b(adivinanza|adivina adivinador|acertijo|riddle)\\b").containsMatchIn(t)) return Intencion.Juego("adivinanza")
        Regex("\\b(?:dato curioso|datos curiosos|sabias que|cuentame algo interesante|dime algo interesante|fun fact|tell me something interesting|un dato)\\b(?:.*?\\b(?:de|del|de la|de los|de las|sobre|acerca de|about|on)\\s+(.+))?").find(t)?.let {
            return Intencion.Juego("dato", it.groupValues[1].trim())
        }
        if (Regex("^(?:juguemos|jugamos|vamos a jugar|quiero jugar|lets play|play a game|juega conmigo)(?: (?:algo|un juego|a game))?$").matches(t)) return Intencion.Juego("menu")
        return null
    }
}
