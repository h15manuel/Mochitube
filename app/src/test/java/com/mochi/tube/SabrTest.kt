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
}
