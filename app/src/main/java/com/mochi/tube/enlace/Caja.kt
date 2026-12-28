package com.mochi.tube.enlace

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Las claves de los aparatos vinculados, cifradas con una llave del Android Keystore que no se puede sacar del aparato. */
internal class Caja(context: Context) {
    private val prefs = context.getSharedPreferences("vinculos_claves", Context.MODE_PRIVATE)

    private fun llave(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        }.generateKey()
    }

    /** false = no se pudo cifrar: entonces no se vincula. */
    @Synchronized fun poner(id: String, clave: ByteArray): Boolean = runCatching {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, llave()) }
        val t = c.doFinal(clave)
        prefs.edit().putString(id, b64(c.iv) + ":" + b64(t)).commit()
    }.getOrDefault(false)

    @Synchronized fun leer(id: String): ByteArray? {
        val (iv, t) = prefs.getString(id, null)?.split(':')?.takeIf { it.size == 2 } ?: return null
        return runCatching {
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, llave(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP))) }
                .doFinal(Base64.decode(t, Base64.NO_WRAP))
        }.getOrNull()?.takeIf { it.size == 32 }
    }

    @Synchronized fun borrar(id: String) { prefs.edit().remove(id).commit() }

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private companion object { const val ALIAS = "mochi_tube_vinculos" }
}
