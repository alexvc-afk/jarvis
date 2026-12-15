import AVFoundation

/// La voz de Jarvis: las voces de macOS (las Premium o Mejoradas suenan mucho mejor; se bajan en
/// Ajustes del Sistema › Accesibilidad › Contenido leído › Voz del sistema › Gestionar voces).
final class Voz: NSObject, AVSpeechSynthesizerDelegate {
    private let sintetizador = AVSpeechSynthesizer()
    private var pendientes: [ObjectIdentifier: CheckedContinuation<Void, Never>] = [:]
    var alEmpezar: (() -> Void)?
    var alTerminar: (() -> Void)?

    override init() {
        super.init()
        sintetizador.delegate = self
    }

    func hablar(texto: String, idioma: String, femenina: Bool, tono: Double, ritmo: Double, vozId: String) async {
        let t = texto.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !t.isEmpty else { return }
        let u = AVSpeechUtterance(string: t)
        u.voice = Voz.elegir(idioma: idioma, femenina: femenina, vozId: vozId)
        u.pitchMultiplier = Float(max(0.5, min(2.0, tono)))
        u.rate = Float(max(0.3, min(0.68, Double(AVSpeechUtteranceDefaultSpeechRate) * ritmo)))
        u.postUtteranceDelay = 0.04
        await withCheckedContinuation { (c: CheckedContinuation<Void, Never>) in
            pendientes[ObjectIdentifier(u)] = c
            alEmpezar?()
            sintetizador.speak(u)
        }
    }

    func callar() {
        sintetizador.stopSpeaking(at: .immediate)
        let todas = pendientes; pendientes.removeAll()
        todas.values.forEach { $0.resume() }
        alTerminar?()
    }

    func speechSynthesizer(_ s: AVSpeechSynthesizer, didFinish u: AVSpeechUtterance) { termino(u) }
    func speechSynthesizer(_ s: AVSpeechSynthesizer, didCancel u: AVSpeechUtterance) { termino(u) }
    private func termino(_ u: AVSpeechUtterance) {
        DispatchQueue.main.async {
            if let c = self.pendientes.removeValue(forKey: ObjectIdentifier(u)) { c.resume() }
            if self.pendientes.isEmpty { self.alTerminar?() }
        }
    }

    // ── Elegir la mejor voz para cada IA ──
    private static func utiles() -> [AVSpeechSynthesisVoice] {
        AVSpeechSynthesisVoice.speechVoices().filter { v in
            !v.identifier.contains("eloquence") && !v.voiceTraits.contains(.isNoveltyVoice) && !v.voiceTraits.contains(.isPersonalVoice)
        }
    }
    static func elegir(idioma: String, femenina: Bool, vozId: String) -> AVSpeechSynthesisVoice? {
        if !vozId.isEmpty, let v = AVSpeechSynthesisVoice(identifier: vozId) { return v }
        let base = String(idioma.prefix(2))
        let candidatas = utiles().filter { $0.language.hasPrefix(base) }
        func puntos(_ v: AVSpeechSynthesisVoice) -> Int {
            var p = v.quality.rawValue * 10
            if v.language == idioma { p += 6 } else if idioma.hasPrefix("es") && v.language == "es-MX" { p += 4 }
            if (femenina && v.gender == .female) || (!femenina && v.gender == .male) { p += 25 }
            return p
        }
        return candidatas.max { puntos($0) < puntos($1) } ?? AVSpeechSynthesisVoice(language: idioma)
    }
    static func lista() -> [[String: Any]] {
        let idiomas = ["es", "en", "pt", "fr", "it", "de"]
        return utiles().filter { idiomas.contains(String($0.language.prefix(2))) }
            .sorted { ($0.language, -$0.quality.rawValue, $0.name) < ($1.language, -$1.quality.rawValue, $1.name) }
            .map { v in
                let pais = Locale(identifier: "es").localizedString(forRegionCode: String(v.language.suffix(2))) ?? v.language
                let calidad = v.quality == .premium ? " · premium" : v.quality == .enhanced ? " · mejorada" : ""
                let genero = v.gender == .female ? "mujer" : v.gender == .male ? "hombre" : ""
                return ["id": v.identifier, "etiqueta": "\(v.name) · \(pais)\(genero.isEmpty ? "" : " · " + genero)\(calidad)", "idioma": v.language,
                        "calidad": v.quality.rawValue, "genero": genero]
            }
    }
}
