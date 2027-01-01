package com.mochi.tube.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Una foto de la galería, recortada al centro y achicada. Se guarda sin la ubicación ni los otros datos que traiga. */
object FotoCuenta {
    private const val LADO = 320

    suspend fun leer(c: Context, u: Uri): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val b = if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, u)) { d, i, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val k = LADO * 2f / minOf(i.size.width, i.size.height)
                if (k < 1f) d.setTargetSize((i.size.width * k).toInt().coerceAtLeast(1), (i.size.height * k).toInt().coerceAtLeast(1))
            } else {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                c.contentResolver.openInputStream(u)!!.use { BitmapFactory.decodeStream(it, null, o) }
                var s = 1; while (minOf(o.outWidth, o.outHeight) / (s * 2) >= LADO) s *= 2
                c.contentResolver.openInputStream(u)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) }!!
            }
            val n = minOf(b.width, b.height); val x = (b.width - n) / 2; val y = (b.height - n) / 2
            val r = Bitmap.createBitmap(LADO, LADO, Bitmap.Config.ARGB_8888)
            Canvas(r).apply { drawColor(android.graphics.Color.BLACK); drawBitmap(b, Rect(x, y, x + n, y + n), Rect(0, 0, LADO, LADO), Paint(Paint.FILTER_BITMAP_FLAG)) }
            java.io.ByteArrayOutputStream().also { r.compress(Bitmap.CompressFormat.JPEG, 86, it) }.toByteArray()
        }.onFailure { android.util.Log.w("MochiTube", "Foto de la cuenta: ${it.javaClass.simpleName}") }.getOrNull()
    }
}
