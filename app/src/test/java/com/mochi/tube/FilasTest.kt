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

    @Test fun lasFilasDelVideoVanEnOrden() {
        assertEquals(listOf("A continuación", "También te puede gustar", "Más de este canal", "Recomendados"),
            EstadoTele.filasDelVideo("a", listOf(f("Lo de YouTube", "b"), f("", "c")), "canal").map { it.titulo })
        assertEquals(listOf("Recomendados"), EstadoTele.filasDelVideo("a", emptyList(), null).map { it.titulo })
    }
}
