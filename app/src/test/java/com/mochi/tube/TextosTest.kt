package com.mochi.tube

import com.mochi.tube.player.Pistas
import com.mochi.tube.ui.duracion
import com.mochi.tube.ui.suscriptores
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextosTest {
    @Test fun duraciones() {
        assertEquals("", duracion(0))
        assertEquals("0:05", duracion(5_000))
        assertEquals("12:34", duracion(754_000))
        assertEquals("1:02:34", duracion(3_754_000))
    }

    @Test fun suscriptoresCortos() {
        assertEquals("6,75 M suscriptores", suscriptores("6.75 M de suscriptores"))
        assertEquals("1.234 suscriptores", suscriptores("1.234 de suscriptores")) // miles: no se toca
        assertEquals("950 k suscriptores", suscriptores("950 k suscriptores"))
    }

    private val mpd = """
        <MPD><Period>
        <AdaptationSet id="0" mimeType="audio/mp4" lang="es-US (original)">
          <Role schemeIdUri="urn:mpeg:DASH:role:2011" value="main"/>
          <Representation id="140" bandwidth="1"></Representation>
        </AdaptationSet>
        <AdaptationSet id="1" mimeType="audio/mp4" lang="pt-BR (dubbed-auto)">
          <Role schemeIdUri="urn:mpeg:DASH:role:2011" value="main"/>
          <Representation id="140-1" bandwidth="1"></Representation>
        </AdaptationSet>
        <AdaptationSet id="2" mimeType="video/webm">
          <Representation id="337" bandwidth="1"></Representation>
          <Representation id="248" bandwidth="1"></Representation>
        </AdaptationSet>
        </Period></MPD>
    """.trimIndent()

    @Test fun audioOriginalQuedaPrincipal() {
        val r = Pistas.arreglarMpd(mpd, emptyList())
        assertTrue(r.contains("""lang="es-US" label="""))
        assertTrue(r.contains("(original)\""))
        // El doblaje automático deja de ser «main».
        val doblaje = r.substringAfter("lang=\"pt-BR\"").substringBefore("</AdaptationSet>")
        assertTrue(doblaje.contains("value=\"dub\""))
        assertTrue(doblaje.contains("(doblaje automático)"))
    }

    @Test fun sinHdrSacaLasPistasHdr() {
        val r = Pistas.arreglarMpd(mpd, emptyList(), sinHdr = true)
        assertFalse(r.contains("id=\"337\""))
        assertTrue(r.contains("id=\"248\""))
        assertTrue(Pistas.arreglarMpd(mpd, emptyList()).contains("id=\"337\""))
    }
}

class BusquedasTest {
    @Test fun nuevaArribaSinRepetidas() {
        val l = com.mochi.tube.data.Busquedas.agregar(listOf("gatos", "Perros"), "perros")
        assertEquals(listOf("perros", "gatos"), l)
    }

    @Test fun maximo() {
        var l = emptyList<String>()
        repeat(20) { l = com.mochi.tube.data.Busquedas.agregar(l, "b$it") }
        assertEquals(com.mochi.tube.data.Busquedas.MAX, l.size)
        assertEquals("b19", l.first())
    }

    @Test fun lasDeAntesSeJuntanSinRepetir() {
        val b = com.mochi.tube.data.Busquedas
        assertEquals(listOf("gatos", "perros"), b.juntar(listOf("gatos"), listOf("Gatos", "perros")))
        assertEquals(b.MAX, b.juntar(List(10) { "a$it" }, List(10) { "b$it" }).size)
    }
}

class AutorShortTest {
    @Test fun soloElUsuario() {
        assertEquals("@MateconMote", com.mochi.tube.ui.autorShort("Mate con Mote • @MateconMote"))
        assertEquals("@Canal", com.mochi.tube.ui.autorShort("Canal"))
        assertEquals("@canal", com.mochi.tube.ui.autorShort("@canal"))
    }
}
