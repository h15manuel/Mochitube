package com.mochi.tube.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * La hoja del reproductor, como en Mochy Music: el mini reproductor y el reproductor abierto son la MISMA píldora.
 * Al abrir se ensancha hasta el borde, sus esquinas pasan de 20 dp a 0 y sube con el dedo; el video viaja desde la
 * miniatura del mini y crece hasta quedar arriba a todo el ancho. Reglas del gesto copiadas de Mochy: 8 dp para
 * empezar, soltar rápido (>300 dp/s) va hacia donde iba el dedo, soltar lento abre o cierra pasados 36 dp, y el
 * resorte de llegada arranca a la velocidad del dedo (amortiguación crítica: nunca se pasa ni se queda pegado).
 */

private const val PasoSoltar = 300f      // dp/s
private const val RecorridoDecide = 36f  // dp
private const val CierreMini = 48f       // dp: tirón hacia abajo que cierra el video desde el mini
private const val OmegaMin = 8.94f
private const val OmegaMax = 42f

/** Cuánto está abierta la hoja ([p]: 0 mini, 1 abierta), el corrimiento lateral y la caída del mini al cerrarlo. */
@Stable
class EstadoHoja {
    val p = Animatable(0f)
    val lado = Animatable(0f)
    val caida = Animatable(0f)
    /** Distancia en px entre el mini y la hoja abierta (la pone el diseño en cada cuadro). */
    var recorrido by mutableFloatStateOf(1f)
    var densidad = 1f

    /** Dónde tiene que terminar (1 abierta, 0 mini), para no lanzar dos animaciones a la vez. */
    var objetivo by mutableStateOf(0f); private set

    fun ir(scope: CoroutineScope, abierta: Boolean) {
        val t = if (abierta) 1f else 0f
        if (objetivo == t) return
        objetivo = t
        scope.launch { p.animateTo(t, Resortes.Hoja) }
    }

    /** Movida del dedo con la hoja tomada (px, hacia abajo positivo). */
    suspend fun arrastrar(dy: Float) {
        p.snapTo((p.value - dy / recorrido).coerceIn(0f, 1f))
    }

    /** Suelta a la velocidad del dedo (px/s, abajo positivo). [abrir] decide hacia dónde. */
    suspend fun soltar(velPx: Float, abrir: Boolean) {
        val t = if (abrir) 1f else 0f
        val distancia = abs(t - p.value) * recorrido
        val omega = if (distancia > 1f) (abs(velPx) / distancia).coerceIn(OmegaMin, OmegaMax) else OmegaMin
        p.animateTo(t, spring(dampingRatio = 1f, stiffness = omega * omega), initialVelocity = -velPx / recorrido)
    }

    // El dedo en coordenadas de PANTALLA: el video y la lista bajan con la hoja, así que medido en sus propias
    // coordenadas el dedo «se queda quieto» y la hoja no lo seguiría. Mochy también mide en coordenadas de la raíz.
    private var dedoRaiz = Float.NaN
    private var ultimoDedo = Float.NaN
    private val rastreador = VelocityTracker()

    fun dedo(y: Float, t: Long, recien: Boolean) {
        if (recien) { rastreador.resetTracking(); ultimoDedo = Float.NaN }
        dedoRaiz = y
        rastreador.addPosition(t, Offset(0f, y))
    }

    /** Cuánto se movió de verdad el dedo desde el último arrastre (la primera vez vale lo que dijo quien arrastra). */
    fun deltaDedo(dyLocal: Float): Float {
        val d = if (dedoRaiz.isNaN() || ultimoDedo.isNaN()) dyLocal else dedoRaiz - ultimoDedo
        ultimoDedo = dedoRaiz
        return d
    }

    /** Velocidad real del dedo (px/s, abajo positivo) y fin del arrastre. */
    fun velocidadDedo(porDefecto: Float): Float {
        ultimoDedo = Float.NaN
        return if (dedoRaiz.isNaN()) porDefecto else rastreador.calculateVelocity().y
    }

    /** Fija hacia dónde va antes de avisar (así [ir] no lanza otra animación encima). */
    fun marcar(abierta: Boolean) { objetivo = if (abierta) 1f else 0f }

