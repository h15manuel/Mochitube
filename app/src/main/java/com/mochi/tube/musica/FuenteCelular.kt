package com.mochi.tube.musica

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import java.io.IOException

/** Las canciones que son archivos del celular: se escuchan desde ahí, sin copiarlas a la tele. */
@OptIn(UnstableApi::class)
internal class FuenteCelular(private val celular: String) : BaseDataSource(true) {
    class Fabrica(private val celular: String) : DataSource.Factory { override fun createDataSource(): DataSource = FuenteCelular(celular) }

    private var flujo: Linea.Flujo? = null
    private var pedido: DataSpec? = null
    private var faltan = C.LENGTH_UNSET.toLong()
    private var abierta = false

    override fun open(dataSpec: DataSpec): Long {
        pedido = dataSpec
        transferInitializing(dataSpec)
        val hasta = if (dataSpec.length == C.LENGTH_UNSET.toLong()) null else dataSpec.position + dataSpec.length - 1
        val f = EnlaceMochy.archivo(celular, "/file/" + cancion(dataSpec.uri), dataSpec.position, hasta)
        flujo = f
        if (f.estado != 206 && f.estado != 200) throw IOException("el celular respondió ${f.estado}")
        // Sin «206» manda el archivo entero: se salta lo que ya estaba.
        if (f.estado == 200) { var s = dataSpec.position; val b = ByteArray(16 * 1024); while (s > 0) { val n = f.datos.read(b, 0, minOf(s, b.size.toLong()).toInt()); if (n < 0) throw IOException("archivo cortado"); s -= n } }
        val largo = f.cabeceras["content-length"]?.toLongOrNull()?.let { if (f.estado == 200) it - dataSpec.position else it }
        faltan = if (dataSpec.length != C.LENGTH_UNSET.toLong()) dataSpec.length else largo ?: C.LENGTH_UNSET.toLong()
        abierta = true
        transferStarted(dataSpec)
        return faltan
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (faltan == 0L) return C.RESULT_END_OF_INPUT
        val n = flujo?.datos?.read(buffer, offset, if (faltan > 0) minOf(faltan, length.toLong()).toInt() else length) ?: return C.RESULT_END_OF_INPUT
        if (n < 0) { if (faltan > 0) throw IOException("el celular cortó"); return C.RESULT_END_OF_INPUT }
        if (faltan > 0) faltan -= n
        bytesTransferred(n)
        return n
    }

    override fun getUri(): Uri? = pedido?.uri
    override fun close() { flujo?.close(); flujo = null; pedido = null; if (abierta) { abierta = false; transferEnded() } }

    companion object {
        fun uri(id: String): Uri = Uri.Builder().scheme("mochy").authority("celular").appendPath(id).build()
        private fun cancion(u: Uri) = u.lastPathSegment ?: throw IOException("sin canción")
    }
}
