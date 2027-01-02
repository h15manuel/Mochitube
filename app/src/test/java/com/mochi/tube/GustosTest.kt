package com.mochi.tube

import com.mochi.tube.data.Biblioteca
import com.mochi.tube.data.CanalDeGrupo
import com.mochi.tube.data.CanalLocal
import com.mochi.tube.data.GrupoCanales
import com.mochi.tube.data.Gustos
import com.mochi.tube.data.Perfil
import com.mochi.tube.data.Respaldo
import com.mochi.tube.data.VideoLocal
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GustosTest {
    private val canal = "UC" + "a".repeat(22); private val video = "abcdefghijk"
    private val g1 = GrupoCanales("grupo:" + "0".repeat(8) + "-0000-0000-0000-" + "0".repeat(12), "Noticias", listOf(CanalDeGrupo(canal, "Canal")))

    @Test fun seOcultaYSePerdona() {
        val a = Gustos().ocultar(canal, "Canal", true, 100).ocultar(video, "Video", true, 101)
        assertEquals(listOf(video, canal), a.ocultos.map { it.id }); assertTrue(a.ocultos[1].canal)
        val b = a.ocultar(canal, "", false, 102)
        assertEquals(listOf(video), b.ocultos.map { it.id }); assertEquals("Canal", b.todosOcultos.first { it.id == canal }.nombre)
        assertEquals("un id raro no entra", Gustos(), Gustos().ocultar("x y", "", true))
    }

    @Test fun enDosAparatosMandaLoUltimo() {
        val ahora = System.currentTimeMillis()
        val a = Gustos().ocultar(canal, "Canal", true, ahora); val b = a.ocultar(canal, "", false, ahora + 5)
        assertTrue(a.mezclar(b).ocultos.isEmpty()); assertEquals(a.mezclar(b).huella(), b.mezclar(a).huella())
        assertNotEquals(a.huella(), b.huella())
    }

    @Test fun vaYVuelveEnteroYLoRaroSeSalta() {
        val a = Gustos().ocultar(canal, "Canal", true, 50).ponerGrupo(g1, 60)
        assertEquals(a, Gustos.leer(JSONObject(a.aJson().toString())))
        assertEquals(Gustos(), Gustos.leer(JSONObject("""{"o":[{"id":"<x>"},7],"g":[{"id":"grupo:no","n":"x"}]}""")))
        assertEquals(Gustos(), Gustos.leer(null))
    }

    /** Una tele con la versión anterior no sabe de gustos: la huella de siempre no puede cambiar por ellos. */
    @Test fun laHuellaDeSiempreNoCambia() {
        val b = Biblioteca().seguir(CanalLocal(canal, "Canal", null), true, 10)
        assertEquals(b.huella(), b.copy(gustos = Gustos().ocultar(video, "", true, 20)).huella())
        val viejo = b.copy(gustos = Gustos().ocultar(video, "v", true, 20)); val suya = Biblioteca.leer(b.aJson().apply { remove("gustos") })
        assertEquals("lo mío no se pierde al juntarme con ella", 1, viejo.mezclar(suya).gustos.ocultos.size)
    }

    @Test fun unGrupoReconoceSusVideos() {
        val v = VideoLocal(video, "t", "Otro").aVideo()
        assertTrue("por id, aunque el nombre cambie", g1.tiene(v.copy(channelId = canal)))
        assertFalse(g1.tiene(v)); assertTrue("sin id, por nombre", g1.tiene(v.copy(author = " canal ")))
        assertFalse("otro canal con el mismo nombre no entra", g1.tiene(v.copy(author = "Canal", channelId = "UC" + "b".repeat(22))))
    }

    @Test fun borrarUnGrupoLoDejaSinCanales() {
        val x = Gustos().ponerGrupo(g1, 10).borrarGrupo(g1.id)
        assertTrue(x.grupos.isEmpty()); assertTrue(x.todosGrupos.single().canales.isEmpty())
    }

    @Test fun elRespaldoNoLlevaLaClaveNiLosVinculos() {
        val p = Perfil("id-secreto", "Ñandú & Cía", "f:1", "CLAVESECRETA", 5, "GRUPOSECRETO", setOf("APARATO"))
        val b = Biblioteca().guardar(VideoLocal(video, "Título", "Canal"), true, 10).seguir(CanalLocal(canal, "Canal", null), true, 11)
        val x = Respaldo.escribir(p, b, 1_000)
        listOf("id-secreto", "CLAVESECRETA", "GRUPOSECRETO", "APARATO").forEach { assertFalse(it, it in String(x)) }
        val l = Respaldo.leer(x)!!
        assertEquals("Ñandú & Cía", l.nombre); assertEquals(b, l.b); assertEquals("1 canal, 1 lista con 1 video, 0 videos vistos", l.resumen)
        assertTrue(Respaldo.archivo(p, 0).startsWith("mochi-tube-n")); assertFalse(Respaldo.archivo(p, 0).contains(Regex("[^a-z0-9.-]")))
    }

    @Test fun unArchivoDanadoOAjenoSeRechaza() {
        val x = Respaldo.escribir(Perfil("a", "b"), Biblioteca())
        assertNull(Respaldo.leer(x.copyOf(x.size / 2))); assertNull(Respaldo.leer("{}".toByteArray())); assertNull(Respaldo.leer(ByteArray(0)))
        assertNull(Respaldo.leer("""{"app":"otra","v":1,"b":{}}""".toByteArray())); assertNull(Respaldo.leer(ByteArray(Respaldo.TOPE + 1)))
    }

    private fun v(i: Int) = VideoLocal("video%06d".format(i), "Título $i", "Canal")

    @Test fun loQuitadoDelHistorialNoVuelve() {
        val a = Biblioteca().ver(v(1), 10).ver(v(2), 20); val b = a.sacarVisto(v(1).id, 30)
        assertEquals(listOf(v(2).id), b.historial.map { it.id })
        val m = b.vistos.first { it.fuera }; assertEquals("" to "", m.titulo to m.autor)
        assertEquals("el otro aparato no lo devuelve", b.historial, b.mezclar(a).historial); assertEquals(b.mezclar(a).huella(), a.mezclar(b).huella())
        assertEquals("la marca se guarda y se lee", b, Biblioteca.leer(JSONObject(b.aJson().toString())))
        assertEquals("verlo de nuevo lo trae", 2, b.ver(v(1), 40).historial.size); assertEquals(b, b.sacarVisto("no-existe-x"))
    }

    @Test fun elRespaldoDevuelveLoQuitadoDelHistorial() {
        val a = Biblioteca().ver(v(1), 10).ver(v(2), 20); val b = a.sacarVisto(v(1).id, 30)
        val x = b.sumarVistos(a.vistos)
        assertEquals(setOf(v(1).id, v(2).id), x.historial.map { it.id }.toSet()); assertEquals("sin repetidos", 2, x.vistos.size)
        assertEquals("el otro aparato no lo vuelve a quitar", 2, x.mezclar(b).historial.size)
        assertEquals("lo que ya se ve no cambia", a, a.sumarVistos(listOf(v(1).copy(ms = 5, cuando = 99))))
        assertEquals("lo quitado en el respaldo no quita nada", a, a.sumarVistos(b.vistos.filter { it.fuera }))
    }

    /** Lo que una versión anterior a los grupos lee y vuelve a mandar: los mismos campos de siempre, sin «gustos». */
    private fun versionVieja(b: Biblioteca): Biblioteca {
        val j = JSONObject(b.aJson().toString()); assertEquals("la versión vieja la acepta", 2, j.getInt("v"))
        val x = JSONObject(); listOf("v", "vistos", "canales", "listas").forEach { x.put(it, j.get(it)) }
        return Biblioteca.leer(x)
    }

    @Test fun conUnaVersionViejaNoSePierdeNada() {
        val a = Biblioteca().ver(v(1), 10).ver(v(2), 20).sacarVisto(v(1).id, 30).seguir(CanalLocal(canal, "Canal", null), true, 40)
            .let { it.copy(gustos = it.gustos.ocultar(video, "Un video", true).ponerGrupo(g1, 50)) }
        val vieja = versionVieja(a)
        assertTrue(vieja.gustos.ocultos.isEmpty() && vieja.gustos.grupos.isEmpty())
        val vuelta = a.mezclar(vieja.ver(v(3), 60))
        assertEquals("los grupos y lo oculto siguen", a.gustos, vuelta.gustos)
        assertEquals("llega lo que vio la otra", listOf(v(3).id, v(2).id), vuelta.historial.map { it.id }); assertEquals(a.canales, vuelta.canales)
        assertEquals("las huellas se igualan y dejan de mandarse cosas", vuelta.huella(), versionVieja(vuelta).huella())
    }

    @Test fun loQueSeBuscaEnUnCanalNoRompeElPedido() {
        for (q in listOf("educación", "dice \"hola\"", "a\\b", "50% real")) assertEquals(q, JSONObject("{\"query\":\"${com.mochi.tube.data.Enlaces.sinRomper(q)}\"}").getString("query"))
        assertEquals("sin saltos", "ab", com.mochi.tube.data.Enlaces.sinRomper(" a\nb ")); assertEquals(100, com.mochi.tube.data.Enlaces.sinRomper("x".repeat(300)).length)
    }

    @Test fun seguirUnaLista() {
        val p = com.mochi.tube.data.Partir; val min = 60_000L
        fun l(vararg visto: Int) = visto.mapIndexed { i, x -> v(i).aVideo().copy(durationMs = 10 * min, watched = x) }
        assertEquals("el que quedó a medias", 2, p.desde(l(100, 0, 40, 0))); assertEquals("el que viene tras el último visto", 2, p.desde(l(100, 97, 0, 0)))
        assertNull("sin empezar", p.desde(l(0, 0))); assertNull("todos vistos", p.desde(l(100, 100))); assertNull(p.desde(emptyList()))
        val local = p.conAvance(listOf(v(1).aVideo(), v(2).aVideo()), listOf(v(2).copy(durMs = 10 * min, ms = 5 * min), v(1).copy(durMs = min, ms = min, fuera = true)))
        p.anotar("y:prueba", v(1).copy(durMs = 10 * min, ms = 10 * min)); p.anotar("y:prueba", v(2).copy(durMs = 10 * min, ms = 2 * min))
        val cargada = listOf(v(1).aVideo().copy(durationMs = 10 * min, watched = 30), v(2).aVideo(), v(3).aVideo())
        assertEquals("con YouTube manda lo que viste recién, no lo que traía la lista", 1, p.desde(p.conAvance(cargada, p.vistosDe("y:prueba"))))
        assertTrue("lo de una cuenta no se ve en otra", p.vistosDe("y:otra").isEmpty())
        assertEquals("el avance sale del historial; lo quitado no cuenta", listOf(0, 50), local.map { it.watched }); assertEquals(1, p.desde(local))
    }

    @Test fun mezclarNoPierdeNiRepite() {
        val p = com.mochi.tube.data.Partir; val l = List(20) { v(it).aVideo() }
        for (s in 0..30) { val m = p.mezclar(l, kotlin.random.Random(s)); assertEquals(l.map { it.id }.toSet(), m.map { it.id }.toSet()); assertEquals(20, m.size); assertNotEquals(l.first().id, m.first().id) }
        assertEquals("ni directos, ni estrenos, ni Shorts", listOf(l[3].id), p.mezclar(listOf(l[0].copy(live = true), l[1].copy(upcoming = true), l[2].copy(shorts = true), l[3])).map { it.id })
        assertEquals(p.TOPE, p.mezclar(List(300) { v(it).aVideo() }).size)
    }

    @Test fun laSuscripcionSeLeeDeLosVideosDelCanal() {
        val s = com.mochi.tube.ui.SuscripcionDeCanal
        assertTrue(s.sirve(canal)); assertFalse("una lista no se sigue", s.sirve("VLPL123"))
        val l = List(5) { v(it).aVideo() }
        assertEquals("hasta tres, sin repetir", l.take(3).map { it.id }, s.candidatos(listOf(l[0]) + l))
        assertTrue(s.candidatos(listOf(l[0].copy(kind = com.mochi.tube.data.Video.Kind.PLAYLIST))).isEmpty())
    }

    @Test fun conElHistorialLlenoLasHuellasSeIgualan() {
        val lleno = (1..Biblioteca.TOPE_VISTOS).fold(Biblioteca()) { b, i -> b.ver(v(i), 1_000L + i) }
        val b = lleno.sacarVisto(v(5).id, 9_000); assertEquals(Biblioteca.TOPE_VISTOS, b.vistos.size)
        val x = b.mezclar(lleno); val y = lleno.mezclar(b); assertEquals(x.huella(), y.huella()); assertEquals(x.huella(), x.mezclar(y).huella())
    }

    @Test fun laColaSeGuardaYVence() {
        val dia = 24 * 3600_000L; val l = listOf(v(1).aVideo(), v(2).aVideo()); val s = com.mochi.tube.data.Cola.escribir(l, 1_000)
        assertEquals(l.map { it.id }, com.mochi.tube.data.Cola.leer(s, 1_000 + 7 * dia).map { it.id })
        assertTrue(com.mochi.tube.data.Cola.leer(s, 1_001 + 7 * dia).isEmpty()); assertTrue("reloj para atrás", com.mochi.tube.data.Cola.leer(s, 999).isEmpty())
        for (x in listOf(null, "", "{", "{\"c\":1000}", "{\"c\":1000,\"v\":[{\"id\":\"<x>\"}]}")) assertTrue("$x", com.mochi.tube.data.Cola.leer(x, 1_000).isEmpty())
    }

    @Test fun laListaDeUnaCuentaNoSigueEnOtra() {
        val c = com.mochi.tube.data.Cola
        c.poner("Lista de A", listOf(v(1).aVideo(), v(2).aVideo())); c.alAbrir(v(1).id); c.agregarAlFinal(v(3).aVideo())
        c.soltarTodo(); c.alAbrir(v(1).id) // la otra cuenta abre el mismo video desde Inicio
        assertTrue(c.videos.isEmpty()); assertTrue(c.agregados.isEmpty()); assertEquals("", c.nombre)
    }
}
