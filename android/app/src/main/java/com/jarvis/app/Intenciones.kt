package com.jarvis.app

import java.text.Normalizer

/** Lo que el usuario quiere hacer. Kotlin puro: se prueba sin teléfono. */
sealed class Intencion {
    data class Linterna(val encender: Boolean) : Intencion()
    data class Volumen(val subir: Boolean? = null, val porcentaje: Int? = null, val silencio: Boolean = false) : Intencion()
    data class Brillo(val subir: Boolean? = null, val porcentaje: Int? = null, val automatico: Boolean = false) : Intencion()
    object Hora : Intencion()
    object Fecha : Intencion()
    object Bateria : Intencion()
    data class Temporizador(val segundos: Int, val mensaje: String = "") : Intencion()
    data class Alarma(val hora: Int, val minuto: Int, val mensaje: String = "") : Intencion()
    data class AbrirApp(val nombre: String) : Intencion()
    data class Llamar(val quien: String) : Intencion()
    data class Reproducir(val consulta: String, val tipo: String?, val app: String?) : Intencion()   // tipo: playlist|cancion|album|artista
    data class Mensaje(val quien: String, val texto: String, val via: String?) : Intencion()   // via: whatsapp | sms | telegram | null (la de los ajustes)
    data class Buscar(val consulta: String, val donde: Donde) : Intencion()
    data class Musica(val control: Control) : Intencion()
    object Notificaciones : Intencion()
    object Ayuda : Intencion()
    data class Camara(val video: Boolean) : Intencion()
    data class CambiarIdioma(val codigo: String) : Intencion()
    object Silenciar : Intencion()
    object Olvidar : Intencion()
    data class CambiarIA(val id: String) : Intencion()
    data class Charla(val texto: String) : Intencion()

    // ── Día a día (v0.8) ──
    data class Recordatorio(val texto: String, val cuando: Cuando) : Intencion()
    data class PedirCuando(val texto: String) : Intencion()
    object VerRecordatorios : Intencion()
    data class CancelarRecordatorio(val texto: String) : Intencion()
    data class CuantoFalta(val nombre: String) : Intencion()
    data class CancelarTemporizador(val nombre: String) : Intencion()
    data class ListaAgregar(val lista: String, val cosas: List<String>) : Intencion()
    data class ListaVer(val lista: String) : Intencion()
    data class ListaQuitar(val lista: String, val cosas: List<String>) : Intencion()
    data class ListaBorrar(val lista: String) : Intencion()
    data class Nota(val texto: String) : Intencion()
    object VerNotas : Intencion()
    object BorrarNotas : Intencion()
    data class Recordar(val texto: String) : Intencion()
    data class BuscarRecuerdo(val texto: String) : Intencion()
    data class OlvidarRecuerdo(val texto: String) : Intencion()
    data class Gasto(val monto: Double, val concepto: String) : Intencion()
    data class VerGastos(val periodo: String, val concepto: String) : Intencion()
    object BorrarGastos : Intencion()
    data class Agenda(val dia: Dia) : Intencion()
    data class AgendarEvento(val titulo: String, val dia: Dia, val hora: Int?, val minuto: Int) : Intencion()
    object ResumenDia : Intencion()
    data class AjusteSistema(val que: String, val encender: Boolean) : Intencion()
    object Emergencia : Intencion()
    object DondeEstas : Intencion()
    data class LeerMensajesEnVoz(val activar: Boolean) : Intencion()
    data class LeerMensajeDe(val quien: String) : Intencion()
    data class Responder(val quien: String, val texto: String) : Intencion()
    object Contestar : Intencion()
    object Colgar : Intencion()
    data class CambiarNombre(val nombre: String) : Intencion()
    data class Calculo(val es: String, val en: String) : Intencion()
    data class Traducir(val texto: String, val idioma: String) : Intencion()
    data class LeerCamara(val traducirA: String?) : Intencion()
    object Resumir : Intencion()
    data class Clima(val dia: Int, val lluvia: Boolean) : Intencion()
    data class Juego(val tipo: String, val dato: String = "") : Intencion()

