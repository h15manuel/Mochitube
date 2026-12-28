package com.mochi.tube.enlace

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.math.BigInteger
import java.security.MessageDigest

/**
 * Lo justo del formato de Google (protobuf) y los mensajes del control remoto de Android TV que usa Mochi Tube. El orden de los
 * mensajes sale de androidtvremote2, de tronikos (Apache 2.0). Sin Android: se prueba con tests.
 */
internal object Proto {
    class Escribe {
        private val b = ByteArrayOutputStream()
        fun num(campo: Int, v: Long) = apply { varint(b, (campo shl 3).toLong()); varint(b, v) }
        fun bytes(campo: Int, v: ByteArray) = apply { varint(b, (campo shl 3 or 2).toLong()); varint(b, v.size.toLong()); b.write(v) }
        fun texto(campo: Int, v: String) = bytes(campo, v.toByteArray())
        fun dentro(campo: Int, e: Escribe) = bytes(campo, e.listo())
        fun listo(): ByteArray = b.toByteArray()
    }

    fun varint(b: ByteArrayOutputStream, valor: Long) { var v = valor; while (v and 0x7FL.inv() != 0L) { b.write((v and 0x7F or 0x80).toInt()); v = v ushr 7 }; b.write(v.toInt()) }

    /** Campos del primer nivel: número → valores (Long o ByteArray). Lo que no entiende, lo rechaza. */
    fun leer(d: ByteArray): Map<Int, List<Any>> {
        val r = HashMap<Int, MutableList<Any>>(); var i = 0
        fun v(): Long { var n = 0L; var s = 0; while (true) { if (i >= d.size || s > 63) throw IOException("mensaje cortado"); val x = d[i++].toInt(); n = n or ((x and 0x7F).toLong() shl s); if (x and 0x80 == 0) return n; s += 7 } }
        while (i < d.size) {
            val t = v(); val campo = (t ushr 3).toInt()
            val valor: Any = when ((t and 7).toInt()) {
                0 -> v()
                2 -> { val n = v(); if (n < 0 || n > d.size - i) throw IOException("mensaje cortado"); d.copyOfRange(i, i + n.toInt()).also { i += n.toInt() } }
                5 -> { if (d.size - i < 4) throw IOException("mensaje cortado"); i += 4; 0L }
                1 -> { if (d.size - i < 8) throw IOException("mensaje cortado"); i += 8; 0L }
                else -> throw IOException("mensaje raro")
            }
            r.getOrPut(campo) { ArrayList() } += valor
        }
        return r
    }

    /** Un mensaje: su largo y después su contenido. */
    fun enmarcar(d: ByteArray): ByteArray = ByteArrayOutputStream().also { varint(it, d.size.toLong()); it.write(d) }.toByteArray()
    fun recibir(e: InputStream): ByteArray {
        var n = 0; var s = 0
        while (true) { val x = e.read(); if (x < 0) throw IOException("la tele cortó"); n = n or ((x and 0x7F) shl s); if (x and 0x80 == 0) break; s += 7; if (s > 21) throw IOException("mensaje de tamaño raro") }
        if (n < 0 || n > 64 * 1024) throw IOException("mensaje de tamaño raro")
        val d = ByteArray(n); var k = 0
        while (k < n) { val l = e.read(d, k, n - k); if (l < 0) throw IOException("la tele cortó"); k += l }
        return d
    }

    // ---------- Vincular ----------

    private fun polo() = Escribe().num(1, 2).num(2, 200)
    fun pedirVinculo(nombre: String) = polo().dentro(10, Escribe().texto(1, "atvremote").texto(2, nombre)).listo()
    private fun codificacion() = Escribe().num(1, 3).num(2, 6) // seis letras o números (hexadecimal)
    fun opciones() = polo().dentro(20, Escribe().dentro(1, codificacion()).num(3, 1)).listo()
    fun configuracion() = polo().dentro(30, Escribe().dentro(1, codificacion()).num(2, 1)).listo()
    fun secreto(s: ByteArray) = polo().dentro(40, Escribe().bytes(1, s)).listo()

    fun codigoValido(c: String) = c.matches(Regex("[0-9A-Fa-f]{6}"))

    /**
     * Lo que se le contesta a la tele: mezcla las dos llaves con el código de la pantalla. null = el código está mal escrito (los
     * dos primeros caracteres lo comprueban) o no es esa tele.
     */
    fun respuesta(codigo: String, miModulo: BigInteger, miExp: BigInteger, suModulo: BigInteger, suExp: BigInteger): ByteArray? {
        if (!codigoValido(codigo)) return null
        val c = ByteArray(3) { codigo.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        val h = MessageDigest.getInstance("SHA-256").run {
            for (n in listOf(miModulo, miExp, suModulo, suExp)) update(sinSigno(n))
            update(c, 1, 2); digest()
        }
        return h.takeIf { it[0] == c[0] }
    }

    private fun sinSigno(n: BigInteger): ByteArray = n.toByteArray().let { if (it.size > 1 && it[0] == 0.toByte()) it.copyOfRange(1, it.size) else it }

    // ---------- Encender y abrir ----------

    /** Saludo (1), teclas (2), saber si está encendida (32) y abrir enlaces (512): no pide micrófono, texto ni volumen. */
    const val FUNCIONES = 1L or 2L or 32L or 512L
    fun configurar(suyas: Long) = Escribe().dentro(1, Escribe().num(1, FUNCIONES and suyas).dentro(2, Escribe().num(3, 1).texto(4, "1").texto(5, "mochitube").texto(6, "1.0.0"))).listo()
    fun activo(suyas: Long) = Escribe().dentro(2, Escribe().num(1, FUNCIONES and suyas)).listo()
    fun pong(v: Long) = Escribe().dentro(9, Escribe().num(1, v)).listo()
    /** Despertar (224), nunca «encender/apagar» (26): si ya está prendida, no la apaga. */
    fun despertar() = Escribe().dentro(10, Escribe().num(1, 224).num(2, 3)).listo()
    /** Encender/apagar (26): en una tele prendida la APAGA. Solo la usa [Encendido], y solo cuando está claro que sigue apagada. */
    fun encender() = Escribe().dentro(10, Escribe().num(1, 26).num(2, 3)).listo()
    fun abrir(enlace: String) = Escribe().dentro(90, Escribe().texto(1, enlace)).listo()
}
