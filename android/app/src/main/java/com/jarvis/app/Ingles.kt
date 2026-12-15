package com.jarvis.app

/** Órdenes del teléfono en inglés. Recibe texto ya normalizado (minúsculas, sin acentos). */
object Ingles {
    private val N = mapOf(
        "a" to 1, "an" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7,
        "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14,
        "fifteen" to 15, "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19, "twenty" to 20,
        "thirty" to 30, "forty" to 40, "fifty" to 50, "sixty" to 60, "ninety" to 90, "hundred" to 100
    )

    fun numero(s: String): Int? {
        s.trim().toIntOrNull()?.let { return it }
        val p = s.trim().split(Regex("[ -]")).filter { it.isNotBlank() && it != "and" }
        if (p.isEmpty()) return null
        var t = 0
        for (w in p) t += N[w] ?: return null
        return t
    }

    private const val NUM = "(\\d+|[a-z]+(?:[ -][a-z]+)?)"

    fun duracion(t: String): Int? {
        if (Regex("\\bhalf an hour\\b").containsMatchIn(t)) return 1800
        if (Regex("\\b(a )?quarter of an hour\\b").containsMatchIn(t)) return 900
        var seg = 0; var ok = false
        Regex("$NUM (hours?|hrs?|minutes?|mins?|seconds?|secs?)\\b").findAll(t).forEach { m ->
            val n = numero(m.groupValues[1]) ?: numero(m.groupValues[1].split(" ").last()) ?: return@forEach
            ok = true
            seg += when { m.groupValues[2].startsWith("h") -> n * 3600; m.groupValues[2].startsWith("m") -> n * 60; else -> n }
        }
        if (Regex("hours? and a half").containsMatchIn(t)) seg += 1800
        return if (ok && seg > 0) seg else null
    }

    fun hora(t: String): Pair<Int, Int>? {
        val m = Regex("(?:at|for) (\\d{1,2})(?:[: ](\\d{2}))? ?(am|pm|a m|p m|in the morning|in the evening|at night|tonight)?|(?:at|for) ([a-z]+)(?: (?!am\\b|pm\\b|a m\\b|p m\\b)([a-z]+(?:[ -][a-z]+)?))? ?(am|pm|a m|p m)?")
            .find(t) ?: return null
        var h: Int; var min = 0; val suf: String
        if (m.groupValues[1].isNotEmpty()) {
            h = m.groupValues[1].toInt(); if (m.groupValues[2].isNotEmpty()) min = m.groupValues[2].toInt(); suf = m.groupValues[3]
        } else {
            h = numero(m.groupValues[4]) ?: return null
            if (m.groupValues[5].isNotEmpty()) min = numero(m.groupValues[5]) ?: numero(m.groupValues[5].split(" ").first()) ?: 0
            suf = m.groupValues[6]
        }
        if ((suf.startsWith("p") || suf.contains("evening") || suf.contains("night")) && h in 1..11) h += 12
        if ((suf.startsWith("a") || suf.contains("morning")) && h == 12) h = 0
        if (h !in 0..23 || min !in 0..59) return null
        return h to min
    }

    private fun pct(t: String): Int? {
        Regex("to (\\d{1,3}) ?(?:%|percent)?").find(t)?.let { return it.groupValues[1].toInt().coerceIn(0, 100) }
        Regex("to ([a-z]+(?:[ -][a-z]+)?) percent").find(t)?.let { return numero(it.groupValues[1])?.coerceIn(0, 100) }
        if (Regex("\\b(max|maximum|full)\\b").containsMatchIn(t)) return 100
        if (Regex("\\b(min|minimum)\\b").containsMatchIn(t)) return 5
        if (Regex("\\bhalf\\b").containsMatchIn(t)) return 50
        return null
    }

    private val ARRIBA = Regex("\\b(up|louder|higher|increase|raise|more|brighter)\\b")
    private val ABAJO = Regex("\\b(down|quieter|lower|decrease|reduce|less|dimmer|dim)\\b")

