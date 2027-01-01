package com.mochi.tube

import com.mochi.tube.enlace.Canal
import com.mochi.tube.enlace.EnCola
import com.mochi.tube.enlace.EstadoRemoto
import com.mochi.tube.enlace.MensajeRaro
import com.mochi.tube.enlace.Mensajes
import com.mochi.tube.enlace.NoEsQuienDice
import com.mochi.tube.enlace.Orden
import com.mochi.tube.enlace.Rechazo
import com.mochi.tube.enlace.Saludo
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** La conversación celular ↔ tele, por sockets de verdad, y todo lo que un mensaje malo no puede hacer. */
class EnlaceTest {
    private val a = "00000000000000aa"; private val b = "00000000000000bb"; private val pedido = "0123456789abcdef"
    private val clave = ByteArray(32) { it.toByte() }

    private fun <X, Y> entre(cliente: (Socket) -> X, servidor: (Socket) -> Y): Pair<Result<X>, Result<Y>> {
        val hilos = Executors.newFixedThreadPool(2)
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { ss ->
            val y = hilos.submit(Callable { ss.accept().use { it.soTimeout = 5000; servidor(it) } })
            val x = hilos.submit(Callable { Socket(ss.inetAddress, ss.localPort).use { it.soTimeout = 5000; cliente(it) } })
            fun <T> java.util.concurrent.Future<T>.fin(): Result<T> = try { Result.success(get(15, TimeUnit.SECONDS)) } catch (e: ExecutionException) { Result.failure(e.cause!!) }
            return (x.fin() to y.fin()).also { hilos.shutdownNow() }
        }
    }
    private fun llamar(s: Socket, k: ByteArray = clave) = Saludo.llamar(s.getInputStream(), s.getOutputStream(), a, b, k)
    private fun contestar(s: Socket, k: ByteArray? = clave, vincular: Int = Saludo.NO_LISTO) = Saludo.contestar(s.getInputStream(), s.getOutputStream(), b, { if (it == a) k else null }, { vincular })
    private fun conocido(s: Socket) = (contestar(s) as Saludo.Entrada.Conocido).canal

    @Test fun mandanUnVideoYVuelveElEstado() {
        val o = Orden.Abrir(pedido, "dQw4w9WgXcQ", 61_000, false, true, listOf(EnCola("abcdefghijk", "Otro", "Canal")))
        val e = EstadoRemoto(pedido, "dQw4w9WgXcQ", "Título", "Autor", 61_500, 212_000, sonando = true, listo = true, volumen = 40, sigue = "Otro", vista = false)
        val (x, y) = entre({ s -> llamar(s).run { mandar(Mensajes.escribir(o)); Mensajes.estado(recibir()) } }, { s -> conocido(s).run { Mensajes.orden(recibir()).also { mandar(Mensajes.escribir(e)) } } })
        assertEquals(o, y.getOrThrow()); assertEquals(e, x.getOrThrow())
    }

    @Test fun conOtraClaveNoSeLeeNada() {
        val (_, y) = entre({ s -> llamar(s, ByteArray(32)).run { mandar(Mensajes.escribir(Orden.Hola)); recibir() } }, { s -> conocido(s).recibir() })
        assertTrue("${y.exceptionOrNull()}", y.exceptionOrNull() is NoEsQuienDice)
    }

    @Test fun aUnDesconocidoSeLeDiceQueNo() {
        val (x, _) = entre({ llamar(it) }, { contestar(it, k = null) })
        assertEquals(Saludo.DESCONOCIDO, (x.exceptionOrNull() as Rechazo).motivo)
    }

    @Test fun sinLaVentanaAbiertaNoSePuedeVincular() {
        val (x, _) = entre({ s -> Saludo.vincular(s.getInputStream(), s.getOutputStream(), a) }, { contestar(it) })
        assertEquals(Saludo.NO_LISTO, (x.exceptionOrNull() as Rechazo).motivo)
    }

    @Test fun vincularMuestraElMismoNumero() {
        val (x, y) = entre({ s -> Saludo.vincular(s.getInputStream(), s.getOutputStream(), a).also { it.second.canal.mandar(byteArrayOf(7)) } },
            { s -> (contestar(s, vincular = Saludo.BIEN) as Saludo.Entrada.Nuevo).also { it.acuerdo.canal.recibir() } })
        val c = x.getOrThrow().second; val t = y.getOrThrow().acuerdo
        assertTrue(c.numero.matches(Regex("\\d{6}"))); assertEquals(c.numero, t.numero); assertArrayEquals(c.clave, t.clave)
    }

