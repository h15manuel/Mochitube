package com.mochi.tube.ui.tele

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.key
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.mochi.diseno.Accion
import com.mochi.diseno.AppIcons
import com.mochi.diseno.BotonTexto
import com.mochi.diseno.FocoSurface
import com.mochi.diseno.Forma
import com.mochi.diseno.Hoja
import com.mochi.diseno.HojaConfirmar
import com.mochi.diseno.HojaMenu
import com.mochi.diseno.Letra
import com.mochi.diseno.LocalMotion
import com.mochi.diseno.Pal
import com.mochi.diseno.PrimaryButton
import com.mochi.diseno.ProgressLine
import com.mochi.diseno.ToggleRow
import com.mochi.diseno.quedaEnLaFila
import com.mochi.diseno.toast
import com.mochi.diseno.tonoLimpio
import com.mochi.tube.musica.Cancion
import com.mochi.tube.musica.CelularMochy
import com.mochi.tube.musica.EnlaceMochy
import com.mochi.tube.musica.Letras
import com.mochi.tube.musica.Musica
import com.mochi.tube.musica.SobreLaCancion
import com.mochi.tube.musica.Verso
import com.mochi.tube.player.Reproductor
import com.mochi.tube.ui.VistaVideo
import com.mochi.tube.ui.colorDe
import kotlinx.coroutines.delay
import com.mochi.tube.ui.AppIcons as Iconos

