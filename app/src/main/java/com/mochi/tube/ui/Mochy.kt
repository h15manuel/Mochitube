package com.mochi.tube.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * Piezas del diseño de Mochy Music (realidkroo, github.com/realidkroo/mochy-music) rehechas para Mochi Tube:
 * vidrio de la barra y el mini reproductor, la píldora que se estira entre pestañas, tarjetas, interruptor,
 * botón atrás redondo, grupos de ajustes y la grilla de puntos de fondo.
 */

/** Alto de la barra y del mini reproductor (un estadio de 64 dp, como en Mochy). */
val AltoBarra = 64.dp
/** Margen a los costados de la barra y el mini reproductor. */
val MargenBarra = 24.dp
/** Ancho máximo de la barra y el mini (en horizontal quedan centrados, no de punta a punta). */
val AnchoMaxBarra = 560.dp

/** Margen a los costados de la barra y el mini: 24 dp, o lo que haga falta para no pasar de [AnchoMaxBarra]. */
@Composable
fun margenBarra(): Dp {
    val w = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    return maxOf(MargenBarra, (w - AnchoMaxBarra) / 2)
}

/** Esquinas del mini reproductor. */
val EsquinaMini = 20.dp

// ------------------------------------------------------------ Vidrio

/**
 * El «vidrio» de la barra y el mini reproductor: #131313 casi opaco, un pelo de 2 px blanco al 5 % por dentro del borde
 * y una sombra suave debajo. (Mochy desenfoca la app detrás; acá el tono va un poco más opaco para que se lea igual.)
 */
fun Modifier.vidrio(shape: Shape, sombra: Boolean = true, color: Color = Pal.Bar): Modifier =
    (if (sombra) this.shadow(10.dp, shape, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.5f)) else this)
        .clip(shape)
        .background(color)
        .drawBehind { }
        .border(1.dp, Pal.Pelo, shape)

// ------------------------------------------------------------ Barra de pestañas

/** Una pestaña: ícono apagado (contorno) y encendido (relleno). */
class PestanaNav(val nombre: String, val apagado: ImageVector, val encendido: ImageVector)

/**
 * La píldora de la pestaña elegida: sus dos bordes (en pestañas), cuánto se ve y cuánto la levanta el dedo.
 * Al cambiar de pestaña el borde delantero llega rápido y el trasero lo sigue, así se estira y se asienta.
 */
@Stable
class EstadoPildora(inicial: Int) {
    val desde = Animatable(inicial.toFloat())
    val hasta = Animatable(inicial.toFloat())
    val alzada = Animatable(0f)

    suspend fun irA(destino: Float) = coroutineScope {
        val derecha = destino > (desde.value + hasta.value) / 2f
        launch { desde.animateTo(destino, if (derecha) Resortes.Trasero else Resortes.Delantero) }
        hasta.animateTo(destino, if (derecha) Resortes.Delantero else Resortes.Trasero)
    }
}

/**
 * Barra de pestañas de Mochy: estadio de vidrio flotante de 64 dp, solo íconos, la píldora clara detrás de la elegida
 * que se estira al cambiar y se puede arrastrar con el dedo de un lado a otro (elige donde la soltás). La barra se
 * inclina hacia el dedo y el ícono tocado se aplasta y rebota. Tocar la pestaña en la que ya estás llama a [onRepetir].
 */