    @Test fun unMensajeRepetidoSeCorta() {
        val (_, y) = entre({ s ->
            // Se graba lo que sale y se manda el último mensaje dos veces.
            val copia = java.io.ByteArrayOutputStream()
            val sale = object : java.io.FilterOutputStream(s.getOutputStream()) { override fun write(b: ByteArray, off: Int, len: Int) { copia.write(b, off, len); out.write(b, off, len) } }
            val c = Saludo.llamar(s.getInputStream(), sale, a, b, clave)
            copia.reset(); c.mandar(Mensajes.escribir(Orden.Sonar(true)))
            s.getOutputStream().run { write(copia.toByteArray()); flush() }; Thread.sleep(300)
        }, { s -> conocido(s).run { Mensajes.orden(recibir()); recibir() } })
        assertTrue("${y.exceptionOrNull()}", y.exceptionOrNull() is NoEsQuienDice)
    }

    @Test fun unMensajeGiganteSeRechaza() {
        val (_, y) = entre({ s -> llamar(s).mandar(ByteArray(Canal.MAX_CHICO + 1)) }, { s -> conocido(s).recibir() })
        assertTrue(y.isFailure)
    }

    private fun rechaza(json: String) = assertTrue(json, runCatching { Mensajes.orden(json.toByteArray()) }.isFailure)

    @Test fun loQueNoEstaEnLaListaSeRechaza() {
        rechaza("""{"c":"instalar","url":"https://x"}"""); rechaza("""{"c":"cuenta"}"""); rechaza("{}"); rechaza("basura")
        rechaza("""{"c":"abrir","pedido":"$pedido","id":"https://malo.com"}"""); rechaza("""{"c":"abrir","pedido":"x","id":"dQw4w9WgXcQ"}""")
        rechaza("""{"c":"buscar","texto":"  "}"""); rechaza("""{"c":"siguiente"}""")
        rechaza("""{"c":"abrir","pedido":"$pedido","id":"dQw4w9WgXcQ","cola":[${List(Mensajes.MAX_COLA + 1) { """{"id":"dQw4w9WgXcQ"}""" }.joinToString(",")}]}""")
    }

    @Test fun losNumerosTienenTopeYLosTextosQuedanLimpios() {
        assertEquals(Orden.Volumen(100), Mensajes.orden("""{"c":"volumen","nivel":900}""".toByteArray()))
        assertEquals(Orden.Dormir(21_600), Mensajes.orden("""{"c":"dormir","seg":999999}""".toByteArray())); assertEquals(Orden.Dormir(-1), Mensajes.orden(Mensajes.escribir(Orden.Dormir(-1))))
        assertEquals(Orden.Ir(0), Mensajes.orden("""{"c":"ir","ms":-5}""".toByteArray()))
        assertEquals("ab", Mensajes.limpio("a\n\u202Eb", 10))
    }

    @Test fun laColaMasLargaCabeEnUnMensaje() {
        val larga = List(Mensajes.MAX_COLA) { EnCola("dQw4w9WgXcQ", "進".repeat(200), "撃".repeat(200)) }
        assertTrue(Mensajes.escribir(Orden.Abrir(pedido, "dQw4w9WgXcQ", 0, false, true, larga)).size <= Canal.MAX_CHICO)
    }

    @Test fun laCuentaViajaConSusDatosRevisados() {
        val o = Orden.Cuenta("unir", "", "", "042715", "Familia", "d:3:5")
        assertEquals(o, Mensajes.orden(Mensajes.escribir(o)))
        val g = "0".repeat(8) + "-0000-4000-8000-" + "0".repeat(12)
        assertEquals(Orden.Cuenta("datos", g, "h", "", "", ""), Mensajes.orden(Mensajes.escribir(Orden.Cuenta("datos", g, "h", "", "", ""))))
        for (malo in listOf("""{"c":"cuenta","p":"datos","g":""}""", """{"c":"cuenta","p":"otra"}""", """{"c":"cuenta","p":"unir","num":"12","n":"x"}""", """{"c":"cuenta","p":"unir","num":"123456","n":""}"""))
            assertTrue(malo, runCatching { Mensajes.orden(malo.toByteArray()) }.exceptionOrNull() is MensajeRaro)
        assertEquals("", (Mensajes.orden("""{"c":"cuenta","p":"unir","num":"123456","n":"x","i":"http://malo"}""".toByteArray()) as Orden.Cuenta).imagen)
    }
}
