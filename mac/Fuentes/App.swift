import AppKit
import WebKit
import UserNotifications
import AVFoundation
import Speech
import Carbon.HIToolbox

/// Atajo global (⌥ Espacio): la función de Carbon no puede capturar nada, así que avisa por aquí.
var alPulsarAtajo: (() -> Void)?

/// Una tira invisible arriba de la ventana para poder arrastrarla (la ventana no tiene barra de título).
final class TiraArrastre: NSView {
    override func mouseDown(with e: NSEvent) {
        if e.clickCount == 2 { window?.zoom(nil) } else { window?.performDrag(with: e) }
    }
}

final class Delegado: NSObject, NSApplicationDelegate, NSWindowDelegate, WKScriptMessageHandler, WKNavigationDelegate, WKUIDelegate, UNUserNotificationCenterDelegate {
    var ventana: NSWindow!
    var vidrio: NSVisualEffectView?
    weak var cajaRaiz: NSView?
    var zonasArrastre: [TiraArrastre] = []
    /// La página dice qué partes de la barra de herramientas están vacías: ahí se puede arrastrar la ventana (como en cualquier app de Mac)
    func ponerZonasArrastre(_ zonas: [[String: Any]]) {
        guard let caja = cajaRaiz else { return }
        zonasArrastre.forEach { $0.removeFromSuperview() }
        zonasArrastre = zonas.prefix(8).compactMap { z in
            let x = z.numero("x", 0), y = z.numero("y", 0), w = z.numero("w", 0), h = z.numero("h", 0)
            guard w > 4, h > 4 else { return nil }
            let v = TiraArrastre(frame: NSRect(x: x, y: caja.bounds.height - y - h, width: w, height: h))
            v.autoresizingMask = [.minYMargin]
            caja.addSubview(v)
            return v
        }
    }
    var web: WKWebView!
    var barra: NSStatusItem?
    var atajoRef: EventHotKeyRef?
    let voz = Voz()
    let oido = Oido()
    let cerebro = CerebroMac()
    let local = CerebroLocal()      // cerebros Qwen3 con llama.cpp (sirven en Intel y en chip M)
    let avisos = Avisos()
    let calendario = Calendario()
    var cargada = false

    // ══════ Arranque ══════
    func applicationDidFinishLaunching(_ n: Notification) {
        anota("Jarvis para Mac arrancando")
        crearMenu()
        crearVentana()
        crearBarra()
        registrarAtajo()
        UNUserNotificationCenter.current().delegate = self
        avisos.alLlegar = { [weak self] id in self?.evento("aviso", ["id": id]) }
        oido.alParcial = { [weak self] t in self?.evento("parcial", ["texto": t]) }
        oido.alNivel = { [weak self] v in self?.evento("nivel", ["v": Double(v)]) }
        oido.alDespertar = { [weak self] resto in self?.mostrar(); self?.evento("despertar", ["resto": resto]) }
        oido.alPreparando = { [weak self] t in self?.evento("oidoPreparando", ["texto": t]) }
        local.alProgreso = { [weak self] id, hecho, total in
            self?.evento("descarga", ["modulo": id, "hecho": hecho, "total": total])
        }
        voz.alEmpezar = { [weak self] in self?.oido.pausar(true) }
        voz.alTerminar = { [weak self] in self?.oido.pausar(false) }
        alPulsarAtajo = { [weak self] in self?.mostrar(); self?.evento("atajo", [:]) }
    }
    func applicationShouldHandleReopen(_ s: NSApplication, hasVisibleWindows f: Bool) -> Bool { mostrar(); return true }
    func applicationShouldTerminateAfterLastWindowClosed(_ s: NSApplication) -> Bool { false }
    func applicationDidBecomeActive(_ n: Notification) { if cargada { evento("volver", [:]) } }
    func windowShouldClose(_ s: NSWindow) -> Bool { ventana.orderOut(nil); return false }     // cerrar = esconder; sigue en la barra de menú

    @objc func mostrar() {
        NSApp.activate(ignoringOtherApps: true)
        ventana.makeKeyAndOrderFront(nil)
    }
    @objc func hablarDesdeMenu() { mostrar(); evento("atajo", [:]) }
    @objc func salir() { NSApp.terminate(nil) }

