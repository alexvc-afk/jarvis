import UIKit
import AVFoundation
import AudioToolbox
import MediaPlayer
import Contacts

/// Lo que Jarvis puede hacer en el iPhone: abrir apps y páginas, linterna, brillo, volumen, música, batería, contactos y sonidos.
enum Sistema {
    // Nombre dicho → esquema de URL de la app
    static let APPS: [String: String] = [
        "whatsapp": "whatsapp://", "wasap": "whatsapp://", "spotify": "spotify://", "youtube": "youtube://", "instagram": "instagram://",
        "tiktok": "tiktok://", "telegram": "tg://", "musica": "music://", "apple music": "music://", "mapas": "maps://", "maps": "maps://",
        "notas": "mobilenotes://", "calendario": "calshow://", "fotos": "photos-redirect://", "atajos": "shortcuts://", "correo": "message://",
        "mensajes": "sms:", "facetime": "facetime://", "telefono": "tel:", "ajustes": UIApplication.openSettingsURLString,
        "configuracion": UIApplication.openSettingsURLString, "safari": "x-web-search://", "app store": "itms-apps://", "netflix": "nflx://",
        "gmail": "googlegmail://", "chrome": "googlechrome://", "facebook": "fb://", "x": "twitter://", "twitter": "twitter://",
        "claude": "claude://", "chatgpt": "chatgpt://", "camara": "camera://", "reloj": "clock-alarm://", "recordatorios": "x-apple-reminderkit://",
    ]

    @MainActor static func abrirApp(_ dicho: String) async -> [String: Any] {
        let n = normalizar(dicho)
        guard let s = APPS[n], let u = URL(string: s) else { return ["ok": false] }
        let ok = await UIApplication.shared.open(u)
        return ok ? ["ok": true, "nombre": dicho] : ["ok": false]
    }
    @MainActor static func abrirURL(_ s: String) async -> [String: Any] {
        guard let u = URL(string: s) else { return ["error": "dirección inválida"] }
        return await UIApplication.shared.open(u) ? ["ok": true] : ["error": "no se pudo abrir"]
    }

