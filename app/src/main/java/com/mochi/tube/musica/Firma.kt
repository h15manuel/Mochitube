package com.mochi.tube.musica

import java.net.URLDecoder
import java.net.URLEncoder
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Cómo se reconocen Mochy Music y esta app: cada pedido lleva una firma hecha con una clave que acordaron al vincularse y que nunca
 * viaja. Es el mismo trato que ya usa Mochi Puente. Sin nada de Android, para poder probarlo solo.
 */
internal object Firma {
    const val CABECERA = "X-Mochy-Auth"
    /** Los relojes de la tele y del celular pueden no estar iguales; más que esto, no se acepta. */
    const val VENTANA = 10 * 60_000L
    private val azar = SecureRandom()

    fun hex(b: ByteArray): String = buildString(b.size * 2) { b.forEach { append(Character.forDigit(it.toInt() shr 4 and 0xF, 16)).append(Character.forDigit(it.toInt() and 0xF, 16)) } }
    fun deHex(s: String): ByteArray = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    private fun resumen(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b)

    fun firmar(clave: String, texto: String): String =
        hex(Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(clave.toByteArray(), "HmacSHA256")) }.doFinal(texto.toByteArray()))

    /** Lo que se firma: qué se pide, cuándo y con qué cuerpo. Los campos «d», «e» y «s» son la firma misma cuando va en el enlace. */
    fun texto(metodo: String, ruta: String, query: Map<String, String>, hora: Long, unico: String, cuerpo: ByteArray): String {
        val campos = query.filterKeys { it != "d" && it != "e" && it != "s" }.toSortedMap().entries.joinToString("&") { "${it.key}=${it.value}" }
        return listOf(metodo.uppercase(), ruta, campos, hora.toString(), unico, hex(resumen(cuerpo))).joinToString("\n")
    }

    /** [desfase]: cuánto va adelantado el reloj del otro. */
    fun cabecera(yo: String, clave: String, metodo: String, ruta: String, query: Map<String, String>, cuerpo: ByteArray, desfase: Long = 0): String {
        val hora = System.currentTimeMillis() + desfase
        val unico = hex(ByteArray(12).also(azar::nextBytes))
        return "v2 $yo $hora $unico ${firmar(clave, texto(metodo, ruta, query, hora, unico, cuerpo))}"
    }

    /** Los campos que firman un enlace para bajar un archivo del celular. */
    fun enlace(yo: String, clave: String, ruta: String, vence: Long): Map<String, String> =
        mapOf("d" to yo, "e" to vence.toString(), "s" to firmar(clave, texto("GET", ruta, emptyMap(), vence, "", ByteArray(0))))

    fun leerQuery(s: String): Map<String, String> = s.split('&').filter { it.isNotEmpty() }.mapNotNull { par ->
        runCatching { URLDecoder.decode(par.substringBefore('='), "UTF-8") to URLDecoder.decode(par.substringAfter('=', ""), "UTF-8") }.getOrNull()
    }.toMap()

    fun escribirQuery(q: Map<String, String>): String = q.entries.joinToString("&") { "${URLEncoder.encode(it.key, "UTF-8")}=${URLEncoder.encode(it.value, "UTF-8")}" }

    fun iguales(a: String, b: String) = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    // ---------- Vincularse: cada lado manda la mitad pública de una llave recién hecha y los dos llegan a la misma clave ----------

    fun parNuevo(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    fun publica(par: KeyPair): String = Base64.getEncoder().encodeToString(par.public.encoded)

    /** La clave en común, mezclada con el código de la pantalla. Null si lo que mandó el otro no es una llave de este tipo. */
    fun acordar(par: KeyPair, otraPublica: String, codigo: String, unId: String, otroId: String): String? = runCatching {
        val otra = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(otraPublica))) as ECPublicKey
        require(otra.params.curve == (par.public as ECPublicKey).params.curve)
        val secreto = KeyAgreement.getInstance("ECDH").run { init(par.private); doPhase(otra, true); generateSecret() }
        val d = MessageDigest.getInstance("SHA-256")
        d.update("mochy-link-v2".toByteArray()); d.update(secreto); d.update(codigo.trim().toByteArray())
        listOf(unId, otroId).sorted().forEach { d.update(it.toByteArray()) }
        hex(d.digest())
    }.getOrNull()
}

/** Revisa que un pedido venga de un celular vinculado y que no sea la copia de uno anterior. */
internal class Portero(private val reloj: () -> Long = System::currentTimeMillis) {
    /** [id] si pasa; si no, [motivo]. «unknown» le dice al celular que aquí ya no está vinculado. */
    class Veredicto(val id: String?, val motivo: String?)

    private val vistos = object : LinkedHashMap<String, Long>() {
        override fun removeEldestEntry(viejo: MutableMap.MutableEntry<String, Long>): Boolean = size > 8192
    }

    @Synchronized fun revisar(p: Pedido, claveDe: (String) -> String?): Veredicto {
        val x = p.cabeceras[Firma.CABECERA.lowercase()]?.split(' ').orEmpty()
        if (x.size != 5 || x[0] != "v2") return Veredicto(null, "unsigned")
        val (_, id, cuando, unico, firma) = x
        val hora = cuando.toLongOrNull() ?: return Veredicto(null, "unsigned")
        if (unico.length !in 8..64) return Veredicto(null, "unsigned")
        val clave = claveDe(id) ?: return Veredicto(null, "unknown")
        if (!Firma.iguales(Firma.firmar(clave, Firma.texto(p.metodo, p.ruta, p.query, hora, unico, p.cuerpo)), firma)) return Veredicto(null, "signature")
        val ahora = reloj()
        if (kotlin.math.abs(ahora - hora) > Firma.VENTANA) return Veredicto(null, "clock")
        vistos.entries.removeAll { kotlin.math.abs(ahora - it.value) > Firma.VENTANA }
        if (vistos.put("$id:$unico", hora) != null) return Veredicto(null, "replay")
        return Veredicto(id, null)
    }
}
