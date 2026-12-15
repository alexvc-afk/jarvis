package com.jarvis.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.ImageView
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * Los oídos de Jarvis. Vive en primer plano (con notificación fija) para poder escuchar
 * aunque la pantalla esté apagada. Todo el reconocimiento es offline (Vosk).
 */
class ServicioEscucha : Service(), RecognitionListener {

    private enum class Modo { ESPERA, COMANDO }

    private var modelo: Model? = null
    private var oido: SpeechService? = null
    private var modo = Modo.ESPERA
    private var ventanaHasta = 0L
    private val principal = Handler(Looper.getMainLooper())
    private val hilo = Executors.newSingleThreadExecutor()
    private var finComando: Runnable? = null
    private var burbuja: ImageView? = null
    private var google: SpeechRecognizer? = null
    // Si Google falla, se usa el offline un rato y luego se vuelve a intentar (un corte de internet no lo apaga para siempre)
    private var googleFallaHasta = 0L
    private val googleFalla get() = System.currentTimeMillis() < googleFallaHasta
    private fun pausarGoogle(e: Int) { googleFallaHasta = System.currentTimeMillis() + when (e) {
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER, SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 60_000L
        else -> 10 * 60_000L } }
    private var enDispositivoFallaEn = ""   // idioma en el que el reconocimiento dentro del teléfono no sirvió
    private var googleEnDispositivo = false
    private var inicioGoogle = 0L
    private var reintentosGoogle = 0
    private var ultimoNivel = 0L          // si Google falló en esta sesión, se usa el reconocimiento offline
    private var enGoogle = false
    private val bufer = StringBuilder()     // frases acumuladas mientras hablas (para no cortarte)
    private var procesarBufer: Runnable? = null
    private var inicioComando = 0L
    private var conversando = false   // tras responder por voz, te escucha otra vez para seguir la charla
    private val pitido by lazy { try { ToneGenerator(AudioManager.STREAM_MUSIC, 60) } catch (_: Exception) { null } }
    /** El sonido de "ya te escucho": el de cada IA, o el bip clásico. */
    private fun bip() { if (Ajustes.sonidoIA) Sonidos.despertar(Personalidades.actual().id) else pitido?.startTone(ToneGenerator.TONE_PROP_ACK, 110) }

