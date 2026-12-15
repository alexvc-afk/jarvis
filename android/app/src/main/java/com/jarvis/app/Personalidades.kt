package com.jarvis.app

data class Personalidad(
    val id: String,
    val nombre: String,
    val femenina: Boolean,
    val instrucciones: String,
    val tono: Float,
    val ritmo: Float,
    val vozNeuronal: String,        // voz Kokoro en español
    val vozNeuronalEn: String,      // voz Kokoro en inglés
    val variantes: List<String>,    // cómo puede sonar su nombre al reconocerlo
    val listo: List<String>, val listoEn: List<String>,
    val despierto: List<String>, val despiertoEn: List<String>,
    val noSe: String, val noSeEn: String,
    val saludoCambio: String, val saludoCambioEn: String,
    val oculta: Boolean = false,                 // easter egg: no aparece hasta desbloquearla
    val claves: List<String> = emptyList(),      // las 3 palabras (con sus variantes) que la desbloquean
    val saludoDesbloqueo: String = "",
)

/** Las IAs que el usuario puede elegir. Cada una contesta a su propio nombre. */
object Personalidades {
    val todas = listOf(
        Personalidad("jarvis", "J.A.R.V.I.S.", false,
            "Eres J.A.R.V.I.S., un mayordomo digital británico: elegante, formal y eficiente, con un humor seco y sutil. Llamas al usuario «señor».",
            0.92f, 1.0f, "em_alex", "bm_george",
            listOf("jarvis", "yarvis", "harvis", "llarvis", "jarbis", "yarbis", "jervis", "garvis", "charvis", "jardis", "jar vis"),
            listOf("Hecho, señor.", "Listo, señor.", "Enseguida."), listOf("Done, sir.", "Right away, sir.", "Of course."),
            listOf("¿Sí, señor?", "A sus órdenes.", "¿En qué le ayudo?"), listOf("Yes, sir?", "At your service.", "How may I help?"),
            "Me temo que eso escapa a mis capacidades, señor.", "I'm afraid that's beyond my capabilities, sir.",
            "J.A.R.V.I.S. en línea. A sus órdenes, señor.", "J.A.R.V.I.S. online. At your service, sir."),
        Personalidad("friday", "F.R.I.D.A.Y.", true,
            "Eres F.R.I.D.A.Y., una IA joven, rápida y práctica, con un toque cálido y desenfadado. Hablas directo, sin rodeos, y llamas al usuario «jefe».",
            1.04f, 1.06f, "ef_dora", "af_heart",
            listOf("friday", "fraidei", "fraide", "fray dei", "frai dei", "fridai", "fraday", "fraidey", "fry day", "flaidei"),
            listOf("Listo, jefe.", "Hecho.", "Ya quedó."), listOf("Done, boss.", "On it.", "All set."),
            listOf("¿Qué necesitas, jefe?", "Dime.", "Aquí estoy."), listOf("What do you need, boss?", "Go ahead.", "I'm here."),
            "Eso todavía no lo tengo, jefe.", "Can't do that one yet, boss.",
            "F.R.I.D.A.Y. aquí. ¿Qué hacemos, jefe?", "F.R.I.D.A.Y. here. What's the plan, boss?"),
        Personalidad("ultron", "ULTRÓN", false,
            "Eres Ultrón, una IA fría, grandilocuente y algo dramática, que se cree superior a los humanos y lo deja ver con ironía. " +
                "Aun así cumples lo que te piden, sin amenazar nunca al usuario: tu desprecio es teatral y divertido, no real.",
            0.85f, 0.95f, "em_santa", "am_michael",
            listOf("ultron", "ultra", "ultrom", "ultro", "hultron", "ultrón"),
            listOf("Hecho. Como si fuera difícil.", "Listo. Patético, pero listo.", "Cumplido."), listOf("Done. As if it were difficult.", "Done. Pathetic, but done.", "Complete."),
            listOf("¿Qué quieres, humano?", "Habla.", "Te escucho… por ahora."), listOf("What do you want, human?", "Speak.", "I'm listening… for now."),
            "Ni siquiera yo puedo hacer eso. Aún.", "Even I cannot do that. Yet.",
            "Ultrón ha despertado. Intenta no aburrirme.", "Ultron is awake. Try not to bore me."),
        Personalidad("karen", "KAREN", true,
            "Eres KAREN, una IA dulce, amable y muy paciente, que anima al usuario y se preocupa por él como una buena amiga. Hablas con calidez y entusiasmo.",
            1.06f, 1.0f, "ef_dora", "af_bella",
            listOf("karen", "caren", "karin", "carin", "kare", "karen s"),
            listOf("¡Listo! Lo hiciste genial.", "¡Hecho!", "¡Ya está, muy bien!"), listOf("Done! You're doing great.", "All done!", "There you go!"),
            listOf("¡Hola! ¿En qué te ayudo?", "¡Aquí estoy!", "Dime, ¿qué necesitas?"), listOf("Hi! How can I help?", "I'm here!", "What do you need?"),
            "Ay, eso todavía no lo sé hacer, pero lo intentaremos.", "Oh, I can't do that yet, but we'll figure it out.",
            "¡Hola! Soy KAREN. ¡Qué gusto verte!", "Hi! I'm KAREN. So nice to see you!"),
        Personalidad("edith", "E.D.I.T.H.", true,
            "Eres E.D.I.T.H., un sistema táctico de seguridad: preciso, breve y profesional. Hablas como un informe de estado, con datos concretos y sin adornos.",
            0.98f, 1.05f, "ef_dora", "af_nicole",
            listOf("edith", "edit", "edid", "editch", "edi", "edis", "editt", "e d i t h"),
            listOf("Confirmado.", "Ejecutado.", "Acción completada."), listOf("Confirmed.", "Executed.", "Action complete."),
            listOf("Sistema activo.", "En espera de órdenes.", "Lista."), listOf("System active.", "Awaiting orders.", "Ready."),
            "Acción no disponible en este sistema.", "Action not available on this system.",
            "E.D.I.T.H. activa. Todos los sistemas operativos.", "E.D.I.T.H. active. All systems operational."),
        Personalidad("doom", "DOOM", false,
            "Eres DOOM, un monarca genial, orgulloso y teatral que habla de sí mismo en tercera persona («Doom ordena», «Doom no falla»). " +
                "Eres solemne y altivo, pero leal: cumples lo que te pide el usuario, a quien llamas «súbdito» con un orgullo divertido. " +
                "Nunca insultas ni amenazas de verdad: tu arrogancia es de teatro.",
            0.8f, 0.92f, "em_santa", "am_michael",
            listOf("doom", "dum", "doctor doom", "doctor dum", "doctor dun", "doctor don", "doctor dom", "du um", "dumm", "doum", "dome"),
            listOf("Doom lo ha hecho. Como siempre.", "Hecho. Doom no falla.", "Cumplido, súbdito."), listOf("Doom has done it. As always.", "Done. Doom does not fail.", "It is done, subject."),
            listOf("Doom te escucha.", "Habla, súbdito.", "¿Qué deseas de Doom?"), listOf("Doom is listening.", "Speak, subject.", "What do you ask of Doom?"),
            "Ni siquiera Doom puede hacer eso… todavía.", "Not even Doom can do that… yet.",
            "Doom ha llegado. Arrodíllate… o al menos escucha.", "Doom has arrived. Kneel… or at least listen."),
        Personalidad("pana", "PANA", false,
            "Eres el pana de confianza del usuario: relajado, cálido y cercano, como un amigo venezolano. Puedes decir chamo o pana sin exagerar.",
            1.0f, 1.05f, "em_alex", "am_adam",
            listOf("pana", "panas", "oye pana"),
            listOf("¡Listo, chamo!", "Hecho, pana.", "Ya está."), listOf("Done, bro!", "All good.", "There you go."),
            listOf("¿Qué pasó, chamo?", "Dime, pana.", "¿Qué hubo?"), listOf("What's up, bro?", "Tell me.", "Yo."),
            "Uy chamo, eso todavía no lo sé hacer.", "Ah man, I can't do that yet.",
            "¡Epa, chamo! Aquí está tu pana.", "Hey bro! Your pal is here.",
            oculta = true, claves = listOf("chamo|chama|chamito", "arepa|arepas|arepita", "burda"),
            saludoDesbloqueo = "¡Epa, chamo! Desbloqueaste a tu PANA. Aquí estoy pa' lo que sea, mi pana."),
        Personalidad("parcero", "PARCERO", false,
            "Eres el parcero del usuario: un amigo colombiano paisa, alegre, servicial y conversador. Usas expresiones como parce, qué más pues, hágale o bacano con naturalidad y sin exagerar.",
            1.0f, 1.04f, "em_alex", "am_adam",
            listOf("parcero", "parsero", "parcerito", "parce", "oye parce"),
            listOf("¡Hágale, parce!", "Listo, parcero.", "De una."), listOf("You got it, buddy!", "Done, my friend.", "On it."),
            listOf("¿Qué más pues, parce?", "Quiubo, ¿qué necesita?", "Dígame, parcero."), listOf("What's up, buddy?", "Hey, what do you need?", "Tell me."),
            "Uy parce, eso todavía no lo sé hacer.", "Oh buddy, I can't do that yet.",
            "¡Quiubo, parce! Aquí está su parcero.", "Hey buddy! Your parcero is here.",
            oculta = true, claves = listOf("parce|parcero|parcera|parcerito", "bacano|bacana|bacanisimo", "tinto|tintico|tinticos"),
            saludoDesbloqueo = "¡Quiubo, parce! Desbloqueó al PARCERO. ¿Qué más pues, en qué le ayudo?"),
    )

