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

    private val uc = "UC" + "a".repeat(22)
    private fun id(n: Int) = "video%06d".format(n)

    @Test fun seGuardaYSeLeeIgual() {
        val b = Biblioteca().ver(v(id(1), ms = 5)).seguir(CanalLocal(uc, "Ñandú", "https://yt3.ggpht.com/y"), true).guardar(v(id(2)), true).crearLista("local:x", "Cocina").poner("local:x", v(id(3)), true)
        assertEquals(b.huella(), Biblioteca.leer(JSONObject(b.aJson().toString())).huella()); assertEquals(b, Biblioteca.leer(JSONObject(b.aJson().toString()))); assertEquals(Biblioteca(), Biblioteca.leer(JSONObject()))
    }

    @Test fun loGuardadoAntesSigueEnSuOrden() {
        fun x(n: Int) = """{"id":"${id(n)}","t":"T$n","a":"A","d":100000,"m":5}"""
        val b = Biblioteca.leer(JSONObject("""{"vistos":[${x(1)},${x(2)}],"luego":[${x(3)},${x(4)}],"canales":[{"id":"$uc","n":"C","f":""}]}"""))
        assertEquals(listOf(id(1), id(2)), b.vistos.sortedByDescending { it.cuando }.map { it.id }); assertEquals(listOf(id(3), id(4)), b.luego.map { it.id }); assertEquals(1, b.canales.size)
        assertEquals(id(1), b.ver(v(id(1))).vistos.first().id)
    }

    @Test fun dosCopiasTerminanIguales() {
        val base = Biblioteca().ver(v(id(1)), 100).guardar(v(id(2)), true, 100).crearLista("local:x", "Cocina", 100).poner("local:x", v(id(3)), true, 100).seguir(CanalLocal(uc, "C", null), true, 100)
        val ahora = System.currentTimeMillis()
        val celular = base.ver(v(id(1), ms = 9), ahora).poner("local:x", v(id(4)), true, ahora).guardar(v(id(2)), false, ahora)
        val tele = base.ver(v(id(5)), ahora + 5).renombrarLista("local:x", "Recetas", ahora + 5).seguir(CanalLocal(uc, "C", null), false, ahora + 5)
        val a = celular.mezclar(tele); val b = tele.mezclar(celular)
        assertEquals(a.huella(), b.huella()); assertEquals(a.huella(), a.mezclar(b).huella())
        assertEquals(listOf(id(5), id(1)), a.vistos.map { it.id }); assertEquals(9L, a.vistos.last().ms)
        assertTrue(a.luego.isEmpty()); assertTrue(a.canales.isEmpty())
        assertEquals("Recetas", a.lista("local:x")!!.nombre); assertEquals(listOf(id(3), id(4)), a.lista("local:x")!!.videos.map { it.id })
    }

    @Test fun loBorradoNoVuelveYUnRelojAdelantadoNoManda() {
        val ahora = System.currentTimeMillis()
        val b = Biblioteca().crearLista("local:x", "L", ahora).poner("local:x", v(id(1)), true, ahora)
        assertTrue(b.borrarLista("local:x", ahora + 1).mezclar(b).listas.isEmpty()); assertTrue(b.mezclar(b.borrarLista("local:x", ahora + 1)).listas.isEmpty())
        val adelantado = b.poner("local:x", v(id(2)), true, ahora + 3600_000)
        assertTrue(adelantado.mezclar(adelantado.poner("local:x", v(id(2)), false, ahora)).lista("local:x")!!.videos.none { it.id == id(2) })
    }

    @Test fun loRaroDelOtroAparatoSeSalta() {
        val b = Biblioteca.leer(JSONObject("""{"vistos":[{"id":"../../x","t":"a","c":1},{"id":"${id(1)}","t":"ok","c":99999999999999,"m":-5}],"canales":[{"id":"malo","n":"x"},{"id":"$uc","n":"C","f":"http://192.168.1.1/x","c":1}],"listas":[{"id":"../x","n":"L","c":1}]}"""))
        assertEquals(listOf(id(1)), b.vistos.map { it.id }); assertEquals(0L, b.vistos[0].ms); assertTrue(b.vistos[0].cuando < System.currentTimeMillis() + 25 * 3600_000L)
        assertEquals(1, b.canales.size); assertNull(b.canales[0].foto); assertTrue(b.todasListas.isEmpty())
    }

    @Test fun unNombreLargoQuedaIgualEnLosDos() {
        val n = "a".repeat(59) + " bcd"; val g = Biblioteca.nombreDeLista(n)
        assertEquals(g, Biblioteca.nombreDeLista(g)); val b = Biblioteca().crearLista("local:x", g); assertEquals(b.huella(), Biblioteca.leer(JSONObject(b.aJson().toString())).huella())
    }

    @Test fun laClaveDeCuatroNumeros() {
        val g = com.mochi.tube.data.Clave.guardar("0427"); val k = com.mochi.tube.data.Clave
        assertTrue(k.bienFormada(g)); assertTrue(k.es("0427", g)); assertTrue(!k.es("4270", g)); assertTrue("0427" !in g); assertTrue(!k.es("0427", "")); assertTrue(!k.valida("12a4") && !k.valida("123") && k.valida("0000"))
        assertEquals(0L, k.espera(4)); assertEquals(30_000L, k.espera(5)); assertEquals(60_000L, k.espera(6)); assertEquals(k.espera(11), k.espera(99))
    }

    @Test fun loMasNuevoPrimero() {
        val l = listOf("120 vistas · hace 2 días", "hace 5 minutos", "1,2 M de vistas · hace 3 semanas", "sin dato", "hace 4 horas", "2 years ago")
        assertEquals(listOf("hace 5 minutos", "hace 4 horas", "120 vistas · hace 2 días", "1,2 M de vistas · hace 3 semanas", "2 years ago", "sin dato"), l.sortedBy(Locales::haceCuanto))
    }

    @Test fun lasFechasCortasTambienSeEntienden() {
        val h = Locales::haceCuanto
        assertEquals(300L, h("Ado · 497 k hace 5 h")); assertEquals(10L, h("1.2 M hace 10 min")); assertEquals(1_440L, h("10 k hace 1 día")); assertEquals(20_160L, h("833 hace 2 sem"))
        assertEquals(17 * 525_600L, h("887 hace 17 a")); assertEquals(3 * 43_200L, h("hace 3 meses")); assertEquals(16 * 525_600L, h("2.5B 16y ago")); assertEquals(120L, h("5 views · 2 hours ago")); assertEquals(0L, h("hace 30 s"))
        assertEquals(Long.MAX_VALUE, h("1,2 M de vistas"))
    }

    @Test fun elCanalEscondidoEnSuLlave() {
        fun b64(b: ByteArray) = java.util.Base64.getUrlEncoder().encodeToString(b)
        fun campo(n: Int, t: String) = byteArrayOf((n shl 3 or 2).toByte(), t.length.toByte()) + t.toByteArray()
        val canal = "UC_x5XG1OV2P6uZZ5FSM9Ttw"; val k = com.mochi.tube.data.Importar
        val adentro = b64(campo(2, canal)); val llave = b64(campo(1, "FEsubscriptions") + campo(3, adentro))
        assertEquals(canal, k.canalEn(llave)); assertEquals(canal, k.canalEn(java.net.URLEncoder.encode(llave, "UTF-8"))); assertEquals(canal, k.canalEn(adentro))
        assertNull(k.canalEn(b64(campo(1, "FEsubscriptions")))); assertNull(k.canalEn("no es nada")); assertNull(k.canalEn(b64(campo(1, canal) + campo(2, "UC" + "b".repeat(22)))))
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
