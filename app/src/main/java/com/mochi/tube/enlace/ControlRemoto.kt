package com.mochi.tube.enlace

import android.annotation.SuppressLint
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.mochi.tube.data.Enlaces
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager
import javax.security.auth.x500.X500Principal

/**
 * El control remoto que Google trae de fábrica en Android TV, para encender la tele y abrir Mochi Tube sin ninguna otra app. Se da
 * permiso una vez, con un código que muestra la tele. Google autoriza más cosas; aquí solo existen encender y abrir.
 */
class ControlRemoto(context: Context) {
    private val prefs = context.getSharedPreferences("control_remoto", Context.MODE_PRIVATE)

    fun permitido(id: String) = prefs.contains(id)
    /** Borra lo guardado aquí. La tele puede seguir recordando el permiso hasta que se borre en ella. */
    fun olvidar(id: String) { prefs.edit().remove(id).apply(); if (prefs.all.isEmpty()) runCatching { almacen().deleteEntry(ALIAS) } }

    /** La llave vive en el Android Keystore: no se puede sacar del celular ni está en la app. */
    private fun almacen() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private fun certificado(): X509Certificate {
        val ks = almacen()
        if (!ks.containsAlias(ALIAS)) KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore").apply {
            initialize(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_DECRYPT).setKeySize(2048)
                .setCertificateSubject(X500Principal("CN=Mochi Tube"))
                .setDigests(KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA1, KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA384, KeyProperties.DIGEST_SHA512)
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1, KeyProperties.SIGNATURE_PADDING_RSA_PSS)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE, KeyProperties.ENCRYPTION_PADDING_RSA_PKCS1).build())
        }.generateKeyPair()
        return almacen().getCertificate(ALIAS) as X509Certificate
    }

    /**
     * Las teles usan un certificado hecho en casa, así que ninguna autoridad lo respalda: se anota su huella al dar el permiso y
     * después solo se acepta ese. [huella] null = primera vez (ahí lo prueba el código de la pantalla). Vale solo para este socket.
     */
    @SuppressLint("CustomX509TrustManager")
    private class SoloEsa(private val huella: String?) : X509TrustManager {
        override fun checkClientTrusted(c: Array<out X509Certificate>?, a: String?) = throw java.security.cert.CertificateException("no")
        override fun checkServerTrusted(c: Array<out X509Certificate>?, a: String?) {
            val x = c?.firstOrNull() ?: throw java.security.cert.CertificateException("sin certificado")
            if (huella != null && huella(x) != huella) throw java.security.cert.CertificateException("no es la misma tele")
        }
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private fun conectar(host: String, puerto: Int, huella: String?): SSLSocket {
        val a = InetAddress.getByName(host)
        require(Cercanos.deLaCasa(a)) { "fuera de la casa" }
        certificado()
        val km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(almacen(), null) }.keyManagers
        val s = SSLContext.getInstance("TLS").apply { init(km, arrayOf(SoloEsa(huella)), null) }.socketFactory.createSocket() as SSLSocket
        return try { s.connect(InetSocketAddress(a, puerto), 4_000); s.soTimeout = 10_000; s.startHandshake(); s } catch (e: Exception) { s.close(); throw e }
    }

    /** Dar permiso, en dos pasos: [empezar] hace que la tele muestre su código; [terminar] lo comprueba. */
    inner class Permiso internal constructor(private val id: String, private val s: SSLSocket) : java.io.Closeable {
        private val suyo = s.session.peerCertificates.first() as X509Certificate
        internal fun hablar(m: ByteArray, espera: Int) { s.outputStream.run { write(Proto.enmarcar(m)); flush() }
            val r = Proto.leer(Proto.recibir(s.inputStream))
            if (r[2]?.firstOrNull() != 200L) throw IOException("la tele no aceptó")
            if (espera !in r) throw IOException("la tele respondió otra cosa") }
        /** false = el código no es el de la pantalla. */
        fun terminar(codigo: String): Boolean {
            val mia = certificado().publicKey as RSAPublicKey; val suya = suyo.publicKey as RSAPublicKey
            val r = Proto.respuesta(codigo.trim(), mia.modulus, mia.publicExponent, suya.modulus, suya.publicExponent) ?: return false
            s.soTimeout = 10_000
            hablar(Proto.secreto(r), 41)
            prefs.edit().putString(id, huella(suyo)).apply()
            return true
        }
        override fun close() { runCatching { s.close() } }
    }

    fun empezar(id: String, host: String): Permiso {
        val p = Permiso(id, conectar(host, 6467, null))
        try { p.hablar(Proto.pedirVinculo("Mochi Tube"), 11); p.hablar(Proto.opciones(), 20); p.hablar(Proto.configuracion(), 31) } catch (e: Exception) { p.close(); throw e }
        return p
    }

    /**
     * Enciende la tele (ver [Encendido]) y abre el video en Mochi Tube. [contesta]: ¿Mochi Tube responde allá? Devuelve si la tele
     * quedó encendida, no si el video ya suena.
     */
    fun encenderYAbrir(id: String, host: String, enlace: String, contesta: () -> Boolean, sigue: () -> Boolean): Boolean {
        require(Enlaces.propio(enlace) != null) { "enlace" }
        return conversar(id, host) { t ->
            Encendido.encender({ t.prendida == true }, contesta, sigue, { p ->
                android.util.Log.i("MochiTube", "Tele: $p (dice estar ${if (t.prendida == true) "encendida" else "apagada"})")
                t.manda(when (p) { Encendido.Paso.DESPERTAR -> Proto.despertar(); Encendido.Paso.BOTON -> Proto.encender(); Encendido.Paso.ABRIR -> Proto.abrir(enlace) })
            }, { ms -> t.atender(ms) { t.prendida == true || !sigue() } })
        }
    }

    /** Te arrepentiste y la tele ya tenía el video esperando: se lo saca, sin encenderla. */
    fun cancelar(id: String, host: String, pedido: String) = conversar(id, host) { it.manda(Proto.abrir(Enlaces.paraCancelar(pedido))) }

    /** La tele al otro lado, ya saludada. [prendida]: lo último que dijo de sí misma. */
    private class Tele(private val s: SSLSocket) {
        var prendida: Boolean? = null; private set
        private var suyas = 0L
        private val entra = java.io.PushbackInputStream(s.inputStream)
        fun manda(m: ByteArray) { s.outputStream.write(Proto.enmarcar(m)); s.outputStream.flush() }
        /** Contesta lo que diga hasta que [listo] o pasen [ms]. */
        fun atender(ms: Int, listo: () -> Boolean) {
            val tope = System.nanoTime() + ms * 1_000_000L
            while (!listo()) {
                val queda = (tope - System.nanoTime()) / 1_000_000
                if (queda <= 0) return
                // Solo se espera con plazo corto el primer byte: cortar a medio mensaje dejaría todo lo demás corrido.
                s.soTimeout = queda.coerceIn(50, 1_000).toInt()
                val b = try { entra.read() } catch (e: java.net.SocketTimeoutException) { continue }
                if (b < 0) throw IOException("la tele cortó")
                entra.unread(b); s.soTimeout = 5_000
                val m = Proto.leer(Proto.recibir(entra))
                fun dentro(c: Int) = (m[c]?.firstOrNull() as? ByteArray)?.let(Proto::leer)
                dentro(1)?.let { suyas = it[1]?.firstOrNull() as? Long ?: 0L; manda(Proto.configurar(suyas)) }
                if (2 in m) manda(Proto.activo(suyas))
                dentro(8)?.let { manda(Proto.pong(it[1]?.firstOrNull() as? Long ?: 0L)) }
                dentro(40)?.let { prendida = it[1]?.firstOrNull() == 1L }
            }
        }
    }

    private fun <T> conversar(id: String, host: String, que: (Tele) -> T): T {
        val h = prefs.getString(id, null) ?: throw IOException("sin permiso")
        return conectar(host, 6466, h).use { s ->
            val t = Tele(s)
            t.atender(12_000) { t.prendida != null }
            if (t.prendida == null) throw IOException("la tele no contestó")
            que(t).also { Thread.sleep(600) } // que alcance a salir antes de cortar
        }
    }

    companion object {
        private const val ALIAS = "mochi_tube_control"
        private fun huella(c: X509Certificate) = MessageDigest.getInstance("SHA-256").digest(c.encoded).joinToString("") { "%02x".format(it) }
    }
}