/**
 * La música que mandó Mochy Music: la carátula, la letra que avanza y la cola, sobre los colores del disco. Se maneja desde el celular
 * o con el control: OK pausa, ← → adelanta, ↓ la cola, ↑ quién canta, y Atrás vuelve a la app con la música sonando.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun MusicaTele() {
    val m = Musica; val r = Reproductor
    val c = m.actual ?: return
    val quieta = LocalMotion.current.reduce
    val raiz = remember { FocusRequester() }
    val pausa = remember { FocusRequester() }
    val primera = remember { FocusRequester() }
    val lista = remember { FocusRequester() }
    var controles by remember { mutableStateOf(true) }
    var cola by remember { mutableStateOf(false) }
    var info by remember(c.id) { mutableStateOf(false) }                     // pediste ver quién canta
    var quien by remember(c.id) { mutableStateOf<SobreLaCancion?>(null) }
    var buscada by remember(c.id) { mutableStateOf(false) }                 // ya se sabe si tiene letra
    var tecla by remember { mutableIntStateOf(0) }
    var conFoco by remember { mutableStateOf(false) }
    var enLista by remember { mutableStateOf(false) }
    var okAbajo by remember { mutableStateOf(false) }
    var pos by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    var imagen by remember { mutableStateOf<Bitmap?>(null) }
    var letra by remember(c.id) { mutableStateOf<List<Verso>>(emptyList()) }
    val mudo = com.mochi.tube.musica.VideoMudo
    val video = m.muestraVideo || mudo.listo != null

    LaunchedEffect(c.id) { pos = 0; dur = 0; while (true) { r.player?.takeIf { !r.cargando }?.let { pos = it.currentPosition; dur = it.duration.coerceAtLeast(0) }; delay(200) } }
    LaunchedEffect(c) { imagen = m.caratula(c) }
    LaunchedEffect(c) { delay(300); letra = Letras.de(c).orEmpty(); buscada = true }
    LaunchedEffect(c) { delay(1_200); quien = SobreLaCancion.de(c) }
    val reloj = relojDeLaCancion(c.id)
    // Con la música andando, los botones se van y queda lo que se mira.
    LaunchedEffect(controles, tecla, r.reproduciendo, cola) { if (controles && !cola && r.reproduciendo) { delay(6_000); controles = false } }
    val dueno = if (cola) "cola" else if (controles) "botones" else "nada"
    LaunchedEffect(dueno, conFoco) { if (conFoco) return@LaunchedEffect; repeat(8) { delay(60); runCatching { (if (dueno == "cola") primera else if (dueno == "botones") pausa else raiz).requestFocus() }; if (conFoco) return@LaunchedEffect } }
    LaunchedEffect(dueno) { repeat(if (dueno == "cola") 10 else 2) { delay(50); if (dueno == "cola" && enLista) return@LaunchedEffect; runCatching { (if (dueno == "cola") primera else if (dueno == "botones") pausa else raiz).requestFocus() } } }

    fun mover(ms: Long) { val p = r.player ?: return; if (p.duration > 0) { p.seekTo((p.currentPosition + ms).coerceIn(0, p.duration)); pos = p.currentPosition } }
    val s = quien?.takeIf { !it.vacio }
    val lado = when { cola -> "cola"; info && s != null -> "info"; video -> ""; letra.isNotEmpty() -> "letra"; buscada && s != null -> "info"; else -> "" }
    BackHandler { when { cola -> cola = false; info -> info = false; controles && r.reproduciendo -> controles = false; else -> EstadoTele.oyendo = false } }

    val tono = remember(imagen) { imagen?.let { Color(tonoLimpio(colorDe(it).toArgb())) } ?: Pal.CardStrong }
    val color by animateColorAsState(tono, if (quieta) snap() else tween(900), label = "disco")
    Box(
        Modifier.fillMaxSize().background(Pal.Bg)
            // El color del disco baja de a poco hasta el negro: una sola sombra, sin cortes.
            .drawBehind { drawRect(Brush.linearGradient(0f to color.copy(alpha = 0.85f), 0.55f to color.copy(alpha = 0.32f), 1f to color.copy(alpha = 0.08f))) }
            .onFocusChanged { conFoco = it.hasFocus }.focusProperties { onExit = { cancelFocusChange() } }.focusGroup()
            .onPreviewKeyEvent { e ->
                val baja = e.type == KeyEventType.KeyDown
                if (baja) tecla++
                when (e.key) {
                    Key.MediaPlayPause -> { if (baja) r.alternar(); return@onPreviewKeyEvent true }
                    Key.MediaPlay -> { if (baja) r.sonar(true); return@onPreviewKeyEvent true }
                    Key.MediaPause, Key.MediaStop -> { if (baja) r.sonar(false); return@onPreviewKeyEvent true }
                    Key.MediaNext -> { if (baja) m.siguiente(); return@onPreviewKeyEvent true }
                    Key.MediaPrevious -> { if (baja) m.anterior(); return@onPreviewKeyEvent true }
                    else -> {}
                }
                if (dueno == "cola") return@onPreviewKeyEvent false
                if (e.key == Key.DirectionDown) { if (baja) { if (info) info = false else cola = true }; return@onPreviewKeyEvent true }
                if (e.key == Key.DirectionUp) { if (baja) { info = s != null && lado != "info" }; return@onPreviewKeyEvent true }
                if (dueno == "botones") return@onPreviewKeyEvent false
                when (e.key) {
                    // Se actúa al soltar: así ese mismo OK no aprieta el botón que acaba de aparecer.
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { if (baja) okAbajo = true else if (okAbajo) { okAbajo = false; r.alternar(); controles = true }; true }
                    Key.DirectionLeft -> { if (baja) mover(-10_000); true }
                    Key.DirectionRight -> { if (baja) mover(10_000); true }
                    else -> false
                }
            },
    ) {
        // El video oficial va mudo sobre la canción. Hasta que tiene imagen se ve la carátula.
        mudo.porMostrar?.let { p -> VistaVideo(Modifier.fillMaxSize().graphicsLayer { alpha = if (mudo.listo != null) 1f else 0f }, transparente = true, de = p) }
        if (m.muestraVideo) VistaVideo(Modifier.fillMaxSize())
        if (video) {
            if (letra.isNotEmpty() && !cola && !info) VersoSobreElVideo(letra, reloj, quieta)
            if (controles || cola || info) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Pal.Bg.copy(alpha = 0.35f), 0.45f to Color.Transparent, 1f to Pal.Bg.copy(alpha = 0.8f))))
        }
        Box(Modifier.fillMaxSize().focusRequester(raiz).focusable(enabled = dueno == "nada").semantics { contentDescription = "${c.titulo}, de ${c.artista}" })
        m.celular?.let { n ->
            Row(Modifier.align(Alignment.TopEnd).padding(top = 22.dp, end = Margen).clip(Forma.Completa).background(Pal.SobreImagen).padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(AppIcons.Antena, contentDescription = null, modifier = Modifier.size(15.dp)); Text(n, fontSize = Letra.Detalle, maxLines = 1)
            }
        }
        val alLado = lado.isNotEmpty()
        Row(Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 30.dp), horizontalArrangement = if (alLado) Arrangement.spacedBy(60.dp) else Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(if (video && !alLado) 520.dp else if (alLado) 384.dp else 352.dp).then(if (video) Modifier.fillMaxHeight() else Modifier), verticalArrangement = if (video) Arrangement.Bottom else Arrangement.Center, horizontalAlignment = if (alLado || video) Alignment.Start else Alignment.CenterHorizontally) {
                if (!video) Caratula(imagen, c, r.reproduciendo || r.cargando, quieta)
                val al = if (alLado || video) TextAlign.Start else TextAlign.Center
                if (!video || controles || cola) {
                    Text(c.titulo.ifBlank { r.actual?.title.orEmpty() }.ifBlank { "Buscando la canción…" }, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = al, modifier = Modifier.padding(top = 18.dp))
                    Text(c.artista, color = Pal.MutedImagen, fontSize = Letra.Titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = al, modifier = Modifier.padding(top = 2.dp))
                    Avance({ pos }, if (dur > 0) dur else c.segundos.coerceAtLeast(0) * 1000L)
                    r.error?.let { Text(it, color = Pal.Sakura, fontSize = Letra.Detalle, modifier = Modifier.padding(top = 8.dp)) }
                }
                val alfa by animateFloatAsState(if (controles || cola) 1f else 0f, if (quieta) snap() else tween(260), label = "botones")
                // El botón elegido crece con su nombre: la fila puede salirse un poco de la columna en vez de aplastar al último.
                Box(Modifier.wrapContentWidth(if (alLado || video) Alignment.Start else Alignment.CenterHorizontally, unbounded = true).padding(top = 14.dp).heightIn(min = 72.dp).graphicsLayer { alpha = alfa }) {
                    if (controles || cola) Row(if (cola) Modifier else Modifier.quedaEnLaFila(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BotonRedondo(Iconos.AnteriorLleno, "Anterior", { m.anterior() })
                        BotonRedondo(if (r.reproduciendo) Iconos.Pause else AppIcons.Play, if (r.reproduciendo) "Pausa" else "Seguir", { r.alternar() }, Modifier.focusRequester(pausa), principal = true)
                        if (m.haySiguiente) BotonRedondo(Iconos.SiguienteLleno, "Siguiente", { m.siguiente() })
                        val gusta = m.meGusta(c)
                        if (m.puedeGustar) BotonRedondo(if (gusta) Iconos.CorazonLleno else Iconos.Corazon, if (gusta) "Te gusta" else "Me gusta", { m.meGustaEsta() }, activo = gusta)
                        if (s != null) BotonRedondo(Iconos.Info, "Quién canta", { info = lado != "info"; cola = false }, activo = lado == "info")
                        BotonRedondo(Iconos.Azar, "Al azar", { m.cambiarAzar() }, activo = m.azar)
                        BotonRedondo(Iconos.Repetir, when (m.repetir) { 1 -> "Esta"; 2 -> "Todas"; else -> "Repetir" }, { m.cambiarRepetir() }, Modifier.focusProperties { if (cola) right = lista }, activo = m.repetir != 0)
                    }
                    // Lo que hacen las flechas, solo mientras se ven los botones.
                    if (controles && !cola) Text(if (s != null) "↑ Quién canta     ↓ Lo que viene" else "↓ Lo que viene", color = Pal.MutedImagen, fontSize = Letra.Detalle, maxLines = 1, modifier = Modifier.padding(start = 6.dp, top = 52.dp))
                }
            }
            if (alLado) Crossfade(lado, Modifier.weight(1f).fillMaxHeight(), if (quieta) snap() else tween(300), label = "lado") { q ->
                when (q) {
                    "cola" -> Box(Modifier.focusRequester(lista).onFocusChanged { enLista = it.hasFocus }.focusGroup()) { ColaDeMusica(primera) { cola = false } }
                    "info" -> s?.let { QuienCanta(it) }
                    "letra" -> LaLetra(letra, reloj, quieta)
                }
            }
        }
        if (r.cargando) CircularProgressIndicator(Modifier.align(Alignment.BottomEnd).padding(Margen).size(26.dp), color = Pal.Text, strokeWidth = 2.5.dp)
    }
}

/** Aparte, para que lo que cambia cinco veces por segundo sea solo esto y no la pantalla entera. */
@Composable
private fun Avance(ms: () -> Long, dur: Long) = Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(tiempo(ms()), fontSize = Letra.Detalle, color = Pal.MutedImagen)
    ProgressLine(if (dur > 0) ms().toFloat() / dur else 0f, Modifier.weight(1f), color = Pal.Text, height = 5.dp)
    Text(tiempo(dur), fontSize = Letra.Detalle, color = Pal.MutedImagen)
}

