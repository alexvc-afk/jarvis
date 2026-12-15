import UIKit
import AudioToolbox
import UserNotifications

/// Recordatorios, temporizadores y alarmas: el iPhone los muestra aunque Jarvis esté cerrado,
/// y si Jarvis está abierto, además los dice en voz alta.
final class Avisos {
    var alLlegar: ((Int) -> Void)?
    private var relojes: [Int: Timer] = [:]
    private var alarma: Timer?

    func permitido() async -> Bool {
        let s = await UNUserNotificationCenter.current().notificationSettings()
        return s.authorizationStatus == .authorized || s.authorizationStatus == .provisional
    }
    func pedir() async -> Bool {
        (try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge])) ?? false
    }

    func programar(id: Int, cuando: Double, titulo: String, texto: String, tipo: String) {
        cancelar(id)
        let fecha = Date(timeIntervalSince1970: cuando / 1000)
        let t = Timer(fire: fecha, interval: 0, repeats: false) { [weak self] _ in self?.llego(id, tipo) }
        RunLoop.main.add(t, forMode: .common)
        relojes[id] = t
        let c = UNMutableNotificationContent()
        c.title = titulo
        c.body = texto
        c.sound = tipo == "alarma" ? .defaultCritical : .default
        c.interruptionLevel = tipo == "recordatorio" ? .active : .timeSensitive
        let disparo = UNTimeIntervalNotificationTrigger(timeInterval: max(1, fecha.timeIntervalSinceNow), repeats: false)
        UNUserNotificationCenter.current().add(UNNotificationRequest(identifier: "aviso-\(id)", content: c, trigger: disparo)) { e in
            if let e { anota("Aviso \(id) no se programó: \(e)") }
        }
    }
    func cancelar(_ id: Int) {
        relojes.removeValue(forKey: id)?.invalidate()
        UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: ["aviso-\(id)"])
    }
    private func llego(_ id: Int, _ tipo: String) {
        relojes[id] = nil
        // Con Jarvis abierto la notificación ya suena; aquí solo se repite el timbre de alarmas y temporizadores
        if UIApplication.shared.applicationState == .active {
            if tipo == "alarma" { sonarAlarma(veces: 12) } else if tipo == "temporizador" { sonarAlarma(veces: 4) }
        }
        alLlegar?(id)
    }
    private func sonarAlarma(veces: Int) {
        pararAlarma()
        var n = 0
        alarma = Timer.scheduledTimer(withTimeInterval: 1.2, repeats: true) { [weak self] t in
            AudioServicesPlayAlertSound(1005)
            n += 1
            if n >= veces { t.invalidate(); self?.alarma = nil }
        }
    }
    func pararAlarma() { alarma?.invalidate(); alarma = nil }
}
