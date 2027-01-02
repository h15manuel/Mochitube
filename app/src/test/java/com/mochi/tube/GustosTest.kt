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
}
