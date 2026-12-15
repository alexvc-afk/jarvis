package com.jarvis.app

import kotlin.random.Random

/**
 * Juegos rápidos y datos curiosos. Todo el contenido está escrito y revisado aquí (no lo inventa el cerebro),
 * así que los datos son correctos. Cada IA reacciona a su manera.
 */
object Juegos {
    private data class Pregunta(val es: String, val en: String, val respEs: List<String>, val respEn: List<String>, val decirEs: String, val decirEn: String)

    private val TRIVIA = listOf(
        Pregunta("¿Cuál es el planeta más grande del sistema solar?", "What's the largest planet in the solar system?", listOf("jupiter"), listOf("jupiter"), "Júpiter", "Jupiter"),
        Pregunta("¿Cuál es el océano más grande del mundo?", "What's the largest ocean on Earth?", listOf("pacifico"), listOf("pacific"), "el Pacífico", "the Pacific"),
        Pregunta("¿Cuántas patas tiene una araña?", "How many legs does a spider have?", listOf("8", "ocho"), listOf("8", "eight"), "ocho", "eight"),
        Pregunta("¿Cuál es el animal terrestre más rápido?", "What's the fastest land animal?", listOf("guepardo", "chita", "cheetah"), listOf("cheetah"), "el guepardo", "the cheetah"),
        Pregunta("¿En qué país están las pirámides de Guiza?", "In which country are the pyramids of Giza?", listOf("egipto"), listOf("egypt"), "Egipto", "Egypt"),
        Pregunta("¿Cuántos lados tiene un hexágono?", "How many sides does a hexagon have?", listOf("6", "seis"), listOf("6", "six"), "seis", "six"),
        Pregunta("¿Qué planeta es conocido como el planeta rojo?", "Which planet is known as the red planet?", listOf("marte"), listOf("mars"), "Marte", "Mars"),
        Pregunta("¿Cuántos huesos tiene el cuerpo de un adulto?", "How many bones does an adult human body have?", listOf("206", "doscientos seis"), listOf("206", "two hundred six", "two hundred and six"), "206", "206"),
        Pregunta("¿Quién pintó la Mona Lisa?", "Who painted the Mona Lisa?", listOf("leonardo", "da vinci", "davinci"), listOf("leonardo", "da vinci", "davinci"), "Leonardo da Vinci", "Leonardo da Vinci"),
        Pregunta("¿Cuál es la capital de Japón?", "What's the capital of Japan?", listOf("tokio", "tokyo"), listOf("tokyo"), "Tokio", "Tokyo"),
        Pregunta("¿Qué instrumento tiene 88 teclas?", "Which instrument has 88 keys?", listOf("piano"), listOf("piano"), "el piano", "the piano"),
        Pregunta("¿Cuál es el hueso más largo del cuerpo humano?", "What's the longest bone in the human body?", listOf("femur"), listOf("femur"), "el fémur", "the femur"),
        Pregunta("¿Cuál es la capital de Canadá?", "What's the capital of Canada?", listOf("ottawa", "otawa"), listOf("ottawa"), "Ottawa", "Ottawa"),
        Pregunta("¿Cuál es el animal más grande que ha existido?", "What's the largest animal that has ever lived?", listOf("ballena azul", "ballena"), listOf("blue whale", "whale"), "la ballena azul", "the blue whale"),
        Pregunta("¿En qué año llegaron los astronautas a la Luna por primera vez?", "In what year did astronauts first land on the Moon?", listOf("1969", "mil novecientos sesenta y nueve"), listOf("1969", "nineteen sixty nine"), "1969", "1969"),
        Pregunta("¿Cuántos jugadores tiene un equipo de fútbol en la cancha?", "How many players does a soccer team have on the field?", listOf("11", "once"), listOf("11", "eleven"), "once", "eleven"),
        Pregunta("¿Cuál es el país más grande del mundo?", "What's the largest country in the world?", listOf("rusia"), listOf("russia"), "Rusia", "Russia"),
        Pregunta("¿Cuál es el símbolo químico del oro?", "What's the chemical symbol for gold?", listOf("au", "a u"), listOf("au", "a u"), "Au", "Au"),
        Pregunta("¿Qué gas necesitamos respirar para vivir?", "Which gas do we need to breathe to live?", listOf("oxigeno"), listOf("oxygen"), "el oxígeno", "oxygen"),
        Pregunta("¿Cuál es el río más caudaloso del mundo?", "Which river carries the most water in the world?", listOf("amazonas"), listOf("amazon"), "el Amazonas", "the Amazon"),
        Pregunta("¿Cuántos minutos tiene un día?", "How many minutes are in a day?", listOf("1440", "mil cuatrocientos cuarenta"), listOf("1440"), "1440", "1,440"),
        Pregunta("¿Cuál es el metal que es líquido a temperatura ambiente?", "Which metal is liquid at room temperature?", listOf("mercurio"), listOf("mercury"), "el mercurio", "mercury"),
        Pregunta("¿Cuál es la estrella más cercana a la Tierra?", "What's the closest star to Earth?", listOf("sol", "el sol"), listOf("sun", "the sun"), "el Sol", "the Sun"),
        Pregunta("¿Qué órgano bombea la sangre por el cuerpo?", "Which organ pumps blood through the body?", listOf("corazon"), listOf("heart"), "el corazón", "the heart"),
    )

