package com.jarvis.app

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class Respuesta(val texto: String, val ok: Boolean = true, val accion: String = "",
    val hablarEn: Pair<String, String>? = null,     // (idioma, texto): se dice con la voz de ese idioma (traducciones)
    val textoAntes: String? = null)

/** Decide qué hacer con cada orden: primero comandos del teléfono (instantáneos), si no, el cerebro local. */
class Cerebro(ctx: Context) {
    val acciones = Acciones(ctx)
    val local = CerebroLocal(ctx)
    val diarias = Diarias(ctx, acciones)

    /** alFrase: si el cerebro piensa en voz alta, recibe cada frase en cuanto está lista (para hablar sin esperar al final). */
    suspend fun procesar(texto: String, alFrase: ((String) -> Unit)? = null, enRutina: Boolean = false): Respuesta = withContext(Dispatchers.Default) {
        // ¿Dijiste las 3 palabras secretas de un país? Desbloquea su IA
        if (!enRutina) Secretos.revisar(texto)?.let { s ->
            Ajustes.personalidad = s.id; local.olvidar()
            return@withContext Respuesta(tr(s.saludoDesbloqueo, s.saludoCambioEn), accion = "desbloqueo")
        }
        val p = Personalidades.actual()
        // Tus rutinas ("buenos días", "modo carro"…): varias órdenes con una frase
        if (!enRutina) Memoria.rutinaDe(texto)?.let { r ->
            val partes = mutableListOf<String>()
            for (paso in r.pasos) {
                // Los pasos que no se pueden hacer (falta un permiso, el clima apagado…) se saltan en silencio
                val dicho = if (Intenciones.normalizar(paso) in setOf("saluda", "saludo", "greet", "say hello")) p.saludoHora()
                            else try { procesar(paso, null, enRutina = true).let { if (it.ok) it.texto else "" } } catch (e: Throwable) { "" }
                if (dicho.isNotBlank()) partes += dicho
            }
            return@withContext Respuesta(partes.joinToString(" ").ifBlank { p.listoT() }, accion = "rutina")
        }
        val listo = p.listoT()
        // ¿Te pregunté cuándo recordarte algo? ("mañana a las 9")
        if (!enRutina) diarias.completarCuando(texto)?.let { return@withContext Respuesta(it, accion = "diario") }
        // Tus frases del Panel van antes que todo ("modo fiesta" → "pon música")
        val orden = Comandos.frase(texto) ?: texto
        val intencion = Intenciones.analizar(orden)
        // ¿Hay un juego esperando tu respuesta? (si das otra orden, el juego se cancela)
        if (Juegos.esperando()) {
            if (intencion is Intencion.Charla) Juegos.responder(orden, p)?.let { return@withContext Respuesta(it, accion = "juego") } else Juegos.cancelar()
        }
        when (val i = intencion) {
            is Intencion.Linterna -> Respuesta(acciones.linterna(i.encender), accion = "linterna")
            is Intencion.Volumen -> Respuesta(acciones.volumen(i), accion = "volumen")
            is Intencion.Brillo -> Respuesta(acciones.brillo(i), accion = "brillo")
            Intencion.Hora -> Respuesta(acciones.hora())
            Intencion.Fecha -> Respuesta(acciones.fecha())
            Intencion.Bateria -> Respuesta(acciones.bateria())
            is Intencion.Temporizador -> Respuesta("$listo ${diarias.temporizador(i.segundos, i.mensaje)}", accion = "diario")
            is Intencion.Alarma -> Respuesta("$listo ${acciones.alarma(i.hora, i.minuto, i.mensaje)}")
            is Intencion.AbrirApp -> Respuesta(acciones.abrirApp(i.nombre))
            is Intencion.Llamar -> Respuesta(acciones.llamar(i.quien))
            is Intencion.Reproducir -> Respuesta(acciones.reproducir(i.consulta, i.tipo, i.app), accion = "musica")
            is Intencion.Mensaje -> Respuesta(acciones.mensaje(i.quien, i.texto, i.via), accion = "mensaje")
            is Intencion.Buscar -> Respuesta(acciones.buscar(i.consulta, i.donde))
            is Intencion.Musica -> Respuesta(acciones.musica(i.control))
            Intencion.Notificaciones -> Respuesta(acciones.notificaciones())
            Intencion.Ayuda -> Respuesta(tr(AYUDA, AYUDA_EN))
            Intencion.Silenciar -> Respuesta(tr("Me quedo en silencio. Toca el orbe cuando me necesites.", "Going quiet. Tap the orb when you need me."), accion = "silenciar")
            Intencion.Olvidar -> { local.olvidar(); Respuesta(tr("Listo, empezamos de cero.", "Done, fresh start.")) }
            is Intencion.CambiarIA -> {
                Ajustes.personalidad = i.id; local.olvidar()
                Respuesta(Personalidades.porId(i.id).saludoT(), accion = "cambio_ia")
            }
            is Intencion.Camara -> Respuesta(acciones.camara(i.video), accion = "camara")
            is Intencion.CambiarIdioma -> {
                Ajustes.idioma = i.codigo; local.olvidar()
                Respuesta(when (i.codigo.take(2)) {
                    "en" -> "Done, I'll speak English from now on."; "pt" -> "Pronto, agora falo português."
                    "fr" -> "C'est fait, je parle français maintenant."; "it" -> "Fatto, ora parlo italiano."
                    "de" -> "Erledigt, ich spreche jetzt Deutsch."; else -> "Listo, ahora te hablo en español."
                }, accion = "ajustes")
            }
            // ── Día a día ──
            is Intencion.Recordatorio -> Respuesta(diarias.recordatorio(i.texto, i.cuando), accion = "diario")
            is Intencion.PedirCuando -> Respuesta(diarias.pedirCuando(i.texto))
            Intencion.VerRecordatorios -> Respuesta(diarias.verRecordatorios())
            is Intencion.CancelarRecordatorio -> Respuesta(diarias.cancelarRecordatorio(i.texto), accion = "diario")
            is Intencion.CuantoFalta -> Respuesta(diarias.cuantoFalta(i.nombre))
            is Intencion.CancelarTemporizador -> Respuesta(diarias.cancelarTemporizador(i.nombre), accion = "diario")
            is Intencion.ListaAgregar -> Respuesta(diarias.listaAgregar(i.lista, i.cosas), accion = "diario")
            is Intencion.ListaVer -> Respuesta(diarias.listaVer(i.lista))
            is Intencion.ListaQuitar -> Respuesta(diarias.listaQuitar(i.lista, i.cosas), accion = "diario")
            is Intencion.ListaBorrar -> Respuesta(diarias.listaBorrar(i.lista), accion = "diario")
            is Intencion.Nota -> Respuesta(diarias.nota(i.texto), accion = "diario")
            Intencion.VerNotas -> Respuesta(diarias.verNotas())
            Intencion.BorrarNotas -> Respuesta(diarias.borrarNotas(), accion = "diario")
            is Intencion.Recordar -> Respuesta(diarias.recordar(i.texto), accion = "diario")
            is Intencion.BuscarRecuerdo -> Respuesta(diarias.buscarRecuerdo(i.texto))
            is Intencion.OlvidarRecuerdo -> Respuesta(diarias.olvidarRecuerdo(i.texto), accion = "diario")
            is Intencion.Gasto -> Respuesta(diarias.gasto(i.monto, i.concepto), accion = "diario")
            is Intencion.VerGastos -> Respuesta(diarias.verGastos(i.periodo, i.concepto))
            Intencion.BorrarGastos -> Respuesta(diarias.borrarGastos(), accion = "diario")
            is Intencion.Agenda -> diarias.agenda(i.dia).let { Respuesta(it, ok = !it.contains(tr("necesito permiso", "need calendar permission"))) }
            is Intencion.AgendarEvento -> Respuesta(diarias.agendar(i.titulo, i.dia, i.hora, i.minuto))
            Intencion.ResumenDia -> Respuesta(diarias.resumenDia())
            is Intencion.AjusteSistema -> if (enRutina && i.que == "nomolestar" && !diarias.puedeNoMolestar()) Respuesta("", ok = false) else Respuesta(diarias.ajusteSistema(i.que, i.encender))
            Intencion.Emergencia -> Respuesta(diarias.emergencia(), accion = "emergencia")
            Intencion.DondeEstas -> Respuesta(diarias.dondeEstas())
            is Intencion.LeerMensajesEnVoz -> Respuesta(diarias.leerMensajesEnVoz(i.activar), accion = "ajustes")
            is Intencion.LeerMensajeDe -> Respuesta(diarias.leerMensajeDe(i.quien))
            is Intencion.Responder -> Respuesta(diarias.responder(i.quien, i.texto), accion = "mensaje")
            Intencion.Contestar -> Respuesta(diarias.contestar())
            Intencion.Colgar -> Respuesta(diarias.colgar())
            is Intencion.CambiarNombre -> Respuesta(diarias.cambiarNombre(i.nombre), accion = "ajustes")
            is Intencion.Calculo -> Respuesta(tr(i.es, i.en))
            is Intencion.Traducir -> diarias.traducir(i.texto, i.idioma)
            is Intencion.LeerCamara -> Respuesta(diarias.leerCamara(i.traducirA), accion = "camara")
            Intencion.Resumir -> resumir(p, alFrase)
            is Intencion.Clima -> Respuesta(diarias.clima(i.dia, i.lluvia), ok = Ajustes.clima)
            // Un dato de un tema que no tengo escrito ("un dato curioso de los volcanes"): mejor que lo conteste el cerebro
            is Intencion.Juego -> if (i.tipo == "dato" && i.dato.isNotBlank() && Juegos.deTema(i.dato) == null && local.disponible()) charlar(orden, p, alFrase)
                else Respuesta(Juegos.jugar(i.tipo, i.dato, p), accion = "juego")
            is Intencion.Charla -> charlar(orden.takeIf { it != texto } ?: i.texto, p, alFrase)
        }
    }

