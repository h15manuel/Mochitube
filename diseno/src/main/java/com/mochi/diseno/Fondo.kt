package com.mochi.diseno

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** Mientras hay una hoja abierta, la página de atrás se achica un poco y redondea sus esquinas. */
object Fondo {
    internal var hojas by mutableIntStateOf(0)
}

/** Va dentro de cada hoja del teléfono. */
@Composable
fun AchicarFondo() = DisposableEffect(Unit) { Fondo.hojas++; onDispose { Fondo.hojas-- } }

/** La página que queda detrás de las hojas. Frena al llegar, sin rebote. */
fun Modifier.detrasDeHojas(quieta: Boolean): Modifier = composed {
    val p by animateFloatAsState(if (Fondo.hojas > 0 && !quieta) 1f else 0f, if (quieta) snap() else spring(1f, 780f), label = "fondo")
    graphicsLayer {
        if (p < 0.001f) return@graphicsLayer
        val s = 1f - 0.08f * p; scaleX = s; scaleY = s
        shape = RoundedCornerShape(28.dp * p); clip = true
    }
}