@Composable
fun BarraNav(
    pestanas: List<PestanaNav>,
    elegida: Int,
    onElegir: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onRepetir: (Int) -> Unit = {},
    onDobleToque: ((Int) -> Unit)? = null,
    /** Translúcida (Shorts en pantallas bajas, para que se vea el video debajo). */
    translucida: Boolean = false,
) {
    val n = pestanas.size
    val pildora = remember { EstadoPildora(elegida) }
    val elegidaAhora by rememberUpdatedState(elegida)
    val elegir by rememberUpdatedState(onElegir)
    val scope = rememberCoroutineScope()
    LaunchedEffect(elegida) { pildora.irA(elegida.toFloat()) }
    val forma = RoundedCornerShape(50)
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = margenBarra(), vertical = 8.dp)
            .heightIn(min = AltoBarra)
            .inclinar3D(maxTilt = 4f, escala = 0.985f)
            .vidrio(forma, sombra = !translucida, color = if (translucida) Color(0x59131313) else Pal.Bar),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = AltoBarra)
                .padding(horizontal = 6.dp)
                .drawBehind {
                    // La píldora detrás de la pestaña elegida (blanco al 10 %, más clara y un poco más grande si el dedo la levanta).
                    val slot = size.width / n
                    val alz = pildora.alzada.value
                    val crece = alz * 3.dp.toPx()
                    val margen = 8.dp.toPx()
                    val izq = pildora.desde.value * slot + 2.dp.toPx() - crece
                    val der = (pildora.hasta.value + 1f) * slot - 2.dp.toPx() + crece
                    val arriba = margen - crece
                    val alto = size.height - margen * 2 + crece * 2
                    drawRoundRect(
                        Color.White.copy(alpha = 0.10f * (1f + 0.7f * alz)),
                        topLeft = Offset(izq, arriba), size = Size(der - izq, alto), cornerRadius = CornerRadius(alto / 2f),
                    )
                }
                .pointerInput(n) {
                    // Arrastrar de costado lleva la píldora con el dedo y elige donde se suelta; un toque simple es del ícono.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val slot = size.width.toFloat() / n
                        fun enDedo(x: Float) = (x / slot - 0.5f).coerceIn(0f, n - 1f)
                        scope.launch { pildora.alzada.animateTo(1f, Resortes.Levantar) }
                        var arrastrando = false
                        var recorrido = 0f
                        var x = down.position.x
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            recorrido += ch.positionChange().x
                            x = ch.position.x
                            if (!arrastrando && abs(recorrido) > viewConfiguration.touchSlop) arrastrando = true
                            if (arrastrando) {
                                ch.consume()
                                scope.launch { pildora.irA(enDedo(x)) }
                            }
                        }
                        scope.launch { pildora.alzada.animateTo(0f, Resortes.Asentar) }
                        if (arrastrando) {
                            val i = enDedo(x).roundToInt()
                            scope.launch { pildora.irA(i.toFloat()) }
                            if (i != elegidaAhora) elegir(i)
                        }
                    }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            pestanas.forEachIndexed { i, p ->
                val sel = i == elegida
                val src = remember { MutableInteractionSource() }
                val luz by animateFloatAsState(if (sel) 1f else 0f, tween(200), label = "luz")
                val ultimo = remember { longArrayOf(0L) }
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = AltoBarra)
                        .aplastar(src, 0.85f)
                        .clickable(src, indication = null) {
                            val ahora = android.os.SystemClock.uptimeMillis()
                            if (onDobleToque != null && sel && ahora - ultimo[0] < 300) { ultimo[0] = 0; onDobleToque(i) }
                            else {
                                ultimo[0] = ahora
                                if (sel) onRepetir(i) else onElegir(i)
                            }
                        }
                        .semantics { contentDescription = p.nombre; selected = sel },
                    contentAlignment = Alignment.Center,
                ) {
                    // El ícono apagado y el relleno, uno sobre otro, con fundido de 200 ms (las apagadas al 70 %).
                    Icon(p.apagado, null, Modifier.size(23.dp).graphicsLayer { alpha = (1f - luz) * 0.7f }, tint = Color.White)
                    Icon(p.encendido, null, Modifier.size(23.dp).graphicsLayer { alpha = luz }, tint = Color.White)
                }
            }
        }
    }
}

// ------------------------------------------------------------ Tarjetas y filas

/** Recuadro suave detrás de lo que se aprieta (en vez de la onda cuadrada de Android). */
fun Modifier.resaltado(source: MutableInteractionSource, radio: Dp, desborde: Dp = 0.dp): Modifier = composed {
    val apretado by source.collectIsPressedAsState()
    val a by animateFloatAsState(if (apretado) 1f else 0f, tween(if (apretado) 60 else 260), label = "resaltado")
    drawBehind {
        if (a > 0f) {
            val d = desborde.toPx()
            drawRoundRect(Color.White.copy(alpha = 0.08f * a), topLeft = Offset(-d, -d), size = Size(size.width + 2 * d, size.height + 2 * d), cornerRadius = CornerRadius(radio.toPx() + d))
        }
    }
}

