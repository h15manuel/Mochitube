package com.mochi.tube.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.ContentScale
import com.mochi.diseno.deHsl
import com.mochi.tube.data.Locales
import com.mochi.tube.data.Perfil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Los dibujos de las cuentas: hechos aquí, a mano, con formas simples. Se guardan como «d:cuál:color», así que se ven igual en el celular y en
 * la tele sin mandar ninguna imagen. Agregar uno: al final de la lista (el número es su lugar).
 */
object Dibujos {
    val nombres = listOf("Mochi", "Gato", "Conejo", "Oso", "Panda", "Zorro", "Rana", "Pollito", "Fantasma", "Robot", "Pulpo", "Estrella")
    /** Tono del fondo, en grados. */
    val tonos = listOf(340f, 14f, 42f, 128f, 165f, 198f, 225f, 270f)
    val nombresTonos = listOf("Rosado", "Naranjo", "Amarillo", "Verde", "Agua", "Celeste", "Azul", "Morado")

    fun clave(cual: Int, tono: Int) = "d:$cual:$tono"
    /** El de una cuenta; si no eligió ninguno, uno que sale de su id y no cambia. */
    fun de(imagen: String, id: String): Pair<Int, Int> {
        val x = imagen.split(':').takeIf { it.size == 3 && it[0] == "d" }?.let { (it[1].toIntOrNull() ?: 0) to (it[2].toIntOrNull() ?: 0) }
        val h = id.hashCode() and 0x7fffffff
        val (a, b) = x ?: (h % nombres.size to h / nombres.size % tonos.size)
        return a.coerceIn(nombres.indices) to b.coerceIn(tonos.indices)
    }
    fun bienFormada(s: String) = s.isEmpty() || Regex("d:\\d{1,2}:\\d{1,2}|f:\\d{1,15}").matches(s)
}

/** La imagen de una cuenta local: su foto o su dibujo. */
@Composable
fun ImagenCuenta(p: Perfil, modifier: Modifier = Modifier) {
    val foto by produceState<ImageBitmap?>(null, p.id, p.imagen) {
        value = Locales.foto(p)?.let { f -> withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(f.path)?.asImageBitmap() }.getOrNull() } }
    }
    val b = foto
    if (b != null) Image(b, null, modifier.clip(CircleShape), contentScale = ContentScale.Crop)
    else { val (a, t) = Dibujos.de(p.imagen, p.id); Dibujo(a, t, modifier) }
}

@Composable
fun Dibujo(cual: Int, tono: Int, modifier: Modifier = Modifier) = Canvas(modifier.clip(CircleShape)) {
    val h = Dibujos.tonos[tono]
    drawRect(Color(deHsl(h, 0.52f, 0.34f)))
    drawCircle(Color(deHsl(h, 0.55f, 0.43f)), size.minDimension * 0.42f, Offset(size.width * 0.5f, size.height * 0.56f))
    val k = size.minDimension / 100f
    scale(k, k, Offset.Zero) { personaje(cual) }
}

private val Tinta = Color(0xFF2B2430)
private val Rubor = Color(0x66FF6F91)
private val Crema = Color(0xFFFFF6EC)

private fun DrawScope.ovalo(c: Color, x: Float, y: Float, rx: Float, ry: Float) = drawOval(c, Offset(x - rx, y - ry), Size(rx * 2, ry * 2))
private fun DrawScope.ojos(y: Float = 55f, sep: Float = 12f, r: Float = 3.4f) = listOf(50f - sep, 50f + sep).forEach { x ->
    drawCircle(Tinta, r, Offset(x, y)); drawCircle(Color.White, r * 0.36f, Offset(x + r * 0.35f, y - r * 0.4f))
}
private fun DrawScope.rubor(y: Float = 62f, sep: Float = 19f) = listOf(50f - sep, 50f + sep).forEach { x -> ovalo(Rubor, x, y, 4.6f, 2.8f) }
private fun DrawScope.boca(y: Float = 60f, ancho: Float = 4f) = listOf(-ancho, 0f).forEach { d ->
    drawArc(Tinta, 10f, 160f, false, Offset(50f + d, y - ancho / 2), Size(ancho, ancho), style = Stroke(1.7f, cap = StrokeCap.Round))
}
private fun figura(vararg p: Float) = Path().apply { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]); close() }
/** Un triángulo de puntas redondas: se rellena y se repasa el borde. */
private fun DrawScope.oreja(c: Color, vararg p: Float) { val f = figura(*p); drawPath(f, c); drawPath(f, c, style = Stroke(5f, join = androidx.compose.ui.graphics.StrokeJoin.Round)) }

