package com.mochi.tube

import com.mochi.tube.avisos.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class CriterioTest {
    private val z = ZoneId.of("America/Santiago")
    private val h = Horario()
    private fun hora(dia: Int, hora: Int, min: Int = 0) = LocalDateTime.of(2026, 12, dia, hora, min).atZone(z).toInstant().toEpochMilli()
    private fun av(id: String, canal: String, llego: Long) = Aviso(id, "Video $id", canal, null, null, false, llego)
    /** Lleva 10 días aprendiendo y ve mucho a «Favorito». */
    private fun base() = Estado(desde = hora(1, 12), estrenado = true, resumenDia = "2026-12-11", mirados = (1..5).associate { "m$it" to Mirado("favorito", 90) })
    private fun paso(e: Estado, nuevos: List<Aviso>, ahora: Long, vistos: Set<String> = emptySet(), ocupado: Boolean = false) =
        Criterio.paso(e, nuevos, emptyList(), vistos, ahora, ocupado, h, z)

    @Test fun elFavoritoAvisaYElRestoEspera() {
        val t = hora(12, 15)
        val p = paso(base(), listOf(av("a", "Favorito", t), av("b", "Otro", t)), t)
        assertEquals(listOf("a"), p.sueltos.map { it.id }); assertTrue(p.resumen.isEmpty())
        assertEquals(listOf("b"), p.estado.esperan.map { it.id })
        val r = paso(p.estado, emptyList(), hora(12, 20, 5))
        assertEquals(listOf("b"), r.resumen.map { it.id }); assertTrue(r.sueltos.isEmpty())
        assertTrue("un solo resumen al día", paso(r.estado, listOf(av("c", "Otro", hora(12, 21))), hora(12, 21)).resumen.isEmpty())
    }

    @Test fun cambiarLaHoraNoRepiteElResumen() {
        val e = base().copy(resumenDia = "2026-12-12") // el de hoy ya salió a las 9 y ahora se eligen las 20
        val p = paso(e, listOf(av("a", "Otro", hora(12, 15))), hora(12, 15))
        assertTrue(p.resumen.isEmpty()); assertEquals("2026-12-12", p.estado.resumenDia)
        assertEquals(1, paso(p.estado, emptyList(), hora(13, 20)).resumen.size)
    }

    @Test fun noRepite() {
        val t = hora(12, 15); val a = av("a", "Favorito", t)
        val p = paso(base(), listOf(a), t)
        assertTrue(paso(p.estado, listOf(a), t + 1000).sueltos.isEmpty())
    }

    @Test fun topeDelDiaYSobranteAlResumen() {
        val t = hora(12, 15)
        val p = paso(base(), (1..7).map { av("v$it", "Favorito", t) }, t)
        assertEquals(5, p.sueltos.size)
        assertEquals(2, paso(p.estado, emptyList(), hora(12, 20)).resumen.size)
        assertEquals("mañana vuelve a contar", 1, paso(p.estado, listOf(av("n", "Favorito", hora(13, 9))), hora(13, 9)).sueltos.count { it.id == "n" })
    }

    @Test fun deNocheYViendoEspera() {
        val n = hora(12, 23, 30)
        val p = paso(base().copy(resumenDia = "2026-12-12"), listOf(av("a", "Favorito", n)), n)
        assertTrue(p.sueltos.isEmpty())
        assertTrue(paso(p.estado, emptyList(), hora(13, 7, 59)).sueltos.isEmpty())
        assertTrue(paso(p.estado, emptyList(), hora(13, 8, 5), ocupado = true).sueltos.isEmpty())
        assertEquals(1, paso(p.estado, emptyList(), hora(13, 8, 5)).sueltos.size)
    }

    @Test fun elResumenRespetaElSilencio() {
        val tarde = Horario(resumen = 22, nocheDesde = 22, nocheHasta = 7)
        fun p(e: Estado, l: List<Aviso>, t: Long) = Criterio.paso(e, l, emptyList(), emptySet(), t, false, tarde, z)
        val a = p(base(), listOf(av("b", "Otro", hora(12, 15))), hora(12, 15))
        assertTrue(p(a.estado, emptyList(), hora(12, 22, 10)).resumen.isEmpty())
        val m = p(a.estado, emptyList(), hora(13, 7, 5))
        assertEquals("llega al terminar la noche", 1, m.resumen.size)
        assertTrue(p(m.estado, listOf(av("c", "Otro", hora(13, 9))), hora(13, 9)).resumen.isEmpty())
        // El de las 20:00 que Android atrasó hasta la noche.
        val b = paso(base(), listOf(av("b", "Otro", hora(12, 15))), hora(12, 15)).estado
        assertTrue(paso(b, emptyList(), hora(12, 23, 30)).resumen.isEmpty())
        assertEquals(1, paso(b, emptyList(), hora(13, 8, 5)).resumen.size)
    }

    @Test fun elResumenNoPierdeNada() {
        val p = paso(base(), (1..12).map { av("v$it", "Otro", hora(12, 15)) }, hora(12, 20))
        assertEquals(12, p.resumen.size); assertEquals(12, p.estado.ultimos.size); assertTrue(p.estado.esperan.isEmpty())
    }

    @Test fun siempreNoTieneTope() {
        val e = base().copy(sueltos = 5, dia = "2026-12-12", canales = mapOf("otro" to Trato("Otro", Modo.SIEMPRE)))
        val p = paso(e, listOf(av("a", "Favorito", hora(12, 15)), av("b", "Otro", hora(12, 15))), hora(12, 15))
        assertEquals(listOf("b"), p.sueltos.map { it.id }); assertEquals(5, p.estado.sueltos)
    }

    @Test fun loYaVistoNoSale() {
        val t = hora(12, 15)
        val p = paso(base(), listOf(av("b", "Otro", t)), t)
        assertTrue(paso(p.estado, emptyList(), hora(12, 20), vistos = setOf("b")).resumen.isEmpty())
    }

    @Test fun menosYSiempre() {
        val t = hora(12, 15)
        val e = base().copy(canales = mapOf("favorito" to Trato("Favorito", Modo.MENOS), "otro" to Trato("Otro", Modo.SIEMPRE)))
        val p = paso(e, listOf(av("a", "Favorito", t), av("b", "Otro", t)), t)
        assertEquals(listOf("b"), p.sueltos.map { it.id })
        assertEquals("«Menos» solo va en el resumen", listOf("a"), paso(p.estado, emptyList(), hora(12, 20)).resumen.map { it.id })
    }

    @Test fun primerosDiasPideMas() {
        val e = Estado(desde = hora(12, 0), mirados = (1..3).associate { "m$it" to Mirado("x", 90) }) // 6 puntos
        assertFalse(Criterio.importa(e, "X", hora(12, 15)))
        assertTrue(Criterio.importa(e, "X", hora(16, 15)))
    }

    @Test fun abandonarResta() {
        val e = Estado(mirados = mapOf("a" to Mirado("x", 90), "b" to Mirado("x", 5), "c" to Mirado("x", 40)), canales = mapOf("x" to Trato("X", tocados = 1, descartados = 2)))
        assertEquals(2 - 1 + 1 + 2 - 1, Criterio.puntaje(e, "X"))
    }

    @Test fun masTarde() {
        assertEquals(hora(12, 18), Criterio.masTarde(hora(12, 15), h, z))
        assertEquals(hora(13, 8), Criterio.masTarde(hora(12, 21), h, z))
        assertEquals("pasada la medianoche", hora(13, 8), Criterio.masTarde(hora(12, 23), h, z))
        val a = av("a", "Otro", hora(10, 15)).copy(desde = hora(12, 18), pedido = true)
        val e = base().copy(esperan = listOf(a), sueltos = 5, dia = "2026-12-12")
        assertTrue(paso(e, emptyList(), hora(12, 17)).sueltos.isEmpty())
        assertEquals("lo pedido llega aunque se acabó el tope", listOf(a), paso(e, emptyList(), hora(12, 18, 10)).sueltos)
    }

    @Test fun masTardeSobreviveAlResumen() {
        val a = av("a", "Otro", hora(12, 15)).copy(desde = hora(13, 8), pedido = true)
        val p = paso(base().copy(esperan = listOf(a)), emptyList(), hora(12, 20))
        assertTrue(p.resumen.isEmpty()); assertEquals(listOf(a), p.estado.esperan)
    }

    @Test fun olvidarNoVuelveAAprenderLoMismo() {
        val hist = (1..5).associate { "m$it" to Mirado("favorito", 95) }
        val e = Criterio.aprender(Criterio.olvidar(base(), hora(12, 12)), hist)
        assertEquals(0, Criterio.puntaje(e, "Favorito"))
        assertEquals(2, Criterio.puntaje(Criterio.aprender(e, mapOf("nuevo" to Mirado("favorito", 80))), "Favorito"))
    }

    @Test fun encenderDespuesDelResumenEsperaAManana() {
        val e = Criterio.encender(Estado(), hora(12, 21), h, z)
        assertTrue(paso(e.copy(estrenado = true), listOf(av("a", "Otro", hora(12, 21))), hora(12, 21, 30)).resumen.isEmpty())
        assertEquals(1, paso(e, listOf(av("a", "Otro", hora(12, 21))), hora(13, 20)).resumen.size)
    }

    @Test fun loNuevoDeLaLista() {
        assertEquals(listOf("d", "c"), Criterio.nuevos(listOf("d", "c", "b", "a"), listOf("a", "b")))
        assertEquals(emptyList<String>(), Criterio.nuevos(listOf("b", "a", "viejo"), listOf("a", "b", "borrado"))) // subió al borrarse otro
        assertEquals(listOf("d"), Criterio.nuevos(listOf("directo", "d", "a"), listOf("a", "directo"))) // un conocido arriba no tapa lo nuevo
        assertEquals(listOf("y", "x"), Criterio.nuevos(listOf("y", "x"), listOf("a")))
    }

    @Test fun loViejoNoAvisa() {
        listOf("1 k vistas • hace 2 días", "hace 1 semana", "Transmitido hace 3 meses", "2 years ago", "hace 1 año").forEach { assertTrue(it, Criterio.viejo(it)) }
        listOf("234 vistas • hace 17 minutos", "hace 1 día", "5 hours ago", "5.4 K lo están viendo", "", "120 mil vistas", "3 millones de vistas").forEach { assertFalse(it, Criterio.viejo(it)) }
    }

    @Test fun silencio() {
        assertTrue(Criterio.deNoche(23, h)); assertTrue(Criterio.deNoche(3, h)); assertFalse(Criterio.deNoche(8, h))
        assertTrue(Criterio.deNoche(3, Horario(nocheDesde = 0, nocheHasta = 9))); assertFalse(Criterio.deNoche(3, Horario(nocheDesde = 0, nocheHasta = 0)))
    }

    @Test fun guardarYLeer() {
        val e = base().copy(conocidos = listOf("a"), esperan = listOf(av("a", "Ñandú \"x\"", 5).copy(foto = "f", pedido = true)), cola = listOf(av("q", "c", 1)),
            canales = mapOf("x" to Trato("X", Modo.MENOS, 1, 2)), dia = "2026-12-12", sueltos = 3, resumenDia = "2026-12-11")
        assertEquals(e, Criterio.deTexto(Criterio.aTexto(e)))
        assertEquals(Estado(), Criterio.deTexto("esto no es json"))
    }
}
