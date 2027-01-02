package com.mochi.diseno

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

/** Cómo se marca en la tele lo que tiene el control encima: se agranda y brilla. Aquí se cambian sus medidas. */
object Foco {
    /** Cuánto crece una portada. Los botones crecen 7 de cada 10 partes de esto, y lo ancho, 2. */
    const val CRECE = 1.16f
    const val MS = 400
    val Brillo = Color(0xFF666666)
    internal val Curva = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)
}

@Composable
private fun avance(enfocado: Boolean): androidx.compose.runtime.State<Float> =
    animateFloatAsState(if (enfocado) 1f else 0f, tween(LocalMotion.current.ms(Foco.MS), easing = Foco.Curva), label = "foco")

/** Un color que cambia al ritmo del foco. */
@Composable
fun colorFoco(c: Color): Color = if (!LocalEsTele.current) c else animateColorAsState(c, tween(LocalMotion.current.ms(Foco.MS), easing = Foco.Curva), label = "color del foco").value

/** El fondo de algo ancho, que cambia con el foco. Se lee solo al dibujar: no rehace su contenido en cada cuadro. */
@Composable
fun Modifier.fondoFoco(c: Color): Modifier {
    if (!LocalEsTele.current) return drawBehind { drawRect(c) }
    val color = animateColorAsState(c, tween(LocalMotion.current.ms(Foco.MS), easing = Foco.Curva), label = "fondo del foco")
    return drawBehind { drawRect(color.value) }
}

/**
 * Se agranda al tener el foco, por encima de lo de al lado y sin salirse de la pantalla. [parte]: cuánto de [Foco.CRECE] usa; sin decirlo, lo
 * ancho crece poco. [tarjeta]: crece más hacia abajo, para no tapar el título de su fila.
 */
@Composable
fun Modifier.creceFoco(source: InteractionSource, parte: Float? = null, tarjeta: Boolean = false): Modifier {
    if (!LocalEsTele.current) return this
    val enfocado by source.collectIsFocusedAsState()
    val p by avance(enfocado)
    var x by remember { mutableFloatStateOf(0f) }
    var pantalla by remember { mutableFloatStateOf(0f) }
    return zIndex(if (enfocado) 1f else 0f)
        // Solo la enfocada mide dónde está: al engancharse lo hace de inmediato, y las demás no gastan nada al deslizar.
        .then(if (enfocado) Modifier.onGloballyPositioned { x = it.positionInRoot().x; pantalla = it.findRootCoordinates().size.width.toFloat() } else Modifier)
        .graphicsLayer {
            if (p < 0.001f) return@graphicsLayer
            val g = parte ?: if (size.width > 340.dp.toPx()) 0.2f else 0.7f
            val s = 1f + (Foco.CRECE - 1f) * g * p
            scaleX = s; scaleY = s
            val lado = size.width * (s - 1f) / 2f; val borde = 12.dp.toPx()
            // Lo que va casi de lado a lado crece parejo; lo demás se corre para no quedar pegado a la orilla.
            if (pantalla > 0f && size.width * s < pantalla - 2 * borde) translationX = (if (x - lado < borde) borde - (x - lado) else if (x + size.width + lado > pantalla - borde) pantalla - borde - (x + size.width + lado) else 0f).coerceIn(-lado, lado)
            if (tarjeta) translationY = (size.height * (s - 1f) / 2f - 10.dp.toPx()).coerceAtLeast(0f)
        }
}

/**
 * La luz suave alrededor de [shape]. Son capas tenues, una encima de otra y cada una más ancha: un desenfoque de verdad le cuesta mucho a una
 * tele. Parte un poco por dentro del borde, tapada por el contenido, para que no quede un filo oscuro entre los dos.
 */
@Composable
fun Modifier.brilloFoco(source: InteractionSource, shape: Shape): Modifier {
    if (!LocalEsTele.current) return this
    val enfocado by source.collectIsFocusedAsState()
    val p by avance(enfocado)
    return drawBehind {
        if (p < 0.01f) return@drawBehind
        val r = when (val o = shape.createOutline(size, layoutDirection, this)) { is Outline.Rounded -> o.roundRect.topLeftCornerRadius.x; else -> 0f }
        // Lo ancho suele estar dentro de una lista o una hoja: con una luz corta no se ve cortada en sus bordes.
        val largo = (if (size.width > 340.dp.toPx() && size.height < 100.dp.toPx()) 12.dp else 30.dp).toPx()
        val dentro = 4.dp.toPx(); val n = 15
        for (k in 0 until n) {
            // La de más afuera casi no se ve y cada una hacia adentro pesa más: así la luz termina sin un borde.
            val fuera = largo * (1f - k / n.toFloat()); val peso = (2 * k + 1) / (n * n).toFloat()
            val ancho = fuera + dentro; val e = (fuera - dentro) / 2f
            drawRoundRect(Foco.Brillo.copy(alpha = 0.65f * peso * p), Offset(-e, -e), Size(size.width + 2 * e, size.height + 2 * e), CornerRadius((r + e).coerceAtLeast(0f)), Stroke(ancho))
        }
    }
}
