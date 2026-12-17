import Foundation
#if canImport(llama)
import llama
#endif

/// Cerebros locales para la Mac (para las que no tienen Apple Intelligence, como las Intel, o si prefieres otro):
/// modelos Qwen3 en formato GGUF que corren con llama.cpp en la propia Mac, sin internet después de bajarlos.
/// Son los mismos que en el iPhone y Android: rápido (0.6B), listo (1.7B) y experto (4B).
/// En chip M usa la GPU (Metal); en Intel, solo el procesador. Si no lo usas en 10 minutos, se suelta de la memoria.
final class CerebroLocal: NSObject, URLSessionDownloadDelegate {
    struct Modelo { let id, nombre, detalle, url: String; let bytes: Int64; let ramMinima: Double }
    static let MODELOS: [Modelo] = [
        Modelo(id: "cerebro_ligero", nombre: "Cerebro rápido", detalle: "Qwen3 0.6B · para cualquier Mac, también Intel",
               url: "https://huggingface.co/unsloth/Qwen3-0.6B-GGUF/resolve/main/Qwen3-0.6B-Q4_K_M.gguf", bytes: 396_705_472, ramMinima: 0),
        Modelo(id: "cerebro_mejor", nombre: "Cerebro listo", detalle: "Qwen3 1.7B · más listo; en Intel contesta más lento",
               url: "https://huggingface.co/unsloth/Qwen3-1.7B-GGUF/resolve/main/Qwen3-1.7B-Q4_K_M.gguf", bytes: 1_107_409_472, ramMinima: 7.5),
        Modelo(id: "cerebro_experto", nombre: "Cerebro experto", detalle: "Qwen3 4B · para Mac con 16 GB de RAM; en Intel es lento",
               url: "https://huggingface.co/unsloth/Qwen3-4B-Instruct-2507-GGUF/resolve/main/Qwen3-4B-Instruct-2507-Q4_K_M.gguf", bytes: 2_497_281_120, ramMinima: 15.0),
    ]
    static var motorIncluido: Bool {
        #if canImport(llama)
        return true
        #else
        return false
        #endif
    }

    /// (id, bytes bajados, bytes totales)
    var alProgreso: ((String, Int64, Int64) -> Void)?
    private var tareas: [String: URLSessionDownloadTask] = [:]
    private var alTerminar: [String: (String, Bool, String) -> Void] = [:]
    private lazy var sesionRed = URLSession(configuration: .default, delegate: self, delegateQueue: .main)
    private var ultimoAviso: [String: Date] = [:]

    // ══════ Archivos ══════
    static var carpeta: URL {
        var u = Almacen.carpeta.appendingPathComponent("modelos", isDirectory: true)
        try? FileManager.default.createDirectory(at: u, withIntermediateDirectories: true)
        var v = URLResourceValues(); v.isExcludedFromBackup = true   // pesan mucho: no van a Time Machine
        try? u.setResourceValues(v)
        return u
    }
    static func archivo(_ id: String) -> URL { carpeta.appendingPathComponent(id + ".gguf") }
    static func listo(_ id: String) -> Bool { FileManager.default.fileExists(atPath: archivo(id).path) }

    func estado() -> [String: Any] {
        var l: [[String: Any]] = []
        for m in Self.MODELOS {
            l.append(["id": m.id, "nombre": m.nombre, "detalle": m.detalle, "mb": Int(m.bytes / 1_000_000), "ramMinima": m.ramMinima,
                      "listo": Self.listo(m.id), "descargando": tareas[m.id] != nil])
        }
        return ["modelos": l, "motor": Self.motorIncluido, "cargado": cargadoId ?? ""]
    }