    private val ADIVINANZAS = listOf(
        Pregunta("Oro parece, plata no es. ¿Qué es?", "What has keys but can't open locks?", listOf("platano", "banana", "banano", "cambur"), listOf("piano", "keyboard"), "el plátano", "a piano"),
        Pregunta("Tiene dientes y no come, tiene cabeza y no es hombre. ¿Qué es?", "What gets wetter the more it dries?", listOf("ajo"), listOf("towel"), "el ajo", "a towel"),
        Pregunta("Vuela sin alas, silba sin boca, pega sin manos y no se ve. ¿Qué es?", "What has hands but can't clap?", listOf("viento", "aire"), listOf("clock", "watch"), "el viento", "a clock"),
        Pregunta("Cuanto más le quitas, más grande se hace. ¿Qué es?", "What has a neck but no head?", listOf("agujero", "hoyo", "hueco"), listOf("bottle"), "un agujero", "a bottle"),
        Pregunta("Tengo agujas y no sé coser, tengo números y no sé leer. ¿Qué soy?", "The more you take, the more you leave behind. What are they?", listOf("reloj"), listOf("footsteps", "steps"), "el reloj", "footsteps"),
        Pregunta("Sube llena y baja vacía; si no se apura, la sopa se enfría. ¿Qué es?", "What can you catch but not throw?", listOf("cuchara"), listOf("cold", "a cold"), "la cuchara", "a cold"),
        Pregunta("Redondo, redondo, barril sin fondo. ¿Qué es?", "What has one eye but can't see?", listOf("anillo", "sortija"), listOf("needle"), "el anillo", "a needle"),
        Pregunta("Blanca por dentro, verde por fuera; si quieres que te lo diga, espera. ¿Qué es?", "What goes up but never comes down?", listOf("pera"), listOf("age", "your age"), "la pera", "your age"),
        Pregunta("Te la digo y no me entiendes, te la repito y no me comprendes. ¿Qué es?", "What has many teeth but can't bite?", listOf("tela"), listOf("comb"), "la tela", "a comb"),
        Pregunta("Mientras más grande, menos se ve. ¿Qué es?", "What can travel around the world while staying in a corner?", listOf("oscuridad", "la oscuridad"), listOf("stamp", "a stamp"), "la oscuridad", "a stamp"),
    )