/** Tarjeta de Mochy: gris muy oscuro, esquinas grandes, se inclina al apretarla si se puede tocar. */
@Composable
fun TarjetaMochy(
    modifier: Modifier = Modifier,
    radio: Dp = 24.dp,
    color: Color = Pal.Card,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radio)
    val src = remember { MutableInteractionSource() }
    Column(
        modifier
            .let { if (onClick != null) it.nacePagina().inclinar3D(4f, 0.98f) else it }
            .clip(shape)
            .background(color)
            .let { if (onClick != null) it.resaltado(src, radio).clickable(src, indication = null, onClick = onClick) else it },
        content = content,
    )
}

/** Ícono dentro de un círculo: [claro] = círculo gris claro con ícono oscuro (dentro de los grupos). */
@Composable
fun CirculoIcono(icono: ImageVector, claro: Boolean = false, tam: Dp = 40.dp) {
    Box(
        Modifier.size(tam).clip(CircleShape).background(if (claro) Color(0xFFE9E9EC) else Pal.Icono),
        contentAlignment = Alignment.Center,
    ) { Icon(icono, null, Modifier.size(tam * 0.46f), tint = if (claro) Color(0xFF1C1C1F) else Color.White) }
}

/** Botón atrás redondo y gris de las subpáginas de Mochy. */
@Composable
fun BotonAtras(onBack: () -> Unit, modifier: Modifier = Modifier, tam: Dp = 40.dp) {
    val src = remember { MutableInteractionSource() }
    Box(
        modifier.size(tam).aplastar(src).clip(CircleShape).background(Pal.BotonAtras)
            .clickable(src, indication = null, onClick = onBack).semantics { contentDescription = "Volver" },
        contentAlignment = Alignment.Center,
    ) { Icon(AppIcons.Back, null, Modifier.size(tam * 0.45f), tint = Color.White) }
}

/** Interruptor: encendido = carril blanco con bola negra; apagado = carril gris con bola blanca (igual en toda la app y en la tele). */
@Composable
fun InterruptorMochy(valor: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val p by animateFloatAsState(if (valor) 1f else 0f, Resortes.Asentar, label = "interruptor")
    val carril by animateColorAsState(if (valor) com.mochi.diseno.Pal.Vidrio else com.mochi.diseno.Pal.Alta, tween(200), label = "carril")
    val bola by animateColorAsState(if (valor) Color.Black else Color.White, tween(200), label = "bola")
    Box(
        modifier
            .size(width = 54.dp, height = 32.dp)
            .clip(CircleShape)
            .background(carril)
            .clickable { onChange(!valor) }
            .semantics {
                role = androidx.compose.ui.semantics.Role.Switch
                toggleableState = androidx.compose.ui.state.ToggleableState(valor)
            },
    ) {
        Box(Modifier.padding(4.dp).offset(x = 22.dp * p).size(24.dp).clip(CircleShape).background(bola))
    }
}

/** Título de sección de Mochy: gris claro, en negrita, con «›» si se puede tocar. */
@Composable
fun TituloSeccion(texto: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val src = remember { MutableInteractionSource() }
    Row(
        modifier
            .let { if (onClick != null) it.nacePagina().resaltado(src, 100.dp, 6.dp).clickable(src, null, onClick = onClick) else it }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(texto, color = Pal.Seccion, fontSize = 17.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.05).em, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false))
        if (onClick != null) Icon(AppIcons.Derecha, null, Modifier.padding(start = 4.dp).size(16.dp), tint = Pal.Seccion)
    }
}

/** Nombre de un grupo de ajustes: chico y gris, encima de su bloque. */
@Composable
fun Rotulo(texto: String) = Text(texto, color = Pal.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
    modifier = Modifier.padding(start = 6.dp, top = 22.dp, bottom = 10.dp).semantics { heading() })

/** Dentro de un grupo, cada fila se separa de la anterior con una línea fina. */
private val LocalEnGrupo = androidx.compose.runtime.compositionLocalOf { false }

