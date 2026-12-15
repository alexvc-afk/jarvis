import AppKit
import IOKit.ps
import ServiceManagement

/// Lo que Jarvis puede hacer en la Mac: abrir apps y páginas, volumen, música, batería, Wi-Fi, ajustes y sonidos.
enum Sistema {
    // Nombres dichos → app (cuando el nombre no coincide con el de la app)
    static let ALIAS: [String: String] = [
        "calculadora": "com.apple.calculator", "calculator": "com.apple.calculator",
        "ajustes": "com.apple.systempreferences", "configuracion": "com.apple.systempreferences", "preferencias": "com.apple.systempreferences",
        "ajustes del sistema": "com.apple.systempreferences", "settings": "com.apple.systempreferences", "system settings": "com.apple.systempreferences",
        "musica": "com.apple.Music", "apple music": "com.apple.Music", "music": "com.apple.Music", "fotos": "com.apple.Photos", "photos": "com.apple.Photos",
        "mensajes": "com.apple.MobileSMS", "messages": "com.apple.MobileSMS", "imessage": "com.apple.MobileSMS",
        "correo": "com.apple.mail", "mail": "com.apple.mail", "calendario": "com.apple.iCal", "calendar": "com.apple.iCal",
        "notas": "com.apple.Notes", "notes": "com.apple.Notes", "recordatorios": "com.apple.reminders", "reminders": "com.apple.reminders",
        "mapas": "com.apple.Maps", "maps": "com.apple.Maps", "facetime": "com.apple.FaceTime", "safari": "com.apple.Safari",
        "finder": "com.apple.finder", "terminal": "com.apple.Terminal", "app store": "com.apple.AppStore", "tienda": "com.apple.AppStore",
        "contactos": "com.apple.AddressBook", "contacts": "com.apple.AddressBook", "camara": "com.apple.PhotoBooth", "photo booth": "com.apple.PhotoBooth",
        "vista previa": "com.apple.Preview", "preview": "com.apple.Preview", "textedit": "com.apple.TextEdit", "editor de texto": "com.apple.TextEdit",
        "podcasts": "com.apple.podcasts", "tv": "com.apple.TV", "apple tv": "com.apple.TV", "libros": "com.apple.iBooksX", "books": "com.apple.iBooksX",
        "reloj": "com.apple.clock", "clock": "com.apple.clock", "telefono": "com.apple.mobilephone", "iphone": "com.apple.ScreenContinuity",
        "duplicacion del iphone": "com.apple.ScreenContinuity", "freeform": "com.apple.freeform", "pages": "com.apple.iWork.Pages",
        "numbers": "com.apple.iWork.Numbers", "keynote": "com.apple.iWork.Keynote", "imovie": "com.apple.iMovieApp", "final cut": "com.apple.FinalCut",
        "final cut pro": "com.apple.FinalCut", "garageband": "com.apple.garageband10", "xcode": "com.apple.dt.Xcode", "monitor de actividad": "com.apple.ActivityMonitor",
        "chrome": "com.google.Chrome", "google chrome": "com.google.Chrome", "whatsapp": "net.whatsapp.WhatsApp", "wasap": "net.whatsapp.WhatsApp",
        "spotify": "com.spotify.client", "discord": "com.hnc.Discord", "slack": "com.tinyspeck.slackmacgap", "zoom": "us.zoom.xos",
        "word": "com.microsoft.Word", "excel": "com.microsoft.Excel", "powerpoint": "com.microsoft.Powerpoint", "outlook": "com.microsoft.Outlook",
        "teams": "com.microsoft.teams2", "visual studio code": "com.microsoft.VSCode", "vscode": "com.microsoft.VSCode", "code": "com.microsoft.VSCode",
        "capcut": "com.lemon.lvoverseas", "claude": "com.anthropic.claudefordesktop", "chatgpt": "com.openai.chat", "telegram": "ru.keepcoder.Telegram",
        "obs": "com.obsproject.obs-studio", "vlc": "org.videolan.vlc", "steam": "com.valvesoftware.steam", "firefox": "org.mozilla.firefox", "arc": "company.thebrowser.Browser",
    ]