    // ══════ Ventana con la interfaz (la misma del teléfono) ══════
    func crearVentana() {
        let conf = WKWebViewConfiguration()
        let ucc = WKUserContentController()
        ucc.add(self, name: "mac")
        var inicio = Almacen.leer()
        inicio["sistema"] = sistemaRapido()
        ucc.addUserScript(WKUserScript(source: "window.MAC_INICIO = \(aJSON(inicio));", injectionTime: .atDocumentStart, forMainFrameOnly: true))
        for nombre in ["nucleo", "mac"] {
            if let url = Bundle.main.url(forResource: nombre, withExtension: "js", subdirectory: "web"),
               let js = try? String(contentsOf: url, encoding: .utf8) {
                ucc.addUserScript(WKUserScript(source: js, injectionTime: .atDocumentStart, forMainFrameOnly: true))
            } else { anota("Falta web/\(nombre).js") }
        }
        conf.userContentController = ucc
        conf.mediaTypesRequiringUserActionForPlayback = []
        web = WKWebView(frame: .zero, configuration: conf)
        web.setValue(false, forKey: "drawsBackground")
        web.navigationDelegate = self
        web.uiDelegate = self
        web.isInspectable = true

        let marco = NSRect(x: 0, y: 0, width: 1180, height: 760)
        ventana = NSWindow(contentRect: marco, styleMask: [.titled, .closable, .miniaturizable, .resizable, .fullSizeContentView], backing: .buffered, defer: false)
        ventana.title = "Jarvis"
        ventana.titlebarAppearsTransparent = true
        ventana.titleVisibility = .hidden
        ventana.isReleasedWhenClosed = false
        ventana.isOpaque = false
        ventana.backgroundColor = .clear
        ventana.minSize = NSSize(width: 380, height: 600)
        ventana.delegate = self
        // Vidrio de macOS detrás de la interfaz (se ve en el estilo "macOS"; Casco y Taller lo tapan)
        let caja = NSVisualEffectView(frame: marco)
        caja.material = .underWindowBackground
        caja.blendingMode = .behindWindow
        caja.state = .active
        vidrio = caja
        web.frame = caja.bounds
        web.autoresizingMask = [.width, .height]
        caja.addSubview(web)
        // Franja fina arriba para arrastrar la ventana; las zonas vacías de la barra de herramientas las avisa la página
        let tira = TiraArrastre(frame: NSRect(x: 80, y: marco.height - 10, width: marco.width - 80, height: 10))
        tira.autoresizingMask = [.width, .minYMargin]
        caja.addSubview(tira)
        cajaRaiz = caja
        ventana.contentView = caja
        if !ventana.setFrameUsingName("JarvisEscritorio") {
            if let pantalla = NSScreen.main?.visibleFrame, pantalla.width < 1240 || pantalla.height < 800 {
                ventana.setContentSize(NSSize(width: min(1180, pantalla.width - 60), height: min(760, pantalla.height - 40)))
            }
            ventana.center()
        }
        ventana.setFrameAutosaveName("JarvisEscritorio")
        if let url = Bundle.main.url(forResource: "index", withExtension: "html", subdirectory: "web") {
            web.loadFileURL(url, allowingReadAccessTo: url.deletingLastPathComponent())
        } else { anota("Falta web/index.html") }
        ventana.makeKeyAndOrderFront(nil)
        NSApp.activate(ignoringOtherApps: true)
    }

