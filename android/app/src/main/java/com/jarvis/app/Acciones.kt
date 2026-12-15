package com.jarvis.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.view.KeyEvent
import java.text.Normalizer
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Cosas que Jarvis hace directamente en el teléfono. Cada función devuelve lo que Jarvis dice. */
class Acciones(private val ctx: Context) {
    private val es = Locale("es", "ES")
    var linternaPrendida = false; private set

    fun linterna(encender: Boolean): String {
        val cm = ctx.getSystemService(CameraManager::class.java)
        val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            ?: return tr("Este teléfono no tiene linterna.", "This phone has no flashlight.")
        return try { cm.setTorchMode(id, encender); linternaPrendida = encender
            if (encender) tr("Linterna encendida.", "Flashlight on.") else tr("Linterna apagada.", "Flashlight off.")
        } catch (e: Exception) { tr("No pude usar la linterna; quizá la cámara está ocupada.", "I couldn't use the flashlight; the camera may be busy.") }
    }

    fun volumen(i: Intencion.Volumen): String {
        val am = ctx.getSystemService(AudioManager::class.java)
        val s = AudioManager.STREAM_MUSIC
        val max = am.getStreamMaxVolume(s)
        when {
            i.silencio -> am.setStreamVolume(s, 0, 0)
            i.porcentaje != null -> am.setStreamVolume(s, (max * i.porcentaje / 100.0).toInt().coerceIn(0, max), 0)
            i.subir == true -> am.setStreamVolume(s, (am.getStreamVolume(s) + (max / 5).coerceAtLeast(1)).coerceAtMost(max), 0)
            else -> am.setStreamVolume(s, (am.getStreamVolume(s) - (max / 5).coerceAtLeast(1)).coerceAtLeast(0), 0)
        }
        val pct = am.getStreamVolume(s) * 100 / max
        return if (pct == 0) tr("Volumen en silencio.", "Volume muted.") else tr("Volumen al $pct por ciento.", "Volume at $pct percent.")
    }

    fun puedeBrillo() = Settings.System.canWrite(ctx)

    fun brillo(i: Intencion.Brillo): String {
        if (!puedeBrillo()) {
            abrir(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")))
            return tr("Necesito permiso para cambiar el brillo. Te abrí la pantalla para dármelo.", "I need permission to change brightness. I opened the screen to grant it.")
        }
        val cr = ctx.contentResolver
        if (i.automatico) {
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
            return tr("Brillo automático.", "Auto brightness on.")
        }
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        val actual = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
        val nuevo = when {
            i.porcentaje != null -> (i.porcentaje * 255 / 100)
            i.subir == true -> actual + 60
            else -> actual - 60
        }.coerceIn(5, 255)
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, nuevo)
        return tr("Brillo al ${nuevo * 100 / 255} por ciento.", "Brightness at ${nuevo * 100 / 255} percent.")
    }

    fun hora(): String {
        val a = LocalDateTime.now()
        if (Ajustes.idioma.startsWith("en")) return "It's " + a.format(DateTimeFormatter.ofPattern("h:mm a", Locale.US)) + "."
        val h12 = if (a.hour % 12 == 0) 12 else a.hour % 12
        val parte = when (a.hour) { in 0..5 -> "de la madrugada"; in 6..11 -> "de la mañana"; in 12..18 -> "de la tarde"; else -> "de la noche" }
        val min = when (a.minute) { 0 -> "en punto"; 15 -> "y cuarto"; 30 -> "y media"; else -> "y ${a.minute}" }
        return "Son las $h12 $min $parte."
    }