    // ── Batería y Bluetooth (modo carro) ──
    private var avisoBajo = false; private var avisoLleno = false
    private val receptor = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_BATTERY_CHANGED -> revisarBateria(i)
                android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED, android.bluetooth.BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    val d: android.bluetooth.BluetoothDevice? = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(android.bluetooth.BluetoothDevice.EXTRA_DEVICE, android.bluetooth.BluetoothDevice::class.java)
                        else @Suppress("DEPRECATION") i.getParcelableExtra(android.bluetooth.BluetoothDevice.EXTRA_DEVICE)
                    val nombre = try { d?.name } catch (_: SecurityException) { null } ?: return
                    alBluetooth(nombre, i.action == android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED)
                }
            }
        }
    }
    private fun revisarBateria(i: Intent) {
        if (!Ajustes.avisosBateria) return
        val nivel = i.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) * 100 / i.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val st = i.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1)
        val cargando = st == android.os.BatteryManager.BATTERY_STATUS_CHARGING || st == android.os.BatteryManager.BATTERY_STATUS_FULL
        if (nivel < 0) return
        if (cargando || nivel > 20) avisoBajo = false
        if (!cargando) avisoLleno = false
        if (!cargando && nivel in 1..15 && !avisoBajo) { avisoBajo = true
            JarvisApp.asistente.anunciar((if (Ajustes.nombre.isNotBlank()) "${Ajustes.nombre}, " else "") + tr("te queda $nivel por ciento de batería. Conéctame pronto.", "you have $nivel percent battery left. Plug me in soon.").let { if (Ajustes.nombre.isBlank()) it.replaceFirstChar { c -> c.uppercase() } else it }) }
        if (cargando && nivel >= 100 && !avisoLleno) { avisoLleno = true
            JarvisApp.asistente.anunciar(tr("Ya cargué al cien por ciento.", "I'm fully charged.")) }
    }
    private fun alBluetooth(nombre: String, conectado: Boolean) {
        val r = Memoria.rutinas().firstOrNull { it.activa && it.bt.isNotBlank() && it.bt == nombre } ?: return
        if (conectado) principal.postDelayed({ JarvisApp.asistente.ejecutarRutina(r) }, 2500)
        else if (Ajustes.leerMensajes && r.pasos.any { Intenciones.analizar(it) is Intencion.LeerMensajesEnVoz }) {
            Ajustes.leerMensajes = false; Bus.emitir("ajustes", Ajustes.json())
        }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instancia = this
        enPrimerPlano()
        JarvisApp.asistente.alHablar = { hablando -> principal.post { pausar(hablando) } }
        JarvisApp.asistente.alTerminar = { principal.post {
            ventanaHasta = System.currentTimeMillis() + 8000
            if (conversando && usarGoogle() && Ajustes.siempre) { conversando = false; seguirCharla() } else principal.postDelayed({ aplicarModo() }, 600)
        } }
        cargarModelo()
        actualizarBurbuja()
        try {
            val f = android.content.IntentFilter().apply { addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED); addAction(android.bluetooth.BluetoothDevice.ACTION_ACL_DISCONNECTED) }
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(receptor, f, Context.RECEIVER_EXPORTED) else registerReceiver(receptor, f)
        } catch (e: Exception) { Log.w("Escucha", "Sin receptor de batería/Bluetooth", e) }
        // Despierta el cerebro desde ya, para que la primera respuesta no tarde
        // En teléfonos con poca memoria el cerebro no se precarga: se carga cuando le preguntas algo
        if (JarvisApp.asistente.cerebro.local.disponible() && !Ajustes.soltarEfectivo()) Thread { Thread.sleep(4000); JarvisApp.asistente.cerebro.local.precargar() }.start()
        Thread { Thread.sleep(1500); JarvisApp.asistente.voz.precalentar() }.start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Ajustes.terminosOk()) { enPrimerPlano(); stopSelf(); return START_NOT_STICKY }   // sin Términos aceptados no escucha
        when (intent?.action) {
            ACCION_UNA_VEZ -> escucharComando()
            ACCION_SILENCIAR -> { Ajustes.siempre = !Ajustes.siempre; Bus.emitir("ajustes", Ajustes.json()); aplicarModo(); enPrimerPlano() }
            ACCION_REFRESCAR -> { if (modelo == null && Rutas.oidosListos()) cargarModelo(); aplicarModo(); actualizarBurbuja(); enPrimerPlano() }
            ACCION_APAGAR -> { stopSelf(); return START_NOT_STICKY }
        }
        return START_STICKY
    }

    private fun enPrimerPlano() {
        val abrir = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val silenciar = PendingIntent.getService(this, 1, Intent(this, ServicioEscucha::class.java).setAction(ACCION_SILENCIAR), PendingIntent.FLAG_IMMUTABLE)
        val hablar = PendingIntent.getService(this, 2, Intent(this, ServicioEscucha::class.java).setAction(ACCION_UNA_VEZ), PendingIntent.FLAG_IMMUTABLE)
        val texto = when {
            !Rutas.oidosListos() -> "Descarga los oídos en el Panel para que te escuche"
            Ajustes.siempre -> "Escuchando · di «${Ajustes.palabra.replaceFirstChar { it.uppercase() }}»"
            else -> "En silencio · toca Hablar"
        }
        val n = Notification.Builder(this, JarvisApp.CANAL_ESCUCHA)
            .setSmallIcon(R.drawable.ic_notif).setContentTitle(getString(R.string.app_name)).setContentText(texto)
            .setContentIntent(abrir).setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Hablar", hablar).build())
            .addAction(Notification.Action.Builder(null, if (Ajustes.siempre) "Silenciar" else "Escuchar", silenciar).build())
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 30) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            else startForeground(1, n)
        } catch (e: Exception) { Log.e("Escucha", "No pude pasar a primer plano", e) }
    }

    private fun cargarModelo() {
        if (!Rutas.oidosListos()) { Bus.estado("reposo", "sin_oidos"); return }
        hilo.execute {
            try {
                val m = Model(Rutas.oidos.absolutePath)
                principal.post { modelo = m; aplicarModo(); Bus.emitir("oidos", JSONObject().put("listo", true)) }
            } catch (e: Exception) {
                Log.e("Escucha", "Modelo dañado", e)
                Bus.emitir("aviso", JSONObject().put("texto", "Los oídos están dañados. Bórralos y descárgalos de nuevo en el Panel."))
            }
        }
    }

    private fun micPermitido() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** Enciende o apaga el micrófono según el modo y los ajustes. */
    private fun aplicarModo() {
        val m = modelo ?: return
        if (enGoogle) return
        val quiero = (Ajustes.siempre || modo == Modo.COMANDO) && micPermitido()
        if (!quiero) { oido?.stop(); oido?.shutdown(); oido = null; if (!JarvisApp.asistente.ocupado) Bus.estado(if (Ajustes.siempre) "reposo" else "silencio"); return }
        if (oido == null) {
            try {
                oido = SpeechService(Recognizer(m, 16000f), 16000f).also { it.startListening(this) }
            } catch (e: Exception) {
                Log.e("Escucha", "No pude abrir el micrófono", e)
                Bus.emitir("aviso", JSONObject().put("texto", "No pude usar el micrófono. Revisa el permiso."))
                return
            }
        }
        if (!JarvisApp.asistente.ocupado) Bus.estado(if (modo == Modo.COMANDO) "escuchando" else "reposo")
    }

    /** Mientras habla, el micrófono se apaga del todo (así no se escucha a sí mismo); vuelve un momento después. */
    private fun pausar(hablando: Boolean) {
        if (hablando) { cancelarBufer(); terminarComando(); oido?.stop(); oido?.shutdown(); oido = null }
        else principal.postDelayed({ if (!JarvisApp.asistente.ocupado) aplicarModo() }, 600)
    }

    private fun usarGoogle() = Ajustes.reconocimiento != "offline" && !googleFalla && SpeechRecognizer.isRecognitionAvailable(this)

    /** Escucha una orden completa. Suena un bip para que sepas que ya puedes hablar. */
    fun escucharComando() {
        if (modelo == null && !usarGoogle()) { Bus.emitir("aviso", JSONObject().put("texto", "Primero descarga los oídos en el Panel.")); return }
        JarvisApp.asistente.detener()
        cancelarBufer()
        reintentosGoogle = 0
        Bus.estado("escuchando")
        if (usarGoogle()) { bipAlEstarListo = true; principal.postDelayed({ escucharConGoogle() }, 60); return }
        bip()
        modo = Modo.COMANDO
        inicioComando = System.currentTimeMillis()
        aplicarModo()
        oido?.setPause(false)
        reprogramarFin(9000)
    }

    private fun reprogramarFin(ms: Long) {
        finComando?.let { principal.removeCallbacks(it) }
        finComando = Runnable {
            if (modo == Modo.COMANDO) { if (bufer.isNotBlank()) entregarBufer() else { modo = Modo.ESPERA; aplicarModo(); Bus.estado(if (Ajustes.siempre) "reposo" else "silencio") } }
        }.also { principal.postDelayed(it, ms) }
    }

    // ── Reconocimiento de Google: mucho más preciso, varios idiomas, espera a que termines ──
    private fun escucharConGoogle() {
        oido?.stop(); oido?.shutdown(); oido = null       // libera el micrófono para Google
        enGoogle = true
        // En teléfonos modernos (Android 12+, S22 en adelante) Google reconoce la voz dentro del teléfono: más rápido y sin internet
        val enDispositivo = Build.VERSION.SDK_INT >= 31 && enDispositivoFallaEn != Ajustes.idioma && SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
        if (google != null && googleEnDispositivo != enDispositivo) { try { google?.destroy() } catch (_: Exception) {}; google = null }
        val r = google ?: (if (enDispositivo && Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
                           else SpeechRecognizer.createSpeechRecognizer(this)).also { google = it; googleEnDispositivo = enDispositivo }
        r.setRecognitionListener(object : android.speech.RecognitionListener {
            override fun onReadyForSpeech(p: Bundle?) {
                Tiempo.marca("Google listo para escuchar (${if (googleEnDispositivo) "en el teléfono" else "por internet"})")
                if (bipAlEstarListo) { bipAlEstarListo = false; bip() }
                Bus.estado("escuchando")
            }
            override fun onBeginningOfSpeech() { Tiempo.marca("empezaste a hablar") }
            override fun onRmsChanged(v: Float) {
                val ahora = System.currentTimeMillis()
                if (ahora - ultimoNivel > 70) { ultimoNivel = ahora; Bus.emitir("nivel", JSONObject().put("v", ((v + 2f) / 12f).coerceIn(0f, 1f).toDouble())) }
            }
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() { Tiempo.marca("terminaste de hablar"); Bus.estado("pensando", "Entendiendo…") }
            override fun onPartialResults(b: Bundle?) {
                b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }
                    ?.let { Bus.emitir("parcial", JSONObject().put("texto", it)) }
            }
            override fun onResults(b: Bundle?) {
                val t = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
                Tiempo.marca("Google entendió: «$t»")
                terminarGoogle()
                if (t.isNotBlank() && esSoloNombre(t)) {
                    val antes = Ajustes.personalidad
                    cambiarIASiOtroNombre(t)
                    if (antes == Ajustes.personalidad) {      // ya te estaba escuchando: bip y sigue escuchando, sin "a sus órdenes"
                        Tiempo.marca("solo dijiste el nombre → sigo escuchando")
                        reintentosGoogle = 0; bipAlEstarListo = true
                        principal.postDelayed({ escucharConGoogle() }, 60)
                        return
                    }
                    conversando = true; JarvisApp.asistente.atender(t, porVoz = true)
                } else if (t.isNotBlank()) { conversando = true; JarvisApp.asistente.atender(quitarNombre(t), porVoz = true) }
                else Bus.estado(if (Ajustes.siempre) "reposo" else "silencio")
            }
            override fun onError(e: Int) {
                Log.w("Escucha", "Google error $e"); Tiempo.marca("Google error $e")
                terminarGoogle()
                // El de dentro del teléfono no tiene este idioma (o falló): usa el de Google por internet
                if (googleEnDispositivo && e != SpeechRecognizer.ERROR_NO_MATCH && e != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    enDispositivoFallaEn = Ajustes.idioma
                    if (e == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) pedirIdiomaEnTelefono()
                    principal.postDelayed({ escucharConGoogle() }, 120)
                    return
                }
                // Cortó casi de inmediato (pasa a veces al arrancar): una segunda oportunidad sin que tengas que repetir el nombre
                if ((e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) &&
                    System.currentTimeMillis() - inicioGoogle < 2500 && reintentosGoogle == 0) {
                    reintentosGoogle++
                    principal.postDelayed({ escucharConGoogle() }, 150)
                    return
                }
                when (e) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        Bus.estado(if (Ajustes.siempre) "reposo" else "silencio", "No te escuché")
                    else -> {   // Google no disponible: sigue con el reconocimiento offline
                        pausarGoogle(e)
                        if (modelo != null) { modo = Modo.COMANDO; inicioComando = System.currentTimeMillis(); aplicarModo(); reprogramarFin(9000) }
                        Bus.emitir("aviso", JSONObject().put("texto", tr("El reconocimiento de Google no está disponible; uso el offline.", "Google recognition isn't available; using offline.")))
                    }
                }
            }
            override fun onEvent(t: Int, p: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Ajustes.idioma)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, Ajustes.idioma)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            // Espera más antes de dar por terminada la frase (para que no te corte)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1100L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
        }
        inicioGoogle = System.currentTimeMillis()
        try { r.startListening(i) } catch (e: Exception) { terminarGoogle(); pausarGoogle(-1); escucharComando() }
    }

    /** Después de responder, escucha una vez más por si quieres seguir (sin repetir el nombre). */
    private fun seguirCharla() {
        principal.postDelayed({
            if (JarvisApp.asistente.ocupado) return@postDelayed
            reintentosGoogle = 1          // en la charla seguida no reintenta: si no hablas, se duerme
            bipAlEstarListo = true
            escucharConGoogle()
        }, 450)
    }

    private fun terminarGoogle() {
        enGoogle = false
        modo = Modo.ESPERA
        principal.postDelayed({ aplicarModo() }, 250)     // regresa el micrófono a los oídos offline
    }

    /** Si dijiste "Jarvis, prende la luz", quita el nombre. */
    private fun quitarNombre(t: String): String {
        val n = Intenciones.normalizar(t)
        val m = palabra().find(n) ?: return t
        return if (m.range.first <= 1) n.substring(m.range.last + 1).trim().ifBlank { t } else t
    }

    private fun cancelarBufer() { bufer.clear(); procesarBufer?.let { principal.removeCallbacks(it) }; procesarBufer = null }

    /** Espera un momento de silencio antes de procesar, por si sigues hablando. */
    private fun esperarMas(ms: Long = 1300) {
        procesarBufer?.let { principal.removeCallbacks(it) }
        procesarBufer = Runnable { entregarBufer() }.also { principal.postDelayed(it, ms) }
    }

    private fun entregarBufer() {
        val t = bufer.toString().trim()
        cancelarBufer()
        terminarComando()
        if (t.isNotBlank()) { conversando = true; JarvisApp.asistente.atender(t, porVoz = true) }
    }

    // ── Resultados del reconocimiento (llegan en el hilo principal) ──
    override fun onPartialResult(json: String?) {
        val t = texto(json, "partial")
        if (t.isBlank()) return
        if (procesarBufer != null) esperarMas()       // sigues hablando: espera
        if (modo == Modo.ESPERA && !JarvisApp.asistente.ocupado && !enGoogle) {
            val n = Intenciones.normalizar(t)
            val m = palabra().find(n)
            if (m != null && JarvisApp.asistente.esEco(t).not()) {
                val resto = n.substring(m.range.last + 1).trim()
                if (resto.isBlank() && despertarPendiente != null) return     // el mismo "jarvis" repetido: ya viene el bip
                despertarPendiente?.let { principal.removeCallbacks(it) }
                if (resto.isBlank()) {
                    // Dijiste el nombre: si en un momento no sigues hablando, bip y te escucho
                    Tiempo.inicio("nombre oído (parcial): ${m.value.trim()}")
                    despertarPendiente = Runnable { despertarPendiente = null; despertar(m.value) }.also { principal.postDelayed(it, 220) }
                } else if (resto.split(" ").size >= 2) {
                    despertarPendiente = null
                    cambiarIASiOtroNombre(m.value)
                    modo = Modo.COMANDO; inicioComando = System.currentTimeMillis(); despertadoEn = System.currentTimeMillis()
                    bufer.clear(); esperarMas(1100); reprogramarFin(15000)
                }
            }
        }
        if (modo == Modo.COMANDO || System.currentTimeMillis() < ventanaHasta || palabra().containsMatchIn(Intenciones.normalizar(t))) {
            Bus.emitir("parcial", JSONObject().put("texto", t))
        }
    }

    override fun onResult(json: String?) {
        val t0 = texto(json, "text").trim()
        if (t0.isBlank() || JarvisApp.asistente.ocupado || enGoogle) return
        if (JarvisApp.asistente.esEco(t0)) return
        despertarPendiente?.let { principal.removeCallbacks(it); despertarPendiente = null }
        val n0 = Intenciones.normalizar(t0)
        // Si ya despertó con el parcial, no repitas el nombre en la orden
        val t = if (System.currentTimeMillis() - despertadoEn < 6000) palabra().find(n0)?.let { m -> if (m.range.first <= 1) n0.substring(m.range.last + 1).trim() else t0 } ?: t0 else t0
        if (t.isBlank()) { if (modo != Modo.COMANDO) despertar(""); return }
        val n = Intenciones.normalizar(t)
        if (modo == Modo.COMANDO) {
            if (bufer.isNotEmpty()) bufer.append(' ')
            bufer.append(t)
            esperarMas()
            if (System.currentTimeMillis() - inicioComando > 15000) entregarBufer()
            return
        }
        val m = palabra().find(n)
        if (m != null) {
            cambiarIASiOtroNombre(m.value)
            val resto = n.substring(m.range.last + 1).trim()
            if (resto.split(" ").size >= 2 || (resto.isNotBlank() && !usarGoogle())) {
                // Lo dijiste de corrido ("Jarvis, prende la linterna"): junta lo que sigas diciendo
                modo = Modo.COMANDO; inicioComando = System.currentTimeMillis()
                bufer.clear(); bufer.append(resto); esperarMas(1100); reprogramarFin(15000)
            } else {
                escucharComando()     // solo dijiste el nombre: bip y te escucho
            }
        } else if (System.currentTimeMillis() < ventanaHasta && n.split(" ").size >= 2) {
            ventanaHasta = 0; JarvisApp.asistente.atender(t, porVoz = true)     // seguir la charla sin repetir el nombre
        }
    }

    /** El teléfono no tiene el idioma para reconocer sin internet: le pide a Android que lo descargue (una vez). */
    private fun pedirIdiomaEnTelefono() {
        if (Build.VERSION.SDK_INT < 33) return
        val pref = getSharedPreferences("jarvis", MODE_PRIVATE); val clave = "idiomaPedido_" + Ajustes.idioma
        if (pref.getBoolean(clave, false)) return
        pref.edit().putBoolean(clave, true).apply()
        try {
            val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            r.triggerModelDownload(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE, Ajustes.idioma))
            principal.postDelayed({ try { r.destroy() } catch (_: Exception) {} }, 5000)
            Tiempo.marca("pedí a Android el paquete de voz ${Ajustes.idioma} para el teléfono")
        } catch (e: Exception) { Log.w("Escucha", "No pude pedir el paquete de idioma", e) }
    }

    private var bipAlEstarListo = false

    /** "Jarvis", "oye Friday"… sin nada más. */
    private fun esSoloNombre(t: String): Boolean {
        val n = Intenciones.normalizar(t).replace(Regex("^(oye|hey|ey|ok|okay|hola) "), "")
        val m = palabra().find(n) ?: return Personalidades.porNombreHablado(n) != null
        return n.substring(m.range.last + 1).isBlank() && n.substring(0, m.range.first).isBlank()
    }

    private var despertarPendiente: Runnable? = null
    private var despertadoEn = 0L

    private fun despertar(nombre: String) {
        if (JarvisApp.asistente.ocupado || enGoogle || modo == Modo.COMANDO) return
        if (nombre.isNotBlank()) cambiarIASiOtroNombre(nombre)
        despertadoEn = System.currentTimeMillis()
        escucharComando()
    }

    /** "Friday" cuando está Jarvis: se cambia a Friday y te escucha. */
    private fun cambiarIASiOtroNombre(dicho: String) {
        if (Ajustes.palabraPropia.isNotBlank()) return
        val limpio = Intenciones.normalizar(dicho).replace(Regex("^(oye|hey|ey|ok|okay) "), "")
        val ia = Personalidades.porNombreHablado(limpio) ?: return
        if (ia.id == Ajustes.personalidad) return
        Ajustes.personalidad = ia.id
        JarvisApp.asistente.cerebro.local.olvidar()
        Bus.emitir("ajustes", Ajustes.json())
        enPrimerPlano()
    }

    private fun terminarComando() { modo = Modo.ESPERA; finComando?.let { principal.removeCallbacks(it) } }

    override fun onFinalResult(json: String?) = onResult(json)
    override fun onError(e: Exception?) { Log.e("Escucha", "Error del micrófono", e); oido = null; principal.postDelayed({ aplicarModo() }, 2000) }
    override fun onTimeout() { aplicarModo() }

    private fun texto(json: String?, campo: String) = try { JSONObject(json ?: "{}").optString(campo) } catch (_: Exception) { "" }

    /** Cualquier nombre de IA la despierta (si dices otro nombre, se cambia a esa IA). */
    private fun palabra(): Regex {
        val propia = Intenciones.normalizar(Ajustes.palabraPropia)
        val variantes = if (propia.isNotBlank()) listOf(propia)
            else Personalidades.visibles().filter { !it.oculta || it.id == Ajustes.personalidad }   // "pana" o "parce" se dicen mucho en la charla normal
                .flatMap { p -> p.variantes + p.id }.map { Intenciones.normalizar(it) }.filter { it.length >= 4 }
        val alt = variantes.distinct().sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
        return Regex("(^|\\s)(oye |hey |ey |ok |okay )?($alt)\\b")
    }

    // ── Burbuja flotante ──
    @SuppressLint("ClickableViewAccessibility")
    private fun actualizarBurbuja() {
        val quiere = Ajustes.burbuja && Settings.canDrawOverlays(this)
        val wm = getSystemService(WindowManager::class.java)
        if (!quiere) { burbuja?.let { try { wm.removeView(it) } catch (_: Exception) {} }; burbuja = null; return }
        if (burbuja != null) return
        val tam = (64 * resources.displayMetrics.density).toInt()
        val lp = WindowManager.LayoutParams(tam, tam, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START; x = resources.displayMetrics.widthPixels - tam - 20; y = resources.displayMetrics.heightPixels / 3
        }
        val v = ImageView(this).apply { setImageResource(R.drawable.burbuja); alpha = 0.92f }
        var x0 = 0; var y0 = 0; var tx = 0f; var ty = 0f; var movio = false; var t0 = 0L
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { x0 = lp.x; y0 = lp.y; tx = e.rawX; ty = e.rawY; movio = false; t0 = System.currentTimeMillis() }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - tx).toInt(); val dy = (e.rawY - ty).toInt()
                    if (abs(dx) > 12 || abs(dy) > 12) movio = true
                    lp.x = x0 + dx; lp.y = y0 + dy; wm.updateViewLayout(v, lp)
                }
                MotionEvent.ACTION_UP -> if (!movio) {
                    if (System.currentTimeMillis() - t0 > 600) startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    else { v.animate().scaleX(1.2f).scaleY(1.2f).setDuration(120).withEndAction { v.animate().scaleX(1f).scaleY(1f).duration = 120 }; escucharComando() }
                }
            }
            true
        }
        try { wm.addView(v, lp); burbuja = v } catch (e: Exception) { Log.e("Escucha", "No pude mostrar la burbuja", e) }
    }

    override fun onDestroy() {
        try { unregisterReceiver(receptor) } catch (_: Exception) {}
        oido?.stop(); oido?.shutdown(); oido = null
        try { google?.destroy() } catch (_: Exception) {}; google = null
        burbuja?.let { try { getSystemService(WindowManager::class.java).removeView(it) } catch (_: Exception) {} }
        JarvisApp.asistente.alHablar = null; JarvisApp.asistente.alTerminar = null
        instancia = null
        super.onDestroy()
    }

    companion object {
        const val ACCION_UNA_VEZ = "una_vez"
        const val ACCION_SILENCIAR = "silenciar"
        const val ACCION_REFRESCAR = "refrescar"
        const val ACCION_APAGAR = "apagar"
        @Volatile var instancia: ServicioEscucha? = null

        fun enviar(c: Context, accion: String? = null) {
            if (!Ajustes.terminosOk() && accion != ACCION_APAGAR) return   // no escucha hasta que se acepten los Términos
            val i = Intent(c, ServicioEscucha::class.java).setAction(accion)
            try { c.startForegroundService(i) } catch (e: Exception) { Log.e("Escucha", "No pude arrancar el servicio", e) }
        }
    }
}