    static func abrirApp(_ dicho: String) -> [String: Any] {
        let n = normalizar(dicho)
        guard !n.isEmpty else { return ["ok": false] }
        let ws = NSWorkspace.shared
        if let id = ALIAS[n], let url = ws.urlForApplication(withBundleIdentifier: id) { lanzar(url); return ["ok": true, "nombre": nombreDe(url)] }
        var mejor: (URL, Int)? = nil
        let carpetas = ["/Applications", "/System/Applications", "/System/Applications/Utilities", "/Applications/Utilities", NSHomeDirectory() + "/Applications"]
        for c in carpetas {
            for archivo in (try? FileManager.default.contentsOfDirectory(atPath: c)) ?? [] where archivo.hasSuffix(".app") {
                let url = URL(fileURLWithPath: c).appendingPathComponent(archivo)
                let nombres = [String(archivo.dropLast(4)), FileManager.default.displayName(atPath: url.path).replacingOccurrences(of: ".app", with: "")].map(normalizar)
                for v in nombres where !v.isEmpty {
                    let p = v == n ? 4 : v.replacingOccurrences(of: " ", with: "") == n.replacingOccurrences(of: " ", with: "") ? 3
                          : (v.hasPrefix(n + " ") || (n.count >= 4 && v.hasPrefix(n))) ? 2 : (n.count >= 5 && v.contains(n)) ? 1 : 0
                    if p > (mejor?.1 ?? 0) { mejor = (url, p) }
                }
            }
        }
        if let (url, _) = mejor { lanzar(url); return ["ok": true, "nombre": nombreDe(url)] }
        return ["ok": false]
    }
    private static func nombreDe(_ url: URL) -> String { FileManager.default.displayName(atPath: url.path).replacingOccurrences(of: ".app", with: "") }
    private static func lanzar(_ url: URL) {
        let c = NSWorkspace.OpenConfiguration(); c.activates = true
        NSWorkspace.shared.openApplication(at: url, configuration: c) { _, e in if let e { anota("No abrió \(url.lastPathComponent): \(e)") } }
    }

    static func abrirURL(_ s: String) -> [String: Any] {
        guard let u = URL(string: s) else { return ["error": "dirección inválida"] }
        return NSWorkspace.shared.open(u) ? ["ok": true] : ["error": "no se pudo abrir"]
    }

    // ── AppleScript (volumen y música) ──
    @discardableResult
    static func applescript(_ s: String) -> String? {
        var err: NSDictionary?
        guard let r = NSAppleScript(source: s)?.executeAndReturnError(&err) else { anota("AppleScript falló: \(err ?? [:])"); return nil }
        if let e = err { anota("AppleScript: \(e)"); return nil }
        return r.stringValue ?? String(r.int32Value)
    }

    static func volumen(_ a: [String: Any]) -> [String: Any] {
        if a.si("silencio") { applescript("set volume with output muted"); return ["nivel": 0] }
        let actual = Int(applescript("output volume of (get volume settings)") ?? "") ?? 50
        var nuevo = actual
        if let p = a["porcentaje"] as? NSNumber { nuevo = p.intValue }
        else if let s = a["subir"] as? NSNumber { nuevo = actual + (s.boolValue ? 15 : -15) }
        nuevo = max(0, min(100, nuevo))
        guard applescript("set volume output volume \(nuevo) without output muted") != nil else { return ["error": "no"] }
        return ["nivel": nuevo]
    }

    private static func corriendo(_ id: String) -> Bool { NSWorkspace.shared.runningApplications.contains { $0.bundleIdentifier == id } }
    private static func appMusica(_ pref: String) -> String {
        let spotify = corriendo("com.spotify.client"), musica = corriendo("com.apple.Music")
        if pref == "spotify" && NSWorkspace.shared.urlForApplication(withBundleIdentifier: "com.spotify.client") != nil { return "Spotify" }
        if pref == "applemusic" { return "Music" }
        if spotify && !musica { return "Spotify" }
        return "Music"
    }
    static func musica(_ control: String, _ pref: String) -> [String: Any] {
        let app = appMusica(pref)
        let orden = ["PAUSA": "pause", "SEGUIR": "play", "SIGUIENTE": "next track", "ANTERIOR": "previous track"][control] ?? "playpause"
        guard applescript("tell application \"\(app)\" to \(orden)") != nil else { return ["error": "no"] }
        return ["ok": true, "app": app]
    }
    /// Busca en tu biblioteca de Música y lo pone; si no lo tienes, avisa para buscarlo en el catálogo.
    static func reproducir(_ consulta: String, genero: String, app: String) -> [String: Any] {
        guard app != "spotify", app != "youtubemusic" else { return ["ok": false] }
        let q = consulta.replacingOccurrences(of: "\\", with: "").replacingOccurrences(of: "\"", with: "")
        let guion = genero == "playlist"
            ? "tell application \"Music\"\nif exists (playlist \"\(q)\") then\nplay playlist \"\(q)\"\nreturn \"si\"\nend if\nreturn \"no\"\nend tell"
            : "tell application \"Music\"\nset r to (search playlist 1 for \"\(q)\")\nif r is {} then return \"no\"\nplay item 1 of r\nreturn \"si\"\nend tell"
        return ["ok": applescript(guion) == "si"]
    }