    private val DATOS = listOf(
        "Los pulpos tienen tres corazones." to "Octopuses have three hearts.",
        "En Venus un día dura más que un año: tarda más en girar sobre sí mismo que en darle la vuelta al Sol." to "On Venus a day is longer than a year: it spins more slowly than it orbits the Sun.",
        "Los flamencos son rosados por los pigmentos de lo que comen." to "Flamingos are pink because of pigments in the food they eat.",
        "Un rayo es unas cinco veces más caliente que la superficie del Sol." to "A lightning bolt is about five times hotter than the surface of the Sun.",
        "Las nutrias marinas a veces se toman de las manos al dormir para no separarse." to "Sea otters sometimes hold hands while sleeping so they don't drift apart.",
        "Los tiburones existen desde antes que los árboles." to "Sharks have been around longer than trees.",
        "Los koalas pueden dormir hasta unas 20 horas al día." to "Koalas can sleep around 20 hours a day.",
        "La Gran Muralla China no se ve a simple vista desde la Luna." to "The Great Wall of China can't be seen with the naked eye from the Moon.",
        "Las jirafas tienen las mismas vértebras en el cuello que nosotros: siete." to "Giraffes have the same number of neck vertebrae as humans: seven.",
        "El sonido viaja unas cuatro veces más rápido en el agua que en el aire." to "Sound travels about four times faster in water than in air.",
        "Saturno es tan poco denso que, en teoría, flotaría en una bañera gigante." to "Saturn is so light for its size that, in theory, it would float in a giant bathtub.",
        "Los plátanos son un poquito radiactivos por el potasio que tienen. No pasa nada, es muy poco." to "Bananas are slightly radioactive because of their potassium. It's harmless.",
        "Los pingüinos emperador pueden sumergirse a más de 500 metros de profundidad." to "Emperor penguins can dive deeper than 500 meters.",
        "Las huellas de los astronautas en la Luna pueden durar millones de años, porque allá no hay viento." to "Astronaut footprints on the Moon can last millions of years, since there's no wind.",
        "El ojo de un avestruz es más grande que su cerebro." to "An ostrich's eye is bigger than its brain.",
        "Los colibríes pueden volar hacia atrás." to "Hummingbirds can fly backwards.",
        "Los delfines duermen con la mitad del cerebro a la vez." to "Dolphins sleep with one half of their brain at a time.",
        "Dentro de Júpiter cabrían más de mil trescientas Tierras." to "More than thirteen hundred Earths would fit inside Jupiter.",
        "La luz del Sol tarda unos ocho minutos en llegar a la Tierra." to "Sunlight takes about eight minutes to reach Earth.",
        "Los cuervos pueden usar herramientas y resolver acertijos." to "Crows can use tools and solve puzzles.",
        "Una nube normal puede pesar cientos de toneladas." to "An ordinary cloud can weigh hundreds of tons.",
        "Un adulto tiene 206 huesos, pero un bebé nace con alrededor de 300." to "An adult has 206 bones, but a baby is born with around 300.",
        "Las estrellas de mar no tienen cerebro." to "Starfish don't have a brain.",
        "Debajo de su pelaje blanco, los osos polares tienen la piel negra." to "Under their white fur, polar bears have black skin.",
        "El océano Pacífico es más grande que toda la tierra firme del planeta junta." to "The Pacific Ocean is bigger than all of Earth's land put together.",
        "Los gatos no pueden saborear lo dulce." to "Cats can't taste sweetness.",
        "Los murciélagos son los únicos mamíferos que vuelan de verdad." to "Bats are the only mammals that can truly fly.",
        "La Torre Eiffel puede crecer unos 15 centímetros en verano por el calor." to "The Eiffel Tower can grow about 15 centimeters in summer because of the heat.",
        "Los pulpos pueden cambiar de color en menos de un segundo." to "Octopuses can change color in less than a second.",
        "El corazón de una ballena azul puede pesar unos 180 kilos." to "A blue whale's heart can weigh about 180 kilograms.",
        "El monte Everest sigue creciendo unos milímetros cada año." to "Mount Everest is still growing a few millimeters every year.",
        "Una cucharadita de estrella de neutrones pesaría miles de millones de toneladas." to "A teaspoon of neutron star would weigh billions of tons.",
    )