/** Lee las notificaciones de otras apps (WhatsApp, Gmail…), anuncia llamadas y prepara respuestas. */
class LectorNotificaciones : NotificationListenerService() {
    data class Notif(val app: String, val titulo: String, val texto: String, val hora: Long, val pkg: String = "", val key: String = "", val mensaje: Boolean = false)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        val ex = n.extras
        // Llamada entrante: "Te está llamando…"
        if (n.category == Notification.CATEGORY_CALL && n.fullScreenIntent != null) { anunciarLlamada(sbn); return }
        if (sbn.isOngoing || (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        var titulo = (ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) ?: ex.getCharSequence(Notification.EXTRA_TITLE))?.toString().orEmpty()
        var texto = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        // Estilo de mensajería: toma el último mensaje y quién lo mandó
        try {
            @Suppress("DEPRECATION") val ms = ex.getParcelableArray(Notification.EXTRA_MESSAGES)
            (ms?.lastOrNull() as? android.os.Bundle)?.let { b ->
                b.getCharSequence("text")?.toString()?.takeIf { it.isNotBlank() }?.let { texto = it }
                val quien = b.getCharSequence("sender")?.toString()
                if (!quien.isNullOrBlank() && ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) != null && quien != titulo) titulo = "$titulo · $quien"
            }
        } catch (_: Exception) {}
        if (titulo.isBlank() && texto.isBlank()) return
        val app = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString() } catch (_: Exception) { sbn.packageName }
        val responder = n.actions?.firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }
        val esMensaje = n.category == Notification.CATEGORY_MESSAGE || responder != null || sbn.packageName in MENSAJERIA
        val nueva = Notif(app, titulo, texto, sbn.postTime, sbn.packageName, sbn.key, esMensaje)
        synchronized(lista) {
            lista.removeAll { it.app == app && it.titulo == titulo && it.texto == texto }
            lista.addFirst(nueva)
            while (lista.size > 40) lista.removeLast()
            if (responder != null) acciones[sbn.key] = responder
            // Solo guardo las acciones de responder de las notificaciones que sigo recordando
            val vivas = lista.map { it.key }.toSet(); acciones.keys.retainAll(vivas)
        }
        if (esMensaje && Ajustes.leerMensajes && texto.isNotBlank()) {
            val firma = "$titulo|$texto"
            if (firma != ultimaLeida && System.currentTimeMillis() - sbn.postTime < 60_000) {
                ultimaLeida = firma; leido = nueva
                try { JarvisApp.asistente.decirSuelto(tr("Mensaje de $titulo: $texto", "Message from $titulo: $texto")) } catch (_: Throwable) {}
            }
        }
    }

    private fun anunciarLlamada(sbn: StatusBarNotification) {
        if (!Ajustes.anunciarLlamadas || sbn.key == llamadaAnunciada) return
        llamadaAnunciada = sbn.key
        val ex = sbn.notification.extras
        val t = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val x = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val quien = if (Regex("(?i)llamada|incoming|call|entrante").containsMatchIn(t) && x.isNotBlank()) x else t
        if (quien.isBlank()) return
        try { JarvisApp.asistente.decirSuelto(tr("Te está llamando $quien. Di «${Ajustes.palabra}, contesta» o «cuelga».", "$quien is calling. Say «${Ajustes.palabra}, answer» or «hang up».")) } catch (_: Throwable) {}
    }

    override fun onListenerConnected() {
        try { activeNotifications?.sortedBy { it.postTime }?.forEach { if (it.notification?.category != Notification.CATEGORY_CALL) onNotificationPosted(it) } } catch (_: Exception) {}
    }

    companion object {
        private val lista = ArrayDeque<Notif>()
        private val acciones = HashMap<String, Notification.Action>()
        private val pendientes = HashMap<Int, Pair<Notification.Action, String>>()
        private var sigId = 1
        private var ultimaLeida = ""
        private var llamadaAnunciada = ""
        @Volatile var leido: Notif? = null           // el último mensaje que te leí (para "respóndele que…")
        val MENSAJERIA = setOf("com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "com.google.android.apps.messaging", "com.samsung.android.messaging",
            "com.facebook.orca", "com.instagram.android", "com.discord", "org.thoughtcrime.securesms", "com.snapchat.android")

        fun recientes(): List<Notif> = synchronized(lista) { lista.toList() }
        fun tienePermiso(c: Context): Boolean =
            Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners")?.contains(c.packageName) == true

        /** El mensaje más reciente de alguien (por cómo aparece en la notificación). */
        fun ultimoDe(nombre: String): Notif? {
            val n = Intenciones.normalizar(nombre); if (n.length < 2) return null
            val primera = n.split(" ").first()
            return recientes().filter { it.mensaje }.firstOrNull { m -> val t = Intenciones.normalizar(m.titulo)
                t == n || t.startsWith("$n ") || t.contains(n) || (primera.length >= 3 && t.split(" ").contains(primera)) }
        }
        fun puedeResponder(m: Notif) = synchronized(lista) { acciones.containsKey(m.key) }
        fun prepararRespuesta(m: Notif, texto: String): Int = synchronized(lista) {
            val id = sigId++; pendientes[id] = acciones.getValue(m.key) to texto; id
        }
        /** Solo se llama cuando TÚ tocas «Enviar» en la pantalla. */
        fun enviarRespuesta(c: Context, id: Int): Boolean {
            val (a, texto) = synchronized(lista) { pendientes.remove(id) } ?: return false
            return try {
                val i = Intent(); val b = Bundle()
                a.remoteInputs.forEach { b.putCharSequence(it.resultKey, texto) }
                android.app.RemoteInput.addResultsToIntent(a.remoteInputs, i, b)
                a.actionIntent.send(c, 0, i); true
            } catch (e: Exception) { Log.w("Lector", "No pude responder", e); false }
        }
        fun descartarRespuesta(id: Int) { synchronized(lista) { pendientes.remove(id) } }
    }
}

/** Al prender el teléfono avisa para reactivar a Jarvis (Android exige un toque para usar el micrófono). */
class Arranque : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action !in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, "android.intent.action.QUICKBOOT_POWERON")) return
        val abrir = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(c, JarvisApp.CANAL_AVISOS).setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("Jarvis está listo").setContentText("Toca para activar la escucha").setContentIntent(abrir).setAutoCancel(true).build()
        c.getSystemService(android.app.NotificationManager::class.java).notify(7, n)
    }
}