/** Grupo de ajustes: rótulo gris y un bloque redondeado con varias filas. */
@Composable
fun GrupoAjustes(titulo: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth()) {
        if (titulo != null) Rotulo(titulo)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Pal.Card).padding(vertical = 6.dp)) {
            androidx.compose.runtime.CompositionLocalProvider(LocalEnGrupo provides true) { content() }
        }
    }
}

/** Fila de ajuste: ícono, título (+ detalle) y lo que va a la derecha (interruptor, valor o «›»). */
@Composable
fun FilaAjuste(
    icono: ImageVector?,
    titulo: String,
    sub: String? = null,
    onClick: (() -> Unit)? = null,
    derecha: (@Composable RowScope.() -> Unit)? = null,
) {
    val src = remember { MutableInteractionSource() }
    val enGrupo = LocalEnGrupo.current
    var conLinea by remember { mutableStateOf(false) }
    val minimo = with(LocalDensity.current) { 20.dp.toPx() }
    Row(
        Modifier.fillMaxWidth()
            .onPlaced { conLinea = enGrupo && it.positionInParent().y > minimo }
            .drawBehind { if (conLinea) drawLine(Pal.Border, Offset(20.dp.toPx(), 0f), Offset(size.width - 20.dp.toPx(), 0f), 1.dp.toPx()) }
            .let { if (onClick != null) it.resaltado(src, 22.dp).clickable(src, null, onClick = onClick) else it }
            .heightIn(min = 60.dp)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icono != null) { Icon(icono, null, Modifier.size(22.dp), tint = Color.White); Spacer(Modifier.width(16.dp)) }
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(titulo, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
            if (!sub.isNullOrBlank()) Text(sub, color = Pal.Muted, fontSize = 12.5.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 2.dp))
        }
        derecha?.invoke(this)
    }
}

/** Fila de ajuste con el interruptor de Mochy. */
@Composable
fun FilaInterruptorMochy(icono: ImageVector?, titulo: String, sub: String?, valor: Boolean, onChange: (Boolean) -> Unit) =
    FilaAjuste(icono, titulo, sub, onClick = { onChange(!valor) }) { InterruptorMochy(valor, onChange) }

/** Fila que lleva a otra página o abre opciones: valor a la derecha y «›». */
@Composable
fun FilaIr(icono: ImageVector?, titulo: String, valor: String? = null, sub: String? = null, onClick: () -> Unit) =
    FilaAjuste(icono, titulo, sub, onClick = onClick) {
        if (valor != null) Text(valor, color = Pal.Muted, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(end = 6.dp).widthIn(max = 140.dp), overflow = TextOverflow.Ellipsis)
        Icon(AppIcons.Derecha, null, Modifier.size(16.dp), tint = Pal.Muted)
    }

/** Divisor fino entre bloques (#232326). */
@Composable
fun Divisor(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(Pal.Border))

