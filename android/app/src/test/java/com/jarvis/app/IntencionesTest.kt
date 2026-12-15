package com.jarvis.app

import com.jarvis.app.Intencion.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IntencionesTest {
    private fun a(t: String) = Intenciones.analizar(t)

    @Test fun linterna() {
        assertEquals(Linterna(true), a("Prende la linterna"))
        assertEquals(Linterna(true), a("enciende el flash por favor"))
        assertEquals(Linterna(false), a("apaga la linterna"))
    }

    @Test fun volumen() {
        assertEquals(Volumen(subir = true), a("súbele al volumen"))
        assertEquals(Volumen(subir = false), a("baja el volumen"))
        assertEquals(Volumen(porcentaje = 50), a("pon el volumen al 50%"))
        assertEquals(Volumen(porcentaje = 30), a("volumen a treinta por ciento"))
        assertEquals(Volumen(porcentaje = 100), a("volumen al máximo"))
        assertEquals(Volumen(silencio = true), a("silencia el sonido"))
    }

    @Test fun brillo() {
        assertEquals(Brillo(subir = true), a("sube el brillo"))
        assertEquals(Brillo(porcentaje = 20), a("brillo al 20"))
        assertEquals(Brillo(automatico = true), a("pon el brillo automático"))
    }

    @Test fun tiempo() {
        assertEquals(Hora, a("¿Qué hora es?"))
        assertEquals(Fecha, a("qué día es hoy"))
        assertEquals(Bateria, a("¿cuánta batería tengo?"))
    }

    @Test fun temporizadores() {
        assertEquals(300, (a("pon un temporizador de cinco minutos") as Temporizador).segundos)
        assertEquals(1800, (a("timer de media hora") as Temporizador).segundos)
        assertEquals(5400, (a("temporizador de una hora y media") as Temporizador).segundos)
        assertEquals(90, (a("cuenta 1 minuto y 30 segundos") as Temporizador).segundos)
        val r = a("recuérdame en 10 minutos que saque la pizza") as Intencion.Recordatorio     // desde 0.8 es un recordatorio propio
        assertEquals(600, r.cuando.segundos); assertEquals("saque la pizza", r.texto)
        assertEquals(2100, (a("avísame en treinta y cinco minutos") as Intencion.Recordatorio).cuando.segundos)
    }

    @Test fun alarmas() {
        assertEquals(Alarma(7, 0), a("pon una alarma a las 7"))
        assertEquals(Alarma(6, 30), a("despiértame a las seis y media"))
        assertEquals(Alarma(19, 15), a("alarma a las 7:15 de la noche"))
        assertEquals(Alarma(21, 0), a("pon una alarma a las nueve de la noche"))
        assertEquals(Alarma(5, 45), a("alarma a las cinco y cuarenta y cinco"))
    }

    @Test fun apps() {
        assertEquals(AbrirApp("whatsapp"), a("Abre WhatsApp"))
        assertEquals(Intencion.Camara(false), a("abre la cámara"))
        assertEquals(AbrirApp("tiktok"), a("abre la app de TikTok"))
        assertEquals(Llamar("mama"), a("llama a mamá"))
    }

    @Test fun busquedas() {
        assertEquals(Buscar("bad bunny", Donde.YOUTUBE), a("pon bad bunny en youtube"))
        assertEquals(Buscar("como hacer arepas", Donde.GOOGLE), a("busca cómo hacer arepas"))
        assertEquals(Buscar("walmart", Donde.MAPS), a("cómo llego a walmart"))
        assertEquals(Musica(Control.SIGUIENTE), a("siguiente canción"))
        assertEquals(Musica(Control.PAUSA), a("pausa la música"))
    }

    @Test fun otros() {
        assertEquals(Notificaciones, a("léeme mis mensajes"))
        assertEquals(Ayuda, a("¿qué puedes hacer?"))
        assertTrue(a("cuéntame un chiste") is Charla)
        assertTrue(a("¿por qué el cielo es azul?") is Charla)
        assertTrue(a("hola, ¿cómo estás?") is Charla)
    }

    @Test fun numeros() {
        assertEquals(35, Intenciones.numero("treinta y cinco"))
        assertEquals(21, Intenciones.numero("veintiuno"))
        assertEquals(12, Intenciones.numero("12"))
    }
}

class InglesYCambiosTest {
    private fun a(t: String) = Intenciones.analizar(t)

