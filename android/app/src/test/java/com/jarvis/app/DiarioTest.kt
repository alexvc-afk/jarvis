package com.jarvis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class DiarioTest {
    private fun a(t: String) = Intenciones.analizar(t)

    @Test fun recordatorios() {
        val r1 = a("Recuérdame mañana a las 8 llamar al doctor") as Intencion.Recordatorio
        assertEquals("llamar al doctor", r1.texto); assertEquals(Dia(1), r1.cuando.dia); assertEquals(8, r1.cuando.hora)
        val r2 = a("recuérdame en 20 minutos sacar la ropa") as Intencion.Recordatorio
        assertEquals(1200, r2.cuando.segundos); assertEquals("sacar la ropa", r2.texto)
        val r3 = a("Recuérdame sacar la basura el viernes a las 7 de la noche") as Intencion.Recordatorio
        assertEquals("sacar la basura", r3.texto); assertEquals(Dia(semana = 5), r3.cuando.dia); assertEquals(19, r3.cuando.hora)
        val r4 = a("avísame a las 5 que llame a mamá") as Intencion.Recordatorio
        assertEquals("llame a mamá", r4.texto); assertEquals(5, r4.cuando.hora)
        val r5 = a("remind me to call mom tomorrow at 9 am") as Intencion.Recordatorio
        assertEquals("call mom", r5.texto); assertEquals(9, r5.cuando.hora); assertEquals(Dia(1), r5.cuando.dia)
        assertTrue(a("¿qué recordatorios tengo?") is Intencion.VerRecordatorios)
        assertEquals(Intencion.CancelarRecordatorio("doctor"), a("borra el recordatorio del doctor"))
    }

    @Test fun momentos() {
        val ahora = LocalDateTime.of(2026, 12, 10, 15, 0)     // jueves 3 pm
        assertEquals(LocalDateTime.of(2026, 12, 10, 17, 0), Cuando(hora = 5).momento(ahora))       // "a las 5" a las 3 pm = 5 pm
        assertEquals(LocalDateTime.of(2026, 12, 11, 8, 0), Cuando(dia = Dia(1), hora = 8).momento(ahora))
        assertEquals(LocalDateTime.of(2026, 12, 11, 19, 0), Cuando(dia = Dia(semana = 5), hora = 19).momento(ahora))
        assertEquals(LocalDateTime.of(2026, 12, 17, 9, 0), Cuando(dia = Dia(semana = 4), hora = 9).momento(ahora))   // jueves 9 am ya pasó: el próximo
    }

    @Test fun temporizadores() {
        assertEquals(Intencion.Temporizador(900, "arroz"), a("temporizador del arroz de 15 minutos"))
        assertEquals(Intencion.Temporizador(2400, "ropa"), a("pon un temporizador de 40 minutos para la ropa"))
        assertEquals(Intencion.Temporizador(300, ""), a("temporizador de 5 minutos"))
        assertEquals(Intencion.CuantoFalta("arroz"), a("¿cuánto le falta al arroz?"))
        assertEquals(Intencion.CancelarTemporizador("arroz"), a("cancela el temporizador del arroz"))
    }

    @Test fun listas() {
        assertEquals(Intencion.ListaAgregar("compras", listOf("leche", "huevos", "pan")), a("agrega leche, huevos y pan a la lista del súper"))
        assertEquals(Intencion.ListaAgregar("compras", listOf("milk")), a("add milk to my shopping list"))
        assertEquals(Intencion.ListaVer("compras"), a("¿qué hay en la lista del súper?"))
        assertEquals(Intencion.ListaQuitar("compras", listOf("huevos")), a("quita los huevos de la lista"))
        assertEquals(Intencion.ListaBorrar("compras"), a("borra la lista del súper"))
        assertEquals(Intencion.ListaAgregar("pendientes", listOf("pagar la luz")), a("agrega pagar la luz a la lista de pendientes"))
    }

    @Test fun notasMemoriaGastos() {
        assertEquals(Intencion.Nota("el código del portón es 4417"), a("anota que el código del portón es 4417"))
        assertTrue(a("léeme mis notas") is Intencion.VerNotas)
        assertEquals(Intencion.Recordar("estacioné en el nivel 3"), a("recuerda que estacioné en el nivel 3"))
        assertTrue(a("¿dónde estacioné?") is Intencion.BuscarRecuerdo)
        assertEquals(Intencion.Gasto(35.5, "gasolina"), a("gasté 35.50 en gasolina"))
        assertEquals(Intencion.Gasto(20.0, "lunch"), a("I spent 20 dollars on lunch"))
        assertEquals(Intencion.VerGastos("mes", ""), a("¿cuánto he gastado este mes?"))
        assertEquals(Intencion.VerGastos("semana", "comida"), a("¿cuánto gasté en comida esta semana?"))
    }

    @Test fun telefonoYSistema() {
        assertEquals(Intencion.Agenda(Dia(1)), a("¿qué tengo mañana?"))
        val e = a("agenda dentista el viernes a las 3 de la tarde") as Intencion.AgendarEvento
        assertEquals("dentista", e.titulo); assertEquals(15, e.hora)
        assertEquals(Intencion.AjusteSistema("nomolestar", true), a("activa no molestar"))
        assertEquals(Intencion.AjusteSistema("nomolestar", false), a("desactiva el no molestar"))
        assertTrue(a("emergencia") is Intencion.Emergencia)
        assertTrue(a("¿dónde estás?") is Intencion.DondeEstas)
        assertTrue(a("contesta") is Intencion.Contestar)
        assertTrue(a("cuelga") is Intencion.Colgar)
        assertEquals(Intencion.LeerMensajeDe("mamá"), a("¿qué me escribió mamá?"))
        assertEquals(Intencion.Responder("", "ya voy"), a("respóndele que ya voy"))
        assertEquals(Intencion.CambiarNombre("Carlos"), a("llámame Carlos"))
        assertEquals(Intencion.Llamar("mama"), a("llama a mamá"))           // no confundir con el nombre
        assertEquals(Intencion.LeerMensajesEnVoz(true), a("modo carro"))
    }

    @Test fun calculos() {
        assertEquals("15 por 8 es 120.", (a("¿cuánto es 15 por 8?") as Intencion.Calculo).es)
        assertTrue((a("el 18% de 64") as Intencion.Calculo).es.contains("11,52"))
        assertTrue((a("propina del 18 por ciento de 64") as Intencion.Calculo).es.contains("75,52"))
        assertTrue((a("¿cuántos kilos son 150 libras?") as Intencion.Calculo).es.contains("68,04"))
        assertTrue((a("75 fahrenheit a celsius") as Intencion.Calculo).es.contains("23,89"))
        assertTrue((a("divide 90 entre 4") as Intencion.Calculo).es.contains("22,50"))
        assertTrue((a("what is 12 times 7") as Intencion.Calculo).en.contains("84"))
        assertTrue((a("cuánto es la raíz cuadrada de 81") as Intencion.Calculo).es.contains(" 9"))
        assertTrue(a("¿qué es el amor?") is Intencion.Charla)
    }

    @Test fun traduccionClimaJuegos() {
        assertEquals(Intencion.Traducir("tengo una cita médica", "en"), a("¿cómo se dice tengo una cita médica en inglés?"))
        assertEquals(Intencion.Traducir("thank you very much", "es"), a("traduce thank you very much al español"))
        assertEquals(Intencion.Clima(1, true), a("¿va a llover mañana?"))
        assertEquals(Intencion.Clima(0, false), a("¿qué clima hace?"))
        assertEquals(Intencion.Juego("moneda"), a("lanza una moneda"))
        assertEquals(Intencion.Juego("dado", "20"), a("tira un dado de 20"))
        assertEquals(Intencion.Juego("dato"), a("cuéntame un dato curioso"))
        assertTrue(a("lee este texto") is Intencion.LeerCamara)
    }

    @Test fun noRompeLoAnterior() {
        assertTrue(a("prende la linterna") is Intencion.Linterna)
        assertTrue(a("pon una alarma a las 7") is Intencion.Alarma)
        assertTrue(a("mándale a mamá que ya voy") is Intencion.Mensaje)
        assertTrue(a("reproduce Bad Bunny") is Intencion.Reproducir)
        assertTrue(a("¿qué hora es?") is Intencion.Hora)
        assertTrue(a("cuéntame un chiste") is Intencion.Charla)
        assertNull(Diario.analizar("hola cómo estás"))
    }

    @Test fun arreglosDeLaRevision() {
        assertEquals(Intencion.Alarma(6, 30, ""), a("despiértame a las 6 y media"))
        assertEquals(Intencion.Alarma(19, 0, ""), a("pon una alarma para las 7 de la noche"))
        assertEquals(Intencion.Alarma(6, 0, "ir al gym"), a("pon una alarma a las 6 para ir al gym"))
        assertEquals(Intencion.Buscar("como cambiar una llanta", Intencion.Donde.YOUTUBE), a("busca en youtube cómo cambiar una llanta"))
        assertEquals(5400, (a("avísame en una hora y media que revise el horno") as Intencion.Recordatorio).cuando.segundos)
        assertEquals("revise el horno", (a("avísame en una hora y media que revise el horno") as Intencion.Recordatorio).texto)
        assertEquals(Intencion.CancelarRecordatorio(""), a("cancela todos los recordatorios"))
        assertEquals(Intencion.CancelarTemporizador(""), a("quita todos los temporizadores"))
        assertEquals(Intencion.CuantoFalta(""), a("cuánto falta para el temporizador"))
        assertEquals(Intencion.PedirCuando("comprar pan"), a("recuérdame comprar pan"))
        assertTrue(a("qué dice aquí") is Intencion.LeerCamara)
        assertTrue(a("qué tiempo tardo en aprender inglés") is Intencion.Charla)
        assertEquals(Intencion.LeerMensajesEnVoz(false), a("deja de leer mis mensajes"))
        assertEquals(Intencion.ListaVer("compras"), a("what's on my shopping list"))
        assertTrue(a("a qué fecha estamos") is Intencion.Fecha)
        assertTrue((a("2 a la 10") as Intencion.Calculo).es.contains("1024"))
        val e = a("agenda dentista el viernes a las 3") as Intencion.AgendarEvento
        assertEquals(15, e.hora)
        val c = a("pon en mi calendario cumpleaños de mamá el 20") as Intencion.AgendarEvento
        assertEquals(20, c.dia.diaMes); assertEquals("cumpleaños de mamá", c.titulo)
        // "el viernes a las 3" sin decir tarde → 3 de la tarde
        val ahora = LocalDateTime.of(2026, 12, 10, 15, 0)
        assertEquals(LocalDateTime.of(2026, 12, 11, 15, 0), Cuando(dia = Dia(semana = 5), hora = 3, parteDicha = false).momento(ahora))
        assertEquals(LocalDateTime.of(2026, 12, 20, 9, 0), Cuando(dia = Dia(diaMes = 20)).momento(ahora))
        assertEquals(LocalDateTime.of(2027, 1, 3, 9, 0), Cuando(dia = Dia(diaMes = 3, mes = 1)).momento(ahora))
    }
}