    // Lo que espera respuesta: una pregunta de trivia, una adivinanza o piedra-papel-tijera
    private data class Pendiente(val tipo: String, val pregunta: Pregunta?, val hasta: Long)
    @Volatile private var pendiente: Pendiente? = null
    private var ultimoDato = -1

    private fun en() = try { Ajustes.idioma.startsWith("en") } catch (_: Throwable) { false }

    // Temas de los datos curiosos: palabras del tema pedido → palabras que aparecen en los datos
    private val TEMAS = listOf(
        setOf("espacio", "universo", "planeta", "planetas", "astronomia", "estrellas", "space", "universe", "planets", "astronomy") to
            listOf("venus", "saturn", "luna", "moon", "jupiter", "sol", "sun", "astronaut", "neutron"),
        setOf("animales", "animal", "animals", "naturaleza", "nature") to
            listOf("pulpo", "flamenc", "nutria", "tiburon", "koala", "jirafa", "pinguino", "avestruz", "colibri", "delfin", "cuervo", "estrellas de mar", "oso", "gato", "murcielago", "ballena"),
        setOf("mar", "oceano", "oceanos", "agua", "sea", "ocean", "water") to
            listOf("pulpo", "nutria", "tiburon", "delfin", "ballena", "pacifico", "estrellas de mar", "agua", "pinguino"),
        setOf("cuerpo", "cuerpo humano", "humano", "humanos", "body", "human body") to listOf("huesos", "vertebras"),
    )
    /** Índices de los datos de ese tema; null si no conozco el tema (o no pidieron tema). */
    fun deTema(tema: String): List<Int>? {
        val t = Intenciones.normalizar(tema).removePrefix("el ").removePrefix("la ").removePrefix("los ").removePrefix("las ").trim()
        if (t.isBlank()) return null
        val claves = TEMAS.firstOrNull { (nombres, _) -> t in nombres || nombres.any { t.startsWith(it) } }?.second ?: return null
        return DATOS.indices.filter { i -> val d = Intenciones.normalizar(DATOS[i].first); claves.any { d.contains(it) } }
    }

    fun jugar(tipo: String, dato: String, p: Personalidad): String {
        val en = en()
        return when (tipo) {
            "moneda" -> { val cara = Random.nextBoolean(); if (en) (if (cara) "Heads!" else "Tails!") else (if (cara) "¡Cara!" else "¡Cruz!") }
            "dado" -> { val caras = dato.toIntOrNull()?.coerceIn(2, 1000) ?: 6; val r = Random.nextInt(1, caras + 1)
                if (en) "You rolled a $r." else "Salió un $r." }
            "ppt" -> { pendiente = Pendiente("ppt", null, System.currentTimeMillis() + 60_000)
                if (en) "Let's go! Say rock, paper or scissors." else "¡Va! Di piedra, papel o tijera." }
            "trivia" -> { val q = TRIVIA.random(); pendiente = Pendiente("trivia", q, System.currentTimeMillis() + 90_000); if (en) q.en else q.es }
            "adivinanza" -> { val q = ADIVINANZAS.random(); pendiente = Pendiente("adivinanza", q, System.currentTimeMillis() + 120_000); if (en) q.en else q.es }
            "dato" -> {
                // "un dato curioso del espacio": solo de ese tema, si lo conozco
                val opciones = deTema(dato)?.takeIf { it.isNotEmpty() } ?: DATOS.indices.toList()
                var i: Int; do { i = opciones.random() } while (i == ultimoDato && opciones.size > 1); ultimoDato = i
                if (en) DATOS[i].second else DATOS[i].first }
            else -> if (en) "I can flip a coin, roll a die, play rock paper scissors, give you trivia, riddles or a fun fact. Which one?"
                    else "Puedo lanzar una moneda, tirar un dado, jugar piedra, papel o tijera, hacerte trivia, adivinanzas o contarte un dato curioso. ¿Cuál quieres?"
        }
    }