    // ══════ Descargas ══════
    func bajar(_ id: String, alFin: @escaping (String, Bool, String) -> Void) {
        guard let m = Self.MODELOS.first(where: { $0.id == id }), let u = URL(string: m.url) else { alFin(id, false, "No conozco ese cerebro."); return }
        if Self.listo(id) { alFin(id, true, "Ya estaba listo."); return }
        if tareas[id] != nil { return }
        let t = sesionRed.downloadTask(with: u)
        t.taskDescription = id
        tareas[id] = t
        alTerminar[id] = alFin
        t.resume()
        anota("Bajando \(id) (\(m.bytes / 1_000_000) MB)")
    }
    func cancelar(_ id: String) {
        tareas.removeValue(forKey: id)?.cancel()
        if let f = alTerminar.removeValue(forKey: id) { f(id, false, "Descarga cancelada.") }
    }
    func borrar(_ id: String) {
        if cargadoId == id { descargar() }
        try? FileManager.default.removeItem(at: Self.archivo(id))
    }
    func urlSession(_ s: URLSession, downloadTask t: URLSessionDownloadTask, didWriteData b: Int64, totalBytesWritten hecho: Int64, totalBytesExpectedToWrite total: Int64) {
        guard let id = t.taskDescription else { return }
        let ahora = Date()
        if let u = ultimoAviso[id], ahora.timeIntervalSince(u) < 0.4 { return }
        ultimoAviso[id] = ahora
        let tot = total > 0 ? total : (Self.MODELOS.first { $0.id == id }?.bytes ?? 0)
        alProgreso?(id, hecho, tot)
    }
    func urlSession(_ s: URLSession, downloadTask t: URLSessionDownloadTask, didFinishDownloadingTo lugar: URL) {
        guard let id = t.taskDescription else { return }
        let destino = Self.archivo(id)
        var ok = false, msj = ""
        if let r = t.response as? HTTPURLResponse, r.statusCode != 200 {
            msj = "El servidor respondió \(r.statusCode)."
        } else {
            try? FileManager.default.removeItem(at: destino)
            do { try FileManager.default.moveItem(at: lugar, to: destino); ok = true; msj = "Listo." }
            catch { msj = "No pude guardar el archivo: \(error.localizedDescription)" }
        }
        tareas[id] = nil
        anota("Descarga de \(id): \(msj)")
        alTerminar.removeValue(forKey: id)?(id, ok, msj)
    }
    func urlSession(_ s: URLSession, task t: URLSessionTask, didCompleteWithError e: Error?) {
        guard let e, let id = t.taskDescription, tareas[id] != nil else { return }
        tareas[id] = nil
        let msj = (e as NSError).code == NSURLErrorCancelled ? "Descarga cancelada." : "Se cortó la descarga: \(e.localizedDescription)"
        alTerminar.removeValue(forKey: id)?(id, false, msj)
    }

    // ══════ Pensar ══════
    private var cargadoId: String?
    private var historial: [(String, String)] = []   // (rol, texto)
    private var clave = ""
    private var ocupado = false
    #if canImport(llama)
    private var modelo: OpaquePointer?
    private var contexto: OpaquePointer?
    private var enMemoria: [llama_token] = []      // lo que ya está en la memoria del modelo (para no volver a leerlo)
    private static var iniciado = false
    #endif

    func olvidar() { historial = []; clave = "" }
    /// Suelta el modelo de la memoria (se vuelve a cargar al próximo mensaje, tarda unos segundos).
    func soltarSiNoSeUsa() { if !ocupado { descargar() } }
    /// Si no se usa en 10 minutos, se suelta solo (una Mac de 8 GB lo agradece).
    private var reposo: DispatchWorkItem?
    private func programarReposo() {
        reposo?.cancel()
        let t = DispatchWorkItem { [weak self] in
            guard let self, !self.ocupado, self.cargadoId != nil else { return }
            anota("Cerebro local suelto por no usarse")
            self.descargar()
        }
        reposo = t
        DispatchQueue.main.asyncAfter(deadline: .now() + 600, execute: t)
    }

    private func descargar() {
        #if canImport(llama)
        if let c = contexto { llama_free(c) }
        if let m = modelo { llama_model_free(m) }
        contexto = nil; modelo = nil; enMemoria = []
        #endif
        cargadoId = nil
    }

    /// Elige el cerebro local listo más grande que quepa en esta Mac.
    private func elegido() -> String? {
        let ram = Double(ProcessInfo.processInfo.physicalMemory) / 1_073_741_824
        return Self.MODELOS.reversed().first { Self.listo($0.id) && ram >= $0.ramMinima }?.id ?? Self.MODELOS.first { Self.listo($0.id) }?.id
    }

