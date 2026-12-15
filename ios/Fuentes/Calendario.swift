import EventKit

/// Tu calendario del iPhone (el de la app Calendario, con iCloud, Google, etc.).
final class Calendario {
    private let almacen = EKEventStore()

    func permitido() -> Bool { EKEventStore.authorizationStatus(for: .event) == .fullAccess }
    func pedir() async -> Bool { (try? await almacen.requestFullAccessToEvents()) ?? false }

    func eventos(desde: Double, hasta: Double) -> [String: Any] {
        guard permitido() else { return ["error": "permiso"] }
        let p = almacen.predicateForEvents(withStart: Date(timeIntervalSince1970: desde / 1000), end: Date(timeIntervalSince1970: hasta / 1000), calendars: nil)
        let lista: [[String: Any]] = almacen.events(matching: p).sorted { $0.startDate < $1.startDate }.map { e in
            ["titulo": e.title ?? "", "inicio": e.startDate.timeIntervalSince1970 * 1000, "todoElDia": e.isAllDay]
        }
        return ["eventos": lista]
    }

    func crear(titulo: String, inicio: Double, fin: Double, todoElDia: Bool) -> [String: Any] {
        guard permitido() else { return ["error": "permiso"] }
        let e = EKEvent(eventStore: almacen)
        e.title = titulo
        e.startDate = Date(timeIntervalSince1970: inicio / 1000)
        e.endDate = Date(timeIntervalSince1970: fin / 1000)
        e.isAllDay = todoElDia
        e.calendar = almacen.defaultCalendarForNewEvents
        do { try almacen.save(e, span: .thisEvent); return ["ok": true] }
        catch { return ["error": error.localizedDescription] }
    }
}
