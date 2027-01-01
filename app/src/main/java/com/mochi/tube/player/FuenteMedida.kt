package com.mochi.tube.player

import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * Vigila cada pedido de video. Un servidor de YouTube que se queda callado ya se cambia por otro; uno que «gotea» (unos pocos datos por
 * segundo) nunca llegaba a contar como callado y el video se pegaba: aquí se corta igual. Lo que salió lento queda en el registro, sin
 * direcciones: solo un número que distingue un servidor de otro.
 */
@OptIn(UnstableApi::class)
internal class FuenteMedida(private val f: DataSource) : DataSource by f {
    class Fabrica(private val f: DataSource.Factory) : DataSource.Factory { override fun createDataSource(): DataSource = FuenteMedida(f.createDataSource()) }

    private var partio = 0L
    private var abrio = 0L
    private var bytes = 0L
    private var pausa = 0L
    /** Solo el tiempo esperando datos: con lo cargado al tope, el reproductor deja de leer un rato y eso no es lentitud. */
    private var leyendo = 0L
    private var servidor = 0
    private var goteo = Goteo()
    private var fin: String? = null
    private var pedido: DataSpec? = null

    override fun getResponseHeaders(): Map<String, List<String>> = f.responseHeaders

    override fun open(dataSpec: DataSpec): Long {
        partio = ahora(); abrio = 0; bytes = 0; pausa = 0; fin = null; servidor = marca(dataSpec.uri); pedido = dataSpec
        try { return f.open(dataSpec).also { abrio = ahora(); leyendo = 0; goteo = Goteo() } } catch (e: IOException) { fin = "no abrió: ${Fallas.causa(e)}"; contar(); throw e }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        try {
            val a = ahora(); val n = f.read(buffer, offset, length); val tardo = ahora() - a
            pausa = maxOf(pausa, tardo); leyendo += tardo
            if (n == C.RESULT_END_OF_INPUT) { fin = "completo"; return n }
            bytes += n
            if (goteo.corta(leyendo, n)) { fin = "cortado: goteo"; throw HttpDataSource.HttpDataSourceException.createForIOException(SocketTimeoutException(), pedido!!, HttpDataSource.HttpDataSourceException.TYPE_READ) }
            return n
        } catch (e: IOException) { if (fin == null) fin = "cortado: ${Fallas.causa(e)}"; throw e }
    }

    override fun close() {
        // Uno que se abandona a medias también cuenta: es justo el que pega el video.
        if (abrio > 0 && fin == null && abrio - partio + leyendo >= 4_000) fin = "sin terminar"
        if (partio > 0 && abrio > 0 && fin != null) contar()
        partio = 0; abrio = 0; f.close()
    }

    private fun contar() {
        val total = if (abrio > 0) abrio - partio + leyendo else ahora() - partio
        if (fin == "completo" && total < 4_000 && pausa < 2_500 && bytes > 2_000) return
        android.util.Log.w("MochiTube", "Pedido lento: servidor $servidor, contestó en ${if (abrio > 0) abrio - partio else -1} ms, $total ms en total, ${bytes / 1024} KB, pausa mayor $pausa ms, $fin")
    }

    private fun ahora() = SystemClock.elapsedRealtime()
    private fun marca(u: Uri) = (u.host.orEmpty().hashCode() and 0x7fffffff) % 1000

    /** Menos de [MINIMO] bytes en [VENTANA] ms: a ese paso ningún video alcanza a sonar. */
    internal class Goteo(private var desde: Long = 0) {
        private var van = 0L
        fun corta(t: Long, n: Int): Boolean {
            van += n
            if (t - desde < VENTANA) return false
            val poco = van < MINIMO
            desde = t; van = 0
            return poco
        }
    }

    companion object { const val VENTANA = 6_000L; const val MINIMO = 24 * 1024L }
}