    /** "Resúmelo": el último texto que compartiste conmigo, resumido por el cerebro local. */
    private fun resumir(p: Personalidad, alFrase: ((String) -> Unit)?): Respuesta {
        val t = Asistente.textoCompartido ?: return Respuesta(tr("Primero comparte un texto conmigo: en cualquier app toca Compartir y elige Jarvis.", "Share a text with me first: in any app tap Share and pick Jarvis."))
        if (!local.disponible()) return Respuesta(tr("Para resumir necesito el cerebro. Descárgalo en Panel › Módulos.", "I need the brain to summarize. Download it in Panel › Modules."), ok = false)
        local.olvidar()
        val r = local.responder(tr("Resume este texto en 2 o 3 frases cortas, sin inventar nada: ", "Summarize this text in 2 or 3 short sentences, without making anything up: ") + t.take(3500), p, alFrase)
        local.olvidar()
        return Respuesta(r ?: tr("No pude resumirlo.", "I couldn't summarize it."), ok = r != null)
    }

    private fun charlar(texto: String, p: Personalidad, alFrase: ((String) -> Unit)?): Respuesta {
        if (texto.isBlank()) return Respuesta(p.despiertoT())
        // Solo dijiste un nombre: si es el suyo, responde al instante; si es de otra IA, cámbiate a ella
        val sinSaludo = Intenciones.normalizar(texto).replace(Regex("^(hey|oye|ey|hola|ok|okay|hi|hello) "), "")
        if (sinSaludo.split(" ").size <= 4) Personalidades.porNombreHablado(sinSaludo)?.let { otra ->
            if (otra.id == p.id) return Respuesta(p.despiertoT())
            Ajustes.personalidad = otra.id; local.olvidar()
            return Respuesta(otra.saludoT(), accion = "cambio_ia")
        }
        rapida(texto, p)?.let { return Respuesta(it) }
        diarias.recuerdoParaPregunta(texto)?.let { return Respuesta(it) }
        if (!local.disponible()) {
            return Respuesta(tr("Para platicar de todo necesito descargar mi cerebro. Ve al Panel, en Módulos, y toca Descargar en un cerebro. " +
                "Mientras tanto puedo manejar tu teléfono: di «¿qué puedes hacer?».",
                "To chat about anything I need to download my brain. Go to Panel, Modules, and tap Download on the light brain. " +
                "Meanwhile I can control your phone: say «what can you do?»."), ok = false, accion = "sin_cerebro")
        }
        if (!local.cargado()) Bus.estado("pensando", "Despertando el cerebro…")
        val r = local.responder(texto, p, alFrase)
            ?: return Respuesta(tr("Mi cerebro local tuvo un problema: ${local.ultimoError ?: "no respondió"}. Puede que este teléfono no tenga memoria suficiente.",
                "My local brain had a problem: ${local.ultimoError ?: "no answer"}. This phone may not have enough memory."), ok = false)
        return Respuesta(r.ifBlank { p.noSeT() })
    }

