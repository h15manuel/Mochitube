package com.mochi.tube.ui

import android.os.SystemClock
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

/** De qué tarjeta nació cada página: al abrir crece desde ahí y al volver se guarda en la misma. */
object Expandir {
    private var tocado: Rect? = null
    private var cuando = 0L
    private val origenes = HashMap<String, Rect>()

    internal fun tocar(r: Rect) { tocado = r; cuando = SystemClock.uptimeMillis() }

    /** Se abre la página [clave]. Si no fue desde una tarjeta, entra desde el costado. */
    fun alAbrir(clave: String) {
        val r = tocado?.takeIf { SystemClock.uptimeMillis() - cuando < 3_000 && it.width > 0 && it.height > 0 }
        tocado = null
        if (r != null) origenes[clave] = r else origenes.remove(clave)
    }
    fun origen(clave: String): Rect? = origenes[clave]
}

/** De aquí puede nacer una página. Solo mira el dedo: el toque sigue siendo de la tarjeta. */
fun Modifier.nacePagina(): Modifier = composed {
    val lugar = remember { arrayOfNulls<LayoutCoordinates>(1) }
    this.onPlaced { lugar[0] = it }.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            // Solo un toque de verdad: al desplazar la lista también se apoya el dedo en una tarjeta.
            if (waitForUpOrCancellation(PointerEventPass.Initial) != null) lugar[0]?.takeIf { it.isAttached }?.let { Expandir.tocar(it.boundsInWindow()) }
        }
    }
}

/** El resorte de las páginas: llega casi sin rebote. */
fun resortePagina(m: Motion): FiniteAnimationSpec<Float> = m.velocidad().let { v -> spring(dampingRatio = 0.92f, stiffness = 560f * v * v, visibilityThreshold = 0.001f) }

private class Recorte(val alto: Float, val radio: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(0f, 0f, size.width, alto.coerceIn(1f, size.height.coerceAtLeast(1f)), CornerRadius(radio)))
}

/**
 * La página de arriba. [p]: 0 guardada en su tarjeta, 1 abierta. Se lee solo al dibujar. Con [desde] crece desde esa tarjeta; sin él entra desde la
 * derecha.
 */
fun Modifier.paginaQueCrece(desde: Rect?, p: () -> Float): Modifier = composed {
    val lugar = remember { arrayOfNulls<LayoutCoordinates>(1) }
    this.onGloballyPositioned { lugar[0] = it }.graphicsLayer {
        val q = p()
        if (q >= 0.999f || size.width <= 0f) return@graphicsLayer
        val t = q.coerceIn(0f, 1f)
        if (desde == null) { translationX = (1f - q) * size.width / 6f; alpha = (t * 4f).coerceAtMost(1f); return@graphicsLayer }
        // La capa se mueve, pero su lugar en la pantalla no: se descuenta dónde empieza la página.
        val o = lugar[0]?.takeIf { it.isAttached }?.parentLayoutCoordinates?.positionInWindow() ?: Offset.Zero
        val ancho = lerp(desde.width, size.width, q)
        val s = (ancho / size.width).coerceAtLeast(0.05f)
        transformOrigin = TransformOrigin(0f, 0f)
        scaleX = s; scaleY = s
        translationX = lerp(desde.left - o.x, 0f, q); translationY = lerp(desde.top - o.y, 0f, q)
        shape = Recorte(lerp(desde.height, size.height, q) / s, lerp(28.dp.toPx(), 0f, t) / s)
        clip = true
        alpha = (t * 5f).coerceAtMost(1f) // al principio se ve la tarjeta, no una página diminuta
    }.drawWithContent {
        drawContent()
        // Negro sobre negro no se distingue: mientras crece lleva un borde, que se apaga al llegar.
        val q = p()
        if (desde == null || q >= 0.999f || size.width <= 0f) return@drawWithContent
        val t = q.coerceIn(0f, 1f); val s = (lerp(desde.width, size.width, q) / size.width).coerceAtLeast(0.05f)
        drawRoundRect(Color.White, size = Size(size.width, lerp(desde.height, size.height, q) / s), cornerRadius = CornerRadius(lerp(28.dp.toPx(), 0f, t) / s),
            alpha = 0.22f * (1f - t), style = Stroke(3.dp.toPx() / s))
    }
}

/** La página de atrás: se achica apenas y se oscurece mientras la otra la tapa. [p]: 1 es a la vista. */
fun Modifier.paginaDeAtras(p: () -> Float): Modifier = this
    .graphicsLayer { val s = 0.94f + 0.06f * p().coerceIn(0f, 1f); scaleX = s; scaleY = s }
    .drawWithContent { drawContent(); val q = 1f - p().coerceIn(0f, 1f); if (q > 0.001f) drawRect(Color.Black, alpha = 0.55f * q) }

/** Entre pestañas: 1/8 de pantalla desde el lado de la pestaña. Primero se va una y después llega la otra: juntas se encimaban los textos. */
fun Modifier.pestanaQueCorre(lado: Int, llega: Boolean, p: () -> Float): Modifier = graphicsLayer {
    val q = p()
    if (q < 0.999f) { translationX = lado * (1f - q) * size.width / 8f; alpha = (if (llega) (q - CAMBIO) / (1f - CAMBIO) else 1f - (1f - q) / CAMBIO).coerceIn(0f, 1f) }
}

/** En qué parte del camino una pestaña le deja el lugar a la otra. */
private const val CAMBIO = 0.3f

/** La página que se va no recibe toques. */
fun Modifier.sinToques(): Modifier = pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } } }
