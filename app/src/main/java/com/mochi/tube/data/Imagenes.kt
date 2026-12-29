package com.mochi.tube.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Miniaturas: memoria (24 MB) + disco (cacheDir/miniaturas, Android lo limpia si falta lugar). Sin librerías: Coil
 * traería otra OkHttp que choca con la del motor de SmartTube.
 */
object Imagenes {
    private lateinit var dir: File
    private val mem = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val limite = Semaphore(6)

    fun init(context: Context) {
        dir = File(context.cacheDir, "miniaturas").apply { mkdirs() }
    }

    /** Lo que ocupan las miniaturas en disco, en bytes. */
    fun espacio(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0L

    suspend fun borrar() = withContext(Dispatchers.IO) { mem.evictAll(); dir.listFiles()?.forEach { it.delete() } }

    fun enMemoria(url: String): Bitmap? = mem.get(url)

    suspend fun cargar(url: String, anchoMax: Int = 720): Bitmap? = mem.get(url) ?: withContext(Dispatchers.IO) {
        limite.withPermit {
            mem.get(url) ?: runCatching {
                val f = File(dir, hash(url))
                if (!f.exists() || f.length() == 0L) {
                    val c = URL(url).openConnection() as HttpURLConnection
                    c.connectTimeout = 10_000; c.readTimeout = 15_000
                    c.setRequestProperty("User-Agent", "Mozilla/5.0")
                    try {
                        if (c.responseCode !in 200..299) return@runCatching null
                        val tmp = File(dir, f.name + ".tmp")
                        c.inputStream.use { i -> tmp.outputStream().use { o -> val b = ByteArray(16 * 1024); var n = 0L; while (true) { val r = i.read(b); if (r < 0) break; n += r; if (n > 12L * 1024 * 1024) throw java.io.IOException("imagen muy grande"); o.write(b, 0, r) } } }
                        tmp.renameTo(f)
                    } finally { c.disconnect() }
                }
                decodificar(f, anchoMax)?.also { mem.put(url, it) }
            }.getOrNull()
        }
    }

    private fun decodificar(f: File, anchoMax: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var s = 1
        while (o.outWidth / (s * 2) >= anchoMax) s *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
    }

    private fun hash(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
