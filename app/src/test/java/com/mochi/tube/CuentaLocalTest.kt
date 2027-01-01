package com.mochi.tube

import com.mochi.tube.data.Biblioteca
import com.mochi.tube.data.CanalLocal
import com.mochi.tube.data.Locales
import com.mochi.tube.data.Subido
import com.mochi.tube.data.VideoLocal
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class CuentaLocalTest {
    private fun v(id: String, t: String = "Título $id", ms: Long = 0) = VideoLocal(id, t, "Autor", 100_000, ms)

    @Test fun loVistoVaPrimeroYNoSeRepite() {
        val b = Biblioteca().ver(v("a")).ver(v("b")).ver(v("a", ms = 50_000))
        assertEquals(listOf("a", "b"), b.vistos.map { it.id }); assertEquals(50, b.vistos.first().aVideo().watched)
        assertEquals("Título a", b.ver(v("a", t = "")).vistos.first().titulo)
        assertEquals(Biblioteca.TOPE_VISTOS, (1..400).fold(Biblioteca()) { x, i -> x.ver(v("$i")) }.vistos.size)
    }

    @Test fun seguirYGuardarSeDeshacen() {
        val c = CanalLocal("UC1", "Canal", null)
        assertEquals(1, Biblioteca().seguir(c, true).seguir(c, true).canales.size); assertTrue(Biblioteca().seguir(c, true).seguir(c, false).canales.isEmpty())
        assertEquals(1, Biblioteca().guardar(v("a"), true).guardar(v("a"), true).luego.size); assertTrue(Biblioteca().guardar(v("a"), true).guardar(v("a"), false).luego.isEmpty())
    }

    @Test fun seGuardaYSeLeeIgual() {
        val b = Biblioteca().ver(v("a", ms = 5)).seguir(CanalLocal("UC1", "Ñandú", "https://x/y"), true).guardar(v("b"), true)
        assertEquals(b, Biblioteca.leer(JSONObject(b.aJson().toString()))); assertEquals(Biblioteca(), Biblioteca.leer(JSONObject()))
    }

    @Test fun loMasNuevoPrimero() {
        val l = listOf("120 vistas · hace 2 días", "hace 5 minutos", "1,2 M de vistas · hace 3 semanas", "sin dato", "hace 4 horas", "2 years ago")
        assertEquals(listOf("hace 5 minutos", "hace 4 horas", "120 vistas · hace 2 días", "1,2 M de vistas · hace 3 semanas", "2 years ago", "sin dato"), l.sortedBy(Locales::haceCuanto))
    }

    private val zona = ZoneId.of("America/Santiago")
    private fun datos(x: String) = JSONObject("""{"microformat":{"playerMicroformatRenderer":{$x}}}""")

    @Test fun laHoraEnQueSeSubio() {
        val ahora = Instant.parse("2027-01-01T06:00:00Z")
        fun t(x: String) = Subido.texto(Subido.leer(datos(x))!!, ahora, zona)
        assertEquals("Subido a las 22:01", t(""""publishDate":"2026-12-31T17:01:57-08:00""""))
        assertEquals("25 de octubre de 2009, 03:57", t(""""publishDate":"2009-10-24T23:57:33-07:00""""))
        assertEquals("En vivo desde las 00:48", t(""""publishDate":"2026-12-31T19:47:22-08:00","liveBroadcastDetails":{"isLiveNow":true,"startTimestamp":"2027-01-01T03:48:15+00:00"}"""))
        assertNull(Subido.leer(datos(""""publishDate":"1969-12-31T16:00:00-08:00""""))); assertNull(Subido.leer(JSONObject()))
    }
}