    // ── Batería ──
    static func bateria() -> (Int, Bool)? {
        guard let info = IOPSCopyPowerSourcesInfo()?.takeRetainedValue(),
              let lista = IOPSCopyPowerSourcesList(info)?.takeRetainedValue() as? [CFTypeRef] else { return nil }
        for f in lista {
            guard let d = IOPSGetPowerSourceDescription(info, f)?.takeUnretainedValue() as? [String: Any],
                  let cap = d[kIOPSCurrentCapacityKey] as? Int, let max = d[kIOPSMaxCapacityKey] as? Int, max > 0 else { continue }
            return (cap * 100 / max, (d[kIOPSIsChargingKey] as? Bool) ?? false)
        }
        return nil
    }

    // ── Wi-Fi ──
    static func wifi(_ encender: Bool) -> [String: Any] {
        let p = Process()
        p.executableURL = URL(fileURLWithPath: "/usr/sbin/networksetup")
        p.arguments = ["-setairportpower", "en0", encender ? "on" : "off"]
        do { try p.run(); p.waitUntilExit() } catch { return ["error": error.localizedDescription] }
        return p.terminationStatus == 0 ? ["ok": true] : ["error": "no"]
    }

    // ── Ajustes del Sistema ──
    static func abrirAjustes(_ panel: String) {
        let direcciones = [
            "apple_intelligence": "x-apple.systempreferences:com.apple.Siri-Settings.extension",
            "voces": "x-apple.systempreferences:com.apple.Accessibility-Settings.extension?SpokenContent",
            "concentracion": "x-apple.systempreferences:com.apple.Focus-Settings.extension",
            "bluetooth": "x-apple.systempreferences:com.apple.BluetoothSettings",
            "microfono": "x-apple.systempreferences:com.apple.preference.security?Privacy_Microphone",
            "voz": "x-apple.systempreferences:com.apple.preference.security?Privacy_SpeechRecognition",
            "calendario": "x-apple.systempreferences:com.apple.preference.security?Privacy_Calendars",
            "notificaciones": "x-apple.systempreferences:com.apple.Notifications-Settings.extension",
        ]
        if let s = direcciones[panel], let u = URL(string: s) { NSWorkspace.shared.open(u) }
    }

    // ── Sonidos ──
    static func sonido(_ nombre: String, veces: Int) {
        for i in 0..<max(1, min(veces, 10)) {
            DispatchQueue.main.asyncAfter(deadline: .now() + Double(i) * 0.9) { NSSound(named: NSSound.Name(nombre))?.play() }
        }
    }
    static func sonidoIA(_ ia: String) {
        let s = ["jarvis": "Glass", "friday": "Pop", "ultron": "Submarine", "karen": "Ping", "edith": "Morse", "doom": "Basso", "pana": "Funk", "parcero": "Hero"][ia] ?? "Tink"
        NSSound(named: NSSound.Name(s))?.play()
    }

    // ── Abrir al iniciar sesión ──
    static func iniciarConSesion(_ activo: Bool) -> [String: Any] {
        do { if activo { try SMAppService.mainApp.register() } else { try SMAppService.mainApp.unregister() }; return ["ok": true] }
        catch { anota("Inicio de sesión: \(error)"); return ["error": error.localizedDescription] }
    }

    // ── Internet (por si la página no puede descargar algo) ──
    static func obtener(_ s: String) async -> [String: Any] {
        guard let u = URL(string: s) else { return ["error": "dirección inválida"] }
        do { let (d, _) = try await URLSession.shared.data(from: u); return ["texto": String(data: d, encoding: .utf8) ?? ""] }
        catch { return ["error": error.localizedDescription] }
    }
}