private fun DrawScope.personaje(n: Int) {
    when (n) {
        0 -> { // Mochi: redondo, aplastado y con su harina
            ovalo(Crema, 50f, 58f, 31f, 24f); ovalo(Color.White, 40f, 44f, 9f, 4f)
            ojos(57f); rubor(64f); boca(62f)
        }
        1 -> { // Gato
            val c = Color(0xFFF5B66B)
            oreja(c, 25f, 30f, 28f, 48f, 42f, 38f); oreja(c, 75f, 30f, 72f, 48f, 58f, 38f)
            ovalo(c, 50f, 57f, 29f, 24f); ovalo(Crema, 50f, 65f, 13f, 9f)
            listOf(44f, 50f, 56f).forEach { x -> drawLine(Color(0xFFD08A3E), Offset(x, 35f), Offset(x, 41f), 2.6f, StrokeCap.Round) }
            ojos(55f); drawPath(figura(48f, 60f, 52f, 60f, 50f, 62.4f), Color(0xFFE0607E)); boca(64f)
            listOf(-1f, 1f).forEach { s -> listOf(-2f, 3f).forEach { d -> drawLine(Tinta.copy(alpha = 0.55f), Offset(50f + s * 20f, 62f + d * 0.6f), Offset(50f + s * 31f, 61f + d * 1.6f), 1.1f, StrokeCap.Round) } }
        }
        2 -> { // Conejo
            listOf(-1f, 1f).forEach { s -> rotate(s * 9f, Offset(50f + s * 11f, 42f)) { ovalo(Color.White, 50f + s * 11f, 27f, 7f, 19f); ovalo(Color(0xFFFFB9C8), 50f + s * 11f, 28f, 3.2f, 13f) } }
            ovalo(Color.White, 50f, 60f, 27f, 23f); ojos(58f); rubor(65f, 17f)
            ovalo(Color(0xFFE0607E), 50f, 62.5f, 2.3f, 1.7f); boca(66f)
        }
        3 -> { // Oso
            val c = Color(0xFFB98058)
            listOf(28f, 72f).forEach { x -> drawCircle(c, 10f, Offset(x, 37f)); drawCircle(Color(0xFFE7B98F), 5.4f, Offset(x, 37f)) }
            ovalo(c, 50f, 57f, 29f, 25f); ovalo(Color(0xFFF1D3B3), 50f, 65f, 13f, 10f)
            ojos(54f); ovalo(Tinta, 50f, 61f, 3.6f, 2.5f); boca(66f)
        }
        4 -> { // Panda
            listOf(28f, 72f).forEach { x -> drawCircle(Tinta, 9.5f, Offset(x, 36f)) }
            ovalo(Color.White, 50f, 57f, 29f, 25f)
            listOf(-1f, 1f).forEach { s -> rotate(s * 24f, Offset(50f + s * 12f, 55f)) { ovalo(Tinta, 50f + s * 12f, 55f, 6.4f, 8f) }; drawCircle(Color.White, 2.9f, Offset(50f + s * 11.4f, 54f)); drawCircle(Tinta, 1.6f, Offset(50f + s * 11f, 54.4f)) }
            ovalo(Tinta, 50f, 62f, 3.2f, 2.2f); boca(66.5f)
        }
        5 -> { // Zorro
            val c = Color(0xFFF0793B)
            listOf(-1f, 1f).forEach { s -> oreja(c, 50f + s * 27f, 27f, 50f + s * 24f, 48f, 50f + s * 9f, 39f); drawPath(figura(50f + s * 24f, 32f, 50f + s * 22f, 43f, 50f + s * 14f, 39f), Tinta) }
            ovalo(c, 50f, 56f, 29f, 23f)
            listOf(-1f, 1f).forEach { s -> ovalo(Crema, 50f + s * 13f, 67f, 14f, 9f) }
            ojos(56f, 13f); ovalo(Tinta, 50f, 65f, 3.4f, 2.5f); boca(69f)
        }
        6 -> { // Rana
            val c = Color(0xFF8BD068)
            listOf(33f, 67f).forEach { x -> drawCircle(c, 11f, Offset(x, 39f)); drawCircle(Color.White, 7f, Offset(x, 38.5f)); drawCircle(Tinta, 3.8f, Offset(x, 39f)); drawCircle(Color.White, 1.3f, Offset(x + 1.3f, 37.4f)) }
            ovalo(c, 50f, 60f, 30f, 21f); ovalo(Color(0xFFDDF3C8), 50f, 71f, 18f, 8f); rubor(60f, 21f)
            drawArc(Tinta, 15f, 150f, false, Offset(37f, 50f), Size(26f, 14f), style = Stroke(2f, cap = StrokeCap.Round))
        }
        7 -> { // Pollito
            val c = Color(0xFFFFD95A)
            listOf(-9f, 0f, 9f).forEach { d -> drawLine(c, Offset(50f, 36f), Offset(50f + d, 25f), 4f, StrokeCap.Round) }
            ovalo(c, 50f, 58f, 27f, 26f); ojos(55f, 11f); rubor(62f, 18f)
            drawPath(figura(44.5f, 59f, 55.5f, 59f, 50f, 66f), Color(0xFFF08A24))
        }
        8 -> { // Fantasma
            val f = Path().apply {
                moveTo(24f, 84f); lineTo(24f, 52f); cubicTo(24f, 18f, 76f, 18f, 76f, 52f); lineTo(76f, 84f)
                quadraticTo(69.5f, 72f, 63f, 82f); quadraticTo(56.5f, 91f, 50f, 82f); quadraticTo(43.5f, 72f, 37f, 82f); quadraticTo(30.5f, 91f, 24f, 84f); close()
            }
            drawPath(f, Color.White); ojos(50f, 10f, 4.2f); rubor(59f, 17f); ovalo(Tinta, 50f, 61f, 3.2f, 4.2f)
        }
        9 -> { // Robot
            drawLine(Color(0xFFB9C6D6), Offset(50f, 36f), Offset(50f, 25f), 3f, StrokeCap.Round); drawCircle(Color(0xFFFF6F91), 4.2f, Offset(50f, 23f))
            listOf(17f, 75f).forEach { x -> drawRoundRect(Color(0xFF93A4B8), Offset(x, 50f), Size(8f, 16f), CornerRadius(3f)) }
            drawRoundRect(Color(0xFFD9E3EE), Offset(23f, 35f), Size(54f, 45f), CornerRadius(13f))
            drawRoundRect(Color(0xFF253041), Offset(30f, 43f), Size(40f, 21f), CornerRadius(8f))
            listOf(41f, 59f).forEach { x -> drawCircle(Color(0xFF7BE3E0), 4f, Offset(x, 53f)) }
            listOf(41f, 47f, 53f, 59f).forEach { x -> drawLine(Color(0xFF93A4B8), Offset(x, 70f), Offset(x, 74f), 2.4f, StrokeCap.Round) }
        }
        10 -> { // Pulpo
            val c = Color(0xFFC79BF2)
            listOf(26f, 38f, 50f, 62f, 74f).forEachIndexed { i, x -> drawCircle(c, 8f, Offset(x, 76f + if (i % 2 == 0) 0f else 3f)) }
            drawRoundRect(c, Offset(22f, 30f), Size(56f, 48f), CornerRadius(27f))
            ovalo(Color(0xFFE3CBFA), 36f, 40f, 6f, 3.4f); ojos(56f); rubor(63f); boca(61f)
        }
        else -> { // Estrella
            val f = Path(); for (i in 0 until 10) { val r = if (i % 2 == 0) 31f else 18.5f; val a = Math.toRadians(-90.0 + i * 36); val x = 50f + r * Math.cos(a).toFloat(); val y = 56f + r * Math.sin(a).toFloat(); if (i == 0) f.moveTo(x, y) else f.lineTo(x, y) }; f.close()
            drawPath(f, Color(0xFFFFCF4A)); drawPath(f, Color(0xFFFFCF4A), style = Stroke(9f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            ojos(55f, 8.5f, 3.2f); rubor(61f, 14f); boca(60f)
        }
    }
}