/** Control segmentado de Mochy: carril negro y la opción elegida en gris claro. */
@Composable
fun Segmentado(opciones: List<String>, elegida: Int, onElegir: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.clip(CircleShape).background(Color.Black).padding(4.dp)) {
        opciones.forEachIndexed { i, o ->
            val sel = i == elegida
            val fondo by animateColorAsState(if (sel) com.mochi.diseno.Pal.Elegido else Color.Transparent, tween(180), label = "seg")
            Box(
                Modifier.weight(1f).heightIn(min = 36.dp).clip(CircleShape).background(fondo).clickable { onElegir(i) }.semantics { selected = sel }.padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) { Text(o, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
        }
    }
}

/** Chips de Mochy dentro de una bandeja oscura en cápsula (Biblioteca, filas de Inicio). */
@Composable
fun BandejaChips(opciones: List<String>, elegida: Int, onElegir: (Int) -> Unit, modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(0.dp)) {
    // Recuerda dónde quedó cada chip para dejar el elegido a la vista (al volver a armarse la bandeja empezaba de cero
    // y el chip elegido quedaba escondido a la derecha).
    val scroll = rememberScrollState()
    val bordes = remember { mutableMapOf<Int, Pair<Int, Int>>() }
    var anchoVisible by remember { mutableStateOf(0) }
    LaunchedEffect(elegida, anchoVisible) {
        val (x, w) = bordes[elegida] ?: return@LaunchedEffect
        if (anchoVisible == 0) return@LaunchedEffect
        val meta = (x + w / 2 - anchoVisible / 2).coerceIn(0, scroll.maxValue)
        if (x < scroll.value || x + w > scroll.value + anchoVisible) {
            if (scroll.value == 0 && meta > 0 && !scroll.isScrollInProgress) scroll.scrollTo(meta) else scroll.animateScrollTo(meta)
        }
    }
    Row(modifier.fillMaxWidth().onSizeChanged { anchoVisible = it.width }.horizontalScroll(scroll).padding(padding)) {
        Row(Modifier.clip(CircleShape).background(Color(0xFF0E0E10)).border(1.dp, Pal.Border, CircleShape).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            opciones.forEachIndexed { i, o ->
                val sel = i == elegida
                val fondo by animateColorAsState(if (sel) Color(0xFF3A3A3F) else Pal.CardStrong, tween(180), label = "chip")
                val src = remember { MutableInteractionSource() }
                Box(
                    Modifier.onPlaced { c -> bordes[i] = c.positionInParent().x.roundToInt() to c.size.width }
                        .heightIn(min = 38.dp).aplastar(src, 0.94f).clip(CircleShape).background(fondo)
                        .clickable(src, null) { onElegir(i) }.padding(horizontal = 16.dp).semantics { selected = sel },
                    contentAlignment = Alignment.Center,
                ) { Text(o, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (sel) Color.White else Color(0xFFD0D0D4), maxLines = 1) }
            }
        }
    }
}

/** Grilla de puntos blancos al 6 % cada 12 dp (fondo de las páginas especiales de Mochy). Se dibuja una vez y se repite. */
fun Modifier.grillaPuntos(): Modifier = drawWithCache {
    val paso = 12.dp.toPx().roundToInt().coerceAtLeast(2)
    val tile = ImageBitmap(paso, paso)
    val paint = Paint().apply { color = Color.White.copy(alpha = 0.06f); isAntiAlias = true }
    androidx.compose.ui.graphics.Canvas(tile).drawCircle(Offset(paso / 2f, paso / 2f), 0.9.dp.toPx(), paint)
    val brush = ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
    onDrawBehind { drawRect(brush) }
}

/** Texto monoespaciado de las etiquetas técnicas de Mochy («PERFIL USR#…»). */
val Mono = FontFamily.Monospace

// ------------------------------------------------------------ Página con título grande que se encoge

/**
 * Subpágina de Mochy: botón atrás redondo, título enorme debajo y el contenido. Al bajar, el título grande se va y
 * aparece chico al lado del botón atrás, sobre un degradado negro (lo de abajo se oscurece al pasar por debajo).
 */
@Composable
fun PaginaMochy(
    titulo: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
    accion: (@Composable () -> Unit)? = null,
    tono: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val d = LocalDensity.current
    val umbral = with(d) { 18.dp.toPx() } // lo que hay entre el botón Atrás y el título: nunca se le sube encima
    val encogido by remember { derivedStateOf { scroll.value > umbral } }
    val quieta = LocalMotion.current.reduce
    var lineas by remember { androidx.compose.runtime.mutableIntStateOf(1) }
    val p by animateFloatAsState(if (encogido) 1f else 0f, if (quieta) androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring(dampingRatio = 0.95f, stiffness = 520f), label = "encoger")
    val grande = androidx.compose.material3.MaterialTheme.typography.headlineLarge
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        // El tono de la página arriba, que baja a negro y se va al bajar.
        if (tono != null) Box(Modifier.fillMaxWidth().height(300.dp).graphicsLayer { alpha = (1f - p).coerceIn(0f, 1f) }
            .background(Brush.verticalGradient(listOf(tono.copy(alpha = 0.6f), Color.Transparent))))
        // En horizontal el contenido queda centrado con un ancho cómodo de lectura.
        Column(Modifier.fillMaxHeight().widthIn(max = 760.dp).fillMaxWidth().verticalScroll(scroll).statusBarsPadding().padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(16.dp + AltoCabecera))
            // Guarda el lugar del título; el que se ve es el de arriba, que viaja.
            Text(titulo, style = grande, maxLines = 2, modifier = Modifier.padding(top = 18.dp, bottom = 14.dp).graphicsLayer { alpha = 0f }.clearAndSetSemantics { })
            content()
            Spacer(Modifier.height(190.dp))
        }
        Box(Modifier.fillMaxWidth().height(with(d) { WindowInsets.statusBars.getTop(d).toDp() } + 16.dp + AltoCabecera + if (lineas > 1) 42.dp else 22.dp).graphicsLayer { alpha = p.coerceIn(0f, 1f) }
            .background(Brush.verticalGradient(0f to Color.Black, 0.72f to Color.Black.copy(alpha = 0.92f), 1f to Color.Transparent)))
        Box(Modifier.widthIn(max = 760.dp).fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
            // Un solo título: al bajar viaja hasta quedar chico al lado del botón Atrás.
            Text(titulo, style = grande, maxLines = 2, overflow = TextOverflow.Ellipsis, onTextLayout = { lineas = it.lineCount }, modifier = Modifier.graphicsLayer {
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                val s = 1f - 0.36f * p; scaleX = s; scaleY = s
                val arriba = (AltoCabecera + 18.dp).toPx() - scroll.value.coerceAtMost(umbral.toInt())
                val chico = ((AltoCabecera.toPx() - size.height * 0.64f) / 2f).coerceAtLeast(-4.dp.toPx())
                translationY = arriba + (chico - arriba) * p
                // Primero se corre al lado y después sube: así rodea al botón.
                val x = 1f - (1f - p) * (1f - p) * (1f - p)
                translationX = if (onBack != null) (AltoCabecera + 14.dp).toPx() * x else 0f
            })
            Row(Modifier.fillMaxWidth().height(AltoCabecera), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) BotonAtras(onBack)
                Spacer(Modifier.weight(1f))
                accion?.invoke()
            }
        }
    }
}

