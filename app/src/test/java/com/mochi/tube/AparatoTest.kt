package com.mochi.tube

import com.mochi.tube.data.Aparato
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AparatoTest {
    @Test fun telefono() { assertFalse(Aparato.decidir(modoTele = false, leanback = false, tactil = true)) }
    @Test fun tele() { assertTrue(Aparato.decidir(modoTele = true, leanback = true, tactil = false)) }
    @Test fun cajaQueNoDiceQueEsTele() { assertTrue(Aparato.decidir(modoTele = false, leanback = true, tactil = false)) }
    @Test fun tabletConLeanbackSigueSiendoTactil() { assertFalse(Aparato.decidir(modoTele = false, leanback = true, tactil = true)) }
}
