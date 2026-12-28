package com.mochi.tube

import com.mochi.tube.data.Fila
import com.mochi.tube.data.Video
import com.mochi.tube.ui.tele.EstadoTele
import org.junit.Assert.assertEquals
import org.junit.Test

class FilasTest {
    private fun v(id: String) = Video(id, "", "", "", null, 0, null, false, false, false, 0, null, null, Video.Kind.VIDEO, null)
    private fun f(t: String, vararg ids: String) = Fila(t, ids.map(::v), null)

    @Test fun cadaVideoUnaSolaVezYSinElQueSeVe() {
        val r = EstadoTele.sinRepetir("a", listOf(f("1", "a", "b", "c", "b"), f("2", "c", "d"), f("3", "b", "a")))
        assertEquals(listOf("1" to listOf("b", "c"), "2" to listOf("d")), r.map { x -> x.title to x.items.map { it.id } })
    }

    @Test fun losGrupitosSeJuntan() {
        assertEquals(listOf(5), EstadoTele.juntar(listOf(f("", "b", "c"), f("x", "d"), f("", "e", "g"))).map { it.items.size })
        val r = EstadoTele.juntar((1..10).map { f("", "a$it", "b$it") })
        assertEquals(listOf(12, 8), r.map { it.items.size }); assertEquals("a7", r[1].items.first().id)
    }

    @Test fun lasFilasDelVideoVanEnOrden() {
        val muchos = (1..20).map { "v$it" }.toTypedArray()
        assertEquals(listOf("A continuación", "Directos", "También te puede gustar", "Más de este canal", "Recomendados"),
            EstadoTele.filasDelVideo("a", listOf(f("", *muchos), f("Directos", "p", "q", "r", "s"), f("", "c")), "canal").map { it.titulo })
        assertEquals(listOf("Recomendados"), EstadoTele.filasDelVideo("a", emptyList(), null).map { it.titulo })
    }
}
