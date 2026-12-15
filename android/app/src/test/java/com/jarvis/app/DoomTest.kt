package com.jarvis.app

import org.junit.Assert.assertEquals
import org.junit.Test

class DoomTest {
    @Test fun doomSeReconocePorNombre() {
        assertEquals("doom", Personalidades.porNombreHablado("doom")?.id)
        assertEquals("doom", Personalidades.porNombreHablado("doctor doom")?.id)
        assertEquals("doom", Personalidades.porNombreHablado("dum")?.id)
    }
    @Test fun doomEsVisible() {
        assert(Personalidades.visibles().any { it.id == "doom" })
    }
}