/** La carátula se achica un poco en pausa y vuelve al sonar. */
@Composable
private fun Caratula(b: Bitmap?, c: Cancion, suena: Boolean, quieta: Boolean) {
    val escala by animateFloatAsState(if (suena) 1f else 0.93f, if (quieta) snap() else tween(420), label = "caratula")
    Box(Modifier.size(262.dp).graphicsLayer { scaleX = escala; scaleY = escala }.clip(Forma.Tarjeta).background(Pal.CardStrong), contentAlignment = Alignment.Center) {
        Icon(Iconos.Nota, contentDescription = null, tint = Pal.Muted, modifier = Modifier.size(64.dp))
        Crossfade(b, Modifier.fillMaxSize(), if (quieta) snap() else tween(450), label = c.id) { x -> if (x != null) Image(x.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

/** La hora exacta de la canción en cada cuadro. El reproductor la dice a saltos; entre medio se cuenta con el reloj. Se lee solo al dibujar. */
@Composable
private fun relojDeLaCancion(id: String): () -> Long {
    val ms = remember { mutableLongStateOf(0L) }
    LaunchedEffect(id) {
        ms.longValue = 0
        while (true) {
            withFrameNanos { }
            val p = Reproductor.player
            if (p != null && !Reproductor.cargando) { val x = p.currentPosition; if (x != ms.longValue) ms.longValue = x }
            if (p?.isPlaying != true) delay(150)
        }
    }
    return { ms.longValue }
}

/**
 * La letra como en Mochy: el verso que se canta se pinta palabra por palabra, y al pasar al siguiente las líneas suben una detrás de otra, no
 * todas juntas. Solo se mueve y se aclara (sin desenfoque), que es lo que una tele de 2 GB dibuja sin esfuerzo.
 */
@Composable
private fun LaLetra(v: List<Verso>, reloj: () -> Long, quieta: Boolean) = BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
    val va by remember(v) { derivedStateOf { Letras.lugar(v, reloj() + 120).coerceAtLeast(0) } }
    var activo by remember(v) { mutableIntStateOf(va) }
    val altos = remember(v) { IntArray(v.size) }
    fun alto(i: Int) = altos[i].takeIf { it > 0 } ?: altos.firstOrNull { it > 0 } ?: 0 // la que no se ha medido, como las otras
    val restos = remember(v) { Array(v.size) { Animatable(0f) } }
    val aire = with(LocalDensity.current) { 22.dp.roundToPx() }
    val arriba = with(LocalDensity.current) { (maxHeight * 0.28f).roundToPx() }
    val borde = with(LocalDensity.current) { 30.dp.toPx() }
    LaunchedEffect(va) {
        if (va == activo) return@LaunchedEffect
        val cerca = maxOf(0, va - 3)..minOf(v.lastIndex, va + 8)
        if (quieta || abs(va - activo) > 3) { cerca.forEach { restos[it].snapTo(0f) }; activo = va; return@LaunchedEffect }
        // Cada línea parte desde donde estaba y llega a su lugar con un pequeño atraso respecto de la de arriba.
        val paso = if (va > activo) (activo until va).sumOf { alto(it) + aire } else -(va until activo).sumOf { alto(it) + aire }
        cerca.forEach { restos[it].snapTo(restos[it].value + paso) }
        activo = va
        cerca.forEach { i -> launch { delay((i - va + 1).coerceIn(0, 8) * 42L); restos[i].animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 120f)) } }
    }
    val visibles = maxOf(0, activo - 2)..minOf(v.lastIndex, activo + 7)
    Layout(content = { visibles.forEach { i -> key(i) { Linea(v[i], i - activo, reloj, quieta) } } }) { m, c ->
        val p = m.map { it.measure(c.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity)) }
        p.forEachIndexed { n, x -> altos[visibles.first + n] = x.height }
        layout(c.maxWidth, c.maxHeight) {
            var y = arriba - (visibles.first until activo).sumOf { alto(it) + aire }
            p.forEachIndexed { n, x -> val i = visibles.first + n; val lugar = y
                x.placeWithLayer(0, y) {
                    val corre = restos[i].value; translationY = corre
                    // Cerca de los bordes se desvanece entera: nunca se ve media línea cortada.
                    val desde = lugar + corre; alpha = minOf((desde + x.height * 0.35f) / borde, (c.maxHeight - desde - x.height * 0.65f) / borde).coerceIn(0f, 1f)
                }; y += x.height + aire }
        }
    }
}