    /** Respuestas instantáneas para lo más común (no gastan el cerebro). */
    private fun rapida(texto: String, p: Personalidad): String? {
        val t = Intenciones.normalizar(texto)
        return when {
            Regex("^(hola|buenas|buenos dias|buenas tardes|buenas noches|hey|hi|hello|que tal|que onda)( \\w+)?$").matches(t) ->
                p.despiertoT()
            Regex("^(gracias|muchas gracias|thanks|thank you)( \\w+)?$").matches(t) -> when (p.id) {
                "pana" -> tr("¡De nada, chamo!", "No problem, bro!"); "ultron" -> tr("Naturalmente.", "Naturally.")
                "doom" -> tr("Doom acepta tu gratitud.", "Doom accepts your gratitude.")
                "karen" -> tr("¡Con mucho gusto!", "My pleasure!"); "edith" -> tr("Entendido.", "Acknowledged.")
                "friday" -> tr("Para eso estoy, jefe.", "Anytime, boss."); else -> tr("Un placer, señor.", "My pleasure, sir.")
            }
            Regex("^(como te llamas|quien eres|whats your name|who are you)$").matches(t) -> tr("Soy ${p.nombre}, tu asistente personal.", "I'm ${p.nombre}, your personal assistant.")
            Regex("\\b(que|lo que) (estoy viendo|veo|ves|hay en (mi|la) pantalla|tengo en (mi |la )?pantalla)\\b|\\b(puedes|podes) ver\\b|\\bves (esto|mi pantalla)\\b|what (am i|im) (looking at|seeing)|what do you see|can you see")
                .containsMatchIn(t) -> tr("Todavía no puedo ver tu pantalla ni lo que ve la cámara. Si me lo describes, te ayudo.",
                "I can't see your screen or camera yet. Describe it and I'll help.")
            Regex("^(haz|hazme|crea|creame|dibuja|dibujame|genera|generame|draw|make|create|generate)( me)? (un |una |a |an )?(dibujo|imagen|ilustracion|drawing|image|picture)\\b|^dibuja").containsMatchIn(t) ->
                tr("Todavía no puedo dibujar ni crear imágenes, pero te lo puedo describir con palabras.", "I can't draw or make images yet, but I can describe it in words.")
            Regex("^(abre|abreme|abrir|open)$").matches(t) -> tr("¿Qué app abro?", "Which app should I open?")
            Regex("^(busca|buscame|search|look up)$").matches(t) -> tr("¿Qué busco?", "What should I search for?")
            Regex("^(llama|llama a|marca|marcale a|call)$").matches(t) -> tr("¿A quién llamo?", "Who should I call?")
            Regex("^(pon|ponme|play)$").matches(t) -> tr("¿Qué te pongo?", "What should I play?")
            else -> null
        }
    }