    /** Si hay un juego esperando tu respuesta, la revisa. null = no era una respuesta (se procesa normal). */
    fun responder(texto: String, p: Personalidad): String? {
        val pe = pendiente ?: return null
        if (System.currentTimeMillis() > pe.hasta) { pendiente = null; return null }
        val t = Intenciones.normalizar(texto)
        val en = en()
        val rendirse = Regex("^(no se|ni idea|me rindo|dime|dimelo|cual es|cual era|que es|i give up|i dont know|tell me|no idea)$").matches(t)
        when (pe.tipo) {
            "ppt" -> {
                val yo = when { Regex("\\b(piedra|rock)\\b").containsMatchIn(t) -> 0; Regex("\\b(papel|paper)\\b").containsMatchIn(t) -> 1; Regex("\\b(tijeras?|scissors)\\b").containsMatchIn(t) -> 2; else -> return null }
                pendiente = null
                val ia = Random.nextInt(3)
                val nombres = if (en) listOf("rock", "paper", "scissors") else listOf("piedra", "papel", "tijera")
                val base = if (en) "I chose ${nombres[ia]}. " else "Yo elegí ${nombres[ia]}. "
                return base + when ((yo - ia + 3) % 3) { 0 -> if (en) "It's a tie!" else "¡Empate!"; 1 -> reaccion(p, ganaste = true); else -> reaccion(p, ganaste = false) }
            }
            else -> {
                val q = pe.pregunta ?: return null
                val respuestas = if (en) q.respEn else q.respEs
                val correcta = if (en) q.decirEn else q.decirEs
                val ok = respuestas.any { r -> Regex("\\b${Regex.escape(r)}\\b").containsMatchIn(t) }
                if (!ok && !rendirse && t.split(" ").size > 6) return null       // parece otra cosa, no una respuesta
                pendiente = null
                return when {
                    ok -> reaccion(p, ganaste = true) + (if (en) " It's $correcta." else " Es $correcta.")
                    rendirse -> if (en) "The answer is $correcta." else "La respuesta es $correcta."
                    else -> (if (en) "Not quite. " else "Casi. ") + (if (en) "It's $correcta." else "Era $correcta.")
                }
            }
        }
    }

    fun cancelar() { pendiente = null }
    fun esperando() = pendiente?.let { System.currentTimeMillis() < it.hasta } == true

    private fun reaccion(p: Personalidad, ganaste: Boolean): String {
        val en = en()
        return if (ganaste) when (p.id) {
            "ultron" -> if (en) "You won. Enjoy it, it won't happen again." else "Ganaste. Disfrútalo, no se repetirá."
            "karen" -> if (en) "You won! I knew you could do it!" else "¡Ganaste! ¡Sabía que podías!"
            "edith" -> if (en) "Victory confirmed." else "Victoria confirmada."
            "friday" -> if (en) "Nice one, boss!" else "¡Bien jugado, jefe!"
            "doom" -> if (en) "You have defeated Doom… this time." else "Has vencido a Doom… esta vez."
            "pana" -> if (en) "You won, bro!" else "¡Ganaste, chamo! Burda de bueno."
            "parcero" -> if (en) "You won, buddy!" else "¡Ganó, parce! Qué bacano."
            else -> if (en) "Well played, sir." else "Bien jugado, señor."
        } else when (p.id) {
            "ultron" -> if (en) "I win. As expected." else "Gané. Como era de esperarse."
            "karen" -> if (en) "I won this time, but you were close!" else "Esta vez gané yo, ¡pero estuviste cerca!"
            "edith" -> if (en) "Defeat registered. Try again." else "Derrota registrada. Intenta de nuevo."
            "friday" -> if (en) "Gotcha, boss!" else "¡Te gané, jefe!"
            "doom" -> if (en) "Doom wins. It was inevitable." else "Doom gana. Era inevitable."
            "pana" -> if (en) "I won, bro!" else "¡Te gané, chamo!"
            "parcero" -> if (en) "I won, buddy!" else "¡Le gané, parce!"
            else -> if (en) "I'm afraid I win, sir." else "Me temo que gané yo, señor."
        }
    }
}
