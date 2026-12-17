package com.mochii.tube

import com.mochii.tube.data.Cola
import com.mochii.tube.data.Dislikes
import com.mochii.tube.data.Video
import com.mochii.tube.ui.columnasFeed
import com.mochii.tube.ui.estantesShorts
import org.junit.Assert.assertEquals
import org.junit.Test

/** Lógica nueva de la 0.6.x que no depende de la pantalla. */
class LogicaNuevaTest {
    @Test fun dislikesCortos() {
        assertEquals("950", Dislikes.corto(950))
        assertEquals("1.2 K", Dislikes.corto(1234))
        assertEquals("5 K", Dislikes.corto(5000))
        assertEquals("48 K", Dislikes.corto(48_200))
        assertEquals("2.5 M", Dislikes.corto(2_500_000))
        assertEquals("3 M", Dislikes.corto(3_000_000))
    }

    @Test fun columnasSegunAncho() {
        // Teléfono vertical: banners y filas de a 1, grilla de a 2.
        assertEquals(1, columnasFeed(0, 411)); assertEquals(1, columnasFeed(1, 411)); assertEquals(2, columnasFeed(2, 411))
        // Horizontal (~780 dp): de a 2 y la grilla de a 4.
        assertEquals(2, columnasFeed(0, 780)); assertEquals(2, columnasFeed(1, 780)); assertEquals(4, columnasFeed(2, 780))
    }

    @Test fun estantesDeShorts() {
        // El primero después de 3 videos y luego uno cada 12 (como el feed de YouTube).
        assertEquals(0, estantesShorts(0)); assertEquals(0, estantesShorts(2)); assertEquals(1, estantesShorts(3))
        assertEquals(1, estantesShorts(14)); assertEquals(2, estantesShorts(15)); assertEquals(3, estantesShorts(27))
    }

    private fun v(id: String) = Video(id, "t$id", "a", "", null, 0, null, false, false, false, 0, null, null, Video.Kind.VIDEO, null)

    @Test fun colaReproducirAContinuacion() {
        Cola.alAbrir("x") // limpia restos
        listOf("a", "b", "c").forEach { Cola.quitar(it) }
        Cola.agregarAlFinal(v("a")); Cola.agregarAlFinal(v("b"))
        Cola.agregarSiguiente(v("c"))
        assertEquals(listOf("c", "a", "b"), Cola.agregados.map { it.id })
        // Al abrir uno de la cola, sale de ella.
        Cola.alAbrir("c")
        assertEquals(listOf("a", "b"), Cola.agregados.map { it.id })
        Cola.quitar("a")
        assertEquals(listOf("b"), Cola.agregados.map { it.id })
    }
}