    companion object {
        const val AYUDA = "Manejo tu teléfono: linterna, volumen, brillo, hora, batería, alarmas, abrir apps, cámara, llamar y dejarte mensajes listos. " +
            "Para tu día: recordatorios («recuérdame mañana a las 8 llamar al doctor»), temporizadores con nombre («temporizador del arroz de 15 minutos»), " +
            "listas («agrega leche a la lista del súper»), notas, «recuerda que estacioné en el nivel 3», gastos («gasté 20 en comida»), tu agenda, rutinas como «buenos días» o «modo carro», " +
            "cuentas y conversiones, traducciones, el clima, leer textos con la cámara, juegos y datos curiosos. Y si descargas mi cerebro, platicamos de lo que quieras."
        const val AYUDA_EN = "I control your phone: flashlight, volume, brightness, time, battery, alarms, apps, camera, calls and ready-to-send messages. " +
            "For your day: reminders («remind me tomorrow at 8 to call the doctor»), named timers («rice timer for 15 minutes»), lists («add milk to my shopping list»), notes, " +
            "«remember that I parked on level 3», expenses («I spent 20 on lunch»), your calendar, routines like «good morning» or «car mode», math and unit conversions, translations, " +
            "weather, reading text with the camera, games and fun facts. And with my brain downloaded, we can chat about anything."
    }
}