/** [lejos]: 0 es el que se canta; negativo, los que ya pasaron. */
@Composable
private fun Linea(x: Verso, lejos: Int, reloj: () -> Long, quieta: Boolean) {
    val alfa by animateFloatAsState(when { lejos == 0 -> 1f; lejos < 0 -> 0.16f; lejos == 1 -> 0.44f; lejos == 2 -> 0.28f; lejos == 3 -> 0.17f; else -> 0.09f }, if (quieta) snap() else tween(420), label = "alfa")
    val escala by animateFloatAsState(if (lejos == 0) 1f else 0.94f, if (quieta) snap() else spring(0.8f, 200f), label = "escala")
    Box(Modifier.fillMaxWidth().graphicsLayer { alpha = alfa; scaleX = escala; scaleY = escala; transformOrigin = TransformOrigin(0f, 0.5f) }) {
        if (x.texto.isEmpty()) Puntos(x, lejos == 0, reloj) else Palabras(x, lejos == 0, reloj, quieta)
    }
}

/** Las palabras se pintan de izquierda a derecha mientras se cantan, y cada una se levanta un poquito al pasar. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Palabras(x: Verso, cantando: Boolean, reloj: () -> Long, quieta: Boolean) = FlowRow {
    x.palabras.forEach { w ->
        fun va() = ((reloj() - w.ms).toFloat() / (w.fin - w.ms).coerceAtLeast(60)).coerceIn(0f, 1f)
        Box(Modifier.padding(end = if (w.junta) 0.dp else 9.dp).then(if (!cantando || quieta) Modifier else Modifier.graphicsLayer { val p = va(); translationY = -3.5.dp.toPx() * kotlin.math.sin(p * Math.PI.toFloat()) })) {
            Text(w.texto, fontSize = Letra.Pantalla, lineHeight = 1.2.em, fontWeight = FontWeight.Bold, color = if (cantando) Pal.Text.copy(alpha = 0.42f) else Pal.Text)
            if (cantando) Text(w.texto, fontSize = Letra.Pantalla, lineHeight = 1.2.em, fontWeight = FontWeight.Bold,
                modifier = Modifier.clearAndSetSemantics { }.drawWithContent { val p = va(); if (p > 0f) clipRect(right = size.width * p) { this@drawWithContent.drawContent() } })
        }
    }
}

/** Una parte sin voz: tres puntos que se van llenando hasta que vuelve a cantar. */
@Composable
private fun Puntos(x: Verso, ahora: Boolean, reloj: () -> Long) = Canvas(Modifier.size(width = 66.dp, height = 34.dp)) {
    val p = if (ahora) ((reloj() - x.ms).toFloat() / (x.fin - x.ms).coerceAtLeast(500)).coerceIn(0f, 1f) else 0f
    val late = if (ahora) 1f + 0.1f * kotlin.math.sin(reloj() / 320f) else 1f
    repeat(3) { i -> drawCircle(Pal.Text.copy(alpha = 0.3f + 0.7f * (p * 3 - i).coerceIn(0f, 1f)), radius = 6.dp.toPx() * late, center = Offset(8.dp.toPx() + i * 23.dp.toPx(), size.height / 2)) }
}

