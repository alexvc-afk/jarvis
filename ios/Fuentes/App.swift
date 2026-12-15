import UIKit
import WebKit
import UserNotifications
import AVFoundation
import Speech

// Jarvis para iPhone: la misma interfaz del teléfono Android (web/index.html) dentro de una vista web,
// con la voz, los oídos, el cerebro (Apple Intelligence o un modelo local) y lo demás hecho en Swift.

@main
final class Aplicacion: UIResponder, UIApplicationDelegate {
    func application(_ a: UIApplication, didFinishLaunchingWithOptions o: [UIApplication.LaunchOptionsKey: Any]?) -> Bool {
        anota("Jarvis para iPhone arrancando")
        SesionAudio.preparar()
        return true
    }
    func application(_ a: UIApplication, configurationForConnecting s: UISceneSession, options: UIScene.ConnectionOptions) -> UISceneConfiguration {
        let c = UISceneConfiguration(name: "Principal", sessionRole: s.role)
        c.delegateClass = Escena.self
        return c
    }
}

/// El audio del iPhone: hablar y escuchar a la vez, por el altavoz (no por el auricular de llamadas).
enum SesionAudio {
    static func preparar() {
        let s = AVAudioSession.sharedInstance()
        do {
            try s.setCategory(.playAndRecord, mode: .default, options: [.defaultToSpeaker, .allowBluetoothA2DP, .allowBluetoothHFP, .duckOthers])
            try s.setActive(true)
        } catch { anota("Sesión de audio: \(error)") }
    }
}

final class Escena: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?
    func scene(_ scene: UIScene, willConnectTo s: UISceneSession, options o: UIScene.ConnectionOptions) {
        guard let ws = scene as? UIWindowScene else { return }
        let w = UIWindow(windowScene: ws)
        w.rootViewController = Pantalla.compartida
        w.makeKeyAndVisible()
        window = w
    }
    func sceneDidBecomeActive(_ s: UIScene) { Pantalla.compartida.volvio() }
}

final class Pantalla: UIViewController, WKScriptMessageHandler, WKNavigationDelegate, WKUIDelegate, UNUserNotificationCenterDelegate {
    static let compartida = Pantalla()
    var web: WKWebView!
    let voz = Voz()
    let oido = Oido()
    let cerebro = CerebroApple()
    let local = CerebroLocal()
    let avisos = Avisos()
    let calendario = Calendario()
    var cargada = false
    var oscuroForzado: Bool? = nil

    override var preferredStatusBarStyle: UIStatusBarStyle { oscuroForzado == false ? .darkContent : .lightContent }
    override var prefersHomeIndicatorAutoHidden: Bool { false }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor(red: 0.02, green: 0.04, blue: 0.07, alpha: 1)
        let conf = WKWebViewConfiguration()
        let ucc = WKUserContentController()
        ucc.add(self, name: "mac")          // mismo canal que en la Mac: así ios.js comparte el puente
        var inicio = Almacen.leer()
        inicio["sistema"] = sistemaRapido()
        ucc.addUserScript(WKUserScript(source: "window.MAC_INICIO = \(aJSON(inicio));", injectionTime: .atDocumentStart, forMainFrameOnly: true))
        for nombre in ["nucleo", "ios"] {
            if let url = Bundle.main.url(forResource: nombre, withExtension: "js", subdirectory: "web"),
               let js = try? String(contentsOf: url, encoding: .utf8) {
                ucc.addUserScript(WKUserScript(source: js, injectionTime: .atDocumentStart, forMainFrameOnly: true))
            } else { anota("Falta web/\(nombre).js") }
        }
        conf.userContentController = ucc
        conf.allowsInlineMediaPlayback = true
        conf.mediaTypesRequiringUserActionForPlayback = []
        web = WKWebView(frame: view.bounds, configuration: conf)
        web.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        web.isOpaque = false
        web.backgroundColor = .clear
        web.scrollView.backgroundColor = .clear
        web.scrollView.bounces = false
        web.scrollView.contentInsetAdjustmentBehavior = .never   // la página pone sus márgenes con env(safe-area-inset-*)
        web.navigationDelegate = self
        web.uiDelegate = self
        web.isInspectable = true
        view.addSubview(web)