/** Orquesta todo: recibe una orden (por voz o escrita), la procesa y la dice en voz alta. */
class Asistente(private val ctx: Context) {
    val voz = Voz(ctx)
    val cerebro = Cerebro(ctx)
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var trabajo: Job? = null
    @Volatile var ocupado = false; private set
    var alHablar: ((Boolean) -> Unit)? = null      // el servicio pausa el micrófono mientras Jarvis habla
    var alTerminar: (() -> Unit)? = null

    // Lo último que dijo, para no confundir su propia voz (eco del altavoz) con una orden tuya
    @Volatile private var ultimoDicho = ""
    @Volatile private var finDeHabla = 0L

    /** true si lo que "escuchó" es en realidad su propia voz rebotando. */
    fun esEco(oido: String): Boolean {
        if (System.currentTimeMillis() - finDeHabla > 12_000) return false
        val dicho = Intenciones.normalizar(ultimoDicho).split(" ").filter { it.length > 1 }.toSet()
        val palabras = Intenciones.normalizar(oido).split(" ").filter { it.length > 1 }
        if (palabras.isEmpty() || dicho.isEmpty()) return false
        val coinciden = palabras.count { w -> w in dicho || dicho.any { d -> d.length > 4 && (d.endsWith(w) || w.endsWith(d)) } }
        return coinciden >= 2 && coinciden.toFloat() / palabras.size >= 0.6f
    }

