package com.mochi.tube.ui.tele

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mochi.diseno.EmptyNote
import com.mochi.diseno.FocoSurface
import com.mochi.diseno.Forma
import com.mochi.diseno.focusRing
import com.mochi.diseno.brilloFoco
import com.mochi.diseno.creceFoco
import com.mochi.diseno.fondoFoco
import com.mochi.diseno.GhostButton
import com.mochi.diseno.Letra
import com.mochi.diseno.Pal
import com.mochi.diseno.ProgressLine
import com.mochi.diseno.SectionTitle
import com.mochi.diseno.anilloPortada
import com.mochi.diseno.clickFoco
import com.mochi.diseno.enFila
import com.mochi.diseno.entraDondeEstaba
import com.mochi.diseno.quedaEnLaFila
import com.mochi.diseno.rememberMemoriaFila
import com.mochi.tube.data.Enlaces
import com.mochi.tube.data.Red
import com.mochi.tube.data.Video
import com.mochi.tube.ui.Pagina
import com.mochi.tube.ui.RedImagen
import kotlinx.coroutines.launch

/** Margen de las pantallas de la tele (algunas recortan los bordes) y alto que ocupa la barra de arriba. */
val Margen = 21.dp
val BajoLaBarra = 92.dp

/** La grande manda, la normal acompaña y el círculo es para los canales. La chica, solo encima del video: ahí lo que importa es el video. */
enum class Tamano(val ancho: Dp) { GRANDE(316.dp), NORMAL(232.dp), CHICA(160.dp) }

internal fun clave(v: Video) = v.id ?: v.playlistId ?: v.channelId ?: v.title

/** Una sola línea bajo el título: quién y un dato. Sin @usuario ni nombres repetidos. */
internal fun linea(v: Video): String {
    val min = minutosQueQuedan(v)
    val partes = Enlaces.lineaInfo(v.author, v.info).split(" · ").filter { it.isNotBlank() && !it.startsWith("@") }
    return if (min != null) "Quedan $min min" else partes.take(2).joinToString(" · ") { if (it.equals("Sin vistas", true)) "Recién subido" else it }
}

/** Solo con datos de verdad: lo visto y lo que dura. */
internal fun minutosQueQuedan(v: Video): Int? =
    if (v.watched !in 1..94 || v.durationMs < 60_000 || v.live) null else ((v.durationMs * (100 - v.watched) / 100 + 59_999) / 60_000).toInt()

/** La miniatura grande de YouTube (1280×720) si existe; si no, la de siempre. */
@Composable
fun Miniatura(v: Video, modifier: Modifier = Modifier, grande: Boolean = false, onColor: ((android.graphics.Bitmap) -> Unit)? = null) {
    Box(modifier.background(Pal.CardStrong)) {
        RedImagen(v.thumb, Modifier.fillMaxSize(), anchoMax = if (grande) 640 else 480, onColor = onColor, vacio = Pal.CardStrong)
        val id = v.id
        if (grande && id != null) RedImagen("https://i.ytimg.com/vi/$id/maxresdefault.jpg", Modifier.fillMaxSize(), anchoMax = 1280, vacio = androidx.compose.ui.graphics.Color.Transparent)
    }
}