        UNUserNotificationCenter.current().delegate = self
        avisos.alLlegar = { [weak self] id in self?.evento("aviso", ["id": id]) }
        oido.alParcial = { [weak self] t in self?.evento("parcial", ["texto": t]) }
        oido.alNivel = { [weak self] v in self?.evento("nivel", ["v": Double(v)]) }
        oido.alDespertar = { [weak self] resto in self?.evento("despertar", ["resto": resto]) }
        oido.alPreparando = { [weak self] t in self?.evento("oidoPreparando", ["texto": t]) }
        voz.alEmpezar = { [weak self] in self?.oido.pausar(true) }
        voz.alTerminar = { [weak self] in self?.oido.pausar(false) }
        local.alProgreso = { [weak self] id, hecho, total in
            self?.evento("descarga", ["modulo": id, "hecho": hecho, "total": total])
        }
        NotificationCenter.default.addObserver(forName: UIApplication.didReceiveMemoryWarningNotification, object: nil, queue: .main) { [weak self] _ in
            self?.local.soltarSiNoSeUsa()
        }
        if let url = Bundle.main.url(forResource: "index", withExtension: "html", subdirectory: "web") {
            web.loadFileURL(url, allowingReadAccessTo: url.deletingLastPathComponent())
        } else { anota("Falta web/index.html") }
    }

    func volvio() { if cargada { evento("volver", [:]) } }

    // ══════ Puente con JavaScript ══════
    func evento(_ tipo: String, _ d: [String: Any]) {
        guard cargada else { return }
        web.evaluateJavaScript("window.alNativo && window.alNativo(\(aJSON(tipo)), \(aJSON(d)))", completionHandler: nil)
    }
    func responder(_ id: Int, _ r: [String: Any]) {
        web.evaluateJavaScript("window.alMac && window.alMac(\(id), \(aJSON(r)))", completionHandler: nil)
    }
    func userContentController(_ c: WKUserContentController, didReceive m: WKScriptMessage) {
        guard let d = m.body as? [String: Any], let metodo = d["m"] as? String else { return }
        let id = (d["id"] as? NSNumber)?.intValue ?? 0
        let a = d["a"] as? [String: Any] ?? [:]
        Task { @MainActor in
            let r = await self.ejecutar(metodo, a)
            if id != 0 { self.responder(id, r) }
        }
    }

    @MainActor func ejecutar(_ m: String, _ a: [String: Any]) async -> [String: Any] {
        switch m {
        case "guardar": Almacen.escribir(a.texto("estado")); return [:]
        case "apariencia":
            let t = a.texto("tema")
            oscuroForzado = t == "claro" ? false : true
            setNeedsStatusBarAppearanceUpdate()
            return [:]
        case "registro": anota("JS: " + a.texto("texto")); return [:]
        case "salir": oido.cancelar(); voz.callar(); return [:]
        case "legal":
            guard let url = Bundle.main.url(forResource: "legal", withExtension: "md", subdirectory: "web"),
                  let texto = try? String(contentsOf: url, encoding: .utf8) else { return ["error": "sin texto"] }
            return ["texto": texto]
        case "sistema": return await sistema()
        case "hablar":
            await voz.hablar(texto: a.texto("texto"), idioma: a.texto("idioma", "es-US"), femenina: a.si("femenina"), tono: a.numero("tono", 1), ritmo: a.numero("ritmo", 1), vozId: a.texto("voz"))
            return ["ok": true]
        case "callar": voz.callar(); return [:]
        case "escuchar": return await oido.escuchar(idioma: a.texto("idioma", "es-US"), espera: a.numero("espera", 8))
        case "dejarDeEscuchar": oido.cancelar(); return [:]
        case "terminarEscucha": oido.terminar(); return [:]
        case "diagnosticoOido": return oido.ultimoDiagnostico
        case "vigilia": oido.vigilia(activa: a.si("activa"), palabras: a.lista("palabras"), idioma: a.texto("idioma", "es-US")); return [:]
        case "cerebro":
            let pid = a.entero("id") ?? 0
            let alParcial: (String) -> Void = { [weak self] parcial in self?.evento("cerebro", ["id": pid, "texto": parcial]) }
            if a.texto("motor") == "local" {
                return await local.responder(texto: a.texto("texto"), sistema: a.texto("sistema"), clave: a.texto("clave"), reiniciar: a.si("nueva"),
                                             maxTokens: a.entero("tokens") ?? 320, preferido: a.texto("preferido"), alParcial: alParcial)
            }
            return await cerebro.responder(texto: a.texto("texto"), sistema: a.texto("sistema"), clave: a.texto("clave"), reiniciar: a.si("nueva"), alParcial: alParcial)
        case "cerebroOlvidar": cerebro.olvidar(); local.olvidar(); return [:]
        case "modelos": return local.estado()
        case "bajarModelo": local.bajar(a.texto("id")) { [weak self] id, ok, msj in self?.evento("descarga", ["modulo": id, "fin": true, "listo": ok, "mensaje": msj]) }; return [:]
        case "cancelarModelo": local.cancelar(a.texto("id")); return [:]
        case "borrarModelo": local.borrar(a.texto("id")); return [:]
        case "abrirApp": return await Sistema.abrirApp(a.texto("nombre"))
        case "abrirURL": return await Sistema.abrirURL(a.texto("url"))
        case "volumen": return Sistema.volumen(a, en: view)
        case "brillo": return Sistema.brillo(a, en: view)
        case "linterna": return Sistema.linterna(a.si("encender"))
        case "musica": return Sistema.musica(a.texto("control"))
        case "reproducir": return await Sistema.reproducir(a.texto("consulta"), genero: a.texto("genero"), app: a.texto("app"))
        case "contacto": return await Sistema.contacto(a.texto("nombre"))
        case "bateria": if let b = Sistema.bateria() { return ["nivel": b.0, "cargando": b.1] } else { return [:] }
        case "portapapeles": return ["texto": UIPasteboard.general.string ?? ""]
        case "abrirAjustes": Sistema.abrirAjustes(a.texto("panel")); return [:]
        case "sonido": Sistema.sonido(a.texto("nombre"), veces: a.entero("veces") ?? 1); return [:]
        case "sonidoIA": Sistema.sonidoIA(a.texto("ia")); return [:]
        case "vibrar": Sistema.vibrar(); return [:]
        case "pararAlarma": avisos.pararAlarma(); return [:]
        case "avisoProgramar":
            avisos.programar(id: a.entero("id") ?? 0, cuando: a.numero("cuando"), titulo: a.texto("titulo"), texto: a.texto("texto"), tipo: a.texto("tipo"))
            return [:]
        case "avisoCancelar": avisos.cancelar(a.entero("id") ?? 0); return [:]
        case "eventos": return calendario.eventos(desde: a.numero("desde"), hasta: a.numero("hasta"))
        case "crearEvento": return calendario.crear(titulo: a.texto("titulo"), inicio: a.numero("inicio"), fin: a.numero("fin"), todoElDia: a.si("todoElDia"))
        case "pedirPermiso": await pedirPermiso(a.texto("cual")); return ["ok": true]
        case "obtener": return await Sistema.obtener(a.texto("url"))
        default: return ["error": "método desconocido: \(m)"]
        }
    }

    // ══════ Permisos y estado del sistema ══════
    func sistemaRapido() -> [String: Any] {
        let (disp, motivo) = cerebro.estado()
        var r: [String: Any] = [
            "permisos": ["microfono": AVAudioApplication.shared.recordPermission == .granted,
                         "voz": SFSpeechRecognizer.authorizationStatus() == .authorized,
                         "notificaciones_app": false, "calendario": calendario.permitido(), "contactos": Sistema.contactosPermitidos()],
            "cerebro": ["disponible": disp, "motivo": motivo],
            "locales": local.estado(),
            "voces": Voz.lista(),
            "ram": Double(ProcessInfo.processInfo.physicalMemory) / 1_073_741_824,
            "nucleos": ProcessInfo.processInfo.activeProcessorCount,
            "modelo": Equipo.nombre(),
            "simulador": Equipo.simulador,
            "version": Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? ""]
        if let b = Sistema.bateria() { r["bateria"] = ["nivel": b.0, "cargando": b.1] }
        return r
    }
    @MainActor func sistema() async -> [String: Any] {
        var r = sistemaRapido()
        var p = r["permisos"] as? [String: Any] ?? [:]
        p["notificaciones_app"] = await avisos.permitido()
        r["permisos"] = p
        return r
    }
    @MainActor func pedirPermiso(_ cual: String) async {
        switch cual {
        case "microfono":
            if AVAudioApplication.shared.recordPermission == .denied { Sistema.abrirAjustes("app"); return }
            _ = await AVAudioApplication.requestRecordPermission()
            await pedirVoz()
        case "voz", "oidos": await pedirVoz()
        case "notificaciones_app":
            if !(await avisos.pedir()) { Sistema.abrirAjustes("notificaciones") }
        case "calendario":
            if !(await calendario.pedir()) { Sistema.abrirAjustes("app") }
        case "contactos":
            if !(await Sistema.pedirContactos()) { Sistema.abrirAjustes("app") }
        default: break
        }
    }
    @MainActor func pedirVoz() async {
        if SFSpeechRecognizer.authorizationStatus() == .denied { Sistema.abrirAjustes("app"); return }
        if SFSpeechRecognizer.authorizationStatus() == .authorized { return }
        await withCheckedContinuation { (c: CheckedContinuation<Void, Never>) in
            SFSpeechRecognizer.requestAuthorization { _ in c.resume() }
        }
    }

    // ══════ Página ══════
    func webView(_ w: WKWebView, didFinish n: WKNavigation!) { cargada = true; anota("Interfaz cargada") }
    func webView(_ w: WKWebView, decidePolicyFor a: WKNavigationAction, decisionHandler: @escaping @MainActor (WKNavigationActionPolicy) -> Void) {
        if let u = a.request.url, let s = u.scheme, s != "file", s != "about" { UIApplication.shared.open(u); decisionHandler(.cancel); return }
        decisionHandler(.allow)
    }
    func webView(_ w: WKWebView, runJavaScriptAlertPanelWithMessage m: String, initiatedByFrame f: WKFrameInfo, completionHandler: @escaping @MainActor () -> Void) {
        let a = UIAlertController(title: nil, message: m, preferredStyle: .alert)
        a.addAction(UIAlertAction(title: "Aceptar", style: .default) { _ in completionHandler() })
        present(a, animated: true)
    }
    func webView(_ w: WKWebView, runJavaScriptConfirmPanelWithMessage m: String, initiatedByFrame f: WKFrameInfo, completionHandler: @escaping @MainActor (Bool) -> Void) {
        let a = UIAlertController(title: nil, message: m, preferredStyle: .alert)
        a.addAction(UIAlertAction(title: "Cancelar", style: .cancel) { _ in completionHandler(false) })
        a.addAction(UIAlertAction(title: "Aceptar", style: .default) { _ in completionHandler(true) })
        present(a, animated: true)
    }
    func webViewWebContentProcessDidTerminate(_ w: WKWebView) { anota("La interfaz se cerró: la recargo"); cargada = false; w.reload() }

    func userNotificationCenter(_ c: UNUserNotificationCenter, willPresent n: UNNotification, withCompletionHandler h: @escaping (UNNotificationPresentationOptions) -> Void) {
        h([.banner, .sound, .list])
    }
    func userNotificationCenter(_ c: UNUserNotificationCenter, didReceive r: UNNotificationResponse, withCompletionHandler h: @escaping () -> Void) {
        avisos.pararAlarma(); h()
    }
}

