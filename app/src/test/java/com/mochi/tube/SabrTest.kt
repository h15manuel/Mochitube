package com.mochi.tube

import com.mochi.sabr.GoogleVideoHosts
import com.mochi.sabr.parser.misc.Log
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SabrTest {
    @Test fun soloServidoresDeYoutube() {
        assertTrue(GoogleVideoHosts.isTrusted("https://rr3---sn-abc.googlevideo.com/videoplayback?sabr=1&mn=a%2Cb"))
        listOf(null, "", "http://rr3---sn-abc.googlevideo.com/x", "https://malo.com/x", "https://malo.com/.googlevideo.com",
            "https://googlevideo.com.malo.com/x", "https://x.googlevideo.com@malo.com/x", "https://malogooglevideo.com/x", "https://a@x.googlevideo.com/x")
            .forEach { assertFalse("$it", GoogleVideoHosts.isTrusted(it)) }
    }

    @Test fun losRegistrosNoLlevanMensajes() =
        assertEquals("RuntimeException < IOException", Log.why(RuntimeException("https://secreto", IOException("192.168.1.2"))))

    @Test fun unServidorQueGoteaSeCorta() {
        val g = com.mochi.tube.player.FuenteMedida.Goteo(1_000)
        // 3 KB cada 3 segundos, como se vio en la tele: nunca queda callado, pero no alcanza para nada.
        assertFalse(g.corta(4_000, 3_000)); assertTrue(g.corta(7_100, 3_000))
        val bien = com.mochi.tube.player.FuenteMedida.Goteo(0)
        for (i in 1..40) assertFalse(bien.corta(i * 500L, 16_000))
    }
}
