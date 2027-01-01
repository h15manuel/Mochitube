package com.mochi.tube.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.mochi.sabr.GoogleVideoHosts
import com.mochi.sabr.ValidatedNetwork
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException

/**
 * Cada video de YouTube viene con dos servidores posibles. El primero suele ser una copia que tiene tu compañía de internet, y a ratos no contesta:
 * en vez de esperarlo, se pide lo mismo al otro. El que falló se deja descansar media hora. (La vía SABR hace esto por su cuenta.)
 */
@OptIn(UnstableApi::class)
internal class FuenteConRespaldo(private val f: DataSource) : DataSource by f {
    class Fabrica(private val f: DataSource.Factory) : DataSource.Factory { override fun createDataSource(): DataSource = FuenteConRespaldo(f.createDataSource()) }

    private var en: String? = null

    override fun getResponseHeaders(): Map<String, List<String>> = f.responseHeaders

    override fun open(dataSpec: DataSpec): Long {
        val dos = orden(dataSpec.uri.toString())
        dos.forEachIndexed { i, u ->
            en = u
            try { return f.open(if (i == 0 && u == dataSpec.uri.toString()) dataSpec else dataSpec.buildUpon().setUri(Uri.parse(u)).build()) } catch (e: IOException) {
                if (!noContesta(e)) throw e
                GoogleVideoHosts.markNetworkFailed(u)
                runCatching { f.close() }
                if (i == dos.lastIndex) { dos.forEach(GoogleVideoHosts::clearNetworkFailed); throw e } // fallaron todos: la próxima se parte de cero
                android.util.Log.w("MochiTube", "El servidor de video no contesta: se pide a otro")
            }
        }
        throw IOException("sin servidor")
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        try { f.read(buffer, offset, length) } catch (e: IOException) { if (noContesta(e) && ValidatedNetwork.isAvailable()) en?.let(GoogleVideoHosts::markNetworkFailed); throw e } // sin internet no es culpa del servidor

    companion object {
        /** El de siempre y su respaldo; si el de siempre falló hace poco, al revés. */
        fun orden(u: String): List<String> {
            val otro = GoogleVideoHosts.toFallbackUrl(u) ?: return listOf(u)
            return if (GoogleVideoHosts.isNetworkFailed(u) && !GoogleVideoHosts.isNetworkFailed(otro)) listOf(otro, u) else listOf(u, otro)
        }

        /** Un «no» del servidor (403, 404) es una respuesta: ahí cambiar de servidor no arregla nada. */
        fun noContesta(e: Throwable): Boolean = generateSequence(e) { it.cause }.take(6).any { it is SocketTimeoutException || it is ConnectException || it is NoRouteToHostException }
    }
}
