package com.mochi.tube

import com.mochi.tube.data.Enlaces
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EnlacesTest {
    @Test fun idDeTodosLosFormatos() {
        val id = "dQw4w9WgXcQ"
        listOf(
            "https://www.youtube.com/watch?v=$id",
            "https://m.youtube.com/watch?feature=share&v=$id&t=10",
            "https://youtu.be/$id?si=abc",
            "https://youtube.com/shorts/$id",
            "https://www.youtube.com/live/$id?feature=share",
            "https://www.youtube.com/embed/$id",
            "Mirá esto https://youtu.be/$id 😂",
            "https://music.youtube.com/watch?v=$id&list=RDAMVM",
        ).forEach { assertEquals(it, id, Enlaces.idDeVideo(it)) }
    }

    @Test fun sinVideoDevuelveNull() {
        assertNull(Enlaces.idDeVideo("https://www.youtube.com/@canal"))
        assertNull(Enlaces.idDeVideo("hola"))
        // Un ID más largo que 11 no es un video.
        assertNull(Enlaces.idDeVideo("https://youtu.be/abcdefghijklmnop"))
    }

    @Test fun esShort() {
        val id = "dQw4w9WgXcQ"
        org.junit.Assert.assertTrue(Enlaces.esShort("https://youtube.com/shorts/$id?si=abc"))
        org.junit.Assert.assertTrue(Enlaces.esShort("https://m.youtube.com/shorts/$id"))
        org.junit.Assert.assertFalse(Enlaces.esShort("https://www.youtube.com/watch?v=$id"))
        org.junit.Assert.assertFalse(Enlaces.esShort("https://youtu.be/$id"))
    }

    @Test fun segundoInicial() {
        assertEquals(0L, Enlaces.segundoInicial("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals(90L, Enlaces.segundoInicial("https://youtu.be/dQw4w9WgXcQ?t=90"))
        assertEquals(90L, Enlaces.segundoInicial("https://youtu.be/dQw4w9WgXcQ?t=90s"))
        assertEquals(90L, Enlaces.segundoInicial("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=1m30s"))
        assertEquals(3723L, Enlaces.segundoInicial("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=1h2m3s"))
        assertEquals(42L, Enlaces.segundoInicial("https://www.youtube.com/embed/dQw4w9WgXcQ?start=42"))
    }

    @Test fun seguirDondeQuedo() {
        // 50 % de 10 minutos = 5:00, menos 5 s.
        assertEquals(295_000L, Enlaces.inicioPorVisto(50, 600_000, false))
        assertEquals(0L, Enlaces.inicioPorVisto(0, 600_000, false))
        assertEquals(0L, Enlaces.inicioPorVisto(97, 600_000, false)) // casi terminado: desde el principio
        assertEquals(0L, Enlaces.inicioPorVisto(50, 600_000, true)) // directo
        assertEquals(0L, Enlaces.inicioPorVisto(50, 0, false)) // sin duración
        assertEquals(0L, Enlaces.inicioPorVisto(1, 100_000, false)) // no queda negativo
    }

    @Test fun tramosDeDescripcion() {
        val t = "00:00 Intro\n00:05 The cool thing\n1:02:03 final https://youtu.be/dQw4w9WgXcQ?t=5. Fin 3:75"
        val r = Enlaces.tramos(t)
        assertEquals(listOf(0L, 5_000L, 3_723_000L), r.mapNotNull { it.ms })
        assertEquals(listOf("https://youtu.be/dQw4w9WgXcQ?t=5"), r.mapNotNull { it.url })
        // «3:75» no es un tiempo; el «t=5» del enlace tampoco.
        assertEquals(4, r.size)
        assertEquals("00:05", t.substring(r[1].desde, r[1].hasta))
    }

    @Test fun capitulos() {
        val d = "Video\n00:00 Intro\n00:05 - The cool thing\n0:17 End\nhttps://x.com 1:00"
        assertEquals(listOf(Enlaces.Capitulo(0, "Intro"), Enlaces.Capitulo(5_000, "The cool thing"), Enlaces.Capitulo(17_000, "End")), Enlaces.capitulos(d))
        assertEquals(emptyList<Enlaces.Capitulo>(), Enlaces.capitulos("1:00 a\n2:00 b")) // no empieza en 0:00
        assertEquals(emptyList<Enlaces.Capitulo>(), Enlaces.capitulos("0:00 a\n2:00 b\n1:00 c")) // desordenado
    }

    @Test fun lineaSinRepetidos() {
        assertEquals("Lofi Girl · 12K watching", Enlaces.lineaInfo("Lofi Girl • 12K watching", "Lofi Girl · 12K watching"))
        assertEquals("Canal · 1 M de vistas · hace 2 días", Enlaces.lineaInfo("Canal", "1 M de vistas · hace 2 días"))
        assertEquals("Erispheria · 8,8 K vistas", Enlaces.lineaInfo("Erispheria", "@Erispheria · 8,8 K vistas")); assertEquals("@solo", Enlaces.lineaInfo("", "@solo"))
        assertEquals("E · 10 K vistas · hace 2 horas", Enlaces.lineaInfo("E", "10 K vistas · Transmitido hace 2 horas"))
        assertEquals("5 K vistas · hace 1 día", Enlaces.lineaInfo("4K", "4K · 5 K vistas · hace 1 día")); assertEquals("4K Travel · 2 K vistas", Enlaces.lineaInfo("4K Travel", "2 K vistas"))
        assertEquals("24 Horas - TVN Chile · 41 · hace 5 min", Enlaces.lineaInfo("24 Horas - TVN Chile", "24 Horas - TVN Chile\u2003 41 \u2003hace 5 min")); assertEquals("Ado · 497 k · hace 1 día", Enlaces.lineaInfo("Ado", "497 k    hace 1 día"))
        assertEquals("", Enlaces.lineaInfo("", null))
    }

    private fun v(id: String, shorts: Boolean = false) = com.mochi.tube.data.Video(id, id, "", "", null, 60_000, null, false, false, shorts, 0, null, null, com.mochi.tube.data.Video.Kind.VIDEO, null)

    @Test fun colaSigueEnOrden() {
        val cola = listOf(v("a"), v("b", shorts = true), v("c"))
        assertEquals("c", Enlaces.siguienteEnCola(cola, "a")?.id) // se salta el Short
        assertNull(Enlaces.siguienteEnCola(cola, "c")) // último
        assertNull(Enlaces.siguienteEnCola(cola, "x")) // no está en la cola
    }

    @Test fun colaSeVaciaAlAbrirOtro() {
        com.mochi.tube.data.Cola.poner("Ver más tarde", listOf(v("a"), v("c")))
        com.mochi.tube.data.Cola.alAbrir("a") // vino de la lista
        com.mochi.tube.data.Cola.alAbrir("c") // el próximo de la cola: sigue
        assertEquals(2, com.mochi.tube.data.Cola.videos.size)
        com.mochi.tube.data.Cola.alAbrir("zzz") // otro video cualquiera
        assertEquals(0, com.mochi.tube.data.Cola.videos.size)
    }
}
