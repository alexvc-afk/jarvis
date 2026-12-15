package com.jarvis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EquiposTest {
    @Test fun motoG4GbEsBasicaConCerebroRapidoEnCpu() {
        val p = Equipos.perfil(3.4, 8)       // Moto G 5G 2023: Android reporta 3.4 GB
        assertEquals(Equipos.Gama.BASICA, p.gama)
        assertEquals("cerebro_ligero", p.cerebro)
        assertEquals("cpu", p.procesador)
        assertEquals(4, p.hilos)
        assertTrue(p.soltar)
    }
    @Test fun gamasPorRam() {
        assertEquals(Equipos.Gama.MEDIA, Equipos.gama(5.5))      // 6 GB
        assertEquals(Equipos.Gama.ALTA, Equipos.gama(7.3))       // 8 GB (S22)
        assertEquals(Equipos.Gama.TOPE, Equipos.gama(11.2))      // 12 GB
        assertEquals("cerebro_mejor", Equipos.perfil(7.3, 8).cerebro)
        assertEquals("cerebro_experto", Equipos.perfil(11.2, 8).cerebro)
    }
    @Test fun hilosSegunNucleos() {
        assertEquals(3, Equipos.perfil(3.0, 4).hilos)
        assertEquals(0, Equipos.perfil(3.0, 2).hilos)
    }
    @Test fun largosYMemoria() {
        assertEquals(1, Equipos.largo("corta").frases)
        assertEquals(3, Equipos.largo("cualquiera").frases)
        assertEquals(4, Equipos.turnos("poca"))
        assertEquals(12, Equipos.turnos("normal"))
    }
}

class DatosPorTemaTest {
    @Test fun datoDelEspacioTraeTema() {
        val i = Intenciones.analizar("dime un dato curioso del espacio")
        assertEquals(Intencion.Juego("dato", "espacio"), i)
        val idx = Juegos.deTema("espacio")!!
        assertTrue(idx.isNotEmpty())
    }
    @Test fun datoSinTemaSigueIgual() {
        assertEquals(Intencion.Juego("dato", ""), Intenciones.analizar("cuentame un dato curioso"))
        assertEquals(null, Juegos.deTema(""))
        assertEquals(null, Juegos.deTema("los volcanes"))
    }
}
