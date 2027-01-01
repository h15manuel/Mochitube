package com.mochi.sabr.manifest

import com.mochi.sabr.GoogleVideoHosts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CambioDeServidorTest {
    private fun url(red: String, otra: String) = "https://rr1---$red.googlevideo.com/videoplayback?mn=$red%2C$otra&fvip=3&sabr=1"
    private val firmada = url("sn-aaaa111", "sn-bbbb222")

    @Before fun limpiar() = listOf("sn-aaaa111", "sn-bbbb222", "sn-cccc333", "sn-dddd444").forEach { GoogleVideoHosts.clearNetworkFailed(url(it, "x")) }

    /** YouTube mandó el video a otro servidor y ese se quedó pegado: antes se insistía en el mismo. */
    @Test fun seSaleDelServidorAlQueNosMandaron() {
        val s = SabrCdnSelector(firmada); val mandado = url("sn-cccc333", "sn-dddd444")
        assertFalse(s.isCandidate(mandado)); assertFalse(s.maybeAdvance(mandado))
        assertEquals("sn-dddd444", GoogleVideoHosts.getNetwork(s.leaveRedirectTarget(mandado)))
        assertTrue(GoogleVideoHosts.isNetworkFailed(mandado))
        // Si el otro también falló, se vuelve al de la dirección original.
        GoogleVideoHosts.markNetworkFailed(url("sn-dddd444", "x"))
        assertEquals("sn-aaaa111", GoogleVideoHosts.getNetwork(s.leaveRedirectTarget(mandado)))
        assertNull(s.leaveRedirectTarget(firmada))
    }

    @Test fun noSeVuelveAlQueAcabaDeFallar() {
        val a = url("sn-cccc333", "sn-dddd444")
        assertEquals(a, GoogleVideoHosts.avoidFailed(firmada, a))
        GoogleVideoHosts.markNetworkFailed(a)
        assertEquals("sn-dddd444", GoogleVideoHosts.getNetwork(GoogleVideoHosts.avoidFailed(firmada, a)))
        assertEquals("si no hay otro, se acepta", a, GoogleVideoHosts.avoidFailed(url("sn-dddd444", "x"), a))
    }
}