private val AltoCabecera = 44.dp

/** Botón píldora gris de Mochy («Ver →», «Acerca de»). */
@Composable
fun BotonPildora(texto: String, onClick: () -> Unit, modifier: Modifier = Modifier, icono: ImageVector? = null, claro: Boolean = false) {
    val src = remember { MutableInteractionSource() }
    Row(
        modifier.heightIn(min = 44.dp).aplastar(src, 0.94f).clip(CircleShape)
            .background(if (claro) Color.White else Color(0xFF4A4A4E).copy(alpha = 0.85f))
            .clickable(src, null, onClick = onClick).padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (claro) Color.Black else Color.White, maxLines = 1)
        if (icono != null) { Spacer(Modifier.width(8.dp)); Icon(icono, null, Modifier.size(18.dp), tint = if (claro) Color.Black else Color.White) }
    }
}

/**
 * Deslizador de Mochy: carril grueso (gris) con lo elegido en blanco, el valor a la derecha del título y las puntas
 * («cuadrado» / «más redondeado») chiquitas debajo.
 */
@Composable
fun DeslizadorMochy(
    valor: Float,
    rango: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    pasos: Int = 0,
    onFin: () -> Unit = {},
) {
    val frac = ((valor - rango.start) / (rango.endInclusive - rango.start)).coerceIn(0f, 1f)
    val cambiar by rememberUpdatedState(onChange)
    val fin by rememberUpdatedState(onFin)
    fun valorEn(x: Float, ancho: Float): Float {
        var f = (x / ancho).coerceIn(0f, 1f)
        if (pasos > 0) f = (f * pasos).roundToInt() / pasos.toFloat()
        return rango.start + f * (rango.endInclusive - rango.start)
    }
    Box(
        modifier.fillMaxWidth().heightIn(min = 32.dp)
            .pointerInput(rango, pasos) {
                // Solo toques y arrastres de costado: un arrastre vertical es de la página (no cambia el valor).
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var horizontal = false
                    var cancelado = false
                    var total = Offset.Zero
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        if (!horizontal && !cancelado) {
                            total += ch.positionChange()
                            if (total.getDistance() > viewConfiguration.touchSlop) {
                                if (abs(total.x) > abs(total.y)) horizontal = true else cancelado = true
                            }
                        }
                        if (cancelado) break
                        if (horizontal) { ch.consume(); cambiar(valorEn(ch.position.x, size.width.toFloat())) }
                    }
                    if (horizontal) fin()
                    else if (!cancelado) { cambiar(valorEn(down.position.x, size.width.toFloat())); fin() }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)))
        Box(Modifier.fillMaxWidth(frac).height(6.dp).clip(CircleShape).background(Color.White))
    }
}

