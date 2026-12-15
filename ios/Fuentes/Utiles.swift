import Foundation
import os

private let bitacora = Logger(subsystem: "com.jarvis.ios", category: "app")

/// Deja una línea en el registro del sistema (se ve con: log show --predicate 'subsystem == "com.jarvis.ios"').
func anota(_ s: String) {
    bitacora.notice("\(s, privacy: .public)")
}

/// Minúsculas, sin tildes ni signos: "¡Abre Configuración!" → "abre configuracion".
func normalizar(_ t: String) -> String {
    let s = t.lowercased().folding(options: [.diacriticInsensitive], locale: Locale(identifier: "es"))
    let limpio = String(s.unicodeScalars.map { CharacterSet.alphanumerics.contains($0) ? Character($0) : " " })
    return limpio.split(separator: " ").joined(separator: " ")
}

/// Convierte cualquier valor de Swift (diccionarios, listas, textos, números) en JSON para JavaScript.
func aJSON(_ v: Any) -> String {
    if v is String || v is NSNumber {
        if let d = try? JSONSerialization.data(withJSONObject: v, options: [.fragmentsAllowed]), let s = String(data: d, encoding: .utf8) { return s }
        return "null"
    }
    guard JSONSerialization.isValidJSONObject(v), let d = try? JSONSerialization.data(withJSONObject: v), let s = String(data: d, encoding: .utf8) else { return "{}" }
    return s
}

/// Lo guardado (ajustes y día a día) vive en Application Support/Jarvis/estado.json (dentro de la app)
enum Almacen {
    static var carpeta: URL {
        let u = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0].appendingPathComponent("Jarvis", isDirectory: true)
        try? FileManager.default.createDirectory(at: u, withIntermediateDirectories: true)
        return u
    }
    static var archivo: URL { carpeta.appendingPathComponent("estado.json") }
    static func leer() -> [String: Any] {
        guard let d = try? Data(contentsOf: archivo), let o = try? JSONSerialization.jsonObject(with: d) as? [String: Any] else { return [:] }
        return o
    }
    static func escribir(_ s: String) {
        guard !s.isEmpty, (try? JSONSerialization.jsonObject(with: Data(s.utf8))) != nil else { return }
        try? s.write(to: archivo, atomically: true, encoding: .utf8)
    }
}

extension Dictionary where Key == String, Value == Any {
    func texto(_ k: String, _ d: String = "") -> String { (self[k] as? String) ?? d }
    func numero(_ k: String, _ d: Double = 0) -> Double { (self[k] as? NSNumber)?.doubleValue ?? d }
    func entero(_ k: String) -> Int? { (self[k] as? NSNumber)?.intValue }
    func si(_ k: String, _ d: Bool = false) -> Bool { (self[k] as? NSNumber)?.boolValue ?? d }
    func lista(_ k: String) -> [String] { (self[k] as? [Any])?.compactMap { $0 as? String } ?? [] }
}
