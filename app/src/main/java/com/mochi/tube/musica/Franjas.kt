package com.mochi.tube.musica

import android.graphics.Bitmap
import kotlin.math.abs

/** Las fotos que YouTube saca de un video suelen traer franjas negras arriba y abajo, y bandas de un color a los lados de un disco: se recortan. */
internal object Franjas {
    /** Lo que queda sin franjas: izquierda, arriba, derecha, abajo. [punto] da el color de un punto. */
    fun sin(ancho: Int, alto: Int, punto: (Int, Int) -> Int): IntArray {
        if (ancho < 40 || alto < 40) return intArrayOf(0, 0, ancho, alto)
        fun partes(c: Int) = intArrayOf(c shr 16 and 0xFF, c shr 8 and 0xFF, c and 0xFF)
        fun negra(y: Int) = (0 until 32).all { partes(punto((it * (ancho - 1)) / 31, y)).max() < 28 }
        val n = minOf((0 until alto / 2).takeWhile(::negra).size, (0 until alto / 2).takeWhile { negra(alto - 1 - it) }.size)
        val arriba = if (n > alto * 0.03f && n < alto * 0.42f) n + 1 else 0
        val h = alto - arriba * 2
        fun lisa(x: Int, base: IntArray) = (0 until 32).all { i -> partes(punto(x, arriba + (i * (h - 1)) / 31)).let { p -> (0..2).all { abs(p[it] - base[it]) < 22 } } }
        fun lado(desde: Int, paso: Int): Int { val b = partes(punto(desde, arriba + h / 2)); return (0 until ancho / 2).takeWhile { lisa(desde + it * paso, b) }.size }
        val m = minOf(lado(0, 1), lado(ancho - 1, -1))
        val costado = if (m > ancho * 0.03f && m < ancho * 0.42f) m + 1 else 0
        return intArrayOf(costado, arriba, ancho - costado, alto - arriba)
    }

    fun sin(b: Bitmap): Bitmap = runCatching {
        val r = sin(b.width, b.height) { x, y -> b.getPixel(x, y) }
        if (r[2] - r[0] == b.width && r[3] - r[1] == b.height) b else Bitmap.createBitmap(b, r[0], r[1], r[2] - r[0], r[3] - r[1])
    }.getOrDefault(b)
}