/** Ancho del riel de pestañas en horizontal (con su margen). */
val AnchoRiel = 64.dp
val EspacioRiel = AnchoRiel + 24.dp

/**
 * La barra de pestañas en horizontal: un riel vertical de vidrio a la izquierda (el alto es lo que falta al girar el
 * teléfono). Misma píldora que se estira entre pestañas y se arrastra con el dedo, ahora de arriba a abajo.
 */
@Composable
fun RielNav(
    pestanas: List<PestanaNav>,
    elegida: Int,
    onElegir: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onRepetir: (Int) -> Unit = {},
) {
    val n = pestanas.size
    val pildora = remember { EstadoPildora(elegida) }
    val elegidaAhora by rememberUpdatedState(elegida)
    val elegir by rememberUpdatedState(onElegir)
    val scope = rememberCoroutineScope()
    LaunchedEffect(elegida) { pildora.irA(elegida.toFloat()) }
    val forma = RoundedCornerShape(50)
    Box(modifier.width(AnchoRiel).inclinar3D(maxTilt = 4f, escala = 0.985f).vidrio(forma)) {
        Column(
            Modifier
                .width(AnchoRiel)
                .padding(vertical = 6.dp)
                .drawBehind {
                    val slot = size.height / n
                    val alz = pildora.alzada.value
                    val crece = alz * 3.dp.toPx()
                    val margen = 8.dp.toPx()
                    val arriba = pildora.desde.value * slot + 2.dp.toPx() - crece
                    val abajo = (pildora.hasta.value + 1f) * slot - 2.dp.toPx() + crece
                    val ancho = size.width - margen * 2 + crece * 2
                    drawRoundRect(
                        Color.White.copy(alpha = 0.10f * (1f + 0.7f * alz)),
                        topLeft = Offset(margen - crece, arriba), size = Size(ancho, abajo - arriba), cornerRadius = CornerRadius(ancho / 2f),
                    )
                }
                .pointerInput(n) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val slot = size.height.toFloat() / n
                        fun enDedo(y: Float) = (y / slot - 0.5f).coerceIn(0f, n - 1f)
                        scope.launch { pildora.alzada.animateTo(1f, Resortes.Levantar) }
                        var arrastrando = false
                        var recorrido = 0f
                        var y = down.position.y
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            recorrido += ch.positionChange().y
                            y = ch.position.y
                            if (!arrastrando && abs(recorrido) > viewConfiguration.touchSlop) arrastrando = true
                            if (arrastrando) { ch.consume(); scope.launch { pildora.irA(enDedo(y)) } }
                        }
                        scope.launch { pildora.alzada.animateTo(0f, Resortes.Asentar) }
                        if (arrastrando) {
                            val i = enDedo(y).roundToInt()
                            scope.launch { pildora.irA(i.toFloat()) }
                            if (i != elegidaAhora) elegir(i)
                        }
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            pestanas.forEachIndexed { i, p ->
                val sel = i == elegida
                val src = remember { MutableInteractionSource() }
                val luz by animateFloatAsState(if (sel) 1f else 0f, tween(200), label = "luzriel")
                Box(
                    Modifier.fillMaxWidth().height(58.dp).aplastar(src, 0.85f)
                        .clickable(src, indication = null) { if (sel) onRepetir(i) else onElegir(i) }
                        .semantics { contentDescription = p.nombre; selected = sel },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(p.apagado, null, Modifier.size(23.dp).graphicsLayer { alpha = (1f - luz) * 0.7f }, tint = Color.White)
                    Icon(p.encendido, null, Modifier.size(23.dp).graphicsLayer { alpha = luz }, tint = Color.White)
                }
            }
        }
    }
}