/** Con video, solo el verso de ahora, arriba a la izquierda, sobre una sombra suave. */
@Composable
private fun VersoSobreElVideo(v: List<Verso>, reloj: () -> Long, quieta: Boolean) {
    val va by remember(v) { derivedStateOf { Letras.lugar(v, reloj() + 120) } }
    Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to Pal.Bg.copy(alpha = 0.5f), 0.6f to Pal.Bg.copy(alpha = 0.25f), 1f to Color.Transparent)).padding(start = 56.dp, end = 320.dp, top = 34.dp, bottom = 56.dp).heightIn(min = 90.dp)) {
        Crossfade(v.getOrNull(va), animationSpec = if (quieta) snap() else tween(260), label = "verso") { x -> if (x != null) { if (x.texto.isEmpty()) Puntos(x, true, reloj) else Palabras(x, true, reloj, quieta) } }
    }
}

/** Quién canta y de dónde viene la canción. Se abre con ↑, y sale sola cuando no hay letra que mostrar. */
@Composable
private fun QuienCanta(s: SobreLaCancion) = Column(Modifier.fillMaxSize().padding(top = 28.dp), verticalArrangement = Arrangement.Center) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        if (s.foto != null) com.mochi.tube.ui.RedImagen(s.foto, Modifier.size(92.dp).clip(Forma.Completa), anchoMax = 240)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(s.artista, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            s.oyentes?.let { Text(it, color = Pal.MutedImagen, fontSize = Letra.Texto) }
        }
    }
    s.historia?.let { Text(it, color = Pal.MutedImagen, fontSize = Letra.Texto, lineHeight = 1.45.em, maxLines = if (s.datos.size > 3) 6 else 9, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).padding(top = 18.dp)) }
    if (s.datos.isNotEmpty()) Column(Modifier.padding(top = 18.dp).fillMaxWidth().clip(Forma.Tarjeta).background(Pal.SobreImagen).padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        s.datos.take(6).forEach { (k, x) -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Text(k, color = Pal.Muted, fontSize = Letra.Detalle, maxLines = 1, modifier = Modifier.width(110.dp * LocalDensity.current.fontScale)); Text(x, fontWeight = FontWeight.SemiBold, fontSize = Letra.Detalle, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
    }
}

@Composable
private fun ColaDeMusica(primera: FocusRequester, onCerrar: () -> Unit) {
    val l = Musica.proximas
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Lo que viene", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 12.dp, top = 6.dp))
        if (l.isEmpty()) FocoSurface(onCerrar, Modifier.fillMaxWidth().focusRequester(primera), shape = Forma.Portada, color = Pal.SobreImagen) { Text("No hay más canciones. Manda otras desde tu celular", Modifier.padding(18.dp), fontSize = Letra.Texto) }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(l, key = { _, (i, _) -> i }) { n, (i, c) ->
                FocoSurface({ Musica.ir(i); onCerrar() }, Modifier.fillMaxWidth().then(if (n == 0) Modifier.focusRequester(primera) else Modifier), shape = Forma.Portada, color = Pal.SobreImagen) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        com.mochi.tube.ui.RedImagen(c.miniatura, Modifier.size(44.dp).clip(Forma.Chica), anchoMax = 120)
                        Column(Modifier.weight(1f)) {
                            Text(c.titulo, fontWeight = FontWeight.SemiBold, fontSize = Letra.Texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(c.artista, color = Pal.MutedImagen, fontSize = Letra.Detalle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (c.segundos > 0) Text(tiempo(c.segundos * 1000L), color = Pal.MutedImagen, fontSize = Letra.Detalle)
                    }
                }
            }
        }
    }
}

