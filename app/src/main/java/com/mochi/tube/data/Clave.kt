package com.mochi.tube.data

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * La clave de cuatro números de una cuenta. Es para que otra persona de la casa no entre sin querer, no una caja fuerte: por eso lo que
 * frena de verdad es la espera entre intentos. Se guarda revuelta, nunca los números.
 */
object Clave {
    private const val VUELTAS = 20_000
    fun valida(n: String) = n.length == 4 && n.all { it in '0'..'9' }

    /** Lo que se guarda: «sal:resumen». */
    fun guardar(n: String): String { val sal = ByteArray(16).also { SecureRandom().nextBytes(it) }; return hex(sal) + ":" + hex(resumen(n, sal)) }

    fun es(n: String, guardada: String): Boolean {
        val (sal, r) = guardada.split(':').takeIf { it.size == 2 } ?: return false
        return runCatching { MessageDigest.isEqual(resumen(n, deHex(sal)), deHex(r)) }.getOrDefault(false)
    }

    /** Con forma de clave guardada (la que llega del otro aparato). */
    fun bienFormada(s: String) = Regex("[0-9a-f]{32}:[0-9a-f]{64}").matches(s)

    /** Cuánto hay que esperar después de [fallos] errores seguidos. */
    fun espera(fallos: Int): Long = if (fallos < 5) 0 else (30_000L shl (fallos - 5).coerceAtMost(6))

    private fun resumen(n: String, sal: ByteArray) = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(n.toCharArray(), sal, VUELTAS, 256)).encoded
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun deHex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}
