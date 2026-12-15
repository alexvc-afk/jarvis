package com.jarvis.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebViewAssetLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class MainActivity : android.app.Activity() {
    private lateinit var web: WebView
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val cargador = WebViewAssetLoader.Builder().addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this)).build()
        web = WebView(this).apply {
            setBackgroundColor(0xFF020607.toInt())
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest) = cargador.shouldInterceptRequest(r.url)
                override fun onPageFinished(v: WebView, url: String) { aplicarMargenes() }
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    if (r.url.host == "appassets.androidplatform.net") return false
                    try { startActivity(Intent(Intent.ACTION_VIEW, r.url)) } catch (_: Exception) {}
                    return true
                }
            }
            addJavascriptInterface(Puente(), "JarvisNativo")
        }
        setContentView(web)
        // Pantalla de borde a borde: la página dibuja debajo de las barras del sistema y deja el espacio justo
        // (barra de notificaciones, recorte de la cámara, barra de navegación y teclado) con estos márgenes.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION") run { window.statusBarColor = android.graphics.Color.TRANSPARENT; window.navigationBarColor = android.graphics.Color.TRANSPARENT }
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        ViewCompat.setOnApplyWindowInsetsListener(web) { _, ins ->
            val s = ins.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val teclado = ins.getInsets(WindowInsetsCompat.Type.ime()).bottom
            val d = resources.displayMetrics.density
            margenes = listOf(s.top, s.right, maxOf(s.bottom, teclado), s.left, if (teclado > 0) 1 else 0)
                .mapIndexed { i, v -> if (i < 4) "%.1f".format(java.util.Locale.US, v / d) else "$v" }.joinToString(",")
            aplicarMargenes()
            WindowInsetsCompat.CONSUMED
        }
        aplicarTema(!Ajustes.siempreOscuro && (Ajustes.tema == "claro" || (Ajustes.tema == "auto" && !sistemaOscuro())))
        web.loadUrl("https://appassets.androidplatform.net/assets/web/index.html")
        Bus.oyente = miOyente
        web.postDelayed({ manejarIntent(intent) }, 900)
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); setIntent(i); manejarIntent(i) }

    /** Lo que llega de fuera: un texto compartido, el widget/botón de hablar o "lee este texto". */
    private fun manejarIntent(i: Intent?) {
        if (!Ajustes.terminosOk()) return      // hasta aceptar los Términos, nada (ni el widget ni compartir) usa a Jarvis
        when (i?.action) {
            Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let { t ->
                i.action = null; web.evaluateJavascript("window.irA && irA('pChat')", null); JarvisApp.asistente.leerCompartido(t) }
            ACCION_HABLAR, Intent.ACTION_ASSIST -> { i.action = null; web.postDelayed({
                if (!micOk()) { pedirMicrofono(); return@postDelayed }
                ServicioEscucha.instancia?.escucharComando() ?: ServicioEscucha.enviar(this, ServicioEscucha.ACCION_UNA_VEZ) }, 250) }
            ACCION_LEER -> { traducirFoto = i.getStringExtra("traducir").orEmpty(); i.action = null; tomarFotoParaLeer() }
        }
    }

    private var traducirFoto = ""
    private fun fotoArchivo() = File(File(cacheDir, "fotos").apply { mkdirs() }, "leer.jpg")
    private fun tomarFotoParaLeer() {
        val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.archivos", fotoArchivo())
        val i = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).putExtra(android.provider.MediaStore.EXTRA_OUTPUT, uri)
            .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try { startActivityForResult(i, 43) } catch (_: Exception) { JarvisApp.asistente.anunciar(tr("No encontré la cámara.", "I couldn't find the camera.")) }
    }
    private fun leerFoto() {
        val a = JarvisApp.asistente
        Bus.estado("pensando", tr("Leyendo el texto…", "Reading the text…"))
        alcance.launch(Dispatchers.IO) {
            val texto = LectorTexto.leer(this@MainActivity, Uri.fromFile(fotoArchivo()))
            if (texto.isNullOrBlank()) { a.anunciar(tr("No alcancé a ver texto en la foto. Intenta más cerca y con buena luz.", "I couldn't see any text. Try closer and with good light.")); return@launch }
            Asistente.textoCompartido = texto
            if (traducirFoto.isNotBlank()) {
                val de = if (traducirFoto == "es") "en" else Ajustes.idioma.take(2).let { if (it == traducirFoto) "es" else it }
                val t = Traductor.traducir(texto, de, traducirFoto)
                if (t != null) { a.anunciar(t, Traductor.etiquetaVoz(traducirFoto), tr("📷 Dice:\n$texto\n\n🌐 Traducción:\n$t", "📷 It says:\n$texto\n\n🌐 Translation:\n$t")); return@launch }
            }
            a.anunciar(texto.take(3500), null, tr("📷 Dice:\n", "📷 It says:\n") + texto)
        }
    }

    /** Cada pantalla tiene su propio oyente: si Android crea y destruye otra copia, esta no se queda sorda. */
    private val miOyente: (String) -> Unit = { json -> if (::web.isInitialized) web.evaluateJavascript("window.alEvento && window.alEvento($json)", null) }

    private var margenes = "0,0,0,0,0"
    private fun aplicarMargenes() { if (::web.isInitialized) web.evaluateJavascript("window.ponerMargenes && window.ponerMargenes($margenes)", null) }

    fun sistemaOscuro() = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES

    /** Íconos de la barra de notificaciones oscuros en modo claro y blancos en modo oscuro. */
    fun aplicarTema(claro: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = claro; isAppearanceLightNavigationBars = claro
        }
        if (::web.isInitialized) web.setBackgroundColor(if (claro) 0xFFEEF3F5.toInt() else 0xFF020607.toInt())
    }

    override fun onConfigurationChanged(c: android.content.res.Configuration) {
        super.onConfigurationChanged(c)
        val oscuro = sistemaOscuro()
        if (Ajustes.tema == "auto" && !Ajustes.siempreOscuro) aplicarTema(!oscuro)
        web.evaluateJavascript("window.alCambiarSistema && window.alCambiarSistema($oscuro)", null)
    }

    override fun onResume() {
        super.onResume()
        Bus.oyente = miOyente
        arrancarServicio()
        web.evaluateJavascript("window.alVolver && window.alVolver()", null)
    }

    private fun micOk() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun arrancarServicio() {
        if (Ajustes.terminosOk() && micOk() && Rutas.oidosListos()) ServicioEscucha.enviar(this, ServicioEscucha.ACCION_REFRESCAR)
    }

    @Deprecated("Activity clásica")
    override fun onRequestPermissionsResult(rc: Int, p: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(rc, p, r)
        arrancarServicio()
        Bus.emitir("permisos", permisos())
    }

    @Deprecated("Activity clásica")
    override fun onActivityResult(rc: Int, res: Int, data: Intent?) {
        super.onActivityResult(rc, res, data)
        if (rc == 42 && res == RESULT_OK) data?.data?.let { importarCerebro(it) }
        if (rc == 43) { if (res == RESULT_OK) leerFoto() else Bus.estado("reposo") }
    }

    private fun importarCerebro(uri: Uri) {
        Bus.emitir("descarga", JSONObject().put("modulo", "importar").put("progreso", -1))
        alcance.launch(Dispatchers.IO) {
            val ok = try {
                val nombre = "importado--" + (uri.lastPathSegment?.substringAfterLast('/')?.replace(Regex("[^A-Za-z0-9._-]"), "_") ?: "modelo.litertlm")
                val f = File(Rutas.cerebros, if (nombre.endsWith(".litertlm")) nombre else "$nombre.litertlm")
                contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } }
                Ajustes.cerebroArchivo = f.absolutePath; JarvisApp.asistente.cerebro.local.liberar(); true
            } catch (e: Exception) { false }
            Bus.emitir("descarga", JSONObject().put("modulo", "importar").put("fin", true).put("listo", ok)
                .put("mensaje", if (ok) "Cerebro importado." else "No pude importar ese archivo."))
        }
    }

    fun permisos(): JSONObject = JSONObject().apply {
        put("microfono", micOk())
        put("notificaciones_app", Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
        put("leer_notificaciones", LectorNotificaciones.tienePermiso(this@MainActivity))
        put("burbuja", Settings.canDrawOverlays(this@MainActivity))
        put("brillo", Settings.System.canWrite(this@MainActivity))
        put("contactos", checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED)
        put("bateria", getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName))
        put("calendario", checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED)
        put("llamadas", checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED)
        put("ubicacion", Ubicacion.permitida(this@MainActivity))
        put("nomolestar", getSystemService(android.app.NotificationManager::class.java).isNotificationPolicyAccessGranted)
        put("bluetooth", Build.VERSION.SDK_INT < 31 || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED)
        put("alarmas", Build.VERSION.SDK_INT < 31 || getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms())
    }

    override fun onDestroy() { if (Bus.oyente === miOyente) Bus.oyente = null; alcance.cancel(); super.onDestroy() }

    @Deprecated("Activity clásica")
    override fun onBackPressed() { web.evaluateJavascript("window.alAtras && window.alAtras()") { r -> if (r != "true") moveTaskToBack(true) } }

    /** Lo que la interfaz (JavaScript) puede pedirle al teléfono. */
    inner class Puente {
        private val a get() = JarvisApp.asistente

        @JavascriptInterface fun estado(): String = JSONObject().apply {
            val (bat, carga) = a.cerebro.acciones.bateriaJson()
            put("version", packageManager.getPackageInfo(packageName, 0).versionName)
            put("bateria", JSONObject().put("nivel", bat).put("cargando", carga))
            put("modulos", Descargas.estado())
            put("permisos", permisos())
            put("ajustes", Ajustes.json())
            put("estado", Bus.estadoActual)
            put("escuchando", ServicioEscucha.instancia != null)
            put("linterna", a.cerebro.acciones.linternaPrendida)
            put("cerebro", JSONObject().put("archivo", Rutas.cerebroActual()?.name ?: "").put("cargado", a.cerebro.local.cargado()).put("procesador", a.cerebro.local.procesador))
            put("vozSistema", a.voz.vozSistemaNombre)
            put("ram", (getSystemService(android.app.ActivityManager::class.java).let { am ->
                android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.totalMem / 1_073_741_824.0 }))
        }.toString()

        @JavascriptInterface fun aceptarTerminos() { Ajustes.aceptarTerminos(); runOnUiThread { arrancarServicio() } }
        @JavascriptInterface fun salir() { runOnUiThread { finishAndRemoveTask() } }
        @JavascriptInterface fun enviar(texto: String) { runOnUiThread { a.atender(texto) } }
        @JavascriptInterface fun escucharUnaVez() { runOnUiThread {
            if (!micOk()) { pedirMicrofono(); return@runOnUiThread }
            if (!Rutas.oidosListos()) { Bus.emitir("aviso", JSONObject().put("texto", "Primero descarga los oídos en el Panel.")); return@runOnUiThread }
            ServicioEscucha.instancia?.escucharComando() ?: ServicioEscucha.enviar(this@MainActivity, ServicioEscucha.ACCION_UNA_VEZ)
        } }
        @JavascriptInterface fun setSiempre(v: Boolean) { Ajustes.siempre = v; runOnUiThread { ServicioEscucha.enviar(this@MainActivity, ServicioEscucha.ACCION_REFRESCAR) } }
        @JavascriptInterface fun detener() { runOnUiThread { a.detener() } }
        @JavascriptInterface fun finalizar() { runOnUiThread { a.detener(); a.cerebro.local.olvidar() } }
        @JavascriptInterface fun decir(texto: String) { runOnUiThread { a.decirSuelto(texto) } }

        @JavascriptInterface fun accion(nombre: String, valor: String) {
            alcance.launch(Dispatchers.Default) {
                val ac = a.cerebro.acciones
                val r = when (nombre) {
                    "linterna" -> ac.linterna(valor == "true")
                    "volumen" -> ac.volumen(Intencion.Volumen(subir = valor == "+"))
                    "brillo" -> ac.brillo(Intencion.Brillo(subir = valor == "+"))
                    "vibrar" -> { ac.vibrar(); "Bzzz." }
                    "bateria" -> ac.bateria()
                    "hora" -> ac.hora()
                    else -> "Acción desconocida."
                }
                Bus.emitir("accion", JSONObject().put("nombre", nombre).put("texto", r).put("linterna", ac.linternaPrendida))
            }
        }

        @JavascriptInterface fun ajuste(clave: String, valor: String) {
            when (clave) {
                "personalidad" -> if (Personalidades.visibles().any { it.id == valor }) { Ajustes.personalidad = valor; a.cerebro.local.olvidar(); actualizarWidget() }
                "nombre" -> { Ajustes.nombre = valor; a.cerebro.local.olvidar() }
                "avatar" -> Ajustes.avatar = valor == "true"
                "sencillo" -> Ajustes.sencillo = valor == "true"
                "anunciarLlamadas" -> Ajustes.anunciarLlamadas = valor == "true"
                "leerMensajes" -> Ajustes.leerMensajes = valor == "true"
                "avisosBateria" -> Ajustes.avisosBateria = valor == "true"
                "sonidoIA" -> Ajustes.sonidoIA = valor == "true"
                "emergenciaNumero" -> Ajustes.emergenciaNumero = valor
                "contactoConfianza" -> Ajustes.contactoConfianza = valor
                "clima" -> Ajustes.clima = valor == "true"
                "ciudad" -> Ajustes.ciudad = valor
                "unidades" -> if (valor in listOf("auto", "c", "f")) Ajustes.unidades = valor
                "procesador" -> if (valor in listOf("auto", "gpu", "cpu")) { Ajustes.procesador = valor; Thread { a.cerebro.local.liberar() }.start() }
                "cerebroHilos" -> valor.toIntOrNull()?.takeIf { it in listOf(-1, 0, 2, 4, 6, 8) }?.let { Ajustes.cerebroHilos = it; Thread { a.cerebro.local.liberar() }.start() }
                "largoRespuesta" -> if (valor in listOf("corta", "normal", "larga")) { Ajustes.largoRespuesta = valor; a.cerebro.local.olvidar() }
                "memoriaCharla" -> if (valor in listOf("poca", "normal", "mucha")) { Ajustes.memoriaCharla = valor; a.cerebro.local.olvidar() }
                "soltarCerebro" -> if (valor in listOf("auto", "si", "no")) Ajustes.soltarCerebro = valor
                "recomendado" -> { Ajustes.aplicarRecomendado(); Thread { a.cerebro.local.liberar() }.start() }
                "tema" -> { Ajustes.tema = valor }
                "estilo" -> if (valor in listOf("hud", "clasico", "stark")) Ajustes.estilo = valor
                "appMusica" -> if (valor in listOf("auto", "spotify", "applemusic", "youtubemusic")) Ajustes.appMusica = valor
                "appMensajes" -> if (valor in listOf("auto", "whatsapp", "sms", "telegram")) Ajustes.appMensajes = valor
                "palabra" -> Ajustes.palabraPropia = valor
                "idioma" -> Ajustes.idioma = valor
                "reconocimiento" -> Ajustes.reconocimiento = valor
                "vozSistema" -> Ajustes.ponerVozSistema(Ajustes.personalidad, valor)
                "tipoVoz" -> Ajustes.tipoVoz = valor
                "velocidad" -> Ajustes.velocidad = valor.toFloatOrNull() ?: 1f
                "vozNeuronalId" -> Ajustes.vozNeuronalId = valor
                "burbuja" -> {
                    Ajustes.burbuja = valor == "true"
                    if (Ajustes.burbuja && !Settings.canDrawOverlays(this@MainActivity)) runOnUiThread { pedirPermiso("burbuja") }
                }
            }
            runOnUiThread { ServicioEscucha.enviar(this@MainActivity, ServicioEscucha.ACCION_REFRESCAR) }
        }

        @JavascriptInterface fun descargar(modulo: String) = Descargas.iniciar(modulo) { ok, _ ->
            if (ok && modulo == "oidos") runOnUiThread { arrancarServicio() }
            if (ok && modulo.startsWith("cerebro")) a.cerebro.local.precargar()
        }
        @JavascriptInterface fun cancelarDescarga(modulo: String) = Descargas.cancelar(modulo)
        // En otro hilo: soltar el cerebro espera a que termine de pensar, y aquí congelaría la pantalla
        @JavascriptInterface fun borrar(modulo: String) { Thread { Descargas.borrar(modulo); if (modulo == "voz") a.voz.recargarNeuronal(); Bus.emitir("modulos") }.start() }
        @JavascriptInterface fun usarCerebro(modulo: String) {
            Rutas.cerebros.listFiles()?.firstOrNull { it.name.startsWith("$modulo--") }?.let { Ajustes.cerebroArchivo = it.absolutePath; Thread { a.cerebro.local.liberar() }.start() }
        }
        @JavascriptInterface fun importarCerebro() { runOnUiThread {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 42)
        } }

        @JavascriptInterface fun probarVozNeuronal() { alcance.launch {
            val r = a.voz.medirNeuronal()
            Bus.emitir("medicion", JSONObject().put("factor", r?.toDouble() ?: -1.0).put("voces", JSONArray(a.voz.vocesNeuronales())))
        } }

        @JavascriptInterface fun comandos(): String = Ajustes.comandos
        @JavascriptInterface fun guardarComandos(json: String) { Ajustes.comandos = Comandos.escribir(Comandos.leer(json)) }
        /** Para el Panel: ¿a quién encontraría con ese nombre? (solo nombre y últimos 4 dígitos) */
        @JavascriptInterface fun probarContacto(nombre: String): String {
            if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return JSONObject().put("ok", false).put("motivo", "permiso").toString()
            val c = a.cerebro.acciones.resolverContacto(nombre) ?: return JSONObject().put("ok", false).put("motivo", "no").toString()
            return JSONObject().put("ok", true).put("nombre", c.first).put("final", c.second.filter { it.isDigit() }.takeLast(4)).toString()
        }

        @JavascriptInterface fun tema(claro: Boolean) { runOnUiThread { aplicarTema(claro) } }

        // ── Día a día ──
        @JavascriptInterface fun diario(): String = Memoria.json().toString()
        @JavascriptInterface fun guardarDiario(clave: String, json: String) { Memoria.guardarDesdePanel(clave, json) }
        @JavascriptInterface fun borrarAviso(id: Int) { Avisos.cancelar(this@MainActivity, id) }
        @JavascriptInterface fun enviarRespuesta(id: Int): Boolean = LectorNotificaciones.enviarRespuesta(this@MainActivity, id)
        @JavascriptInterface fun descartarRespuesta(id: Int) = LectorNotificaciones.descartarRespuesta(id)
        @JavascriptInterface fun dispositivosBT(): String = JSONArray().apply {
            if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return@apply
            try { getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter?.bondedDevices?.mapNotNull { it.name }?.sorted()?.forEach { put(it) } } catch (_: SecurityException) {}
        }.toString()
        @JavascriptInterface fun traductor(): String = JSONArray(Traductor.descargados().toList()).toString()
        @JavascriptInterface fun descargarTraductor(idioma: String) { alcance.launch(Dispatchers.IO) {
            Bus.emitir("traductor", JSONObject().put("idioma", idioma).put("bajando", true))
            val ok = Traductor.descargar(idioma) && (idioma == "es" || Traductor.descargar("es"))
            Bus.emitir("traductor", JSONObject().put("idioma", idioma).put("fin", true).put("ok", ok))
        } }
        @JavascriptInterface fun borrarTraductor(idioma: String) { alcance.launch(Dispatchers.IO) { Traductor.borrar(idioma); Bus.emitir("traductor", JSONObject().put("fin", true).put("ok", true)) } }
        @JavascriptInterface fun probarContactoConfianza(nombre: String): String = probarContacto(nombre)
        @JavascriptInterface fun sistemaOscuro(): Boolean = this@MainActivity.sistemaOscuro()

        @JavascriptInterface fun voces(): String = JSONArray().apply {
            a.voz.vocesDelIdioma().forEach { v -> put(JSONObject().put("nombre", v.name).put("pais", v.locale.country)
                .put("calidad", v.quality).put("enLinea", v.isNetworkConnectionRequired)) }
        }.toString()
        @JavascriptInterface fun saludar() { runOnUiThread { a.decirSuelto(Personalidades.actual().saludoT()) } }

        @JavascriptInterface fun notificaciones(): String = JSONArray().apply {
            LectorNotificaciones.recientes().take(10).forEach { n ->
                put(JSONObject().put("app", n.app).put("titulo", n.titulo).put("texto", n.texto).put("hora", n.hora))
            }
        }.toString()

        @JavascriptInterface fun pedirPermiso(nombre: String) { runOnUiThread {
            when (nombre) {
                "microfono" -> pedirMicrofono()
                "notificaciones_app" -> if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
                "contactos" -> requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 3)
                "leer_notificaciones" -> abrir(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                "burbuja" -> abrir(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                "brillo" -> abrir(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
                "bateria" -> abrir(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                "calendario" -> requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), 4)
                "llamadas" -> requestPermissions(arrayOf(Manifest.permission.ANSWER_PHONE_CALLS), 5)
                "ubicacion" -> requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION), 6)
                "nomolestar" -> abrir(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                "bluetooth" -> if (Build.VERSION.SDK_INT >= 31) requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 7)
                "alarmas" -> if (Build.VERSION.SDK_INT >= 31) abrir(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
            }
        } }
    }

    private fun pedirMicrofono() {
        val lista = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) lista += Manifest.permission.POST_NOTIFICATIONS
        requestPermissions(lista.toTypedArray(), 1)
    }

    private fun abrir(i: Intent) { try { startActivity(i) } catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) } }

    private fun actualizarWidget() {
        val m = android.appwidget.AppWidgetManager.getInstance(this)
        val ids = m.getAppWidgetIds(android.content.ComponentName(this, WidgetJarvis::class.java))
        if (ids.isNotEmpty()) sendBroadcast(Intent(this, WidgetJarvis::class.java).setAction(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
    }

    companion object {
        const val ACCION_HABLAR = "com.jarvis.app.HABLAR"
        const val ACCION_LEER = "com.jarvis.app.LEER"
    }
}
