package com.mochi.tube

import com.mochi.tube.data.Enlaces
import com.mochi.tube.data.Video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SiguienteTest {
    private fun v(id: String?, shorts: Boolean = false, live: Boolean = false, upcoming: Boolean = false, kind: Video.Kind = Video.Kind.VIDEO) =
        Video(id, id.orEmpty(), "", "", null, 0L, null, live, upcoming, shorts, 0, null, null, kind, null)

    @Test fun loAgregadoVaPrimero() =
        assertEquals("cola", Enlaces.elegirSiguiente("a", listOf(v("cola")), listOf(v("a"), v("lista")), listOf(v("sug")))?.id)

    @Test fun despuesLaLista() =
        assertEquals("lista", Enlaces.elegirSiguiente("a", emptyList(), listOf(v("a"), v("lista")), listOf(v("sug")))?.id)

    @Test fun alFinalDeLaListaSigueUnSugerido() =
        assertEquals("sug", Enlaces.elegirSiguiente("b", emptyList(), listOf(v("a"), v("b")), listOf(v("sug")))?.id)

    @Test fun nuncaRepiteElQueSuena() =
        assertNull(Enlaces.elegirSiguiente("a", listOf(v("a")), listOf(v("a")), listOf(v("a"))))

    @Test fun saltaShortsDirectosCanalesYSinId() =
        assertEquals("ok", Enlaces.elegirSiguiente("a", emptyList(), emptyList(), listOf(
            v("s", shorts = true), v("l", live = true), v("u", upcoming = true), v("c", kind = Video.Kind.CHANNEL), v(null), v("ok")))?.id)

    @Test fun sinNadaNoHaySiguiente() = assertNull(Enlaces.elegirSiguiente("a", emptyList(), emptyList(), emptyList()))

    @Test fun calidadComoLaNombraYoutube() {
        assertEquals(2160, Enlaces.calidad(3840, 2026)); assertEquals(1080, Enlaces.calidad(1920, 1080))
        assertEquals(1080, Enlaces.calidad(1920, 804)); assertEquals(1080, Enlaces.calidad(1080, 1920))
        assertEquals(480, Enlaces.calidad(640, 480)); assertEquals(1080, Enlaces.calidad(1440, 1080)); assertEquals(0, Enlaces.calidad(0, 0))
    }

    @Test fun elEnlacePropioSoloAbreVideos() {
        assertEquals(Enlaces.Propio("dQw4w9WgXcQ", 61, null, false), Enlaces.propio("mochitube://ver/dQw4w9WgXcQ?t=61")); assertEquals(Enlaces.Propio("dQw4w9WgXcQ", 0, null, false), Enlaces.propio("mochitube://ver/dQw4w9WgXcQ"))
        val p = "0123456789abcdef"
        assertEquals(Enlaces.Propio("dQw4w9WgXcQ", 61, p, false), Enlaces.propio(Enlaces.paraVer("dQw4w9WgXcQ", 61, p, false)))
        assertEquals(Enlaces.Propio("dQw4w9WgXcQ", 0, p, true), Enlaces.propio(Enlaces.paraVer("dQw4w9WgXcQ", -3, p, true)))
        assertEquals(p, Enlaces.cancelado(Enlaces.paraCancelar(p))); assertNull(Enlaces.cancelado("mochitube://cancelar/$p/x")); assertNull(Enlaces.cancelado("mochitube://ver/dQw4w9WgXcQ"))
        listOf("mochitube://ver/corto", "mochitube://vincular/dQw4w9WgXcQ", "mochitube://ver/dQw4w9WgXcQ?t=61&ip=1.2.3.4", "mochitube://ver/dQw4w9WgXcQ/../x", "mochitube://ver/dQw4w9WgXcQ?t=6&p=corto", "mochitube://ver/dQw4w9WgXcQ?t=6&s=2", "mochitube://ver/dQw4w9WgXcQ?t=-5").forEach { assertNull(it, Enlaces.propio(it)) }
    }
}