/// Qué iPhone es (para recomendar el cerebro adecuado).
enum Equipo {
    static var simulador: Bool {
        #if targetEnvironment(simulator)
        return true
        #else
        return false
        #endif
    }
    static func identificador() -> String {
        if let s = ProcessInfo.processInfo.environment["SIMULATOR_MODEL_IDENTIFIER"] { return s }
        var u = utsname(); uname(&u)
        return withUnsafeBytes(of: &u.machine) { String(decoding: $0.prefix { $0 != 0 }, as: UTF8.self) }
    }
    /// Nombre comercial de los iPhone más comunes; si no lo conoce, devuelve el identificador.
    static func nombre() -> String {
        let id = identificador()
        let tabla: [String: String] = [
            "iPhone12,1": "iPhone 11", "iPhone12,3": "iPhone 11 Pro", "iPhone12,5": "iPhone 11 Pro Max", "iPhone12,8": "iPhone SE (2.ª gen.)",
            "iPhone13,1": "iPhone 12 mini", "iPhone13,2": "iPhone 12", "iPhone13,3": "iPhone 12 Pro", "iPhone13,4": "iPhone 12 Pro Max",
            "iPhone14,4": "iPhone 13 mini", "iPhone14,5": "iPhone 13", "iPhone14,2": "iPhone 13 Pro", "iPhone14,3": "iPhone 13 Pro Max", "iPhone14,6": "iPhone SE (3.ª gen.)",
            "iPhone14,7": "iPhone 14", "iPhone14,8": "iPhone 14 Plus", "iPhone15,2": "iPhone 14 Pro", "iPhone15,3": "iPhone 14 Pro Max",
            "iPhone15,4": "iPhone 15", "iPhone15,5": "iPhone 15 Plus", "iPhone16,1": "iPhone 15 Pro", "iPhone16,2": "iPhone 15 Pro Max",
            "iPhone17,3": "iPhone 16", "iPhone17,4": "iPhone 16 Plus", "iPhone17,1": "iPhone 16 Pro", "iPhone17,2": "iPhone 16 Pro Max", "iPhone17,5": "iPhone 16e",
            "iPhone18,3": "iPhone 17", "iPhone18,1": "iPhone 17 Pro", "iPhone18,2": "iPhone 17 Pro Max", "iPhone18,4": "iPhone Air",
        ]
        let n = tabla[id] ?? (id.hasPrefix("iPhone") ? "iPhone" : id)
        return simulador ? n + " (simulador)" : n
    }
}