    func responder(texto: String, sistema: String, clave nueva: String, reiniciar: Bool, maxTokens: Int, preferido: String = "", alParcial: @escaping (String) -> Void) async -> [String: Any] {
        #if canImport(llama)
        guard let id = (preferido.isEmpty ? nil : (Self.listo(preferido) ? preferido : nil)) ?? elegido() else {
            return ["error": "No hay ningún cerebro local bajado.", "codigo": "sin_modelo"]
        }
        if ocupado { return ["error": "todavía estoy pensando lo anterior"] }
        ocupado = true
        defer { ocupado = false; programarReposo() }
        if reiniciar || nueva != clave { historial = []; clave = nueva }
        historial.append(("user", texto))
        let prompt = Self.chatml(sistema: sistema, historial: historial)
        let resultado: Result<String, Error> = await Task.detached(priority: .userInitiated) { [self] in
            do { return .success(try self.generar(id: id, prompt: prompt, maxTokens: maxTokens, alParcial: alParcial)) }
            catch { return .failure(error) }
        }.value
        switch resultado {
        case .success(let r):
            historial.append(("assistant", r))
            if historial.count > 48 { historial.removeFirst(historial.count - 48) }
            return ["texto": r]
        case .failure(let e):
            historial.removeLast()
            enMemoria = []
            return ["error": e.localizedDescription]
        }
        #else
        return ["error": "Esta versión no trae el motor de cerebros locales.", "codigo": "sin_motor"]
        #endif
    }

    /// Qwen3 usa el formato ChatML. El bloque <think> vacío le dice que responda sin "pensar en voz alta" (más rápido).
    static func chatml(sistema: String, historial: [(String, String)]) -> String {
        var s = "<|im_start|>system\n\(sistema)<|im_end|>\n"
        for (rol, t) in historial { s += "<|im_start|>\(rol)\n\(t)<|im_end|>\n" }
        s += "<|im_start|>assistant\n<think>\n\n</think>\n\n"
        return s
    }

    #if canImport(llama)
    struct Falla: LocalizedError { let errorDescription: String? ; init(_ s: String) { errorDescription = s } }

    private func cargar(_ id: String) throws {
        if cargadoId == id, contexto != nil { return }
        descargar()
        if !Self.iniciado { llama_backend_init(); Self.iniciado = true }
        var mp = llama_model_default_params()
        #if arch(arm64)
        mp.n_gpu_layers = 99          // chip M: todo en la GPU (Metal)
        let cargado = llama_model_load_from_file(Self.archivo(id).path, mp)
        #else
        // Intel: solo el procesador (la GPU integrada no sirve para esto)
        mp.n_gpu_layers = 0
        var soloCPU: [ggml_backend_dev_t?] = [ggml_backend_dev_by_type(GGML_BACKEND_DEVICE_TYPE_CPU), nil]
        let cargado = soloCPU.withUnsafeMutableBufferPointer { p -> OpaquePointer? in
            mp.devices = p.baseAddress
            return llama_model_load_from_file(Self.archivo(id).path, mp)
        }
        #endif
        guard let m = cargado else { throw Falla("No pude abrir el cerebro (el archivo puede estar dañado: bórralo y bájalo de nuevo).") }
        var cp = llama_context_default_params()
        cp.n_ctx = 4096
        cp.n_batch = 512
        let hilos = Self.nucleosFisicos()
        cp.n_threads = Int32(max(2, min(8, hilos)))
        cp.n_threads_batch = cp.n_threads
        #if !arch(arm64)
        cp.offload_kqv = false
        cp.op_offload = false
        #endif
        guard let c = llama_init_from_model(m, cp) else { llama_model_free(m); throw Falla("No hay memoria suficiente para este cerebro.") }
        modelo = m; contexto = c; cargadoId = id; enMemoria = []
        anota("Cerebro local cargado: \(id) · \(cp.n_threads) hilos")
    }

    /// Núcleos de verdad (en chip M, los de rendimiento): llama.cpp va mejor con uno por núcleo.
    static func nucleosFisicos() -> Int {
        func leer(_ nombre: String) -> Int {
            var v: Int32 = 0; var t = MemoryLayout<Int32>.size
            return sysctlbyname(nombre, &v, &t, nil, 0) == 0 ? Int(v) : 0
        }
        let rendimiento = leer("hw.perflevel0.physicalcpu")
        if rendimiento > 0 { return rendimiento }
        let fisicos = leer("hw.physicalcpu")
        return fisicos > 0 ? fisicos : max(2, ProcessInfo.processInfo.activeProcessorCount / 2)
    }