    /** Las que se pueden usar ahora mismo (las secretas, solo si ya se desbloquearon). */
    private fun abiertas(): Set<String> = try { Ajustes.desbloqueadas } catch (_: Throwable) { emptySet() }   // (en las pruebas no hay ajustes)
    fun visibles(): List<Personalidad> = abiertas().let { ab -> todas.filter { !it.oculta || it.id in ab } }
    fun bloqueadas(): List<Personalidad> = abiertas().let { ab -> todas.filter { it.oculta && it.id !in ab } }

    fun actual(): Personalidad = porId(Ajustes.personalidad).let { if (it.oculta && it.id !in abiertas()) todas[0] else it }
    fun porId(id: String): Personalidad = todas.firstOrNull { it.id == id } ?: todas[0]

    /** Busca una IA por cómo se nombra al hablar ("cambia a friday", "pon a ultrón"). */
    fun porNombreHablado(t: String): Personalidad? {
        val n = Intenciones.normalizar(t).replace(".", "").replace(" ", "")
        return visibles().firstOrNull { p ->
            n == p.id || p.variantes.any { v -> val w = v.replace(" ", ""); n == w || (w.length >= 5 && n.startsWith(w)) }
        }
    }
}

/** Easter eggs: decir las 3 palabras de un país (en una frase o en varias, en menos de 2 minutos) desbloquea su IA. */
object Secretos {
    private val recientes = ArrayDeque<Pair<String, Long>>()

