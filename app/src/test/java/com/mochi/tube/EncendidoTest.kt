package com.mochi.tube

import com.mochi.tube.enlace.Encendido
import com.mochi.tube.enlace.Encendido.Paso.ABRIR
import com.mochi.tube.enlace.Encendido.Paso.BOTON
import com.mochi.tube.enlace.Encendido.Paso.DESPERTAR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EncendidoTest {
    /** Una tele de mentira: [reacciona] dice con qué paso se enciende. */
    private class Tele(var prendida: Boolean = false, val reacciona: Encendido.Paso? = null, val contesta: Boolean = false, val aguanta: Int = 99) {
        val pasos = mutableListOf<Encendido.Paso>()
        fun probar() = Encendido.encender({ prendida }, { contesta }, { pasos.size < aguanta }, { p ->
            pasos += p
            if (p == BOTON) prendida = !prendida else if (p == reacciona) prendida = true
        }, {})
    }

    @Test fun prendidaSoloAbre() { val t = Tele(prendida = true); assertTrue(t.probar()); assertEquals(listOf(ABRIR), t.pasos) }
    @Test fun despiertaConLaTecla() { val t = Tele(reacciona = DESPERTAR); assertTrue(t.probar()); assertEquals(listOf(DESPERTAR, ABRIR), t.pasos) }
    @Test fun laEnciendeLaApp() { val t = Tele(reacciona = ABRIR); assertTrue(t.probar()); assertEquals(listOf(DESPERTAR, ABRIR), t.pasos) }
    @Test fun elBotonEsLoUltimoYUnaSolaVez() { val t = Tele(); assertTrue(t.probar()); assertEquals(listOf(DESPERTAR, ABRIR, BOTON, ABRIR), t.pasos) }
    @Test fun siLaAppContestaNoTocaElBoton() { val t = Tele(contesta = true); assertTrue(t.probar()); assertFalse(BOTON in t.pasos) }
    @Test fun siEnciendeMientrasSePreguntaNoTocaElBoton() {
        var prendida = false; var pregunto = false; val pasos = mutableListOf<Encendido.Paso>()
        assertTrue(Encendido.encender({ prendida }, { pregunto = true; false }, { true }, { pasos += it }, { if (pregunto) prendida = true }))
        assertFalse(BOTON in pasos)
    }
    @Test fun arrepentirseCortaAntesDelBoton() {
        val nada = Tele(aguanta = 0); nada.probar(); assertTrue(nada.pasos.isEmpty())
        val medio = Tele(aguanta = 1); medio.probar(); assertEquals(listOf(DESPERTAR), medio.pasos)
        val casi = Tele(aguanta = 2); casi.probar(); assertFalse(BOTON in casi.pasos)
    }
}
