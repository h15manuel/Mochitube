package com.mochi.tube

import com.mochi.tube.data.ShortsYt
import com.mochi.tube.data.Video
import com.mochi.tube.ui.nuevosShorts
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortsTest {
    private fun entrada(id: String, extra: String = "") = """{"command":{"reelWatchEndpoint":{"videoId":"$id","videoType":"REEL_VIDEO_TYPE_VIDEO"$extra}}}"""

    @Test fun leeSinPublicidadNiRepetidos() {
        val t = ShortsYt.leer(JSONObject("""{"entries":[${entrada("a")},${entrada("anuncio", ""","adClientParams":{"isAd":true}""")},${entrada("a")},{"command":{}},${entrada("b")}],"continuation":"sigue"}"""))
        assertEquals(listOf("a", "b"), t.items.map { it.id }); assertEquals("sigue", t.sigue)
        assertTrue(t.items.all { it.shorts && it.thumb != null })
    }

    @Test fun respuestaVaciaNoFalla() { val t = ShortsYt.leer(JSONObject("{}")); assertTrue(t.items.isEmpty()); assertNull(t.sigue) }

    @Test fun sabeSiReconocioLaCuenta() {
        fun r(v: Int) = JSONObject("""{"responseContext":{"serviceTrackingParams":[{"params":[{"key":"logged_in","value":"$v"}]}]}}""")
        assertTrue(ShortsYt.conCuenta(r(1))); assertFalse(ShortsYt.conCuenta(r(0)))
    }

    @Test fun noRepiteLoVistoNiLoQueYaEsta() {
        fun v(id: String?) = Video(id, "", "", "", null, 0, null, false, false, true, 0, null, null, Video.Kind.VIDEO, null)
        assertEquals(listOf("c"), nuevosShorts(listOf(v("a")), listOf(v("a"), v("b"), v("c"), v("c"), v(null)), setOf("b")).map { it.id })
    }

    @Test fun `en la tele ningun video pasa de 4K horizontal`() {
        assertEquals(3840 to 2160, com.mochi.tube.player.topeDeVideo(0, tele = true, short = true))
        assertEquals(3840 to 2160, com.mochi.tube.player.topeDeVideo(0, tele = true, short = false))
        assertEquals(3840 to 1920, com.mochi.tube.player.topeDeVideo(1080, tele = true, short = true))
        assertEquals(3840 to 1080, com.mochi.tube.player.topeDeVideo(1080, tele = true, short = false))
    }

    @Test fun `en el celular el tope de calidad sigue igual`() {
        assertEquals(null, com.mochi.tube.player.topeDeVideo(0, tele = false, short = true))
        assertEquals(Int.MAX_VALUE to 720, com.mochi.tube.player.topeDeVideo(720, tele = false, short = true))
    }
}