    func crearBarra() {
        let b = NSStatusBar.system.statusItem(withLength: NSStatusItem.squareLength)
        if let img = NSImage(systemSymbolName: "waveform.circle", accessibilityDescription: "Jarvis") { img.isTemplate = true; b.button?.image = img }
        let m = NSMenu()
        m.addItem(NSMenuItem(title: "Mostrar Jarvis", action: #selector(mostrar), keyEquivalent: ""))
        m.addItem(NSMenuItem(title: "Hablarle (⌥ Espacio)", action: #selector(hablarDesdeMenu), keyEquivalent: ""))
        m.addItem(.separator())
        m.addItem(NSMenuItem(title: "Salir de Jarvis", action: #selector(salir), keyEquivalent: "q"))
        m.items.forEach { $0.target = self }
        b.menu = m
        barra = b
    }

    func crearMenu() {
        let principal = NSMenu()
        let appItem = NSMenuItem(); principal.addItem(appItem)
        let appMenu = NSMenu()
        appMenu.addItem(withTitle: "Acerca de Jarvis", action: #selector(NSApplication.orderFrontStandardAboutPanel(_:)), keyEquivalent: "")
        appMenu.addItem(.separator())
        appMenu.addItem(withTitle: "Ocultar Jarvis", action: #selector(NSApplication.hide(_:)), keyEquivalent: "h")
        appMenu.addItem(.separator())
        appMenu.addItem(withTitle: "Salir de Jarvis", action: #selector(NSApplication.terminate(_:)), keyEquivalent: "q")
        appItem.submenu = appMenu
        let editItem = NSMenuItem(); principal.addItem(editItem)
        let edit = NSMenu(title: "Edición")
        edit.addItem(withTitle: "Deshacer", action: Selector(("undo:")), keyEquivalent: "z")
        edit.addItem(withTitle: "Rehacer", action: Selector(("redo:")), keyEquivalent: "Z")
        edit.addItem(.separator())
        edit.addItem(withTitle: "Cortar", action: #selector(NSText.cut(_:)), keyEquivalent: "x")
        edit.addItem(withTitle: "Copiar", action: #selector(NSText.copy(_:)), keyEquivalent: "c")
        edit.addItem(withTitle: "Pegar", action: #selector(NSText.paste(_:)), keyEquivalent: "v")
        edit.addItem(withTitle: "Seleccionar todo", action: #selector(NSText.selectAll(_:)), keyEquivalent: "a")
        editItem.submenu = edit
        let winItem = NSMenuItem(); principal.addItem(winItem)
        let win = NSMenu(title: "Ventana")
        win.addItem(withTitle: "Cerrar", action: #selector(NSWindow.performClose(_:)), keyEquivalent: "w")
        win.addItem(withTitle: "Minimizar", action: #selector(NSWindow.performMiniaturize(_:)), keyEquivalent: "m")
        winItem.submenu = win
        NSApp.mainMenu = principal
    }

    func registrarAtajo() {
        var tipo = EventTypeSpec(eventClass: OSType(kEventClassKeyboard), eventKind: UInt32(kEventHotKeyPressed))
        InstallEventHandler(GetApplicationEventTarget(), { _, _, _ in
            DispatchQueue.main.async { alPulsarAtajo?() }
            return noErr
        }, 1, &tipo, nil, nil)
        let id = EventHotKeyID(signature: OSType(0x4A52_5653), id: 1)   // "JRVS"
        let r = RegisterEventHotKey(UInt32(kVK_Space), UInt32(optionKey), id, GetApplicationEventTarget(), 0, &atajoRef)
        anota("Atajo ⌥Espacio: \(r == noErr ? "listo" : "no se pudo (\(r))")")
    }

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
        case "arrastre": ponerZonasArrastre((a["zonas"] as? [[String: Any]]) ?? []); return [:]
        case "apariencia":
            // Que el vidrio siga el tema elegido en Jarvis (claro u oscuro)
            let t = a.texto("tema")
            ventana.appearance = t == "claro" ? NSAppearance(named: .aqua) : NSAppearance(named: .darkAqua)
            return [:]
        case "registro": anota("JS: " + a.texto("texto")); return [:]
        case "salir": NSApp.terminate(nil); return [:]
        case "legal":
            // Los Términos y la Política de Privacidad (web/legal.md) leídos aquí: la página no puede usar fetch con archivos locales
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
        case "cerebroSoltar": local.soltarSiNoSeUsa(); return [:]          // al apagar el cerebro, libera la memoria
        case "modelos": return local.estado()
        case "bajarModelo": local.bajar(a.texto("id")) { [weak self] id, ok, msj in self?.evento("descarga", ["modulo": id, "fin": true, "listo": ok, "mensaje": msj]) }; return [:]
        case "cancelarModelo": local.cancelar(a.texto("id")); return [:]
        case "borrarModelo": local.borrar(a.texto("id")); return [:]
        case "abrirApp": return Sistema.abrirApp(a.texto("nombre"))
        case "abrirURL": return Sistema.abrirURL(a.texto("url"))
        case "volumen": return Sistema.volumen(a)
        case "musica": return Sistema.musica(a.texto("control"), a.texto("app"))
        case "reproducir": return Sistema.reproducir(a.texto("consulta"), genero: a.texto("genero"), app: a.texto("app"))
        case "bateria": if let b = Sistema.bateria() { return ["nivel": b.0, "cargando": b.1] } else { return [:] }
        case "wifi": return Sistema.wifi(a.si("encender"))
        case "portapapeles": return ["texto": NSPasteboard.general.string(forType: .string) ?? ""]
        case "abrirAjustes": Sistema.abrirAjustes(a.texto("panel")); return [:]
        case "sonido": Sistema.sonido(a.texto("nombre", "Glass"), veces: a.entero("veces") ?? 1); return [:]
        case "sonidoIA": Sistema.sonidoIA(a.texto("ia")); return [:]
        case "pararAlarma": avisos.pararAlarma(); return [:]
        case "avisoProgramar":
            avisos.programar(id: a.entero("id") ?? 0, cuando: a.numero("cuando"), titulo: a.texto("titulo"), texto: a.texto("texto"), tipo: a.texto("tipo"))
            return [:]
        case "avisoCancelar": avisos.cancelar(a.entero("id") ?? 0); return [:]
        case "eventos": return calendario.eventos(desde: a.numero("desde"), hasta: a.numero("hasta"))
        case "crearEvento": return calendario.crear(titulo: a.texto("titulo"), inicio: a.numero("inicio"), fin: a.numero("fin"), todoElDia: a.si("todoElDia"))
        case "pedirPermiso": await pedirPermiso(a.texto("cual")); return ["ok": true]
        case "iniciarConSesion": return Sistema.iniciarConSesion(a.si("activo"))
        case "obtener": return await Sistema.obtener(a.texto("url"))
        default: return ["error": "método desconocido: \(m)"]
        }
    }

    // ══════ Permisos y estado del sistema ══════
    func sistemaRapido() -> [String: Any] {
        let (disp, motivo) = cerebro.estado()
        var r: [String: Any] = [
            "permisos": ["microfono": AVCaptureDevice.authorizationStatus(for: .audio) == .authorized,
                         "voz": SFSpeechRecognizer.authorizationStatus() == .authorized,
                         "notificaciones_app": false, "calendario": calendario.permitido()],
            "cerebro": ["disponible": disp, "motivo": motivo],
            "locales": local.estado(),
            "voces": Voz.lista(),
            "ram": Double(ProcessInfo.processInfo.physicalMemory) / 1_073_741_824,
            "nucleos": ProcessInfo.processInfo.activeProcessorCount,
            "modelo": Self.chip()]
        if let b = Sistema.bateria() { r["bateria"] = ["nivel": b.0, "cargando": b.1] }
        return r
    }
    /// El chip de la Mac, como "Mac con Apple M3" (vacío si no se sabe).
    static func chip() -> String {
        var largo = 0
        guard sysctlbyname("machdep.cpu.brand_string", nil, &largo, nil, 0) == 0, largo > 1 else { return "" }
        var buf = [CChar](repeating: 0, count: largo)
        guard sysctlbyname("machdep.cpu.brand_string", &buf, &largo, nil, 0) == 0 else { return "" }
        let nombre = String(cString: buf).trimmingCharacters(in: .whitespaces)
        return nombre.isEmpty ? "" : "Mac con " + nombre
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
            if AVCaptureDevice.authorizationStatus(for: .audio) == .denied { Sistema.abrirAjustes("microfono"); return }
            _ = await AVCaptureDevice.requestAccess(for: .audio)
            await pedirVoz()
        case "voz", "oidos": await pedirVoz()
        case "notificaciones_app":
            if !(await avisos.pedir()) { Sistema.abrirAjustes("notificaciones") }
        case "calendario":
            if !(await calendario.pedir()) { Sistema.abrirAjustes("calendario") }
        default: break
        }
    }
    @MainActor func pedirVoz() async {
        if SFSpeechRecognizer.authorizationStatus() == .denied { Sistema.abrirAjustes("voz"); return }
        if SFSpeechRecognizer.authorizationStatus() == .authorized { return }
        await withCheckedContinuation { (c: CheckedContinuation<Void, Never>) in
            SFSpeechRecognizer.requestAuthorization { _ in c.resume() }
        }
    }

    // ══════ Página ══════
    func webView(_ w: WKWebView, didFinish n: WKNavigation!) { cargada = true; anota("Interfaz cargada") }
    func webView(_ w: WKWebView, decidePolicyFor a: WKNavigationAction, decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        if let u = a.request.url, let s = u.scheme, s != "file", s != "about" { NSWorkspace.shared.open(u); decisionHandler(.cancel); return }
        decisionHandler(.allow)
    }
    func webView(_ w: WKWebView, runJavaScriptAlertPanelWithMessage m: String, initiatedByFrame f: WKFrameInfo, completionHandler: @escaping () -> Void) {
        let a = NSAlert(); a.messageText = m; a.addButton(withTitle: "Aceptar"); a.runModal(); completionHandler()
    }
    func webView(_ w: WKWebView, runJavaScriptConfirmPanelWithMessage m: String, initiatedByFrame f: WKFrameInfo, completionHandler: @escaping (Bool) -> Void) {
        let a = NSAlert(); a.messageText = m; a.addButton(withTitle: "Aceptar"); a.addButton(withTitle: "Cancelar")
        completionHandler(a.runModal() == .alertFirstButtonReturn)
    }
    func webViewWebContentProcessDidTerminate(_ w: WKWebView) { anota("La interfaz se cerró: la recargo"); cargada = false; w.reload() }

    // Avisos con Jarvis abierto: también se ven
    func userNotificationCenter(_ c: UNUserNotificationCenter, willPresent n: UNNotification, withCompletionHandler h: @escaping (UNNotificationPresentationOptions) -> Void) {
        h([.banner, .sound, .list])
    }
    func userNotificationCenter(_ c: UNUserNotificationCenter, didReceive r: UNNotificationResponse, withCompletionHandler h: @escaping () -> Void) {
        mostrar(); avisos.pararAlarma(); h()
    }
}