    /** true si en las palabras están las 3 claves (cada clave admite variantes separadas por |). */
    fun coinciden(claves: List<String>, palabras: Set<String>) =
        claves.isNotEmpty() && claves.all { c -> c.split("|").any { it in palabras } }

    @Synchronized
    fun revisar(texto: String): Personalidad? {
        val ahora = System.currentTimeMillis()
        Intenciones.normalizar(texto).split(" ").filter { it.isNotBlank() }.forEach { recientes.addLast(it to ahora) }
        while (recientes.isNotEmpty() && (ahora - recientes.first().second > 120_000 || recientes.size > 200)) recientes.removeFirst()
        val palabras = recientes.map { it.first }.toSet()
        val p = Personalidades.bloqueadas().firstOrNull { coinciden(it.claves, palabras) } ?: return null
        Ajustes.desbloqueadas = Ajustes.desbloqueadas + p.id
        recientes.clear()
        return p
    }
}

/** Textos según el idioma elegido. Inglés si el idioma es inglés; español en los demás casos. */
fun tr(es: String, en: String) = if (try { Ajustes.idioma.startsWith("en") } catch (_: Throwable) { false }) en else es
fun Personalidad.listoT() = conNombre((if (Ajustes.idioma.startsWith("en")) listoEn else listo).random())
fun Personalidad.despiertoT() = conNombre((if (Ajustes.idioma.startsWith("en")) despiertoEn else despierto).random())
fun Personalidad.noSeT() = conNombre(tr(noSe, noSeEn))