/** Lista vertical de una pantalla: lo enfocado nunca queda tapado por la barra ni pegado al borde de abajo. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ListaTele(estado: LazyListState = rememberLazyListState(), arriba: Dp = BajoLaBarra, espacio: Dp = 24.dp, content: LazyListScope.() -> Unit) {
    val d = LocalDensity.current
    // Inicio parte pegado arriba (la portada pasa por debajo de la barra), pero lo enfocado respeta la barra igual.
    val sube = with(d) { (maxOf(arriba, BajoLaBarra) + 48.dp).toPx() }; val baja = with(d) { 72.dp.toPx() }
    val espec = remember(sube, baja) { object : BringIntoViewSpec {
        override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = when {
            offset < sube -> offset - sube
            offset + size > containerSize - baja -> minOf(offset + size - (containerSize - baja), offset - sube)
            else -> 0f
        }
    } }
    LaunchedEffect(estado) { androidx.compose.runtime.snapshotFlow { estado.firstVisibleItemIndex > 0 || estado.firstVisibleItemScrollOffset > 40 }.collect { EstadoTele.bajada = it } }
    val antes = remember { intArrayOf(EstadoTele.alaBarra) }
    LaunchedEffect(EstadoTele.alaBarra) { if (EstadoTele.alaBarra != antes[0]) { antes[0] = EstadoTele.alaBarra; estado.animateScrollToItem(0) } }
    CompositionLocalProvider(LocalBringIntoViewSpec provides espec) {
        LazyColumn(Modifier.fillMaxSize(), estado, contentPadding = PaddingValues(top = arriba, bottom = 56.dp), verticalArrangement = Arrangement.spacedBy(espacio), content = content)
    }
}

/** De lado: la tarjeta enfocada queda con el margen de la pantalla. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilaTelePura(primera: String, estado: LazyListState = rememberLazyListState(), espacio: Dp = 18.dp, content: LazyListScope.(com.mochi.diseno.MemoriaFila) -> Unit) {
    val m = with(LocalDensity.current) { Margen.toPx() }
    val espec = remember(m) { object : BringIntoViewSpec {
        override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = when {
            offset < m -> offset - m
            offset + size > containerSize - m -> offset + size - (containerSize - m)
            else -> 0f
        }
    } }
    val memoria = rememberMemoriaFila()
    CompositionLocalProvider(LocalBringIntoViewSpec provides espec) {
        LazyRow(Modifier.fillMaxWidth().entraDondeEstaba(memoria, primera).quedaEnLaFila(), estado,
            contentPadding = PaddingValues(horizontal = Margen, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(espacio)) { content(memoria) }
    }
}

/** Todo lo que comparte una tarjeta: abre con OK, menú con OK mantenido y recuerda su lugar para cuando vuelvas. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.tarjeta(v: Video, source: MutableInteractionSource, onClick: () -> Unit): Modifier {
    val foco = remember { FocusRequester() }
    val propia = clave(v)
    fun recordar() { if (!EstadoTele.encima) { EstadoTele.volver = foco; EstadoTele.ultimaClave = propia } }
    val recuperar = EstadoTele.recuperar == propia
    LaunchedEffect(recuperar) { if (recuperar) { kotlinx.coroutines.delay(60); runCatching { foco.requestFocus() }; EstadoTele.recuperar = null } }
    return this.focusRequester(foco)
        .semantics(mergeDescendants = true) { contentDescription = listOf(v.title, linea(v), v.badge.orEmpty()).filter { it.isNotBlank() }.joinToString(". ") }
        .combinedClickable(interactionSource = source, indication = null, onLongClick = { recordar(); EstadoTele.menu = v }, onClick = { recordar(); onClick() })
}

@Composable
private fun Marca(v: Video, modifier: Modifier) {
    val t = if (v.live) "En vivo" else v.badge
    if (!t.isNullOrBlank()) Text(t, fontSize = Letra.Detalle, maxLines = 1, modifier = modifier.padding(10.dp).clip(Forma.Completa).background(Pal.Velo).padding(horizontal = 10.dp, vertical = 3.dp))
}

/** Miniatura con su título y una línea. Las listas de videos llevan dos portadas asomadas detrás. */
@Composable
fun TarjetaVideo(v: Video, modifier: Modifier = Modifier, tamano: Tamano = Tamano.NORMAL, onClick: () -> Unit = { EstadoTele.abrir(v) }) {
    val source = remember { MutableInteractionSource() }
    val lista = v.kind == Video.Kind.PLAYLIST
    Column(modifier.width(tamano.ancho).creceFoco(source, 1f, tarjeta = true).tarjeta(v, source, onClick), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().padding(top = if (lista) 12.dp else 0.dp)) {
            if (lista) {
                Box(Modifier.align(Alignment.TopCenter).offset(y = (-12).dp).fillMaxWidth(0.80f).aspectRatio(16f / 9f).clip(Forma.Portada).background(Pal.CardStrong))
                Box(Modifier.align(Alignment.TopCenter).offset(y = (-6).dp).fillMaxWidth(0.90f).aspectRatio(16f / 9f).clip(Forma.Portada).background(Pal.Alta))
            }
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).anilloPortada(source, Forma.Portada).clip(Forma.Portada)) {
                Miniatura(v, Modifier.fillMaxSize(), grande = tamano == Tamano.GRANDE)
                // Con la barra de avance sobra la duración: ya dice cuánto queda.
                if (minutosQueQuedan(v) == null) Marca(v, Modifier.align(Alignment.BottomEnd))
                if (v.watched in 1..100) ProgressLine(v.watched / 100f, Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 9.dp).clip(Forma.Completa).background(Pal.Velo), height = 6.dp)
            }
        }
        Text(v.title, style = if (tamano == Tamano.GRANDE) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val l = linea(v)
        if (l.isNotBlank()) Text(l, color = Pal.Muted, fontSize = Letra.Detalle, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Un canal: su foto en un círculo y el nombre. */
@Composable
fun CirculoCanal(v: Video, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    Column(modifier.width(96.dp).creceFoco(source, 1f).tarjeta(v, source) { EstadoTele.abrir(v) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RedImagen(v.thumb, Modifier.size(84.dp).anilloPortada(source, Forma.Completa).clip(Forma.Completa), anchoMax = 240, vacio = Pal.CardStrong)
        Text(v.title, fontSize = Letra.Detalle, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/** Un video destacado: la imagen a un lado y el título grande al otro (primer resultado, lo primero de una lista). */
@Composable
fun VideoDestacado(v: Video, rotulo: String, modifier: Modifier = Modifier, onClick: () -> Unit = { EstadoTele.abrir(v) }) {
    val source = remember { MutableInteractionSource() }
    val enfocado by source.collectIsFocusedAsState()
    Row(modifier.fillMaxWidth().padding(horizontal = Margen).creceFoco(source, 0.2f).brilloFoco(source, Forma.Tarjeta).clip(Forma.Tarjeta).fondoFoco(if (enfocado) Pal.Alta else Pal.Card).tarjeta(v, source, onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Box(Modifier.width(340.dp).aspectRatio(16f / 9f).clip(Forma.Portada)) { Miniatura(v, Modifier.fillMaxSize(), grande = true); Marca(v, Modifier.align(Alignment.BottomEnd)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(rotulo, color = Pal.Sakura, fontSize = Letra.Detalle)
            Text(v.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(linea(v), color = Pal.Muted, fontSize = Letra.Detalle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Un video de una lista: miniatura a la izquierda y texto al lado, como los capítulos de Mochi Play. */
@Composable
fun VideoEnLista(v: Video, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val enfocado by source.collectIsFocusedAsState()
    Row(modifier.creceFoco(source, 0.2f).brilloFoco(source, Forma.Tarjeta).clip(Forma.Tarjeta).fondoFoco(if (enfocado) Pal.Alta else androidx.compose.ui.graphics.Color.Transparent).tarjeta(v, source, onClick).padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(172.dp).aspectRatio(16f / 9f).clip(Forma.Portada)) {
            Miniatura(v, Modifier.fillMaxSize()); Marca(v, Modifier.align(Alignment.BottomEnd))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(v.title, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(linea(v), color = Pal.Muted, fontSize = Letra.Detalle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Una fila de videos ya conocidos. */
@Composable
fun FilaDe(titulo: String, videos: List<Video>, tamano: Tamano = Tamano.NORMAL, estado: LazyListState = rememberLazyListState(), onAbrir: (Video) -> Unit = { EstadoTele.abrir(it) }, alFinal: (suspend () -> Unit)? = null) {
    if (videos.isEmpty()) return
    // Se pide desde la fila y no desde la tarjeta: al avanzar rápido la tarjeta sale de pantalla y cortaba el pedido.
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(titulo, Modifier.padding(horizontal = Margen))
        FilaTelePura(clave(videos.first()), estado) { memoria ->
            itemsIndexed(videos, key = { _, v -> clave(v) }) { i, v ->
                if (alFinal != null && i >= videos.size - 4) LaunchedEffect(videos.size) { scope.launch { alFinal() } }
                TarjetaVideo(v, Modifier.enFila(memoria, clave(v)), tamano) { onAbrir(v) }
            }
        }
    }
}

/** Un Short: miniatura vertical con el título encima de la parte oscura. */
@Composable
private fun TarjetaShortTele(v: Video, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val enfocado by source.collectIsFocusedAsState()
    LaunchedEffect(enfocado, v.id) {
        if (!enfocado) return@LaunchedEffect
        kotlinx.coroutines.delay(500) // si vas de pasada, no se pide nada
        v.id?.let { com.mochi.tube.player.Reproductor.adelantar(it) }
    }
    Box(modifier.width(148.dp).aspectRatio(9f / 16f).creceFoco(source, 1f, tarjeta = true).tarjeta(v, source, onClick).anilloPortada(source, Forma.Portada).clip(Forma.Portada)) {
        RedImagen(v.thumb, Modifier.fillMaxSize(), anchoMax = 480, vacio = Pal.CardStrong)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Pal.Bg)))
        Text(v.title, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomStart).padding(12.dp))
    }
}

/** Shorts recomendados: sigue cargando hacia la derecha, y al abrir uno detrás van los demás de la fila. */
@Composable
fun FilaShorts(videos: List<Video>, estado: LazyListState = rememberLazyListState(), alFinal: suspend () -> Unit) {
    if (videos.isEmpty()) return
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle("Shorts", Modifier.padding(horizontal = Margen))
        FilaTelePura(clave(videos.first()), estado) { memoria ->
            itemsIndexed(videos, key = { _, v -> clave(v) }) { i, v ->
                if (i >= videos.size - 4) LaunchedEffect(videos.size) { scope.launch { alFinal() } }
                TarjetaShortTele(v, Modifier.enFila(memoria, clave(v))) { EstadoTele.abrirShort(v, videos.drop(i + 1) + videos.take(i)) }
            }
        }
    }
}

/** Una fila que se pide sola y sigue cargando hacia la derecha. */
@Composable
fun FilaVideos(fila: FilaTele, tamano: Tamano = Tamano.NORMAL) {
    val p = fila.pagina
    val scope = rememberCoroutineScope()
    LaunchedEffect(p, Red.vuelta) { p.primera(forzar = p.error) }
    // Si estabas parado en las siluetas, al llegar los videos el foco pasa a ellos (si no, se perdía).
    val estaba = remember(p) { booleanArrayOf(false) }
    when {
        p.items.isNotEmpty() -> {
            val foco = remember { FocusRequester() }
            val recibe = remember { estaba[0] }
            if (recibe) LaunchedEffect(Unit) { estaba[0] = false; androidx.compose.runtime.withFrameNanos { }; runCatching { foco.requestFocus() } }
            Box(if (recibe) Modifier.focusRequester(foco).focusGroup() else Modifier) { FilaDe(fila.titulo, p.items, tamano, p.estado, alFinal = { p.mas() }) }
        }
        p.error -> EmptyNote("No pude cargar «${fila.titulo}»", "Revisa el internet y prueba de nuevo.", Modifier.padding(horizontal = Margen)) {
            GhostButton("Reintentar", null, onClick = { scope.launch { p.primera(true) } })
        }
        !p.listo -> Column(Modifier.onFocusChanged { if (it.hasFocus) estaba[0] = true else if (!p.listo && p.items.isEmpty()) estaba[0] = false }, verticalArrangement = Arrangement.spacedBy(4.dp)) { SectionTitle(fila.titulo, Modifier.padding(horizontal = Margen)); FilaCargando(fila.titulo, tamano) }
    }
}

/** Siluetas con la forma de lo que viene. También es una parada del control: si no, el foco se saltaba la fila. */
@Composable
fun FilaCargando(titulo: String, tamano: Tamano = Tamano.NORMAL) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Margen, vertical = 10.dp).semantics { contentDescription = "Cargando $titulo" }.clickFoco(Forma.Portada) {}, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        repeat(5) {
            Column(Modifier.width(tamano.ancho), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(Forma.Portada).background(Pal.Card))
                Box(Modifier.fillMaxWidth(0.7f).size(12.dp).clip(Forma.Completa).background(Pal.Card))
            }
        }
    }
}

/** Botón redondo del reproductor: solo el ícono; el nombre aparece cuando está enfocado. */
@Composable
fun BotonRedondo(icono: ImageVector, nombre: String, onClick: () -> Unit, modifier: Modifier = Modifier, principal: Boolean = false, activo: Boolean = false) {
    val source = remember { MutableInteractionSource() }
    val enfocado by source.collectIsFocusedAsState()
    androidx.compose.material3.Surface(
        onClick = onClick, shape = Forma.Completa, interactionSource = source, modifier = modifier.focusRing(source, Forma.Completa).semantics { contentDescription = nombre },
        color = com.mochi.diseno.colorFoco(if (principal) (if (enfocado) Pal.Sakura else Pal.Text) else if (enfocado) Pal.Text else if (activo) Pal.Alta else Pal.SobreImagen),
        contentColor = com.mochi.diseno.colorFoco(if (principal || enfocado) Pal.Bg else Pal.Text),
    ) {
        Row(Modifier.padding(horizontal = 11.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icono, contentDescription = null, modifier = Modifier.size(20.dp))
            if (enfocado) Text(nombre, fontSize = Letra.Detalle, maxLines = 1)
        }
    }
}

/** Botón Atrás redondo de las páginas, como en Mochi Play. */
@Composable
fun BotonAtras(onClick: () -> Unit) = FocoSurface(onClick, Modifier.size(48.dp).semantics { contentDescription = "Volver" }, shape = Forma.Completa, color = Pal.Alta, invierte = true) {
    Box(contentAlignment = Alignment.Center) { Icon(com.mochi.diseno.AppIcons.Back, contentDescription = null, modifier = Modifier.size(20.dp)) }
}

/**
 * Un campo para escribir con el control. Es un botón hasta que aprietas OK: recién ahí aparece el teclado. Un campo de texto de
 * verdad abría el teclado al pasar y no soltaba las flechas.
 */
@Composable
fun CampoTele(texto: String, ayuda: String, onTexto: (String) -> Unit, modifier: Modifier = Modifier, icono: ImageVector? = null, accion: androidx.compose.ui.text.input.ImeAction = androidx.compose.ui.text.input.ImeAction.Done, onListo: () -> Unit = {}) {
    var escribiendo by remember { androidx.compose.runtime.mutableStateOf(false) }
    val boton = remember { FocusRequester() }
    val campo = remember { FocusRequester() }
    val teclado = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    fun salir() { teclado?.hide(); escribiendo = false }
    var volvio by remember { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(escribiendo) {
        if (escribiendo) { volvio = true; kotlinx.coroutines.delay(60); runCatching { campo.requestFocus() }; teclado?.show() }
        else if (volvio) { volvio = false; kotlinx.coroutines.delay(60); runCatching { boton.requestFocus() } }
    }
    val dentro: @Composable (@Composable () -> Unit) -> Unit = { c ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (icono != null) Icon(icono, contentDescription = null, tint = Pal.Muted, modifier = Modifier.size(20.dp))
            Box(Modifier.weight(1f)) { if (texto.isEmpty()) Text(ayuda, color = Pal.Muted, fontSize = Letra.Texto, maxLines = 1); c() }
        }
    }
    if (!escribiendo) FocoSurface({ escribiendo = true }, modifier.fillMaxWidth().focusRequester(boton), shape = Forma.Completa, color = Pal.CardStrong) { dentro { Text(texto, fontSize = Letra.Texto, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
    else {
        androidx.activity.compose.BackHandler { salir() }
        var valor by remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.text.input.TextFieldValue()) }
        androidx.compose.foundation.text.BasicTextField(
            valor.takeIf { it.text == texto } ?: com.mochi.tube.ui.alFinal(texto), { valor = it; onTexto(it.text) }, modifier.fillMaxWidth().clip(Forma.Completa).background(Pal.Alta).focusRequester(campo), singleLine = true,
            textStyle = com.mochi.diseno.letra(color = Pal.Text, fontSize = Letra.Texto), cursorBrush = androidx.compose.ui.graphics.SolidColor(Pal.Text),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = accion),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions { salir(); onListo() }, decorationBox = { dentro(it) },
        )
    }
}
