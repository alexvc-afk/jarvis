import AVFoundation
import Speech

/// Los oídos de Jarvis en la Mac.
/// Motor principal: SpeechAnalyzer + SpeechTranscriber (macOS 26), el mismo que usan Notas y Notas de Voz.
/// En macOS 15 (y en las Mac con Intel que se quedaron ahí) usa solo el reconocedor viejo, que necesita el Dictado encendido.
/// Corre en la Mac y NO depende de que el Dictado o Siri estén encendidos.
/// Si el idioma no está en ese motor, cae al reconocedor viejo (SFSpeechRecognizer), que sí necesita el Dictado.
/// Dos modos: "orden" (escucha una frase y termina) y "vigilia" (escucha de fondo hasta oír el nombre de la IA).
final class Oido {
    enum Modo { case nada, orden, vigilia, despierta }
    private let motor = AVAudioEngine()
    private var reloj: Timer?
    private var continuacion: CheckedContinuation<[String: Any], Never>?
    private var modo: Modo = .nada
    private var ultimoTexto = ""
    private var ultimoCambio = Date()
    private var inicio = Date()
    private var espera: Double = 8
    private var generacion = 0
    private var intento = 0
    private var ultimoError = ""
    // Diagnóstico: ¿llega audio? ¿qué tan fuerte?
    private var bloques = 0
    private var nivelMax: Float = 0
    private var resultados = 0
    private var enviados = 0
    private var resultadosCrudos = 0
    private var cambiosRango = 0
    private var nivelConvMax: Float = 0
    private func convLlego(_ v: Float) { if v > nivelConvMax { nivelConvMax = v } }
    private func audioLlego(_ v: Float, _ envio: Bool = false) { bloques += 1; if envio { enviados += 1 }; if v > nivelMax { nivelMax = v } }
    /// Lo último que midió (para la prueba de oídos)
    var ultimoDiagnostico: [String: Any] { ["bloques": bloques, "enviados": enviados, "nivelMax": Double(nivelMax), "resultados": resultados, "crudos": resultadosCrudos, "rango": cambiosRango, "nivelConvertido": Double(nivelConvMax), "motor": usandoNuevo ? "nuevo" : "viejo"] }
    // Motor nuevo (SpeechAnalyzer)
    private var usandoNuevo = false
    // (se guardan como cierres, sin los tipos de macOS 26, para que la app abra en macOS 15 e Intel)
    private var cerrarEntrada: (() -> Void)?
    private var cancelarAnalizador: (() -> Void)?
    private var tareaResultados: Task<Void, Never>?
    private var finalizado = ""
    private var volatil = ""
    private var localesListos: [String: Locale] = [:]
    private var sinMotorNuevo: Set<String> = []
    // Motor viejo (SFSpeechRecognizer)
    private var peticion: SFSpeechAudioBufferRecognitionRequest?
    private var tarea: SFSpeechRecognitionTask?
    // Vigilia
    private var vigiliaActiva = false
    private var palabras: [[String]] = []
    private var idiomaVigilia = "es-US"
    private var pausada = false
    private var corteDespertar = 0

    var alParcial: ((String) -> Void)?
    var alNivel: ((Float) -> Void)?
    var alDespertar: ((String) -> Void)?
    var alPreparando: ((String) -> Void)?

    // ══════ Escuchar una orden ══════
    @MainActor func escuchar(idioma: String, espera: Double) async -> [String: Any] {
        if modo != .nada { detenerMotor(); modo = .nada }
        if let c = continuacion { continuacion = nil; c.resume(returning: ["error": "silencio"]) }
        modo = .orden
        self.espera = espera
        ultimoError = ""
        if let e = await arrancar(idioma: idioma) {
            if modo == .orden { modo = .nada; detenerMotor() }
            reanudarVigilia()
            return ["error": e]
        }
        guard modo == .orden else { return ["error": "silencio"] }   // la cancelaron mientras se preparaba
        return await withCheckedContinuation { (c: CheckedContinuation<[String: Any], Never>) in continuacion = c }
    }
    /// Termina ya (con lo que haya oído).
    func terminar() { if modo == .orden { terminarCon(ultimoTexto) } }
    /// Cancela sin hacer nada.
    func cancelar() {
        guard modo == .orden else { return }
        modo = .nada
        intento += 1
        detenerMotor()
        let c = continuacion; continuacion = nil
        c?.resume(returning: ["error": "silencio"])
        reanudarVigilia()
    }