    @Test fun ingles() {
        assertEquals(Linterna(true), a("Turn on the flashlight"))
        assertEquals(Linterna(false), a("turn the torch off"))
        assertEquals(Volumen(subir = true), a("volume up"))
        assertEquals(Volumen(porcentaje = 40), a("set the volume to 40 percent"))
        assertEquals(Hora, a("What time is it?"))
        assertEquals(Fecha, a("what day is today"))
        assertEquals(Bateria, a("how much battery do I have"))
        assertEquals(600, (a("set a timer for ten minutes") as Temporizador).segundos)
        assertEquals(Alarma(7, 30, ""), a("set an alarm for 7:30 am"))
        assertEquals(Alarma(18, 0, ""), a("wake me up at six pm"))
        assertEquals(AbrirApp("whatsapp"), a("open WhatsApp"))
        assertEquals(Llamar("mom"), a("call my mom"))
        assertEquals(Buscar("lofi music", Donde.YOUTUBE), a("play lofi music on youtube"))
        assertEquals(Musica(Control.SIGUIENTE), a("skip this song"))
        assertTrue(a("tell me a joke") is Charla)
    }

    @Test fun cambiarIA() {
        assertEquals(CambiarIA("friday"), a("cambia a Friday"))
        assertEquals(CambiarIA("ultron"), a("pon a Ultrón"))
        assertEquals(CambiarIA("karen"), a("quiero hablar con Karen"))
        assertEquals(CambiarIA("edith"), a("activa E.D.I.T.H."))
        assertEquals(CambiarIA("jarvis"), a("switch to Jarvis"))
        assertEquals(CambiarIA("friday"), a("cambia a fraidei"))
        // que no se confunda con otras órdenes
        assertEquals(Brillo(subir = true), a("pon el brillo más alto"))
        assertTrue(a("pon el brillo medio") !is CambiarIA)
        assertEquals(Buscar("bad bunny", Donde.YOUTUBE), a("pon bad bunny en youtube"))
    }
}

class CamaraIdiomaTest {
    @org.junit.Test fun camara() {
        for (f in listOf("toma una foto", "tómame una selfie", "abre la cámara", "saca una foto desde la cámara", "take a picture", "open the camera"))
            org.junit.Assert.assertEquals(f, Intencion.Camara(false), Intenciones.analizar(f))
        org.junit.Assert.assertEquals(Intencion.Camara(true), Intenciones.analizar("graba un video"))
    }
    @org.junit.Test fun idioma() {
        val casos = mapOf("cambia el inglés" to "en-US", "cambia a inglés" to "en-US", "háblame en inglés" to "en-US", "habla en español" to "es-US",
            "switch to spanish" to "es-US", "speak spanish" to "es-US", "en portugués" to "pt-BR", "change language to french" to "fr-FR", "ponte en italiano" to "it-IT")
        for ((f, c) in casos) org.junit.Assert.assertEquals(f, Intencion.CambiarIdioma(c), Intenciones.analizar(f))
        // y no rompe lo demás
        org.junit.Assert.assertTrue(Intenciones.analizar("cambia a friday") is Intencion.CambiarIA)
        org.junit.Assert.assertTrue(Intenciones.analizar("abre ajustes") is Intencion.AbrirApp)
        org.junit.Assert.assertTrue(Intenciones.analizar("enciende la linterna") is Intencion.Linterna)
    }
    @org.junit.Test fun codificacion() {
        org.junit.Assert.assertEquals("¡Señor, qué tal!", CerebroLocal.arreglarCodificacion("Â¡Señor, qué tal!"))
        org.junit.Assert.assertEquals("Hola, señor", CerebroLocal.arreglarCodificacion("Hola, señor"))
    }
}

class SecretosTest {
    private fun palabras(t: String) = Intenciones.normalizar(t).split(" ").toSet()
    @org.junit.Test fun pana() {
        val c = listOf("chamo|chama|chamito", "arepa|arepas|arepita", "burda")
        org.junit.Assert.assertTrue(Secretos.coinciden(c, palabras("Oye chamo, qué burda de arepa")))
        org.junit.Assert.assertTrue(Secretos.coinciden(c, palabras("BURDA de arepas, chama")))
        org.junit.Assert.assertFalse(Secretos.coinciden(c, palabras("chamo, qué arepa")))
    }
    @org.junit.Test fun parcero() {
        val c = listOf("parce|parcero|parcera|parcerito", "bacano|bacana|bacanisimo", "tinto|tintico|tinticos")
        org.junit.Assert.assertTrue(Secretos.coinciden(c, palabras("Parcero, qué bacano un tintico")))
        org.junit.Assert.assertFalse(Secretos.coinciden(c, palabras("qué bacano el vino tinto")))
        org.junit.Assert.assertFalse(Secretos.coinciden(emptyList(), palabras("parce bacano tinto")))
    }
}