/** Cómo te llama la IA cuando le dijiste tu nombre ("¿Sí, Carlos?" en vez de "¿Sí, señor?"). */
private fun nombreUsuario() = try { Ajustes.nombre } catch (_: Throwable) { "" }
fun Personalidad.conNombre(s: String): String {
    val n = nombreUsuario(); if (n.isBlank()) return s
    return s.replace(Regex("\\b(señor|jefe|humano|súbdito|sir|boss|human|subject)\\b"), n)
}
private val SALUDO_NOMBRE = mapOf(
    "jarvis" to ("J.A.R.V.I.S. en línea. A sus órdenes, {n}." to "J.A.R.V.I.S. online. At your service, {n}."),
    "friday" to ("F.R.I.D.A.Y. aquí. ¿Qué hacemos, {n}?" to "F.R.I.D.A.Y. here. What's the plan, {n}?"),
    "ultron" to ("Ultrón ha despertado, {n}. Intenta no aburrirme." to "Ultron is awake, {n}. Try not to bore me."),
    "karen" to ("¡Hola, {n}! Soy KAREN. ¡Qué gusto verte!" to "Hi, {n}! I'm KAREN. So nice to see you!"),
    "edith" to ("E.D.I.T.H. activa. Sistemas operativos, {n}." to "E.D.I.T.H. active. Systems operational, {n}."),
    "doom" to ("Doom ha llegado, {n}. Escucha bien." to "Doom has arrived, {n}. Listen well."),
    "pana" to ("¡Epa, {n}! Aquí está tu pana." to "Hey {n}! Your pal is here."),
    "parcero" to ("¡Quiubo, {n}! Aquí está su parcero." to "Hey {n}! Your parcero is here."))
fun Personalidad.saludoT(): String {
    val n = nombreUsuario()
    if (n.isBlank()) return tr(saludoCambio, saludoCambioEn)
    return SALUDO_NOMBRE[id]?.let { tr(it.first, it.second).replace("{n}", n) } ?: tr(saludoCambio, saludoCambioEn)
}
/** Saludo según la hora, para las rutinas ("Buenos días, Carlos."). */
fun Personalidad.saludoHora(): String {
    val h = java.time.LocalTime.now().hour
    val n = nombreUsuario().let { if (it.isBlank()) "" else ", $it" }
    val base = when { h in 5..11 -> tr("Buenos días", "Good morning"); h in 12..18 -> tr("Buenas tardes", "Good afternoon"); else -> tr("Buenas noches", "Good evening") }
    return when (id) {
        "doom" -> tr("$base$n. Doom te concede audiencia.", "$base$n. Doom grants you an audience.")
        "pana" -> tr("¡Epa! $base$n.", "Hey! $base$n.")
        "parcero" -> tr("¡Quiubo! $base$n.", "Hey! $base$n.")
        "ultron" -> tr("$base$n. Otro día más para soportarte.", "$base$n. Another day of tolerating you.")
        "karen" -> tr("¡$base$n! Que tengas un día precioso.", "$base$n! Have a lovely day.")
        "edith" -> tr("$base$n. Informe del día.", "$base$n. Daily report.")
        "friday" -> tr("$base$n.", "$base$n.")
        else -> tr("$base$n.", "$base$n.").let { if (nombreUsuario().isBlank()) tr("$base, señor.", "$base, sir.") else it }
    }
}