    fun fecha(): String = if (Ajustes.idioma.startsWith("en")) "Today is " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.US)) + "." else "Hoy es " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", es)) + "."

    fun bateriaJson(): Pair<Int, Boolean> {
        val bm = ctx.getSystemService(BatteryManager::class.java)
        return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) to bm.isCharging
    }

    fun bateria(): String {
        val (n, carga) = bateriaJson()
        return tr("Tienes $n por ciento de batería" + (if (carga) " y se está cargando." else "."), "Battery at $n percent" + (if (carga) " and charging." else "."))
    }

    fun temporizador(seg: Int, mensaje: String): String {
        val i = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seg); putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            if (mensaje.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, mensaje)
        }
        return if (abrir(i)) tr("Temporizador de ${duracionTexto(seg)} en marcha.", "Timer set for ${duracionTextoEn(seg)}.") else tr("No encontré una app de reloj para el temporizador.", "I couldn't find a clock app for the timer.")
    }

    fun alarma(h: Int, m: Int, mensaje: String): String {
        val i = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, h); putExtra(AlarmClock.EXTRA_MINUTES, m); putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            putExtra(AlarmClock.EXTRA_MESSAGE, mensaje.ifBlank { "Jarvis" })
        }
        val hh = if (h % 12 == 0) 12 else h % 12
        val parte = when (h) { in 0..5 -> "de la madrugada"; in 6..11 -> "de la mañana"; in 12..18 -> "de la tarde"; else -> "de la noche" }
        return if (abrir(i)) tr("Alarma puesta para las $hh${if (m > 0) " y $m" else ""} $parte.", "Alarm set for $hh:${"%02d".format(m)} ${if (h < 12) "a.m." else "p.m."}") else tr("No encontré una app de reloj para la alarma.", "I couldn't find a clock app for the alarm.")
    }

    private fun sinTildes(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").replace(" ", "")

    fun camara(video: Boolean): String {
        val i = Intent(if (video) MediaStore.INTENT_ACTION_VIDEO_CAMERA else MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        return if (abrir(i)) tr(if (video) "Abriendo la cámara en video. Tú le das a grabar." else "Abriendo la cámara. Tú tomas la foto.",
            if (video) "Opening the video camera. You hit record." else "Opening the camera. You take the shot.")
        else tr("No pude abrir la cámara.", "I couldn't open the camera.")
    }

    /** Nombres en español de apps que en el teléfono pueden estar en inglés (o al revés). */
    private val SINONIMOS = mapOf(
        "ajustes" to listOf("settings", "configuracion", "ajustes"), "configuracion" to listOf("settings", "configuracion", "ajustes"),
        "galeria" to listOf("gallery", "galeria", "photos", "fotos", "google photos"), "fotos" to listOf("gallery", "galeria", "photos", "fotos", "google photos"),
        "telefono" to listOf("phone", "telefono"), "marcador" to listOf("phone", "telefono"), "mensajes" to listOf("messages", "mensajes"),
        "calculadora" to listOf("calculator", "calculadora"), "reloj" to listOf("clock", "reloj"), "calendario" to listOf("calendar", "calendario"),
        "contactos" to listOf("contacts", "contactos"), "tienda" to listOf("play store", "galaxy store", "store"), "play store" to listOf("play store"),
        "correo" to listOf("gmail", "email", "correo"), "navegador" to listOf("chrome", "samsung internet", "internet"), "internet" to listOf("chrome", "samsung internet", "internet"),
        "musica" to listOf("spotify", "youtube music", "yt music", "music"), "notas" to listOf("samsung notes", "notes", "keep", "notas"),
        "mapas" to listOf("maps", "mapas", "google maps"), "archivos" to listOf("my files", "files", "archivos"), "grabadora" to listOf("voice recorder", "recorder", "grabadora"),
        "clima" to listOf("weather", "clima"), "tiempo" to listOf("weather", "clima"), "billetera" to listOf("wallet"), "consejos" to listOf("tips"))

    fun abrirApp(nombreDicho: String): String {
        val nombre = nombreDicho.replace(Regex("^(la |el |los |las |mi |the |my )"), "").trim()
        val buscado0 = sinTildes(nombre)
        if (buscado0 in listOf("ajustes", "configuracion", "settings", "configuraciones")) {
            if (abrir(Intent(Settings.ACTION_SETTINGS))) return tr("Abriendo los ajustes.", "Opening settings.")
        }
        if (buscado0 in listOf("camara", "camera")) return camara(false)
        for (alterno in listOf(buscado0) + (SINONIMOS[buscado0] ?: emptyList())) {
            val r = abrirAppExacta(alterno, nombre)
            if (r != null) return r
        }
        return tr("No encontré ninguna app llamada $nombre.", "I couldn't find an app called $nombre.")
    }

    private fun abrirAppExacta(buscado: String, nombre: String): String? {
        val pm = ctx.packageManager
        val lanzadores = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val elegido = lanzadores
            .map { it to sinTildes(it.loadLabel(pm).toString()) }
            .sortedBy { (_, n) -> when { n == buscado -> 0; n.startsWith(buscado) -> 1; n.contains(buscado) -> 2; buscado.contains(n) && n.length > 2 -> 3; else -> 9 } }
            .firstOrNull { (_, n) -> n == buscado || n.startsWith(buscado) || n.contains(buscado) || (buscado.contains(n) && n.length > 2) }
            ?: return null
        val info = elegido.first.activityInfo
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(info.packageName, info.name)
        return if (abrir(i)) tr("Abriendo ${elegido.first.loadLabel(pm)}.", "Opening ${elegido.first.loadLabel(pm)}.") else tr("No pude abrir $nombre.", "I couldn't open $nombre.")
    }

    fun llamar(quienDicho: String): String {
        val c = resolverContacto(quienDicho) ?: return sinContacto(quienDicho)
        // Abre el marcador con el número: tú tocas el botón de llamar (más seguro)
        return if (abrir(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${c.second}")))) tr("Te dejé listo el número de ${c.first}. Toca llamar.", "${c.first}'s number is ready. Tap call.")
        else tr("No pude abrir el teléfono.", "I couldn't open the phone app.")
    }

    /** Deja el mensaje escrito en WhatsApp, Mensajes o Telegram; tú revisas y tocas enviar. */
    fun mensaje(quienDicho: String, texto: String, viaDicha: String?): String {
        val c = resolverContacto(quienDicho) ?: return sinContacto(quienDicho)
        val (nombre, numero) = c
        val wa = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { instalada(it) }
        val via = viaDicha ?: Ajustes.appMensajes.let { if (it == "auto") (if (wa != null) "whatsapp" else "sms") else it }
        val ok = when (via) {
            "whatsapp" -> {
                val url = "https://api.whatsapp.com/send?phone=${internacional(numero)}" + (if (texto.isNotBlank()) "&text=${Uri.encode(texto)}" else "")
                val i = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                (wa != null && abrir(Intent(i).setPackage(wa))) || abrir(i)
            }
            "telegram" -> abrir(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto).setPackage("org.telegram.messenger"))
            else -> abrir(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$numero")).apply { if (texto.isNotBlank()) putExtra("sms_body", texto) })
        }
        if (!ok) return tr("No pude abrir ${nombreApp(via)}.", "I couldn't open ${nombreApp(via)}.")
        return when {
            via == "telegram" -> tr("Abrí Telegram con el mensaje: elige a $nombre y toca enviar.", "Telegram is open with the message: pick $nombre and tap send.")
            texto.isBlank() -> tr("Te abrí el chat con $nombre en ${nombreApp(via)}.", "I opened your chat with $nombre in ${nombreApp(via)}.")
            else -> tr("Listo, el mensaje para $nombre está escrito en ${nombreApp(via)}. Revísalo y toca enviar.", "Done, the message to $nombre is ready in ${nombreApp(via)}. Check it and tap send.")
        }
    }

    // ── Música: "reproduce la playlist X en Apple Music" ──
    private val APPS_MUSICA = linkedMapOf("spotify" to "com.spotify.music", "applemusic" to "com.apple.android.music", "youtubemusic" to "com.google.android.apps.youtube.music")
    private val NOMBRE_MUSICA = mapOf("spotify" to "Spotify", "applemusic" to "Apple Music", "youtubemusic" to "YouTube Music")

    private fun sesiones(): List<android.media.session.MediaController> = try {
        ctx.getSystemService(android.media.session.MediaSessionManager::class.java)
            .getActiveSessions(android.content.ComponentName(ctx, LectorNotificaciones::class.java))
    } catch (_: Exception) { emptyList() }      // sin permiso de notificaciones no se puede
    private fun controlDe(pkg: String) = sesiones().firstOrNull { it.packageName == pkg }
    private fun sonando(c: android.media.session.MediaController) = c.playbackState?.state == android.media.session.PlaybackState.STATE_PLAYING
    private fun esperarQueSuene(pkg: String, ms: Long): android.media.session.MediaController? {
        val fin = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < fin) { controlDe(pkg)?.let { if (sonando(it)) return it }; Thread.sleep(250) }
        return null
    }

    /** Pide a la app de música que busque y reproduzca. Si no puede darle play sola, deja abierta la playlist para que toques Play. */
    fun reproducir(consulta: String, tipo: String?, appDicha: String?): String {
        val clave = appDicha ?: Ajustes.appMusica.takeIf { it != "auto" }
            ?: sesiones().map { it.packageName }.firstNotNullOfOrNull { p -> APPS_MUSICA.entries.firstOrNull { it.value == p }?.key }   // la que usas últimamente
            ?: APPS_MUSICA.keys.firstOrNull { instalada(APPS_MUSICA.getValue(it)) }
            ?: return tr("No encontré Spotify, Apple Music ni YouTube Music en tu teléfono.", "I couldn't find Spotify, Apple Music or YouTube Music.")
        val pkg = APPS_MUSICA.getValue(clave); val app = NOMBRE_MUSICA.getValue(clave)
        if (!instalada(pkg)) return tr("No tienes $app instalada.", "$app isn't installed.")
        val extras = android.os.Bundle().apply {
            putString(android.app.SearchManager.QUERY, consulta)
            when (tipo) {
                "playlist" -> { putString(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/playlist"); putString("android.intent.extra.playlist", consulta) }
                "album" -> { putString(MediaStore.EXTRA_MEDIA_FOCUS, MediaStore.Audio.Albums.ENTRY_CONTENT_TYPE); putString(MediaStore.EXTRA_MEDIA_ALBUM, consulta) }
                "artista" -> { putString(MediaStore.EXTRA_MEDIA_FOCUS, MediaStore.Audio.Artists.ENTRY_CONTENT_TYPE); putString(MediaStore.EXTRA_MEDIA_ARTIST, consulta) }
                "cancion" -> { putString(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/audio"); putString(MediaStore.EXTRA_MEDIA_TITLE, consulta) }
            }
        }
        val que = when (tipo) { "playlist" -> tr("la playlist", "the playlist"); "album" -> tr("el álbum", "the album"); "artista" -> tr("música de", "music by"); "cancion" -> tr("la canción", "the song"); else -> "" }
        val antes = controlDe(pkg)?.metadata?.description?.title?.toString()
        fun ok(c0: android.media.session.MediaController): String {
            // Espera a que cambie la canción (al principio a veces sigue mostrando la anterior)
            var c = c0; val fin = System.currentTimeMillis() + 2500
            while (System.currentTimeMillis() < fin && c.metadata?.description?.title?.toString() == antes) { Thread.sleep(200); c = controlDe(pkg) ?: c }
            val d = c.metadata?.description?.takeIf { it.title?.toString() != antes }
            val ahora = listOfNotNull(d?.title?.toString(), d?.subtitle?.toString()).joinToString(" — ")
            return tr("Poniendo $que «$consulta» en $app.", "Playing $que «$consulta» on $app.").replace("  ", " ") + (if (ahora.isNotBlank()) tr(" Suena: $ahora.", " Now playing: $ahora.") else "")
        }
        // 1) Si la app ya está abierta, se lo pide directo a su reproductor
        controlDe(pkg)?.let { c ->
            c.transportControls.playFromSearch(consulta, extras)
            esperarQueSuene(pkg, 3500)?.let { return ok(it) }
        }
        // 2) La abre con la búsqueda (así también arranca si estaba cerrada) y vuelve a pedirle que reproduzca
        val i = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).setPackage(pkg).putExtras(extras)
        val abierta = abrir(i) || (clave == "spotify" && abrir(Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:" + Uri.encode(consulta)))))
        if (!abierta) return tr("No pude abrir $app.", "I couldn't open $app.")
        esperarQueSuene(pkg, 2500)?.let { return ok(it) }
        controlDe(pkg)?.let { c -> c.transportControls.playFromSearch(consulta, extras); esperarQueSuene(pkg, 3500)?.let { return ok(it) } }
        controlDe(pkg)?.playbackState?.errorMessage?.toString()?.takeIf { it.isNotBlank() }?.let { e ->
            return tr("$app no pudo reproducir: $e", "$app couldn't play it: $e")
        }
        return tr("Te abrí $que «$consulta» en $app. Toca Play para que suene.", "I opened $que «$consulta» in $app. Tap Play to start it.").replace("  ", " ")
    }

    private fun nombreApp(v: String) = when (v) { "whatsapp" -> "WhatsApp"; "telegram" -> "Telegram"; else -> tr("Mensajes", "Messages") }
    private fun instalada(p: String) = try { ctx.packageManager.getPackageInfo(p, 0); true } catch (_: Exception) { false }

    /** Número con código de país y solo dígitos (WhatsApp lo pide así). */
    private fun internacional(numero: String): String {
        val tm = ctx.getSystemService(android.telephony.TelephonyManager::class.java)
        val pais = (tm?.networkCountryIso?.ifBlank { null } ?: tm?.simCountryIso?.ifBlank { null } ?: "us").uppercase()
        val e164 = try { android.telephony.PhoneNumberUtils.formatNumberToE164(numero, pais) } catch (_: Exception) { null }
        return (e164 ?: numero).filter { it.isDigit() }
    }

    private fun sinContacto(quien: String) =
        if (ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
            tr("Para eso necesito permiso de contactos. Actívalo en el Panel.", "I need contacts permission for that. Turn it on in the Panel.")
        else tr("No encontré a $quien en tus contactos.", "I couldn't find $quien in your contacts.")

    /** (nombre, número). Primero tus apodos del Panel, después los contactos del teléfono. */
    fun resolverContacto(quienDicho: String): Pair<String, String>? {
        val destino = Comandos.contactoDe(quienDicho) ?: quienDicho
        if (destino.count { it.isDigit() } >= 5) return destino to destino.filter { it.isDigit() || it == '+' }
        return buscarContacto(destino) ?: if (destino != quienDicho) null else buscarContacto(Comandos.base(quienDicho))
    }

    private fun buscarContacto(nombre: String): Pair<String, String>? {
        if (ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        val buscado = sinTildes(nombre); val palabras = Intenciones.normalizar(nombre)
        if (buscado.isBlank()) return null
        ctx.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)?.use { c ->
            var parcial: Pair<String, String>? = null
            while (c.moveToNext()) {
                val original = c.getString(0) ?: continue
                val numero = c.getString(1) ?: continue
                val n = sinTildes(original)
                if (n == buscado) return original to numero
                val nn = Intenciones.normalizar(original)
                if (parcial == null && (nn.split(" ").contains(palabras) || nn.startsWith("$palabras ") || (buscado.length >= 4 && n.startsWith(buscado)))) parcial = original to numero
            }
            return parcial
        }
        return null
    }

    fun buscar(q: String, donde: Intencion.Donde): String {
        // Tus lugares guardados ("llévame a casa") van directo a la navegación
        if (donde == Intencion.Donde.MAPS) Memoria.lugar(q)?.let { l ->
            val nav = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(l.direccion)))
            if (abrir(Intent(nav).setPackage("com.google.android.apps.maps")) || abrir(nav) || abrir(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(l.direccion)))))
                return tr("Vamos a ${l.nombre}. Te abrí la ruta en Maps.", "Heading to ${l.nombre}. Directions are open in Maps.")
        }
        val e = Uri.encode(q)
        if (donde == Intencion.Donde.APPLEMUSIC) {      // Apple Music abre la búsqueda (artista, álbum o playlist) sin empezar a sonar
            val i = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).setPackage("com.apple.android.music").putExtra(android.app.SearchManager.QUERY, q)
            return if (abrir(i)) tr("Buscando $q en Apple Music.", "Searching $q on Apple Music.") else tr("No tienes Apple Music instalada.", "Apple Music isn't installed.")
        }
        if (donde == Intencion.Donde.YTMUSIC) {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/search?q=$e"))
            val ok = abrir(Intent(i).setPackage("com.google.android.apps.youtube.music")) || abrir(i)
            return if (ok) tr("Buscando $q en YouTube Music.", "Searching $q on YouTube Music.") else tr("No pude abrir YouTube Music.", "I couldn't open YouTube Music.")
        }
        val (uri, sitio) = when (donde) {
            Intencion.Donde.YOUTUBE -> "https://www.youtube.com/results?search_query=$e" to "YouTube"
            Intencion.Donde.SPOTIFY -> "spotify:search:$e" to "Spotify"
            Intencion.Donde.MAPS -> "geo:0,0?q=$e" to "Maps"
            Intencion.Donde.GOOGLE -> "https://www.google.com/search?q=$e" to "Google"
            else -> "https://www.google.com/search?q=$e" to "Google"
        }
        val ok = abrir(Intent(Intent.ACTION_VIEW, Uri.parse(uri)))
        return if (ok) tr("Buscando $q en $sitio.", "Searching $q on $sitio.") else tr("No tengo $sitio instalado.", "$sitio isn't installed.")
    }

    fun musica(c: Intencion.Control): String {
        val am = ctx.getSystemService(AudioManager::class.java)
        val tecla = when (c) {
            Intencion.Control.PAUSA -> KeyEvent.KEYCODE_MEDIA_PAUSE
            Intencion.Control.SEGUIR -> KeyEvent.KEYCODE_MEDIA_PLAY
            Intencion.Control.SIGUIENTE -> KeyEvent.KEYCODE_MEDIA_NEXT
            Intencion.Control.ANTERIOR -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        }
        val t = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, tecla, 0))
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, tecla, 0))
        return when (c) { Intencion.Control.PAUSA -> tr("Pausado.", "Paused."); Intencion.Control.SEGUIR -> tr("Reanudando.", "Resuming.")
            Intencion.Control.SIGUIENTE -> tr("Siguiente.", "Next."); Intencion.Control.ANTERIOR -> tr("Anterior.", "Previous.") }
    }

    fun notificaciones(): String {
        val lista = LectorNotificaciones.recientes()
        if (!LectorNotificaciones.tienePermiso(ctx)) return tr("Para leer tus notificaciones dame acceso en el Panel, en Permisos.", "To read your notifications, give me access in Panel, Permissions.")
        if (lista.isEmpty()) return tr("No tienes notificaciones nuevas.", "No new notifications.")
        val top = lista.take(4).joinToString(". ") { n -> "${n.app}: ${n.titulo}${if (n.texto.isNotBlank()) ", ${n.texto.take(90)}" else ""}" }
        return tr("Tienes ${lista.size} notificaciones. $top.", "You have ${lista.size} notifications. $top.")
    }

    fun vibrar() {
        val v = ctx.getSystemService(android.os.Vibrator::class.java)
        v?.vibrate(android.os.VibrationEffect.createOneShot(350, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun abrir(i: Intent): Boolean = try {
        ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (e: ActivityNotFoundException) { false } catch (e: SecurityException) { false }

    companion object {
        fun duracionTextoEn(seg: Int): String {
            val h = seg / 3600; val m = (seg % 3600) / 60; val s = seg % 60
            return listOfNotNull(if (h > 0) "$h hour${if (h > 1) "s" else ""}" else null,
                if (m > 0) "$m minute${if (m > 1) "s" else ""}" else null, if (s > 0) "$s second${if (s > 1) "s" else ""}" else null).joinToString(" and ")
        }
        fun duracionTexto(seg: Int): String {
            val h = seg / 3600; val m = (seg % 3600) / 60; val s = seg % 60
            return listOfNotNull(
                if (h > 0) "$h ${if (h == 1) "hora" else "horas"}" else null,
                if (m > 0) "$m ${if (m == 1) "minuto" else "minutos"}" else null,
                if (s > 0) "$s ${if (s == 1) "segundo" else "segundos"}" else null
            ).joinToString(" y ")
        }
    }
}