class MensajesYComandosTest {
    private fun m(t: String) = Intenciones.analizar(t)
    @org.junit.Test fun mensajesEspanol() {
        org.junit.Assert.assertEquals(Intencion.Mensaje("mama", "ya voy en camino", null), m("Mándale a mamá que ya voy en camino"))
        org.junit.Assert.assertEquals(Intencion.Mensaje("pedro", "llego tarde", "whatsapp"), m("envíale un whatsapp a Pedro diciendo que llego tarde"))
        org.junit.Assert.assertEquals(Intencion.Mensaje("la viuda negra", "Te quiero mucho, ¿cenamos?", null), m("Escríbele a la Viuda Negra que Te quiero mucho, ¿cenamos?"))
        org.junit.Assert.assertEquals(Intencion.Mensaje("papa", "ya llegué", "sms"), m("dile a papá por mensaje que ya llegué"))
        org.junit.Assert.assertEquals(Intencion.Mensaje("ana", "", null), m("manda un mensaje a Ana"))
        org.junit.Assert.assertTrue(m("escribe un poema") !is Intencion.Mensaje)
        org.junit.Assert.assertTrue(m("llama a mamá") is Intencion.Llamar)
    }
    @org.junit.Test fun mensajesIngles() {
        org.junit.Assert.assertEquals(Intencion.Mensaje("mom", "I'm on my way", null), m("text mom that I'm on my way"))
        org.junit.Assert.assertEquals(Intencion.Mensaje("john", "see you at 8", "whatsapp"), m("send a message to John on whatsapp saying see you at 8"))
    }
    @org.junit.Test fun apodosYFrases() {
        val l = listOf(Comandos.Item("contacto", "la Viuda Negra", "Mamá"), Comandos.Item("contacto", "Thanos", "Papá"),
                       Comandos.Item("frase", "modo fiesta", "pon música"))
        org.junit.Assert.assertEquals("Mamá", Comandos.contactoDe("la viuda negra", l))
        org.junit.Assert.assertEquals("Mamá", Comandos.contactoDe("Viuda Negra", l))
        org.junit.Assert.assertEquals("Papá", Comandos.contactoDe("a Thanos", l))
        org.junit.Assert.assertNull(Comandos.contactoDe("mamá", l))
        org.junit.Assert.assertEquals("pon música", Comandos.frase("¡Modo fiesta!", l))
        org.junit.Assert.assertNull(Comandos.frase("modo fiesta ya", l))
        // la llamada con apodo llega como Llamar("la viuda negra") y se resuelve con el apodo
        org.junit.Assert.assertEquals(Intencion.Llamar("la viuda negra"), m("llama a la Viuda Negra"))
        org.junit.Assert.assertEquals(Intencion.Llamar("thanos"), m("llamar a Thanos"))
    }
}

class MusicaTest {
    private fun m(t: String) = Intenciones.analizar(t)
    @org.junit.Test fun reproducir() {
        org.junit.Assert.assertEquals(Intencion.Reproducir("Gym 2025", "playlist", "spotify"), m("Abre Spotify y reproduce la playlist Gym 2025"))
        org.junit.Assert.assertEquals(Intencion.Reproducir("Tusa", "cancion", "applemusic"), m("pon la canción Tusa en Apple Music"))
        org.junit.Assert.assertEquals(Intencion.Reproducir("Bad Bunny", null, null), m("reproduce Bad Bunny"))
        org.junit.Assert.assertEquals(Intencion.Reproducir("Today's Hits", "playlist", "applemusic"), m("abre apple music y pon la playlist Today's Hits"))
        org.junit.Assert.assertEquals(Intencion.Reproducir("Chill Vibes", "playlist", "spotify"), m("play the playlist Chill Vibes on Spotify"))
        org.junit.Assert.assertEquals(Intencion.Reproducir("Karol G", "artista", "youtubemusic"), m("ponme música de Karol G en YouTube Music"))
    }
    @org.junit.Test fun noRompeOtrosComandos() {
        for ((frase, clase) in listOf("pon una alarma a las 6" to Intencion.Alarma::class, "pon música" to Intencion.Musica::class,
                "dale play" to Intencion.Musica::class, "abre spotify" to Intencion.AbrirApp::class, "pon el volumen al 50" to Intencion.Volumen::class))
            org.junit.Assert.assertEquals(frase + " → " + m(frase), clase, m(frase)::class)
        org.junit.Assert.assertFalse(m("pon a friday") is Intencion.Reproducir)
        org.junit.Assert.assertEquals(Intencion.Buscar("bad bunny", Intencion.Donde.APPLEMUSIC), m("Busca Bad Bunny en Apple Music"))
        org.junit.Assert.assertEquals(Intencion.Buscar("bad bunny", Intencion.Donde.APPLEMUSIC), m("Busca en Apple music Bad Bunny"))
        org.junit.Assert.assertEquals(Intencion.Buscar("feid", Intencion.Donde.SPOTIFY), m("busca Feid en Spotify"))
    }
}
