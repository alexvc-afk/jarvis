import Foundation
import FoundationModels

/// El cerebro: el modelo de Apple Intelligence que vive en el iPhone (gratis, privado y sin internet).
final class CerebroApple {
    private var sesion: LanguageModelSession?
    private var clave = ""

    func estado() -> (Bool, String) {
        switch SystemLanguageModel.default.availability {
        case .available: return (true, "")
        case .unavailable(let motivo):
            switch motivo {
            case .deviceNotEligible: return (false, "no_compatible")
            case .appleIntelligenceNotEnabled: return (false, "apagado")
            case .modelNotReady: return (false, "descargando")
            @unknown default: return (false, "no_disponible")
            }
        }
    }

    func olvidar() { sesion = nil; clave = "" }

    /// Responde mostrando el texto mientras lo escribe (alParcial recibe el texto acumulado).
    func responder(texto: String, sistema: String, clave nueva: String, reiniciar: Bool, alParcial: @escaping (String) -> Void) async -> [String: Any] {
        let (ok, motivo) = estado()
        guard ok else { return ["error": "Apple Intelligence no está listo (\(motivo))", "codigo": motivo] }
        if reiniciar || sesion == nil || nueva != clave {
            sesion = LanguageModelSession(instructions: sistema)
            clave = nueva
        }
        guard let s = sesion else { return ["error": "sin sesión"] }
        if s.isResponding { return ["error": "todavía estoy pensando lo anterior"] }
        do {
            var ultimo = ""
            for try await parcial in s.streamResponse(to: texto) {
                ultimo = parcial.content
                alParcial(ultimo)
            }
            return ["texto": ultimo]
        } catch let e as LanguageModelSession.GenerationError {
            sesion = nil
            switch e {
            case .exceededContextWindowSize: return ["error": "conversación muy larga", "codigo": "contexto"]
            case .guardrailViolation: return ["error": "seguridad", "codigo": "seguridad"]
            case .unsupportedLanguageOrLocale: return ["error": "idioma no soportado", "codigo": "idioma"]
            default: return ["error": e.localizedDescription]
            }
        } catch {
            sesion = nil
            return ["error": error.localizedDescription]
        }
    }
}
