package com.mochi.tube

import com.mochi.tube.enlace.Proto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.MessageDigest

class ProtoTest {
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    @Test fun mensajesComoLosDeGoogle() {
        // Calculados a mano con el formato protobuf.
        assertEquals("5205" + "08e001" + "1003", hex(Proto.despertar()))
        assertEquals("4a02" + "0805", hex(Proto.pong(5)))
        assertEquals("080210c801a20108" + "0a0408031006" + "1801", hex(Proto.opciones()))
        assertEquals("080210c801f20108" + "0a0408031006" + "1001", hex(Proto.configuracion()))
    }

    @Test fun vaYVuelve() {
        val d = Proto.abrir("mochitube://ver/dQw4w9WgXcQ?t=61")
        val r = Proto.leer(Proto.recibir(Proto.enmarcar(d).inputStream()))
        assertEquals("mochitube://ver/dQw4w9WgXcQ?t=61", String(Proto.leer(r[90]!!.first() as ByteArray)[1]!!.first() as ByteArray))
    }

    @Test fun lanzaConMensajesRotos() {
        assertTrue(runCatching { Proto.leer(byteArrayOf(0x0A, 0x7F, 1)) }.isFailure)
        assertTrue(runCatching { Proto.recibir(byteArrayOf(-1, -1, -1, -1, 1).inputStream()) }.isFailure)
        assertTrue(runCatching { Proto.recibir(ByteArray(0).inputStream()) }.isFailure)
    }

    @Test fun elCodigoSeComprueba() {
        val m1 = BigInteger("c0ffee1234567890", 16); val m2 = BigInteger("deadbeefcafebabe", 16); val e = BigInteger.valueOf(65537)
        val h = MessageDigest.getInstance("SHA-256").run {
            update(byteArrayOf(0xc0.toByte(), 0xff.toByte(), 0xee.toByte(), 0x12, 0x34, 0x56, 0x78, 0x90.toByte())); update(byteArrayOf(1, 0, 1))
            update(byteArrayOf(0xde.toByte(), 0xad.toByte(), 0xbe.toByte(), 0xef.toByte(), 0xca.toByte(), 0xfe.toByte(), 0xba.toByte(), 0xbe.toByte())); update(byteArrayOf(1, 0, 1))
            update(byteArrayOf(0xAB.toByte(), 0xCD.toByte())); digest()
        }
        val bueno = "%02x".format(h[0]) + "abcd"
        assertNotNull(Proto.respuesta(bueno, m1, e, m2, e)); assertArrayEquals(h, Proto.respuesta(bueno.uppercase(), m1, e, m2, e))
        val malo = "%02x".format((h[0] + 1).toByte()) + "abcd"
        assertNull(Proto.respuesta(malo, m1, e, m2, e)); assertNull(Proto.respuesta("12345", m1, e, m2, e)); assertNull(Proto.respuesta("zz1234", m1, e, m2, e))
    }

    @Test fun despertarNoEsElBotonDeApagar() = assertTrue(!hex(Proto.despertar()).contains("081a")) // 26 = encender/apagar
}
