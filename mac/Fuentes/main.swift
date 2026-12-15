import AppKit

// Jarvis para Mac: arranque.
let app = NSApplication.shared
let delegado = Delegado()          // se guarda aquí porque NSApplication solo guarda una referencia débil
app.delegate = delegado
app.setActivationPolicy(.regular)
app.run()