    // ── Volumen: iOS solo deja cambiarlo con el control de volumen del sistema (MPVolumeView) ──
    @MainActor static func volumen(_ a: [String: Any], en vista: UIView) -> [String: Any] {
        let v = MPVolumeView(frame: CGRect(x: -2000, y: -2000, width: 10, height: 10))
        vista.addSubview(v)
        let actual = Int((AVAudioSession.sharedInstance().outputVolume * 100).rounded())
        var nuevo = actual
        if a.si("silencio") { nuevo = 0 }
        else if let p = a["porcentaje"] as? NSNumber { nuevo = p.intValue }
        else if let s = a["subir"] as? NSNumber { nuevo = actual + (s.boolValue ? 15 : -15) }
        nuevo = max(0, min(100, nuevo))
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.05) {
            v.subviews.compactMap { $0 as? UISlider }.first?.setValue(Float(nuevo) / 100, animated: false)
            DispatchQueue.main.asyncAfter(deadline: .now() + 1) { v.removeFromSuperview() }
        }
        return ["nivel": nuevo]
    }
    @MainActor static func brillo(_ a: [String: Any], en vista: UIView) -> [String: Any] {
        guard let pantalla = vista.window?.windowScene?.screen else { return ["error": "sin pantalla"] }
        var b = Double(pantalla.brightness)
        if let p = a["porcentaje"] as? NSNumber { b = p.doubleValue / 100 }
        else if let s = a["subir"] as? NSNumber { b += s.boolValue ? 0.2 : -0.2 }
        b = max(0.02, min(1, b))
        pantalla.brightness = CGFloat(b)
        return ["nivel": Int(b * 100)]
    }
    static func linterna(_ encender: Bool) -> [String: Any] {
        guard let d = AVCaptureDevice.default(for: .video), d.hasTorch else { return ["error": "sin linterna"] }
        do { try d.lockForConfiguration(); d.torchMode = encender ? .on : .off; d.unlockForConfiguration(); return ["ok": true] }
        catch { return ["error": error.localizedDescription] }
    }

    // ── Música (app Música de Apple) ──
    @MainActor static func musica(_ control: String) -> [String: Any] {
        let p = MPMusicPlayerController.systemMusicPlayer
        switch control {
        case "PAUSA": p.pause()
        case "SEGUIR": p.play()
        case "SIGUIENTE": p.skipToNextItem()
        case "ANTERIOR": p.skipToPreviousItem()
        default: p.playbackState == .playing ? p.pause() : p.play()
        }
        return ["ok": true, "app": "Music"]
    }
    @MainActor static func reproducir(_ consulta: String, genero: String, app: String) async -> [String: Any] {
        guard app != "spotify", app != "youtubemusic" else { return ["ok": false] }
        if MPMediaLibrary.authorizationStatus() == .notDetermined {
            _ = await withCheckedContinuation { (c: CheckedContinuation<MPMediaLibraryAuthorizationStatus, Never>) in MPMediaLibrary.requestAuthorization { c.resume(returning: $0) } }
        }
        guard MPMediaLibrary.authorizationStatus() == .authorized else { return ["ok": false] }
        let q = MPMediaQuery.songs()
        q.addFilterPredicate(MPMediaPropertyPredicate(value: consulta, forProperty: MPMediaItemPropertyTitle, comparisonType: .contains))
        var items = q.items ?? []
        if items.isEmpty {
            let a = MPMediaQuery.songs()
            a.addFilterPredicate(MPMediaPropertyPredicate(value: consulta, forProperty: MPMediaItemPropertyArtist, comparisonType: .contains))
            items = a.items ?? []
        }
        guard !items.isEmpty else { return ["ok": false] }
        let p = MPMusicPlayerController.systemMusicPlayer
        p.setQueue(with: MPMediaItemCollection(items: items)); p.play()
        return ["ok": true]
    }

    // ── Contactos (para «llama a mamá») ──
    static func contactosPermitidos() -> Bool { CNContactStore.authorizationStatus(for: .contacts) == .authorized }
    static func pedirContactos() async -> Bool { (try? await CNContactStore().requestAccess(for: .contacts)) ?? false }
    static func contacto(_ nombre: String) async -> [String: Any] {
        guard contactosPermitidos() else { return ["error": "permiso"] }
        let claves = [CNContactGivenNameKey, CNContactFamilyNameKey, CNContactNicknameKey, CNContactPhoneNumbersKey] as [CNKeyDescriptor]
        let l = (try? CNContactStore().unifiedContacts(matching: CNContact.predicateForContacts(matchingName: nombre), keysToFetch: claves)) ?? []
        guard let c = l.first(where: { !$0.phoneNumbers.isEmpty }), let n = c.phoneNumbers.first?.value.stringValue else { return ["error": "no encontrado"] }
        return ["nombre": [c.givenName, c.familyName].filter { !$0.isEmpty }.joined(separator: " "), "numero": n]
    }

    static func bateria() -> (Int, Bool)? {
        let d = UIDevice.current
        d.isBatteryMonitoringEnabled = true
        guard d.batteryLevel >= 0 else { return nil }
        return (Int(d.batteryLevel * 100), d.batteryState == .charging || d.batteryState == .full)
    }

    @MainActor static func abrirAjustes(_ panel: String) {
        let s = panel == "notificaciones" ? UIApplication.openNotificationSettingsURLString : UIApplication.openSettingsURLString
        if let u = URL(string: s) { UIApplication.shared.open(u) }
    }

    static func sonido(_ nombre: String, veces: Int) {
        for i in 0..<max(1, min(veces, 10)) {
            DispatchQueue.main.asyncAfter(deadline: .now() + Double(i) * 0.9) { AudioServicesPlayAlertSound(1005) }
        }
    }
    static func sonidoIA(_ ia: String) {
        let s: UInt32 = ["jarvis": 1113, "friday": 1104, "ultron": 1050, "karen": 1057, "edith": 1103, "doom": 1053, "pana": 1111, "parcero": 1112][ia] ?? 1113
        AudioServicesPlaySystemSound(s)
    }
    static func vibrar() { AudioServicesPlaySystemSound(kSystemSoundID_Vibrate) }

    static func obtener(_ s: String) async -> [String: Any] {
        guard let u = URL(string: s) else { return ["error": "dirección inválida"] }
        do { let (d, _) = try await URLSession.shared.data(from: u); return ["texto": String(data: d, encoding: .utf8) ?? ""] }
        catch { return ["error": error.localizedDescription] }
    }
}