/** En la barra de arriba, mientras suena música y estás en otra parte de la app: la carátula te lleva de vuelta. */
@Composable
fun VolverALaMusica(modifier: Modifier = Modifier) {
    val c = Musica.actual ?: return
    FocoSurface({ EstadoTele.oyendo = true }, modifier.size(48.dp).semantics { contentDescription = "Volver a la música: ${c.titulo}" }, shape = Forma.Completa, color = Pal.Alta) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(Iconos.Nota, contentDescription = null, modifier = Modifier.size(20.dp))
            com.mochi.tube.ui.RedImagen(c.miniatura, Modifier.size(40.dp).clip(Forma.Completa), anchoMax = 120, vacio = Color.Transparent)
        }
    }
}

// ------------------------------------------------------------ Conectar Mochy Music

@Composable
internal fun MochyEnLaTele() {
    val e = EnlaceMochy; val ctx = LocalContext.current
    var vinculando by remember { mutableStateOf(false) }
    var tocado by remember { mutableStateOf<CelularMochy?>(null) }
    var quitar by remember { mutableStateOf<CelularMochy?>(null) }
    Column(Modifier.fillMaxWidth().clip(Forma.Tarjeta).background(Pal.Card).padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Música desde Mochy Music", style = MaterialTheme.typography.titleLarge)
        Text(if (e.desactualizada) "Tu Mochy Music habla distinto que esta versión. Actualiza Mochi Tube y Mochy Music para seguir mandando música." else "Tu tele aparece como dispositivo en el Mochy Music de tu celular: le mandas canciones y la manejas desde ahí. No necesitas Mochy Music en la tele.",
            color = if (e.desactualizada) Pal.Sakura else Pal.Muted, fontSize = Letra.Detalle)
        PrimaryButton(if (e.celulares.isEmpty()) "Conectar Mochy Music" else "Conectar otro celular", AppIcons.Plus, onClick = { vinculando = true })
        e.celulares.forEach { c ->
            FocoSurface({ tocado = c }, Modifier.fillMaxWidth(), shape = Forma.Portada, color = Pal.CardStrong) {
                Row(Modifier.heightIn(min = 52.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Icon(Iconos.User, contentDescription = null, modifier = Modifier.size(20.dp))
                    Text(c.nombre, fontWeight = FontWeight.SemiBold, fontSize = Letra.Texto, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val falta = c.id in e.porReconectar
                    Text(if (falta) "Conéctalo de nuevo" else "Conectado", color = if (falta) Pal.Sakura else Pal.Muted, fontSize = Letra.Detalle)
                }
            }
        }
        if (e.celulares.isNotEmpty()) {
            ToggleRow("Dejar que la maneje", "Mandar canciones, pausar y cambiar el volumen", e.permitido, onChange = e::cambiarPermitido)
            if (e.permitido) ToggleRow("Escuchar con la app cerrada", "Mandas una canción y suena, aunque Mochi Tube no esté abierta", e.cerrada, onChange = e::cambiarCerrada)
            if (e.permitido && e.cerrada && !Musica.puedeAbrirse()) FocoSurface({
                runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))) }.onFailure { toast(ctx, "Esta tele no deja cambiarlo desde aquí. La música suena igual") }
            }, Modifier.fillMaxWidth(), shape = Forma.Portada, color = Pal.CardStrong) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("Que la pantalla se abra sola", fontWeight = FontWeight.SemiBold, fontSize = Letra.Texto)
                    Text("Android pide un permiso: activa «Mostrar sobre otras apps». Sin él, la música suena sin abrir la pantalla", color = Pal.Muted, fontSize = Letra.Detalle)
                }
            }
        }
    }
    if (vinculando) HojaVinculo { vinculando = false }
    tocado?.let { c -> HojaMenu(c.nombre, listOf(Accion("Quitar este celular", AppIcons.Borrar, peligro = true) { tocado = null; quitar = c })) { tocado = null } }
    quitar?.let { c -> HojaConfirmar("¿Quitar «${c.nombre}»?", "Para volver a mandar música hay que conectarlo de nuevo.", "Quitar", { quitar = null }) { e.desvincular(c.id); quitar = null } }
}