    /** Con la hoja abierta: ¿al soltar se cierra? Rápido manda; lento, si se bajó más de 36 dp. */
    fun cierraAlSoltar(velPx: Float): Boolean {
        val paso = PasoSoltar * densidad
        return when {
            velPx > paso -> true
            velPx < -paso -> false
            else -> (1f - p.value) * recorrido > RecorridoDecide * densidad
        }
    }

    /** Desde el mini: ¿al soltar se abre? */
    fun abreAlSoltar(velPx: Float): Boolean {
        val paso = PasoSoltar * densidad
        return when {
            velPx < -paso -> true
            velPx > paso -> false
            else -> p.value * recorrido > RecorridoDecide * densidad
        }
    }
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun clamp01(x: Float) = x.coerceIn(0f, 1f)

/** Rectángulo en px. */
private class Rect4(var l: Float = 0f, var t: Float = 0f, var r: Float = 0f, var b: Float = 0f)

/**
 * La hoja. [miniArriba] es el borde de arriba del mini (px, en la ventana) y [arriba] el alto de la barra de estado.
 * [fondo] y [cuerpo] se dibujan a tamaño de pantalla y suben pegados a la hoja; [mini] ocupa la píldora; [video] va en
 * el rectángulo que viaja de la miniatura a la parte de arriba.
 */
@Composable
fun HojaReproductor(
    hoja: EstadoHoja,
    miniArriba: Float,
    arriba: Float,
    /** Bordes izquierdo y derecho del mini (px); null = centrado con los márgenes de la barra. */
    miniIzq: Float? = null,
    miniDer: Float? = null,
    /** Alto del video con la hoja abierta (px); null = 16:9. Los videos verticales lo piden más alto. */
    altoVideo: Float? = null,
    onTocarMini: () -> Unit,
    onAbierta: (Boolean) -> Unit,
    onCerrarVideo: () -> Unit,
    onSiguiente: (() -> Unit)?,
    fondo: @Composable () -> Unit,
    cuerpo: @Composable () -> Unit,
    mini: @Composable () -> Unit,
    video: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val d = LocalDensity.current
    hoja.densidad = d.density
    val tocar by rememberUpdatedState(onTocarMini)
    val abierta by rememberUpdatedState(onAbierta)
    val cerrar by rememberUpdatedState(onCerrarVideo)
    val siguiente by rememberUpdatedState(onSiguiente)
    BoxWithConstraints(modifier.fillMaxSize()) {
        val W = constraints.maxWidth.toFloat()
        val H = constraints.maxHeight.toFloat()
        val px = d.density
        val margen = maxOf(MargenBarra.value * px, (W - AnchoMaxBarra.value * px) / 2f)
        val izq0 = miniIzq ?: margen
        val der0 = miniDer ?: (W - margen)
        val altoMini = AltoBarra.value * px
        hoja.recorrido = miniArriba.coerceAtLeast(1f)
        // Miniatura del mini (16:9, 86 dp) y video arriba a todo el ancho.
        val anchoMiniVideo = 86f * px
        val altoMiniVideo = anchoMiniVideo * 9f / 16f

        fun rectHoja(p: Float, r: Rect4) {
            r.l = lerp(izq0, 0f, p)
            r.r = lerp(der0, W, p)
            r.t = lerp(miniArriba, 0f, p)
            // Al empezar a abrir, la hoja crece rápido hacia abajo y tapa la barra (como en Mochy).
            r.b = lerp(r.t + altoMini, H, clamp01(p * 2.6f))
        }
        fun rectVideo(p: Float, r: Rect4) {
            val e = p
            val x = lerp(izq0 + 8f * px, 0f, e)
            val w = lerp(anchoMiniVideo, W, e)
            val h = lerp(altoMiniVideo, altoVideo ?: (W * 9f / 16f), e)
            val y = lerp(miniArriba + (altoMini - altoMiniVideo) / 2f, arriba, e)
            r.l = x; r.t = y; r.r = x + w; r.b = y + h
        }
        // Dónde está la hoja en la pantalla según el MISMO diseño con que se reparten los toques (calcularlo con p y
        // caida, que ya cambiaron antes del próximo cuadro, hacía que la hoja se midiera a sí misma y temblara).
        val coordHoja = remember { arrayOfNulls<LayoutCoordinates>(1) }
        val rh = remember { Rect4() }
        val rv = remember { Rect4() }
        val cuerpoActivo by remember { derivedStateOf { hoja.p.value > 0.9f } }
        val miniVisible by remember { derivedStateOf { hoja.p.value < 0.2f } }

        Box(
            Modifier
                .layout { m, c ->
                    rectHoja(hoja.p.value, rh)
                    val w = (rh.r - rh.l).roundToInt().coerceAtLeast(1)
                    val h = (rh.b - rh.t).roundToInt().coerceAtLeast(1)
                    val pl = m.measure(Constraints.fixed(w, h))
                    layout(c.maxWidth, c.maxHeight) { pl.place(rh.l.roundToInt(), rh.t.roundToInt()) }
                }
                .graphicsLayer {
                    val p = hoja.p.value
                    translationX = hoja.lado.value
                    translationY = hoja.caida.value
                    alpha = 1f - clamp01(abs(hoja.lado.value) / (W * 0.9f)) - clamp01(hoja.caida.value / (altoMini * 2.5f))
                    shape = RoundedCornerShape(lerp(EsquinaMini.value, 0f, clamp01(p * 1.15f)).dp)
                    clip = true
                }
                .drawBehind {
                    // Vidrio del mini (#131313) con su pelo de 2 px; se va apagando a medida que abre.
                    val p = hoja.p.value
                    drawRect(Pal.Bar.copy(alpha = 1f))
                    val a = 1f - clamp01(p / 0.08f)
                    if (a > 0f) drawRoundRect(Pal.Pelo.copy(alpha = 0.05f * a), size = Size(size.width, altoMini), cornerRadius = CornerRadius(EsquinaMini.toPx()), style = Stroke(2f))
                }
                .onPlaced { coordHoja[0] = it }
                .pointerInput(W, H, miniArriba) {
                    // Observa el dedo (sin quitárselo a nadie) y lo pasa a coordenadas de pantalla.
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val c = ev.changes.firstOrNull() ?: continue
                            val co = coordHoja[0]?.takeIf { it.isAttached }
                            val y = co?.localToRoot(c.position)?.y ?: (lerp(miniArriba, 0f, hoja.p.value) + hoja.caida.value + c.position.y)
                            hoja.dedo(y, c.uptimeMillis, ev.changes.any { it.pressed && !it.previousPressed })
                        }
                    }
                }
                .pointerInput(W, H, miniArriba) {
                    // Gestos del mini (solo con la hoja cerrada): tocar abre, arriba abre con el dedo, abajo cierra el video,
                    // de costado: a la izquierda el siguiente, a la derecha cierra.
                    val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (hoja.p.value > 0.05f || down.position.y > altoMini) return@awaitEachGesture
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        var total = Offset.Zero
                        var eje = 0
                        var subio = false
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Main)
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            tracker.addPosition(ch.uptimeMillis, ch.position)
                            if (!ch.pressed) {
                                val v0 = tracker.calculateVelocity()
                                // Vertical: la velocidad del dedo en la PANTALLA (el mini se mueve con el dedo y, medida en
                                // sus coordenadas, salía casi cero: soltar rápido hacia arriba no abría).
                                val v = if (eje == 2) androidx.compose.ui.unit.Velocity(v0.x, hoja.velocidadDedo(v0.y)) else v0
                                when (eje) {
                                    0 -> if (!ch.isConsumed) tocar()
                                    2 -> if (subio) {
                                        val ab = hoja.abreAlSoltar(v.y)
                                        hoja.marcar(ab); abierta(ab)
                                        scope.launch { hoja.soltar(v.y, ab) }
                                    } else scope.launch {
                                        if (hoja.caida.value > CierreMini * px || (v.y > 2200f && hoja.caida.value > CierreMini * px / 2f)) {
                                            hoja.caida.animateTo(altoMini * 3f, spring(dampingRatio = 1f, stiffness = 500f))
                                            cerrar(); hoja.caida.snapTo(0f)
                                        } else hoja.caida.animateTo(0f, Resortes.Asentar)
                                    }
                                    1 -> scope.launch {
                                        // Un tercio del ancho DEL MINI (en horizontal el mini es angosto y con el ancho de pantalla había que
                                        // arrastrarlo casi entero para pasar al siguiente).
                                        val lejos = abs(hoja.lado.value) > (der0 - izq0) / 3f || (abs(v.x) > 2500f && abs(hoja.lado.value) > 60f * px)
                                        val izquierda = hoja.lado.value + v.x * 0.1f < 0
                                        val sig = siguiente
                                        when {
                                            lejos && izquierda && sig != null -> {
                                                hoja.lado.animateTo(-W, spring(dampingRatio = 1f, stiffness = 500f))
                                                sig(); hoja.lado.snapTo(W * 0.6f); hoja.lado.animateTo(0f, Resortes.Asentar)
                                            }
                                            lejos && !izquierda -> {
                                                hoja.lado.animateTo(W, spring(dampingRatio = 1f, stiffness = 500f))
                                                cerrar(); hoja.lado.snapTo(0f)
                                            }
                                            else -> hoja.lado.animateTo(0f, Resortes.Asentar)
                                        }
                                    }
                                }
                                break
                            }
                            val delta = ch.positionChange()
                            total += delta
                            if (eje == 0 && (abs(total.x) > slop || abs(total.y) > slop)) {
                                eje = if (abs(total.x) > abs(total.y)) 1 else 2
                                subio = total.y < 0
                            }
                            when (eje) {
                                1 -> { ch.consume(); scope.launch { hoja.lado.snapTo(hoja.lado.value + delta.x) } }
                                2 -> {
                                    ch.consume()
                                    // Lo que se movió el dedo en la pantalla: así la hoja lo sigue 1:1 (antes se quedaba atrás).
                                    val dy = hoja.deltaDedo(delta.y)
                                    if (subio) scope.launch { hoja.arrastrar(dy) }
                                    else scope.launch { hoja.caida.snapTo((hoja.caida.value + dy).coerceAtLeast(0f)) }
                                }
                            }
                        }
                    }
                },
        ) {
            // Fondo del reproductor abierto y su contenido, a tamaño de pantalla, subiendo pegados a la hoja.
            Box(
                Modifier
                    .layout { m, c ->
                        rectHoja(hoja.p.value, rh)
                        val pl = m.measure(Constraints.fixed(W.roundToInt(), H.roundToInt()))
                        layout(c.maxWidth, c.maxHeight) { pl.place(-rh.l.roundToInt(), 0) }
                    }
                    .graphicsLayer { alpha = clamp01(hoja.p.value / 0.1f) },
            ) {
                fondo()
                Box(
                    Modifier.fillMaxSize()
                        .graphicsLayer {
                            val p = hoja.p.value
                            alpha = clamp01((p - 0.35f) / 0.5f)
                            translationY = (1f - clamp01((p - 0.35f) / 0.65f)) * 40.dp.toPx()
                        }
                        .then(if (cuerpoActivo) Modifier else Modifier.pointerInput(Unit) {
                            // Mientras abre o cierra, la lista no recibe toques.
                            awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } } }
                        }),
                ) { cuerpo() }
            }
            // Contenido del mini: título y botones (se va al empezar a abrir).
            Box(
                Modifier.fillMaxWidth().height(AltoBarra)
                    .graphicsLayer {
                        val p = hoja.p.value
                        alpha = 1f - clamp01(p / 0.15f)
                        translationY = -p * 60.dp.toPx()
                    },
            ) { if (miniVisible) mini() }
            // El video que viaja de la miniatura del mini a la parte de arriba.
            if (video != null) Box(
                Modifier.layout { m, c ->
                    val p = hoja.p.value
                    rectHoja(p, rh); rectVideo(p, rv)
                    val w = (rv.r - rv.l).roundToInt().coerceAtLeast(1)
                    val h = (rv.b - rv.t).roundToInt().coerceAtLeast(1)
                    val pl = m.measure(Constraints.fixed(w, h))
                    layout(c.maxWidth, c.maxHeight) { pl.place((rv.l - rh.l).roundToInt(), (rv.t - rh.t).roundToInt()) }
                }.graphicsLayer {
                    // Esquinas: las de la miniatura (12 dp) en el mini, rectas arriba.
                    val p = hoja.p.value
                    shape = RoundedCornerShape(lerp(12f, 0f, clamp01(p * 1.3f)).dp)
                    clip = true
                },
            ) { video() }
        }
    }
}