    private func tokens(_ texto: String, _ vocab: OpaquePointer) -> [llama_token] {
        let n = Int32(texto.utf8.count) + 16
        var buf = [llama_token](repeating: 0, count: Int(n))
        let k = llama_tokenize(vocab, texto, Int32(texto.utf8.count), &buf, n, true, true)
        return k > 0 ? Array(buf.prefix(Int(k))) : []
    }

    private func generar(id: String, prompt: String, maxTokens: Int, alParcial: @escaping (String) -> Void) throws -> String {
        try cargar(id)
        guard let m = modelo, let c = contexto, let vocab = llama_model_get_vocab(m) else { throw Falla("sin modelo") }
        var nuevos = tokens(prompt, vocab)
        let limite = Int(llama_n_ctx(c)) - maxTokens - 8
        if nuevos.count > limite { throw Falla("conversación muy larga") }
        // Reutiliza lo que ya está en memoria (el sistema y los turnos anteriores)
        var comun = 0
        while comun < min(enMemoria.count, nuevos.count) - 1 && enMemoria[comun] == nuevos[comun] { comun += 1 }
        let mem = llama_get_memory(c)
        if comun < enMemoria.count { _ = llama_memory_seq_rm(mem, 0, Int32(comun), -1) }
        enMemoria = Array(enMemoria.prefix(comun))
        var resto = Array(nuevos[comun...])
        // Lee el resto del mensaje en tandas
        var i = 0
        while i < resto.count {
            let fin = min(i + 512, resto.count)
            let r = resto[i..<fin].withUnsafeBufferPointer { p -> Int32 in
                let lote = llama_batch_get_one(UnsafeMutablePointer(mutating: p.baseAddress), Int32(fin - i))
                return llama_decode(c, lote)
            }
            if r != 0 { llama_memory_clear(mem, true); enMemoria = []; throw Falla("el cerebro no pudo leer el mensaje (\(r))") }
            i = fin
        }
        enMemoria += resto
        resto = []
        nuevos = []
        // Escribe la respuesta palabra por palabra
        let cadena = llama_sampler_chain_init(llama_sampler_chain_default_params())
        defer { llama_sampler_free(cadena) }
        llama_sampler_chain_add(cadena, llama_sampler_init_top_k(20))
        llama_sampler_chain_add(cadena, llama_sampler_init_top_p(0.8, 1))
        llama_sampler_chain_add(cadena, llama_sampler_init_temp(0.7))
        llama_sampler_chain_add(cadena, llama_sampler_init_dist(UInt32.random(in: 1...UInt32.max)))
        var bytes: [UInt8] = []
        var texto = ""
        var ultimoEnvio = Date.distantPast
        for _ in 0..<maxTokens {
            var t = llama_sampler_sample(cadena, c, -1)
            if llama_vocab_is_eog(vocab, t) { break }
            var pieza = [CChar](repeating: 0, count: 64)
            let n = llama_token_to_piece(vocab, t, &pieza, 64, 0, false)
            if n > 0 { bytes += pieza.prefix(Int(n)).map { UInt8(bitPattern: $0) } }
            if let s = String(bytes: bytes, encoding: .utf8) { texto = s }   // espera a tener caracteres completos (tildes, ñ)
            let r = llama_decode(c, llama_batch_get_one(&t, 1))
            enMemoria.append(t)
            if r != 0 { break }
            if texto.contains("<|im_end|>") { break }
            if Date().timeIntervalSince(ultimoEnvio) > 0.12 {
                ultimoEnvio = Date()
                let parcial = Self.limpio(texto)
                DispatchQueue.main.async { alParcial(parcial) }
            }
        }
        // La memoria queda con todo lo dicho: el próximo mensaje solo lee lo que cambió
        return Self.limpio(texto)
    }
    #endif

    static func limpio(_ t: String) -> String {
        var s = t
        if let r = s.range(of: "<|im_end|>") { s = String(s[..<r.lowerBound]) }
        if let a = s.range(of: "<think>"), let b = s.range(of: "</think>") , a.lowerBound < b.upperBound { s.removeSubrange(a.lowerBound..<b.upperBound) }
        return s.trimmingCharacters(in: .whitespacesAndNewlines)
    }
}