    fun atender(texto: String, porVoz: Boolean = false) {
        if (!Ajustes.terminosOk()) return
        if (porVoz && esEco(texto)) { Log.i("Asistente", "Ignoro eco: $texto"); Tiempo.marca("ignorado (eco): «$texto»"); alTerminar?.invoke(); return }
        if (!porVoz) Tiempo.inicio("mensaje escrito: «$texto»") else Tiempo.marca("procesando: «$texto»")
        trabajo?.cancel()
        voz.callar()
        trabajo = alcance.launch {
            ocupado = true
            Bus.emitir("usuario", JSONObject().put("texto", texto))
            Bus.estado("pensando")
            // Las frases del cerebro se van diciendo mientras sigue pensando: responde mucho antes
            val frases = Channel<String>(Channel.UNLIMITED)
            val transmitido = AtomicBoolean(false)
            val hablador = launch {
                var empezo = false
                for (f in frases) {
                    if (!empezo) { empezo = true; Tiempo.marca("primera frase lista → empieza a hablar"); alHablar?.invoke(true); Bus.estado("hablando") }
                    ultimoDicho = (ultimoDicho + " " + f).takeLast(600)
                    voz.decir(f)
                }
            }
            ultimoDicho = ""
            val r = try {
                cerebro.procesar(texto, alFrase = { f -> transmitido.set(true); frases.trySend(f) })
            } catch (e: CancellationException) { frases.close(); throw e
            } catch (e: Throwable) { Log.w("Jarvis", "atender", e); Respuesta(tr("Algo salió mal con eso. Inténtalo de nuevo, por favor.", "Something went wrong with that. Please try again."), ok = false) }
            frases.close()
            Tiempo.marca("respuesta completa (${r.accion.ifBlank { "charla" }}): «${r.texto.take(80)}»")
            if (r.accion == "desbloqueo") { Bus.emitir("ajustes", Ajustes.json()); Bus.emitir("desbloqueo", JSONObject().put("id", Ajustes.personalidad)) }
            Bus.emitir("respuesta", JSONObject().put("texto", r.texto).put("ok", r.ok).put("accion", r.accion))
            ocupado = false
            if (transmitido.get()) {
                try { hablador.join() } finally { terminarHabla() }
            } else if (r.hablarEn != null) {
                hablador.cancel()
                ultimoDicho = r.texto; alHablar?.invoke(true); Bus.estado("hablando")
                try { voz.decir(r.textoAntes ?: r.texto); voz.decir(r.hablarEn.second, r.hablarEn.first) } finally { terminarHabla() }
            } else {
                hablador.cancel(); if (r.texto.isNotBlank()) decir(r.texto)
            }
            if (r.accion == "diario") Bus.emitir("diario")
            if (r.accion == "silenciar") { Ajustes.siempre = false; Bus.emitir("ajustes", Ajustes.json()) }
            if (r.accion == "cambio_ia" || r.accion == "ajustes" || r.accion == "desbloqueo") Bus.emitir("ajustes", Ajustes.json())
            alTerminar?.invoke()
        }
    }

    fun decirSuelto(texto: String) { alcance.launch { decir(texto) } }

    /** Algo que la IA dice por su cuenta (un recordatorio, un aviso): se ve en el chat y se escucha. */
    fun anunciar(texto: String, idioma: String? = null, mostrar: String = texto) { alcance.launch {
        Bus.emitir("respuesta", JSONObject().put("texto", mostrar).put("ok", true).put("accion", "aviso"))
        if (!ocupado) decir(texto, idioma)
    } }

    fun ejecutarRutina(r: Memoria.Rutina) { atender(r.frase) }

    /** Un texto que compartiste con Jarvis desde otra app: lo lee y lo guarda para "resúmelo". */
    fun leerCompartido(t: String) {
        textoCompartido = t
        alcance.launch {
            Bus.emitir("respuesta", JSONObject().put("texto", tr("📄 Texto compartido (di «resúmelo» si quieres un resumen):\n", "📄 Shared text (say «summarize it» for a summary):\n") + t.take(2000) + (if (t.length > 2000) "…" else "")).put("ok", true).put("accion", "compartido"))
            decir(t.take(3500))
        }
    }

    companion object { @Volatile var textoCompartido: String? = null }

    private fun terminarHabla() {
        Tiempo.marca("terminó de hablar")
        finDeHabla = System.currentTimeMillis()
        alHablar?.invoke(false)
        Bus.estado("reposo")
    }

    private suspend fun decir(texto: String, idioma: String? = null) {
        ultimoDicho = texto
        alHablar?.invoke(true)
        Bus.estado("hablando")
        try { voz.decir(texto, idioma) } finally { terminarHabla() }
    }

    fun detener() {
        trabajo?.cancel(); voz.callar(); ocupado = false
        alHablar?.invoke(false)
        Bus.estado("reposo")
    }
}
