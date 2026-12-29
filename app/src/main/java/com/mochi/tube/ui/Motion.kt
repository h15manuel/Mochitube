package com.mochi.tube.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Movimiento de la app, al estilo de Mochy Music: resortes suaves, cosas que suben al aparecer y tarjetas que
 * se hunden al tocarlas. [speed] lo ajustás en Ajustes; [reduce] lo apaga casi todo.
 */
data class Motion(val speed: Float = 1f, val reduce: Boolean = false) {
    private val stiffness get() = Spring.StiffnessMediumLow * speed * speed

    fun <T> spring(): FiniteAnimationSpec<T> =
        if (reduce) tween(0) else spring(dampingRatio = 0.82f, stiffness = stiffness)

    /** Resorte con un poco de rebote, para lo que se expande o cambia de tamaño. */
    fun <T> bouncy(): FiniteAnimationSpec<T> =
        if (reduce) tween(0) else spring(dampingRatio = 0.72f, stiffness = stiffness)

    internal fun velocidad() = speed

    fun intOffset(): FiniteAnimationSpec<IntOffset> = spring()

    fun ms(base: Int): Int = if (reduce) 0 else (base / speed).toInt()
}

val LocalMotion = compositionLocalOf { Motion() }

/** Sube y aparece al entrar (escalonado por [index]). */
fun Modifier.appear(index: Int = 0): Modifier = composed {
    val motion = LocalMotion.current
    if (motion.reduce) return@composed Modifier
    val progress = remember { Animatable(0f) }
    val lift = with(LocalDensity.current) { 36.dp.toPx() }
    LaunchedEffect(Unit) {
        delay(motion.ms(40 * index.coerceAtMost(7)).toLong())
        launch { progress.animateTo(1f, motion.spring()) }
    }
    graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * lift
        val s = 0.96f + 0.04f * p
        scaleX = s
        scaleY = s
    }
}

/** Se hunde un poco mientras lo apretás. */
fun Modifier.pressScale(source: MutableInteractionSource): Modifier = composed {
    val motion = LocalMotion.current
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed && !motion.reduce) 0.965f else 1f, motion.bouncy(), label = "press")
    graphicsLayer { scaleX = s; scaleY = s }
}

// ------------------------------------------------------------ Movimiento de Mochy Music

/** Resortes de Mochy: el suave sin rebote de la hoja (0,96 / 80) y el de la inclinación al apretar (sin rebote, 420). */
object Resortes {
    val Hoja = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.96f, stiffness = 80f)
    val Inclinar = androidx.compose.animation.core.spring<Float>(dampingRatio = 1f, stiffness = 420f)
    val Levantar = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.55f, stiffness = 420f)
    val Asentar = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.7f, stiffness = 300f)
    val Delantero = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.82f, stiffness = 700f)
    val Trasero = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.82f, stiffness = 320f)
}

/**
 * Se inclina en 3D hacia donde está el dedo y se achica un poco (la barra, el mini reproductor y las tarjetas de Mochy).
 * Mira el toque sin consumirlo, así que los clics y arrastres siguen funcionando igual.
 */
fun Modifier.inclinar3D(maxTilt: Float = 7f, escala: Float = 0.97f, activo: Boolean = true): Modifier = composed {
    if (!activo || LocalMotion.current.reduce) return@composed this
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val press = remember { Animatable(0f) }
    var nx by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var ny by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    this
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val down = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        .changes.firstOrNull { it.pressed } ?: continue
                    if (size.width > 0 && size.height > 0) {
                        nx = ((down.position.x / size.width) * 2f - 1f).coerceIn(-1f, 1f)
                        ny = ((down.position.y / size.height) * 2f - 1f).coerceIn(-1f, 1f)
                    }
                    scope.launch { press.animateTo(1f, Resortes.Inclinar) }
                    while (true) {
                        val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        if (e.changes.none { it.pressed }) break
                    }
                    scope.launch { press.animateTo(0f, Resortes.Inclinar) }
                }
            }
        }
        .graphicsLayer {
            val t = press.value
            if (t > 0f) {
                val s = 1f - (1f - escala) * t
                scaleX = s; scaleY = s
                rotationX = -ny * maxTilt * t
                rotationY = nx * maxTilt * t
                cameraDistance = size.width.coerceAtLeast(1f) * 3f
            }
        }
}

/** Se aplasta al apretar y rebota al soltar (los íconos de la barra de Mochy: 0,85 → rebote 0,38 / 520). */
fun Modifier.aplastar(source: androidx.compose.foundation.interaction.InteractionSource, escala: Float = 0.88f): Modifier = composed {
    if (LocalMotion.current.reduce) return@composed this
    val s = remember { Animatable(1f) }
    LaunchedEffect(source, escala) {
        var apretados = 0
        source.interactions.collect { i ->
            when (i) {
                is androidx.compose.foundation.interaction.PressInteraction.Press -> {
                    apretados++
                    launch { s.animateTo(escala, androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 1600f)) }
                }
                is androidx.compose.foundation.interaction.PressInteraction.Release, is androidx.compose.foundation.interaction.PressInteraction.Cancel -> {
                    apretados = (apretados - 1).coerceAtLeast(0)
                    if (apretados == 0) launch {
                        if (s.value > escala + 0.03f) s.animateTo(escala, tween(70))
                        s.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.38f, stiffness = 520f))
                    }
                }
            }
        }
    }
    graphicsLayer { scaleX = s.value; scaleY = s.value }
}