@Composable
private fun HojaVinculo(onCerrar: () -> Unit) {
    val e = EnlaceMochy
    DisposableEffect(Unit) { e.abrirVinculo(); onDispose { e.cerrarVinculo() } }
    val listo = e.recien
    // Se cerró sola (muchos códigos malos o saliste de la app): la hoja también.
    var hubo by remember { mutableStateOf(false) }
    LaunchedEffect(e.codigo, listo) { if (e.codigo != null) hubo = true else if (hubo && listo == null) { delay(400); if (e.recien == null) onCerrar() } }
    Hoja(onDismissRequest = onCerrar, title = { Text(if (listo != null) "¡Listo!" else "Conectar Mochy Music") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (listo != null) Text("$listo ya puede mandar música a esta tele. En Mochy Music, toca «Controlar».", color = Pal.Muted, fontSize = Letra.Texto)
                else {
                    Text("En tu celular abre Mochy Music › Ajustes › Dispositivos › Añadir más dispositivos, elige «${com.mochi.tube.enlace.Dispositivos.nombre}» y escribe:", color = Pal.Muted, fontSize = Letra.Texto)
                    Text(e.codigo?.chunked(3)?.joinToString(" ") ?: "· · ·", fontSize = Letra.Pantalla, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).semantics { contentDescription = e.codigo.orEmpty().toList().joinToString(" ") })
                    com.mochi.tube.enlace.Cercanos.miDireccion()?.let { Text("Si no aparece, escribe esta dirección en el celular: $it", color = Pal.Muted, fontSize = Letra.Detalle) }
                }
            }
        },
        confirmButton = { BotonTexto(onClick = onCerrar) { Text(if (listo != null) "Listo" else "Cerrar") } })
}