    @MainActor private func arrancar(idioma: String) async -> String? {
        guard SFSpeechRecognizer.authorizationStatus() == .authorized else { return "falta el permiso de reconocimiento de voz" }
        intento += 1
        let mio = intento
        if #available(macOS 26.0, *), !sinMotorNuevo.contains(idioma) {
            let e = await arrancarNuevo(idioma: idioma, mio)
            if e == nil { return nil }
            anota("Oído: el motor nuevo no sirvió (\(e!)); pruebo el reconocedor viejo")
            guard mio == intento else { return nil }
        }
        return arrancarViejo(idioma: idioma)
    }

    // ══════ Motor nuevo: SpeechAnalyzer (macOS 26) ══════
    @available(macOS 26.0, *)
    @MainActor private func arrancarNuevo(idioma: String, _ mio: Int) async -> String? {
        var loc = localesListos[idioma]
        if loc == nil {
            guard let l = await SpeechTranscriber.supportedLocale(equivalentTo: Locale(identifier: idioma)) else {
                sinMotorNuevo.insert(idioma)
                return "el idioma \(idioma) no está en el motor nuevo"
            }
            let prueba = SpeechTranscriber(locale: l, transcriptionOptions: [], reportingOptions: [.volatileResults], attributeOptions: [])
            do {
                if let pedido = try await AssetInventory.assetInstallationRequest(supporting: [prueba]) {
                    anota("Oído: bajando el modelo de voz de Apple para \(l.identifier)")
                    alPreparando?("Preparando los oídos: macOS baja el modelo de voz una sola vez…")
                    try await pedido.downloadAndInstall()
                    anota("Oído: modelo de voz listo")
                    alPreparando?("Oídos listos.")
                }
            } catch { return "no pude preparar el modelo de voz (\(error.localizedDescription))" }
            localesListos[idioma] = l
            loc = l
        }
        guard mio == intento, let loc else { return nil }
        let estadoModelo = await AssetInventory.status(forModules: [SpeechTranscriber(locale: loc, transcriptionOptions: [], reportingOptions: [.volatileResults], attributeOptions: [])])
        let transcriptor = SpeechTranscriber(locale: loc, transcriptionOptions: [], reportingOptions: [.volatileResults, .fastResults], attributeOptions: [])
        let an = SpeechAnalyzer(modules: [transcriptor], options: SpeechAnalyzer.Options(priority: .userInitiated, modelRetention: .processLifetime))
        let mic = motor.inputNode
        let fMic = mic.outputFormat(forBus: 0)
        guard fMic.sampleRate > 0, fMic.channelCount > 0 else { return "no encuentro un micrófono" }
        guard let fDestino = await SpeechAnalyzer.bestAvailableAudioFormat(compatibleWith: [transcriptor], considering: fMic) else {
            return "el motor de voz no acepta el audio del micrófono"
        }
        let conv: AVAudioConverter? = (fMic == fDestino) ? nil : AVAudioConverter(from: fMic, to: fDestino)
        conv?.primeMethod = .none
        if fMic != fDestino && conv == nil { return "no pude convertir el audio del micrófono" }
        do { try await an.prepareToAnalyze(in: fDestino) } catch { anota("Oído: no pude precalentar el modelo (\(error.localizedDescription))") }
        guard mio == intento, modo != .nada else { await an.cancelAndFinishNow(); return nil }
        detenerMotor()
        generacion += 1
        let gen = generacion
        finalizado = ""; volatil = ""; ultimoTexto = ""
        bloques = 0; nivelMax = 0; resultados = 0; enviados = 0; resultadosCrudos = 0; cambiosRango = 0; nivelConvMax = 0
        await an.setVolatileRangeChangedHandler { [weak self] _, _, _ in DispatchQueue.main.async { self?.cambiosRango += 1 } }
        // Primero se suscribe a los resultados y DESPUÉS arranca el análisis (como en el ejemplo de Apple)
        tareaResultados = Task { @MainActor [weak self] in
            do {
                for try await r in transcriptor.results {
                    self?.resultadosCrudos += 1
                    self?.alResultadoNuevo(String(r.text.characters), final: r.isFinal, gen)
                }
            } catch {
                self?.alErrorNuevo(error, gen)
            }
        }
        let (flujo, cont) = AsyncStream.makeStream(of: AnalyzerInput.self)
        do { try await an.start(inputSequence: flujo) } catch {
            cont.finish(); tareaResultados?.cancel(); tareaResultados = nil
            return "el motor de voz no arrancó (\(error.localizedDescription))"
        }
        guard mio == intento, modo != .nada, gen == generacion else { cont.finish(); tareaResultados?.cancel(); await an.cancelAndFinishNow(); return nil }
        cerrarEntrada = { cont.finish() }
        cancelarAnalizador = { Task { await an.cancelAndFinishNow() } }
        usandoNuevo = true
        let esOrden = modo == .orden
        mic.removeTap(onBus: 0)
        mic.installTap(onBus: 0, bufferSize: 1024, format: fMic) { [weak self] buf, _ in
            var envio = false
            if let conv {
                if let b = Oido.convertir(buf, conv, fDestino) {
                    cont.yield(AnalyzerInput(buffer: b)); envio = true
                    let nc = Oido.nivelInt16(b)
                    DispatchQueue.main.async { self?.convLlego(nc) }
                }
            } else {
                cont.yield(AnalyzerInput(buffer: buf)); envio = true
            }
            let nivel = Oido.nivel(buf) ?? 0
            DispatchQueue.main.async { self?.audioLlego(nivel, envio); if esOrden { self?.alNivel?(nivel) } }
        }
        motor.prepare()
        do { try motor.start() } catch {
            mic.removeTap(onBus: 0)
            cont.finish(); cerrarEntrada = nil; cancelarAnalizador = nil
            tareaResultados?.cancel(); tareaResultados = nil
            await an.cancelAndFinishNow()
            return "no pude usar el micrófono (\(error.localizedDescription))"
        }
        anota("Oído: arranca \(modo) con el motor nuevo · \(loc.identifier) · mic \(fMic) → \(fDestino) · modelo \(estadoModelo) · espera \(espera) s")
        inicio = Date(); ultimoCambio = Date()
        empezarReloj()
        return nil
    }

    private static func convertir(_ b: AVAudioPCMBuffer, _ conv: AVAudioConverter, _ destino: AVAudioFormat) -> AVAudioPCMBuffer? {
        let razon = destino.sampleRate / b.format.sampleRate
        let capacidad = AVAudioFrameCount(Double(b.frameLength) * razon + 64)
        guard let salida = AVAudioPCMBuffer(pcmFormat: destino, frameCapacity: capacidad) else { return nil }
        var entregado = false
        var error: NSError?
        let estado = conv.convert(to: salida, error: &error) { _, est in
            if entregado { est.pointee = .noDataNow; return nil }
            entregado = true
            est.pointee = .haveData
            return b
        }
        if estado == .error || salida.frameLength == 0 { return nil }
        return salida
    }
    private static func nivel(_ b: AVAudioPCMBuffer) -> Float? {
        guard let datos = b.floatChannelData?[0] else { return nil }
        let n = Int(b.frameLength); guard n > 0 else { return nil }
        var s: Float = 0
        for i in 0..<n { s += datos[i] * datos[i] }
        return min(1, sqrt(s / Float(n)) * 14)
    }
    private static func nivelInt16(_ b: AVAudioPCMBuffer) -> Float {
        if let f = b.floatChannelData?[0] { let n = Int(b.frameLength); var s: Float = 0; for i in 0..<n { s += f[i] * f[i] }; return n > 0 ? min(1, sqrt(s / Float(n)) * 14) : 0 }
        guard let d = b.int16ChannelData?[0] else { return -1 }
        let n = Int(b.frameLength); guard n > 0 else { return 0 }
        var s: Float = 0
        for i in 0..<n { let v = Float(d[i]) / 32768; s += v * v }
        return min(1, sqrt(s / Float(n)) * 14)
    }
    private static func unir(_ a: String, _ b: String) -> String {
        if a.isEmpty { return b }
        if b.isEmpty { return a }
        if a.hasSuffix(" ") || b.hasPrefix(" ") { return a + b }
        return a + " " + b
    }

    private func alResultadoNuevo(_ t: String, final: Bool, _ gen: Int) {
        guard gen == generacion else { return }
        resultados += 1
        if final { finalizado = Oido.unir(finalizado, t); volatil = "" } else { volatil = t }
        let todo = Oido.unir(finalizado, volatil).replacingOccurrences(of: "  ", with: " ").trimmingCharacters(in: .whitespaces)
        if todo != ultimoTexto {
            ultimoTexto = todo; ultimoCambio = Date()
            switch modo {
            case .orden: alParcial?(todo)
            case .vigilia: revisarDespertar(todo)
            default: break
            }
        }
        // En vigilia no hace falta guardar todo lo que se dijo en la sala: solo las últimas palabras
        if final && modo == .vigilia {
            let ws = finalizado.split(separator: " ")
            if ws.count > 24 { finalizado = ws.suffix(12).joined(separator: " ") }
        }
    }
    private func alErrorNuevo(_ error: Error, _ gen: Int) {
        guard gen == generacion else { return }
        if error is CancellationError { return }
        let e = error as NSError
        anota("Oído: error del motor nuevo \(e.domain) \(e.code) «\(e.localizedDescription)» tras \(String(format: "%.1f", Date().timeIntervalSince(inicio))) s")
        switch modo {
        case .orden: terminarCon(ultimoTexto)
        case .despierta: despertarCon(ultimoTexto)
        case .vigilia: reiniciarVigilia(despues: 1.0)
        case .nada: break
        }
    }

    // ══════ Motor viejo: SFSpeechRecognizer (necesita el Dictado encendido) ══════
    private func arrancarViejo(idioma: String) -> String? {
        guard let r = SFSpeechRecognizer(locale: Locale(identifier: idioma)) ?? SFSpeechRecognizer(), r.isAvailable else {
            anota("Oído: reconocedor viejo no disponible para \(idioma)")
            return "el reconocimiento de voz no está disponible ahora"
        }
        detenerMotor()
        let p = SFSpeechAudioBufferRecognitionRequest()
        p.shouldReportPartialResults = true
        if r.supportsOnDeviceRecognition { p.requiresOnDeviceRecognition = true }
        p.addsPunctuation = modo == .orden
        p.taskHint = modo == .orden ? .dictation : .search
        let mic = motor.inputNode
        let formato = mic.outputFormat(forBus: 0)
        guard formato.sampleRate > 0, formato.channelCount > 0 else { return "no encuentro un micrófono" }
        mic.removeTap(onBus: 0)
        let esOrden = modo == .orden
        mic.installTap(onBus: 0, bufferSize: 1024, format: formato) { [weak self] buf, _ in
            p.append(buf)
            let nivel = Oido.nivel(buf) ?? 0
            DispatchQueue.main.async { self?.audioLlego(nivel); if esOrden { self?.alNivel?(nivel) } }
        }
        motor.prepare()
        do { try motor.start() } catch {
            mic.removeTap(onBus: 0)
            return "no pude usar el micrófono (\(error.localizedDescription))"
        }
        peticion = p
        usandoNuevo = false
        generacion += 1
        let gen = generacion
        inicio = Date(); ultimoCambio = Date(); ultimoTexto = ""
        bloques = 0; nivelMax = 0; resultados = 0
        anota("Oído: arranca \(modo) con el reconocedor viejo · \(r.locale.identifier) · espera \(espera) s")
        tarea = r.recognitionTask(with: p) { [weak self] res, err in
            DispatchQueue.main.async { self?.resultadoViejo(res, err, gen) }
        }
        empezarReloj()
        return nil
    }

    private func resultadoViejo(_ res: SFSpeechRecognitionResult?, _ err: Error?, _ gen: Int) {
        guard gen == generacion else { return }
        if let res {
            let t = res.bestTranscription.formattedString
            if t != ultimoTexto {
                ultimoTexto = t; ultimoCambio = Date()
                switch modo {
                case .orden: alParcial?(t)
                case .vigilia: revisarDespertar(t)
                default: break
                }
            }
            if res.isFinal {
                switch modo {
                case .orden: terminarCon(t)
                case .despierta: despertarCon(t)
                case .vigilia: reiniciarVigilia(despues: 0)
                default: break
                }
            }
        }
        if let e = err as NSError? {
            anota("Oído: error \(e.domain) \(e.code) «\(e.localizedDescription)» tras \(String(format: "%.1f", Date().timeIntervalSince(inicio))) s · oído «\(ultimoTexto)»")
            if (e.domain == "kLSRErrorDomain" && e.code == 201) || (e.domain == "kAFAssistantErrorDomain" && (e.code == 1101 || e.code == 1700)) {
                ultimoError = "el Dictado de macOS está apagado: actívalo en Ajustes del Sistema › Teclado › Dictado"
            }
        }
        if err != nil && (res == nil || res?.isFinal == false) {
            switch modo {
            case .orden: terminarCon(ultimoTexto)
            case .despierta: despertarCon(ultimoTexto)
            case .vigilia: reiniciarVigilia(despues: ultimoError.isEmpty ? 1.0 : 30)
            default: break
            }
        }
    }

    // ══════ Tiempos ══════
    private func empezarReloj() {
        reloj?.invalidate()
        reloj = Timer.scheduledTimer(withTimeInterval: 0.2, repeats: true) { [weak self] _ in self?.revisarTiempo() }
    }
    private func revisarTiempo() {
        let ya = Date()
        switch modo {
        case .orden:
            if ultimoTexto.isEmpty && ya.timeIntervalSince(inicio) > espera { terminarCon("") }
            else if !ultimoTexto.isEmpty && ya.timeIntervalSince(ultimoCambio) > 1.5 { terminarCon(ultimoTexto) }
            else if ya.timeIntervalSince(inicio) > 30 { terminarCon(ultimoTexto) }
        case .despierta:
            if ya.timeIntervalSince(ultimoCambio) > 1.4 { despertarCon(ultimoTexto) }
        case .vigilia:
            // el reconocedor viejo dura ~1 minuto; el nuevo aguanta mucho más, pero se renueva de vez en cuando
            if ya.timeIntervalSince(inicio) > (usandoNuevo ? 240 : 50) { reiniciarVigilia(despues: 0) }
        case .nada: break
        }
    }

    private func terminarCon(_ t: String) {
        guard modo == .orden else { return }
        anota("Oído: termina tras \(String(format: "%.1f", Date().timeIntervalSince(inicio))) s con «\(t)» · audio: \(bloques) bloques (\(enviados) enviados), nivel máx \(String(format: "%.2f", nivelMax)), \(resultados) resultados (\(resultadosCrudos) crudos), nivel convertido \(String(format: "%.2f", nivelConvMax)), cambios de rango \(cambiosRango)")
        modo = .nada
        detenerMotor()
        let c = continuacion; continuacion = nil
        let limpio = t.trimmingCharacters(in: .whitespacesAndNewlines)
        c?.resume(returning: limpio.isEmpty ? ["error": ultimoError.isEmpty ? "silencio" : ultimoError] : ["texto": limpio])
        reanudarVigilia()
    }

    private func detenerMotor() {
        reloj?.invalidate(); reloj = nil
        generacion += 1
        if motor.isRunning { motor.stop() }
        motor.inputNode.removeTap(onBus: 0)
        // nuevo
        cerrarEntrada?(); cerrarEntrada = nil
        tareaResultados?.cancel(); tareaResultados = nil
        if let c = cancelarAnalizador { cancelarAnalizador = nil; c() }
        // viejo
        peticion?.endAudio()
        tarea?.cancel()
        tarea = nil; peticion = nil
    }

    // ══════ Vigilia: oír el nombre de la IA ══════
    func vigilia(activa: Bool, palabras: [String], idioma: String) {
        vigiliaActiva = activa
        self.palabras = palabras.map { normalizar($0).split(separator: " ").map(String.init) }.filter { !$0.isEmpty }
        idiomaVigilia = idioma
        anota("Vigilia \(activa ? "encendida" : "apagada") con \(palabras.prefix(3))")
        if activa { if modo == .vigilia { reiniciarVigilia(despues: 0) } else { reanudarVigilia() } }
        else if modo == .vigilia || modo == .despierta { modo = .nada; intento += 1; detenerMotor() }
    }
    /// Mientras Jarvis habla, no escucha (para no oírse a sí mismo).
    func pausar(_ p: Bool) {
        pausada = p
        if p { if modo == .vigilia { modo = .nada; intento += 1; detenerMotor() } }
        else { DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { [weak self] in self?.reanudarVigilia() } }
    }
    private func reanudarVigilia() {
        guard vigiliaActiva, !pausada, modo == .nada, !palabras.isEmpty else { return }
        modo = .vigilia
        let idioma = idiomaVigilia
        Task { @MainActor [weak self] in
            guard let self else { return }
            if let e = await self.arrancar(idioma: idioma) {
                anota("Vigilia no arrancó: \(e)")
                if self.modo == .vigilia { self.modo = .nada }
            }
        }
    }
    private func reiniciarVigilia(despues: Double) {
        guard modo == .vigilia else { return }
        modo = .nada
        intento += 1
        detenerMotor()
        if despues <= 0 { reanudarVigilia() }
        else { DispatchQueue.main.asyncAfter(deadline: .now() + despues) { [weak self] in self?.reanudarVigilia() } }
    }
    private func revisarDespertar(_ t: String) {
        let ws = normalizar(t).split(separator: " ").map(String.init)
        for i in 0..<ws.count {
            for p in palabras where i + p.count <= ws.count && Array(ws[i..<(i + p.count)]) == p {
                corteDespertar = i + p.count
                modo = .despierta          // oyó su nombre: espera a que termines la frase
                ultimoCambio = Date()
                return
            }
        }
    }
    private func despertarCon(_ t: String) {
        guard modo == .despierta else { return }
        modo = .nada
        intento += 1
        detenerMotor()
        let original = t.split(separator: " ").map(String.init)
        let resto = original.count > corteDespertar ? original[corteDespertar...].joined(separator: " ") : ""
        let limpio = resto.trimmingCharacters(in: CharacterSet(charactersIn: " ,.;:¡!¿?"))
        anota("Despertó; resto: «\(limpio)»")
        alDespertar?(limpio)
        DispatchQueue.main.asyncAfter(deadline: .now() + 2.5) { [weak self] in self?.reanudarVigilia() }
    }
}