    fun analizar(t: String): Intencion? {
        val apagar = Regex("\\b(off|disable|deactivate)\\b").containsMatchIn(t)
        if (Regex("\\b(flashlight|torch|flash)\\b").containsMatchIn(t)) return Intencion.Linterna(!apagar)
        if (Regex("\\b(volume|sound)\\b").containsMatchIn(t) || Regex("^(mute|unmute|turn it (up|down)|louder|quieter)\\b").containsMatchIn(t)) {
            if (Regex("^mute\\b|\\bmute (the )?(sound|volume|phone)\\b").containsMatchIn(t)) return Intencion.Volumen(silencio = true)
            pct(t)?.let { return Intencion.Volumen(porcentaje = it) }
            return Intencion.Volumen(subir = !ABAJO.containsMatchIn(t))
        }
        if (Regex("\\bbrightness\\b|\\bscreen (brighter|dimmer)\\b").containsMatchIn(t)) {
            if (Regex("\\b(auto|automatic|adaptive)\\b").containsMatchIn(t)) return Intencion.Brillo(automatico = true)
            pct(t)?.let { return Intencion.Brillo(porcentaje = it) }
            return Intencion.Brillo(subir = !ABAJO.containsMatchIn(t))
        }
        if (Regex("^(pause|stop the music|stop music|pause the music|pause music)\\b").containsMatchIn(t)) return Intencion.Musica(Intencion.Control.PAUSA)
        if (Regex("\\b(next (song|track)|skip (this )?(song|track))\\b").containsMatchIn(t)) return Intencion.Musica(Intencion.Control.SIGUIENTE)
        if (Regex("\\b(previous (song|track)|go back a song|last song)\\b").containsMatchIn(t)) return Intencion.Musica(Intencion.Control.ANTERIOR)
        if (Regex("^(resume|play music|resume the music|keep playing)\\b").containsMatchIn(t)) return Intencion.Musica(Intencion.Control.SEGUIR)
        if (Regex("\\b(alarm|wake me( up)?)\\b").containsMatchIn(t)) {
            hora(t)?.let { (h, m) -> return Intencion.Alarma(h, m) }
            duracion(t)?.let { return Intencion.Temporizador(it) }
        }
        if (Regex("\\b(timer|countdown|remind me|let me know)\\b").containsMatchIn(t) || Regex("^in \\S+ (minutes?|seconds?|hours?)").containsMatchIn(t)) {
            val msg = Regex("\\bto (.+)$").find(t.replace(Regex("remind me in [^t]+"), "remind me "))?.groupValues?.get(1)
                ?.takeIf { !Regex("^\\d").containsMatchIn(it) } ?: ""
            duracion(t)?.let { return Intencion.Temporizador(it, msg) }
            if (Regex("remind me").containsMatchIn(t)) hora(t)?.let { (h, m) -> return Intencion.Alarma(h, m, msg) }
        }
        if (Regex("\\b(what time is it|whats the time|what is the time|tell me the time|the time)\\b").containsMatchIn(t)) return Intencion.Hora
        if (Regex("\\b(whats the date|what is the date|what day is (it|today)|todays date|the date)\\b").containsMatchIn(t)) return Intencion.Fecha
        if (Regex("\\b(battery|charge left|how much charge)\\b").containsMatchIn(t)) return Intencion.Bateria
        if (Regex("\\b(notifications|new messages|read my messages|any messages)\\b").containsMatchIn(t)) return Intencion.Notificaciones
        Regex("^(?:call|dial|phone) (.+)$").find(t)?.let { return Intencion.Llamar(it.groupValues[1].removePrefix("my ").trim()) }
        Regex("(?:play|search|find|look up|put on) (.+?) on youtube$").find(t)?.let { return Intencion.Buscar(it.groupValues[1], Intencion.Donde.YOUTUBE) }
        Regex("^(?:search|find|look up) (.+?) (?:on|in) (spotify|apple music|youtube music)$").find(t)?.let { m ->
            return Intencion.Buscar(m.groupValues[1], when { m.groupValues[2].startsWith("spotify") -> Intencion.Donde.SPOTIFY; m.groupValues[2].startsWith("apple") -> Intencion.Donde.APPLEMUSIC; else -> Intencion.Donde.YTMUSIC })
        }
        Regex("(?:play|put on) (.+?) on spotify$").find(t)?.let { return Intencion.Buscar(it.groupValues[1], Intencion.Donde.SPOTIFY) }
        Regex("(?:navigate to|directions to|take me to|how do i get to|how long to get to) (.+)$").find(t)?.let { return Intencion.Buscar(it.groupValues[1], Intencion.Donde.MAPS) }
        Regex("^(?:search for|search|google|look up) (.+?)(?: on google)?$").find(t)?.let { return Intencion.Buscar(it.groupValues[1], Intencion.Donde.GOOGLE) }
        Regex("^(?:open|launch|start|go to) (?:the )?(?:app )?(.+?)(?: app)?$").find(t)?.let { return Intencion.AbrirApp(it.groupValues[1].trim()) }
        if (Regex("\\b(what can you do|help me|how do you work|commands)\\b").containsMatchIn(t) || t == "help") return Intencion.Ayuda
        if (Regex("^(stop listening|be quiet|shut up|quiet|silent mode)$").containsMatchIn(t)) return Intencion.Silenciar
        if (Regex("\\b(forget (this|our|the) conversation|start over|reset the conversation)\\b").containsMatchIn(t)) return Intencion.Olvidar
        return null
    }
}
