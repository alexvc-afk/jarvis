import Foundation
#if arch(arm64)
import FoundationModels        // en la parte Intel de la app ni se incluye: Apple Intelligence no existe ahí
#endif

/// El cerebro: el modelo de Apple Intelligence que vive en la Mac (gratis, privado y sin internet).
/// Solo existe en Macs con chip M y macOS 26 o más nuevo. En una Mac con Intel (o con macOS más viejo)
/// no hay cerebro: Jarvis sigue funcionando con sus comandos.
final class CerebroMac {
    private var sesion: AnyObject?      // LanguageModelSession (macOS 26); se guarda sin tipo para que la app abra en macOS 15
    private var clave = ""

    static var esIntel: Bool {
        #if arch(x86_64)
        return true
        #else
        return false
        #endif
    }

    func estado() -> (Bool, String) {
        #if arch(arm64)
        guard #available(macOS 26.0, *) else { return (false, "macos_viejo") }
        return estado26()
        #else
        return (false, "intel")
        #endif
    }
    #if arch(arm64)
    @available(macOS 26.0, *)
    private func estado26() -> (Bool, String) {
        switch SystemLanguageModel.default.availability {
        case .available: return (true, "")
        case .unavailable(let motivo):
            switch motivo {
            case .deviceNotEligible: return (false, CerebroMac.esIntel ? "intel" : "no_compatible")
            case .appleIntelligenceNotEnabled: return (false, "apagado")
            case .modelNotReady: return (false, "descargando")
            @unknown default: return (false, "no_disponible")
            }
        }
    }
    #endif

    func olvidar() { sesion = nil; clave = "" }

    /// Responde mostrando el texto mientras lo escribe (alParcial recibe el texto acumulado).
    func responder(texto: String, sistema: String, clave nueva: String, reiniciar: Bool, alParcial: @escaping (String) -> Void) async -> [String: Any] {
        #if arch(arm64)
        if #available(macOS 26.0, *) {
            return await responder26(texto: texto, sistema: sistema, clave: nueva, reiniciar: reiniciar, alParcial: alParcial)
        }
        #endif
        let (_, motivo) = estado()
        return ["error": "esta Mac no tiene Apple Intelligence (\(motivo))", "codigo": motivo]
    }

    #if arch(arm64)
    @available(macOS 26.0, *)
    private func responder26(texto: String, sistema: String, clave nueva: String, reiniciar: Bool, alParcial: @escaping (String) -> Void) async -> [String: Any] {
        let (ok, motivo) = estado26()
        guard ok else { return ["error": "Apple Intelligence no está listo (\(motivo))", "codigo": motivo] }
        if reiniciar || sesion == nil || nueva != clave {
            sesion = LanguageModelSession(instructions: sistema)
            clave = nueva
        }
        guard let s = sesion as? LanguageModelSession else { return ["error": "sin sesión"] }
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
    #endif
}