    enum class Donde { YOUTUBE, GOOGLE, MAPS, SPOTIFY, APPLEMUSIC, YTMUSIC }
    enum class Control { PAUSA, SEGUIR, SIGUIENTE, ANTERIOR }
}

object Intenciones {

    fun normalizar(t: String): String {
        val sin = Normalizer.normalize(t.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        return sin.replace(Regex("['’]"), "").replace(Regex("[¿?¡!.,;:\"]"), " ").replace(Regex("\\s+"), " ").trim()
    }

    private val UNIDADES = mapOf(
        "cero" to 0, "un" to 1, "uno" to 1, "una" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4, "cinco" to 5,
        "seis" to 6, "siete" to 7, "ocho" to 8, "nueve" to 9, "diez" to 10, "once" to 11, "doce" to 12,
        "trece" to 13, "catorce" to 14, "quince" to 15, "dieciseis" to 16, "diecisiete" to 17,
        "dieciocho" to 18, "diecinueve" to 19, "veinte" to 20, "veintiun" to 21, "veintiuno" to 21, "veintiuna" to 21,
        "veintidos" to 22, "veintitres" to 23, "veinticuatro" to 24, "veinticinco" to 25, "veintiseis" to 26,
        "veintisiete" to 27, "veintiocho" to 28, "veintinueve" to 29, "treinta" to 30, "cuarenta" to 40,
        "cincuenta" to 50, "sesenta" to 60, "setenta" to 70, "ochenta" to 80, "noventa" to 90, "cien" to 100
    )

    /** Convierte "veinticinco", "treinta y cinco" o "25" en número. */
    fun numero(t: String): Int? {
        val s = t.trim()
        s.toIntOrNull()?.let { return it }
        val p = s.split(" ").filter { it.isNotBlank() && it != "y" }
        if (p.isEmpty()) return null
        var total = 0
        for (w in p) total += UNIDADES[w] ?: return null
        return total
    }

    private const val NUM = "(\\d+|[a-z]+(?: y [a-z]+)?)"

    /** "dentro de cinco minutos", "10 segundos", "media hora", "una hora y media"… → segundos */
    fun duracion(t: String): Int? {
        if (Regex("\\bmedia hora\\b").containsMatchIn(t) && !Regex("hora y media").containsMatchIn(t)) return 1800
        if (Regex("\\bun cuarto de hora\\b").containsMatchIn(t)) return 900
        var seg = 0
        var encontrado = false
        Regex("$NUM (horas?|minutos?|mins?|segundos?|segs?)\\b").findAll(t).forEach { m ->
            val n = numero(m.groupValues[1]) ?: return@forEach
            encontrado = true
            seg += when {
                m.groupValues[2].startsWith("h") -> n * 3600
                m.groupValues[2].startsWith("m") -> n * 60
                else -> n
            }
        }
        if (Regex("horas? y media").containsMatchIn(t)) seg += 1800
        if (Regex("minutos? y medio").containsMatchIn(t)) seg += 30
        return if (encontrado && seg > 0) seg else null
    }

    /** "a las 7", "a las 7:30", "a las siete y media de la noche", "a las 19 horas" → (h, m) */
    fun horaDelDia(t: String): Pair<Int, Int>? {
        val m = Regex("a las? (\\d{1,2})(?:[: ](\\d{2}))?(?: y (media|cuarto|\\d{1,2}))?|a las? ([a-z]+)(?: y (media|cuarto|[a-z]+(?: y [a-z]+)?|\\d{1,2}))?")
            .find(t) ?: return null
        var h: Int
        var min = 0
        if (m.groupValues[1].isNotEmpty()) {
            h = m.groupValues[1].toInt()
            min = when { m.groupValues[2].isNotEmpty() -> m.groupValues[2].toInt(); m.groupValues[3] == "media" -> 30; m.groupValues[3] == "cuarto" -> 15
                m.groupValues[3].isNotEmpty() -> m.groupValues[3].toInt(); else -> 0 }
        } else {
            h = numero(m.groupValues[4]) ?: return null
            min = when (val r = m.groupValues[5]) {
                "" -> 0; "media" -> 30; "cuarto" -> 15
                else -> numero(r) ?: 0
            }
        }
        val resto = t.substring(m.range.last + 1)
        val tarde = Regex("de la (tarde|noche)|\\bpm\\b|p m").containsMatchIn(resto)
        val manana = Regex("de la manana|\\bam\\b|a m|de la madrugada").containsMatchIn(resto)
        if (tarde && h in 1..11) h += 12
        if (manana && h == 12) h = 0
        if (h !in 0..23 || min !in 0..59) return null
        return h to min
    }

    private fun porcentaje(t: String): Int? {
        Regex("(?:al|a|en) (\\d{1,3}) ?(?:%|por ?ciento)?").find(t)?.let { return it.groupValues[1].toInt().coerceIn(0, 100) }
        Regex("(?:al|a|en) ([a-z]+(?: y [a-z]+)?) por ?ciento").find(t)?.let { return numero(it.groupValues[1])?.coerceIn(0, 100) }
        if (Regex("\\b(al|a|en) (maximo|tope|todo)\\b").containsMatchIn(t)) return 100
        if (Regex("\\b(al|a|en) (minimo)\\b").containsMatchIn(t)) return 5
        if (Regex("\\b(a la |al )?mitad\\b").containsMatchIn(t)) return 50
        return null
    }

    private val SUBIR = Regex("\\b(sube|subele|subir|aumenta|aumentale|mas alto|mas fuerte|mas|sube el|subeme)\\b")
    private val BAJAR = Regex("\\b(baja|bajale|bajar|disminuye|reduce|mas bajo|mas suave|menos|bajame)\\b")
    private val PRENDER = Regex("\\b(prende|prendeme|enciende|enciendeme|activa|pon|abre|encender|prender)\\b")
    private val APAGAR = Regex("\\b(apaga|apagame|desactiva|quita|cierra|apagar)\\b")

    /** Entiende órdenes en español y en inglés. */
    fun analizar(textoOriginal: String): Intencion {
        val t = normalizar(textoOriginal)
        if (t.isBlank()) return Intencion.Charla("")
        Diario.analizar(textoOriginal)?.let { return it }
        mensaje(textoOriginal)?.let { return it }
        cambioDeIdioma(t)?.let { return it }
        camara(t)?.let { return it }
        cambioDeIA(t)?.let { return it }
        musica(textoOriginal)?.let { return it }
        val es = analizarEs(textoOriginal, t)
        if (es !is Intencion.Charla) return es
        return Ingles.analizar(t) ?: es
    }

    /** Minúsculas y sin tildes, pero con la misma longitud (para recortar el mensaje del texto original). */
    private fun suave(t: String) = Normalizer.normalize(t.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    private fun via(p: String?): String? = when (p?.trim()) {
        null, "" -> null
        "whatsapp", "wasap", "guasap", "wsp" -> "whatsapp"
        "telegram" -> "telegram"
        else -> "sms"
    }

    private const val SEP = "[\\s,]+"
    private const val APPS = "whatsapp|wasap|guasap|wsp|telegram|sms|mensaje|texto|text"
    private val MSJ_ES = Regex("^\\s*(?:(?:oye|por favor)$SEP)?(?:mand[ae](?:le)?|envi[ae](?:le)?|escrib[ei](?:le)?|dile|dejale|deja)" +
        "(?:${SEP}(?:un|una))?(?:${SEP}(mensaje|mensajito|whatsapp|wasap|guasap|wsp|texto|sms|telegram|recado))?" +
        "(?:${SEP}por$SEP($APPS))?${SEP}(?:a|al)$SEP(.+?)(?:${SEP}por$SEP($APPS))?" +
        "(?:(?:$SEP|\\s*:\\s*)(?:diciendo(?:le)?(?:${SEP}que)?|que|dice(?:${SEP}que)?|con el texto)$SEP(.+?))?\\s*$")
    private val MSJ_EN = Regex("^\\s*(?:please$SEP)?(?:send|text|message|write)(?:${SEP}(?:a|an))?(?:${SEP}(?:message|text|whatsapp|sms))?(?:${SEP}to)?" +
        "$SEP(.+?)(?:$SEP(?:on|via|by|through)$SEP(whatsapp|telegram|sms|text))?(?:$SEP(?:saying|that|says)$SEP(.+?))?\\s*$")

    /** "Mándale a mamá que ya voy", "envíale un whatsapp a Pedro diciendo que llego tarde", "text mom that I'm late". */
    fun mensaje(original: String): Intencion? {
        val s = suave(original)
        val usar = s.length == original.length
        MSJ_ES.find(s)?.let { m ->
            val quien = m.groupValues[3].trim()
            if (quien.isBlank() || quien.split(" ").size > 5) return null
            val cuerpo = m.groups[5]?.let { g -> (if (usar) original.substring(g.range.first, g.range.last + 1) else g.value).trim() } ?: ""
            // "un mensaje" a secas usa la app de los ajustes; "un whatsapp" o "por sms" eligen la app
            val tipo = m.groups[1]?.value?.takeIf { it !in listOf("mensaje", "mensajito", "texto", "recado") }
            return Intencion.Mensaje(quien, cuerpo, via(m.groups[2]?.value ?: m.groups[4]?.value ?: tipo))
        }
        MSJ_EN.find(s)?.let { m ->
            var quien = m.groupValues[1].trim().removeSuffix(" a message").removeSuffix(" a text").removePrefix("my ").trim()
            if (quien.isBlank() || quien.split(" ").size > 4 || quien in listOf("me", "it", "this")) return null
            val cuerpo = m.groups[3]?.let { g -> (if (usar) original.substring(g.range.first, g.range.last + 1) else g.value).trim() } ?: ""
            return Intencion.Mensaje(quien, cuerpo, via(m.groups[2]?.value))
        }
        return null
    }

    private const val APPS_MUSICA = "spotify|apple music|youtube music|yt music"
    private fun appMusica(p: String?) = when { p == null -> null; p.startsWith("spotify") -> "spotify"; p.startsWith("apple") -> "applemusic"; else -> "youtubemusic" }
    private fun tipoMusica(p: String?) = when {
        p == null -> null
        p.startsWith("playlist") || p.startsWith("lista") -> "playlist"
        p.startsWith("cancion") || p.startsWith("tema") || p == "song" -> "cancion"
        p.startsWith("album") || p.startsWith("disco") -> "album"
        else -> "artista"
    }
    private val MUS_ES = Regex("^\\s*(?:(?:abre|abrir|entra a|entra en) ($APPS_MUSICA)[\\s,]+(?:y |e )?)?(pon(?:me)?|reproduce|reproducir|reproduceme|toca|tocame|escuchar|quiero escuchar)" +
        "(?:[\\s,]+(?:la|el|un|una|mi|mis|algo de))?(?:[\\s,]+(playlist|lista de reproduccion|lista|cancion|tema|album|disco|artista|musica de|canciones de))?" +
        "[\\s,]+(.+?)(?:[\\s,]+(?:en|de|desde|por|con) ($APPS_MUSICA))?[\\s.!]*$")
    private val MUS_EN = Regex("^\\s*(?:open ($APPS_MUSICA) and )?(play|put on|listen to)(?: (?:the|my|a|some))?(?: (playlist|song|album|artist|music by|songs by))?" +
        " (.+?)(?: (?:on|in|from) ($APPS_MUSICA))?[\\s.!]*$")

    /** "abre Spotify y reproduce la playlist Gym", "pon la canción Tusa en Apple Music", "play the playlist Chill on Spotify". */
    fun musica(original: String): Intencion? {
        val s = suave(original); val usar = s.length == original.length
        for ((rx, abrir, verbo, tipo, cons, app) in listOf(Sexteto(MUS_ES, 1, 2, 3, 4, 5), Sexteto(MUS_EN, 1, 2, 3, 4, 5))) {
            val m = rx.find(s) ?: continue
            val appG = m.groups[abrir]?.value ?: m.groups[app]?.value
            val tipoG = m.groups[tipo]?.value
            val v = m.groupValues[verbo]
            val g = m.groups[cons] ?: continue
            val consulta = (if (usar) original.substring(g.range.first, g.range.last + 1) else g.value).trim().trim('"', '«', '»')
            val cn = normalizar(consulta)
            // "pon una alarma", "pon el volumen"… no son música: solo cuenta con app, tipo o un verbo de música
            val verboMusical = v in listOf("reproduce", "reproducir", "reproduceme", "toca", "tocame", "escuchar", "quiero escuchar", "play", "listen to", "put on")
            if (appG == null && tipoG == null && !verboMusical) continue
            if (cn.isBlank() || cn in listOf("musica", "la musica", "music", "some music", "algo", "pausa")) continue
            if (Regex("\\b(alarma|temporizador|timer|volumen|brillo|linterna|en youtube|on youtube|recordatorio|alarm|reminder)\\b").containsMatchIn(cn)) continue
            return Intencion.Reproducir(consulta, tipoMusica(tipoG), appMusica(appG))
        }
        return null
    }
    private fun dondeMusica(a: String) = when { a.startsWith("spotify") -> Intencion.Donde.SPOTIFY; a.startsWith("apple") -> Intencion.Donde.APPLEMUSIC; else -> Intencion.Donde.YTMUSIC }
    private data class Sexteto(val rx: Regex, val a: Int, val b: Int, val c: Int, val d: Int, val e: Int)

    private val IDIOMAS = mapOf("ingles" to "en-US", "english" to "en-US", "espanol" to "es-US", "spanish" to "es-US", "castellano" to "es-US",
        "portugues" to "pt-BR", "portuguese" to "pt-BR", "frances" to "fr-FR", "french" to "fr-FR",
        "italiano" to "it-IT", "italian" to "it-IT", "aleman" to "de-DE", "german" to "de-DE")

    /** "cambia a inglés", "háblame en español", "speak spanish", "switch to english". */
    private fun cambioDeIdioma(t: String): Intencion? {
        val lista = IDIOMAS.keys.joinToString("|")
        val m = Regex("^(?:(?:cambia(?:te)?|cambiar|pon(?:te)?|habla(?:me)?|responde(?:me)?|contestame|switch|change|speak|talk|answer|respond)" +
            "(?: (?:a|al|el|en|de|in|to|me|to me|the|language|language to|idioma|el idioma|al idioma))*) ($lista)(?: (?:por favor|please))?$").find(t)
            ?: Regex("^(?:en|in) ($lista)(?: (?:por favor|please))?$").find(t) ?: return null
        return Intencion.CambiarIdioma(IDIOMAS.getValue(m.groupValues[1]))
    }

    /** "toma una foto", "abre la cámara", "graba un video", "take a selfie". */
    private fun camara(t: String): Intencion? {
        if (Regex("\\b(graba(me)?|grabar|record|film)\\b.*\\b(video|clip)\\b").containsMatchIn(t)) return Intencion.Camara(video = true)
        if (Regex("\\b(toma(me)?|tomar|saca(me)?|sacar|haz(me)?|take|snap)\\b.*\\b(foto|fotos|fotografia|selfie|selfi|picture|photo|pic)\\b").containsMatchIn(t) ||
            Regex("\\b(abre|abreme|abrir|open|inicia|launch|start)\\b.*\\b(camara|camera)\\b").containsMatchIn(t) || Regex("^(la )?(camara|camera)$").matches(t))
            return Intencion.Camara(video = false)
        return null
    }

    private fun cambioDeIA(t: String): Intencion? {
        val m = Regex("^(?:cambia(?:te)?|cambiar|pasa(?:me)?|activa|quiero hablar con|habla como|pon|ponme|switch|change|talk to|activate|use)" +
            " (?:a |al |con |la |el |to |modo |mode )*(.+?)(?: mode| modo)?$").find(t) ?: return null
        val resto = m.groupValues[1].replace(Regex("\\b(\\w) (?=\\w\\b)"), "$1")   // "e d i t h" -> "edith"
        if (resto.split(" ").size > 3) return null
        val p = Personalidades.porNombreHablado(resto) ?: return null
        return Intencion.CambiarIA(p.id)
    }

    private fun analizarEs(textoOriginal: String, t: String): Intencion {

        // Linterna
        if (Regex("\\b(linterna|flash|lampara|luz del (telefono|cel))\\b").containsMatchIn(t)) {
            return Intencion.Linterna(encender = !APAGAR.containsMatchIn(t))
        }
        // Volumen
        if (Regex("\\b(volumen|sonido)\\b").containsMatchIn(t) || Regex("^(silencio|silencia|mutea)\\b").containsMatchIn(t)) {
            if (Regex("\\b(silencia|silencio|mutea|quita el sonido|sin sonido)\\b").containsMatchIn(t)) return Intencion.Volumen(silencio = true)
            porcentaje(t)?.let { return Intencion.Volumen(porcentaje = it) }
            return Intencion.Volumen(subir = !BAJAR.containsMatchIn(t))
        }
        // Brillo
        if (Regex("\\bbrillo\\b").containsMatchIn(t)) {
            if (Regex("\\bautomatico\\b").containsMatchIn(t)) return Intencion.Brillo(automatico = true)
            porcentaje(t)?.let { return Intencion.Brillo(porcentaje = it) }
            return Intencion.Brillo(subir = !BAJAR.containsMatchIn(t))
        }
        // Música
        if (Regex("\\b(pausa|pausala|pausa la musica|para la musica|deten la musica)\\b").containsMatchIn(t) && !Regex("\\bescucha").containsMatchIn(t))
            return Intencion.Musica(Intencion.Control.PAUSA)
        if (Regex("\\b(siguiente cancion|pasa la cancion|salta(la)? (la )?cancion|proxima cancion|siguiente tema)\\b").containsMatchIn(t))
            return Intencion.Musica(Intencion.Control.SIGUIENTE)
        if (Regex("\\b(cancion anterior|tema anterior|regresa la cancion)\\b").containsMatchIn(t))
            return Intencion.Musica(Intencion.Control.ANTERIOR)
        if (Regex("^(sigue la musica|reanuda(la)?|reanuda la musica|continua la musica|play|dale play|pon (la |algo de |un poco de )?musica|ponme (algo de )?musica|quiero (escuchar )?musica)$").containsMatchIn(t))
            return Intencion.Musica(Intencion.Control.SEGUIR)
        // Alarma (antes que temporizador: "alarma a las 7")
        if (Regex("\\b(alarma|despiertame|levantame)\\b").containsMatchIn(t)) {
            horaDelDia(t)?.let { (h, m) -> return Intencion.Alarma(h, m, mensajeDe(t)) }
            duracion(t)?.let { return Intencion.Temporizador(it, mensajeDe(t)) }
        }
        // Temporizador / recordatorio en X tiempo
        if (Regex("\\b(temporizador|timer|cronometro|avisame|recuerdame|cuenta)\\b").containsMatchIn(t) || Regex("^(en|dentro de) ").containsMatchIn(t)) {
            duracion(t)?.let { return Intencion.Temporizador(it, mensajeDe(t)) }
            if (Regex("\\b(recuerdame|avisame)\\b").containsMatchIn(t)) horaDelDia(t)?.let { (h, m) -> return Intencion.Alarma(h, m, mensajeDe(t)) }
        }
        // Hora y fecha
        if ((Regex("\\b(que hora es|que horas son|dime la hora|la hora)\\b").containsMatchIn(t) || Regex("^(que )?(hora es|horas son|hora)$").matches(t))) return Intencion.Hora
        if (Regex("\\b(que dia es|que fecha es|a cuantos estamos|a que fecha estamos|que fecha tenemos|en que fecha estamos|la fecha|que dia es hoy)\\b").containsMatchIn(t)) return Intencion.Fecha
        // Batería
        if (Regex("\\b(bateria|pila|carga tengo|cuanta carga)\\b").containsMatchIn(t)) return Intencion.Bateria
        // Notificaciones
        if (Regex("\\b(notificaciones|mensajes nuevos|que me llego|leeme (mis )?mensajes|tengo mensajes)\\b").containsMatchIn(t)) return Intencion.Notificaciones
        // Llamar
        Regex("^(llama|llamame|marca|marcale|llamar) (a |al )?(.+)$").find(t)?.let {
            return Intencion.Llamar(it.groupValues[3].trim())
        }
        // Buscar en sitios
        Regex("(?:busca|buscame|pon|ponme|reproduce|quiero ver) (.+?) en youtube$").find(t)?.let { return Intencion.Buscar(it.groupValues[1], Intencion.Donde.YOUTUBE) }
        Regex("^(?:busca|buscame|pon|ponme|ve a|abre) (?:en )?youtube (?:y busca |busca )?(.+)$").find(t)?.let { return Intencion.Buscar(it.groupValues[1], Intencion.Donde.YOUTUBE) }
        Regex("(?:pon|ponme|reproduce|quiero escuchar) (.+?) en spotify$").find(t)?.let { return Intencion.Buscar(it.groupValues[1], Intencion.Donde.SPOTIFY) }
        Regex("(?:como llego a|como llego al|llevame a|llevame al|navega a|navega al|direccion de|ruta a|ruta al|cuanto (?:me )?(?:tardo|hago|tardo en llegar|hago en llegar) (?:a|al)) (.+)$").find(t)?.let { return Intencion.Buscar(it.groupValues[1], Intencion.Donde.MAPS) }
        Regex("^(?:busca|buscame|encuentra) (.+?) en (spotify|apple music|youtube music|yt music)$").find(t)?.let { return Intencion.Buscar(it.groupValues[1], dondeMusica(it.groupValues[2])) }
        Regex("^(?:busca|buscame) en (spotify|apple music|youtube music|yt music) (.+)$").find(t)?.let { return Intencion.Buscar(it.groupValues[2], dondeMusica(it.groupValues[1])) }
        Regex("^(?:busca|buscame|googlea|busca en google) (.+?)(?: en google)?$").find(t)?.let { return Intencion.Buscar(it.groupValues[1], Intencion.Donde.GOOGLE) }
        // Abrir app
        Regex("^(?:abre|abreme|abrir|inicia|lanza|entra a|entra en|ve a) (?:la app (?:de )?|la aplicacion (?:de )?|el |la )?(.+)$").find(t)?.let {
            return Intencion.AbrirApp(it.groupValues[1].trim())
        }
        // Control del asistente
        if (Regex("\\b(que puedes hacer|que sabes hacer|ayuda|como funcionas|comandos)\\b").containsMatchIn(t)) return Intencion.Ayuda
        if (Regex("^(callate|silencio|deja de escuchar|no escuches|modo silencio)$").containsMatchIn(t)) return Intencion.Silenciar
        if (Regex("\\b(olvida (la|esta) conversacion|empecemos de nuevo|borra la conversacion)\\b").containsMatchIn(t)) return Intencion.Olvidar

        return Intencion.Charla(textoOriginal.trim())
    }

    private fun mensajeDe(t: String): String {
        val m = Regex("\\b(?:para|que) (.+)$").find(t)?.groupValues?.get(1)
            ?.replace(Regex("^(me )?(acuerde|recuerdes|avises)( de)? "), "")?.trim() ?: return ""
        // "para las 7 de la noche", "para mañana", "para dentro de 5 minutos" son la hora, no el motivo
        return if (Regex("^(las?|el|la|manana|hoy|dentro|en) ?(\\d|[a-z]+ (y|de la|en punto)|[a-z]+$|manana|tarde|noche|de)").containsMatchIn(m) &&
            (horaDelDia("a $m") != null || horaDelDia(m) != null || Regex("^(manana|hoy|dentro|en \\d)").containsMatchIn(m))) "" else m
    }
}
