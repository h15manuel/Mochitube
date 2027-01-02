package com.mochi.tube.ui.tele

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mochi.diseno.Accion
import com.mochi.diseno.AppIcons
import com.mochi.diseno.Forma
import com.mochi.diseno.GhostButton
import com.mochi.diseno.HojaMenu
import com.mochi.diseno.Letra
import com.mochi.diseno.LocalMotion
import com.mochi.diseno.Pal
import com.mochi.diseno.PrimaryButton
import com.mochi.diseno.ProgressLine
import com.mochi.diseno.focusRing
import com.mochi.diseno.quedaEnLaFila
import com.mochi.diseno.toast
import com.mochi.tube.data.Ajustes
import com.mochi.tube.data.Yt
import com.mochi.tube.data.intentar
import com.mochi.tube.player.Reproductor
import com.mochi.tube.player.Sesion
import com.mochi.tube.ui.CuadroPrevio
import com.mochi.tube.ui.EstadoShorts
import com.mochi.tube.ui.VistaVideo
import com.mochi.tube.ui.opcionesDeVideo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.mochi.tube.ui.AppIcons as Iconos

/**
 * El video en la tele. Con los controles escondidos: OK pausa y los muestra, ← → adelanta, ↑ capítulos, ↓ opciones y lo que
 * sigue. Con los controles a la vista el foco se mueve normal. Atrás cierra de a un paso.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ReproductorTele() {
    val r = Reproductor
    val actual = r.actual ?: return
    val p = r.player
    val raiz = remember { FocusRequester() }
    val botonPausa = remember { FocusRequester() }
    val botonOpciones = remember { FocusRequester() }
    val botonSaltar = remember { FocusRequester() }
    val botonSigue = remember { FocusRequester() }
    var controles by remember { mutableStateOf(false) }
    var focoEnOpciones by remember { mutableStateOf(false) }
    var enFilas by remember { mutableStateOf(false) }                   // bajaste a las recomendaciones
    var hoja by remember { mutableStateOf("") }                         // «opciones», «calidad»…, «capitulos» o nada
    var tecla by remember { mutableIntStateOf(0) }                      // sube con cada tecla: reinicia el reloj de esconder
    var barraHasta by remember { mutableLongStateOf(0L) }               // la barra sola, al adelantar sin controles
    var destino by remember(actual.videoId) { mutableStateOf<Long?>(null) }   // a dónde se está adelantando
    var pos by remember(actual.videoId) { mutableLongStateOf(0L) }
    var dur by remember(actual.videoId) { mutableLongStateOf(0L) }
    var conFoco by remember { mutableStateOf(false) }
    var okAbajo by remember { mutableStateOf(false) }
    var descartada by remember(actual.videoId) { mutableStateOf<Any?>(null) } // la parte opcional que no quisiste saltar
    val parte = r.opcionalAhora?.takeIf { it != descartada }
    val falta = Sesion.falta
    val vivo = p?.isCurrentMediaItemLive == true

    fun adelantar(seg: Int) {
        val pl = r.player ?: return
        if (pl.duration <= 0) return
        destino = ((destino ?: pl.currentPosition) + seg * 1000L).coerceIn(0, pl.duration)
        barraHasta = System.currentTimeMillis() + 2500
    }
    fun salir() { EstadoTele.cerrarVideo() }
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    /** ↓ el Short que sigue, ↑ el anterior. Si todavía no llega el que sigue, se pide y se pasa cuando aparece. */
    fun otroShort(paso: Int) {
        if (EstadoTele.pasarShort(paso) || paso < 0) return
        val desde = actual.videoId
        alcance.launch {
            kotlinx.coroutines.withTimeoutOrNull(8_000) { EstadoShorts.mas(); while (EstadoTele.shortA(1) == null) delay(200) }
            if (r.actual?.videoId == desde && !EstadoTele.pasarShort(1)) toast(ctx, "Todavía no llegan más Shorts. Prueba de nuevo")
        }
    }
    // Se prepara el que sigue y se piden más antes de llegar al final.
    LaunchedEffect(actual.videoId, r.esShort, EstadoShorts.items.size) {
        if (!r.esShort) return@LaunchedEffect
        val i = EstadoShorts.items.indexOfFirst { it.id == actual.videoId }
        if (i < 0) return@LaunchedEffect
        r.precargarShorts(i, listOf(i + 1, i + 2).mapNotNull { n -> EstadoShorts.items.getOrNull(n)?.id?.let { n to it } })
        if (i >= EstadoShorts.items.size - 6) alcance.launch { EstadoShorts.mas() }
    }
    // Título y canal del Short unos segundos, en cada uno; cómo pasar, solo en los dos primeros.
    var datosShort by remember { mutableStateOf(false) }
    var shortsPasados by remember { mutableIntStateOf(0) }
    LaunchedEffect(actual.videoId, r.esShort) { if (r.esShort) { shortsPasados++; datosShort = true; delay(4500) }; datosShort = false }

    // Por video: si no, al pasar a otro sin salir, la barra se quedaba en 0:00.
    LaunchedEffect(actual.videoId) { while (true) { r.player?.let { pos = it.currentPosition; dur = it.duration.coerceAtLeast(0) }; if (barraHasta != 0L && barraHasta < System.currentTimeMillis()) barraHasta = 0L; delay(300) } }
    // Se salta de una vez, cuando dejas de apretar: buscar en cada paso trababa el video.
    LaunchedEffect(destino) { val d = destino ?: return@LaunchedEffect; delay(450); r.player?.seekTo(d); pos = d; destino = null }
    // Recorriendo recomendaciones no se esconde nada: se lee con calma.
    LaunchedEffect(controles, tecla, r.reproduciendo, hoja, enFilas) { if (controles && hoja.isEmpty() && r.reproduciendo && !enFilas) { delay(5000); controles = false } }
    val ficha = Sesion.ficha
    val filas = remember(actual.videoId, ficha?.suggestions, r.esShort) { if (r.esShort || ficha == null) emptyList() else EstadoTele.filasDelVideo(actual.videoId, ficha.suggestions, ficha.channelId) }
    // Elegiste uno de abajo: se ve el video, no la lista del anterior.
    val videoDeLasFilas = remember { arrayOf(actual.videoId) }
    LaunchedEffect(actual.videoId, filas.isEmpty(), controles) {
        val otro = videoDeLasFilas[0] != actual.videoId; videoDeLasFilas[0] = actual.videoId
        if (enFilas && (otro || filas.isEmpty() || !controles)) { enFilas = false; controles = false }
    }
    // Quién tiene el foco: la cuenta del siguiente, el botón «Saltar», los controles o el video.
    val dueno = when { r.error != null -> "error"; falta != null -> "sigue"; controles -> "controles"; parte != null -> "saltar"; else -> "video" }
    // Si lo enfocado desaparece (cambió el video y se fue la fila de sugeridos), se vuelve a pedir.
    LaunchedEffect(dueno, hoja.isEmpty(), conFoco) {
        if (hoja.isNotEmpty()) return@LaunchedEffect
        repeat(8) {
            delay(60)
            // En las recomendaciones el foco es de ellas (una fila que termina de cargar lo suelta un instante).
            if (enFilas && dueno == "controles") { if (conFoco) return@LaunchedEffect; return@repeat }
            runCatching { when (dueno) { "sigue", "error" -> botonSigue; "controles" -> if (focoEnOpciones) botonOpciones else botonPausa; "saltar" -> botonSaltar; else -> raiz }.requestFocus() }
            if (conFoco) return@LaunchedEffect
        }
    }

    BackHandler {
        when {
            falta != null -> Sesion.cancelarCuenta()
            enFilas -> runCatching { botonPausa.requestFocus() }
            controles -> controles = false
            parte != null -> descartada = parte
            else -> salir()
        }
    }

    Box(
        Modifier.fillMaxSize().background(Pal.Bg)
            // El foco no se escapa a las pantallas de abajo.
            .onFocusChanged { conFoco = it.hasFocus }.focusProperties { onExit = { cancelFocusChange() } }.focusGroup()
            .onPreviewKeyEvent { e ->
                val baja = e.type == KeyEventType.KeyDown
                if (baja) tecla++
                // Teclas de reproducción del control: valen siempre.
                when (e.key) {
                    Key.MediaPlayPause -> { if (baja) r.alternar(); return@onPreviewKeyEvent true }
                    Key.MediaPlay -> { if (baja) r.sonar(true); return@onPreviewKeyEvent true }
                    Key.MediaPause, Key.MediaStop -> { if (baja) r.sonar(false); return@onPreviewKeyEvent true }
                    Key.MediaFastForward -> { if (baja) adelantar(Ajustes.salto); return@onPreviewKeyEvent true }
                    Key.MediaRewind -> { if (baja) adelantar(-Ajustes.salto); return@onPreviewKeyEvent true }
                    Key.MediaNext -> { if (baja) { if (r.esShort) otroShort(1) else Sesion.pasarAlSiguiente(actual.videoId) }; return@onPreviewKeyEvent true }
                    else -> {}
                }
                if (r.esShort && e.key == Key.MediaPrevious) { if (baja) otroShort(-1); return@onPreviewKeyEvent true }
                if (dueno == "controles" || dueno == "sigue") return@onPreviewKeyEvent false
                // También con error: un Short que no abre se pasa y listo. Mantener la flecha no los pasa todos de largo.
                if (r.esShort && (e.key == Key.DirectionDown || e.key == Key.DirectionUp)) {
                    if (baja && e.nativeKeyEvent.repeatCount == 0) otroShort(if (e.key == Key.DirectionDown) 1 else -1)
                    return@onPreviewKeyEvent true
                }
                if (dueno == "error") return@onPreviewKeyEvent false
                when (e.key) {
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> when {
                        dueno == "saltar" -> false
                        // Se actúa al soltar: así ese mismo OK no aprieta el botón que acaba de aparecer.
                        baja -> { okAbajo = true; true }
                        okAbajo -> { okAbajo = false; r.alternar(); focoEnOpciones = false; controles = true; true }
                        else -> true
                    }
                    Key.DirectionLeft -> { if (baja) adelantar(-Ajustes.salto); true }
                    Key.DirectionRight -> { if (baja) adelantar(Ajustes.salto); true }
                    Key.DirectionUp -> { if (baja) { if (r.capitulos.isNotEmpty()) hoja = "capitulos" else { focoEnOpciones = false; controles = true } }; true }
                    Key.DirectionDown -> { if (baja) { focoEnOpciones = true; controles = true }; true }
                    else -> false
                }
            },
    ) {
        VistaVideo(Modifier.fillMaxSize())
        // El video mismo es una parada del control: recibe las flechas cuando no hay nada encima.
        Box(Modifier.fillMaxSize().focusRequester(raiz).focusable(enabled = dueno == "video").semantics { contentDescription = "Video: ${actual.title}" })
        if (r.cargando) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Pal.Text)

        // Recorriendo las filas de abajo, el aviso no se les encima.
        r.error?.takeIf { !enFilas }?.let { msg ->
            Column(Modifier.align(Alignment.Center).widthIn(max = 480.dp).clip(Forma.Tarjeta).background(Pal.HojaFondo).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(msg, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PrimaryButton("Reintentar", null, onClick = { r.reintentar() }, modifier = Modifier.focusRequester(botonSigue))
                    GhostButton("Salir", null, onClick = ::salir)
                }
            }
        }

        if (datosShort && !controles && barraHasta == 0L && destino == null && r.error == null) Column(
            Modifier.align(Alignment.BottomStart).padding(Margen).width(250.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(Sesion.ficha?.title ?: actual.title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(Sesion.ficha?.author ?: actual.author, color = Pal.MutedImagen, fontSize = Letra.Detalle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (shortsPasados <= 2) Text("↓ siguiente · ↑ anterior", color = Pal.Sakura, fontSize = Letra.Detalle)
        }

        if (controles || barraHasta != 0L || destino != null) Controles(
            titulo = Sesion.ficha?.title ?: actual.title, autor = Sesion.ficha?.author ?: actual.author, soloBarra = !controles,
            filas = filas, enFilas = enFilas, onEnFilas = { enFilas = it }, pos = destino ?: pos, dur = dur, vivo = vivo, adelantando = destino != null,
            botonPausa = botonPausa, botonOpciones = botonOpciones, onAdelantar = ::adelantar, onOpciones = { hoja = "opciones" }, onComentarios = { hoja = "comentarios" },
            onCanal = { id, n -> salir(); EstadoTele.entrar(PaginaTele.Canal(id, n)) },
        )

        if (parte != null && !controles && falta == null) GhostButton("Saltar ${nombreDeParte(parte.category)}", AppIcons.Avanza,
            onClick = { r.saltarOpcional() }, modifier = Modifier.align(Alignment.BottomEnd).padding(Margen).focusRequester(botonSaltar))

        val sigue = Sesion.siguiente
        if (falta != null && sigue != null) Column(
            Modifier.align(Alignment.BottomEnd).padding(Margen).width(380.dp).clip(Forma.Tarjeta).background(Pal.HojaFondo).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("A continuación en $falta s", color = Pal.Sakura, fontSize = Letra.Detalle)
            Text(sigue.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(Modifier.quedaEnLaFila(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PrimaryButton("Ver ahora", AppIcons.Play, onClick = { Sesion.pasarAlSiguiente(actual.videoId) }, modifier = Modifier.focusRequester(botonSigue))
                GhostButton("Cancelar", null, onClick = { Sesion.cancelarCuenta() })
            }
        }
    }
    if (hoja.isNotEmpty()) Hojas(hoja, { hoja = it })
}

/** Lo que suena, como video para guardar. */
private fun videoDe(id: String, titulo: String, autor: String, dur: Long) = com.mochi.tube.data.VideoLocal(id, titulo, autor, dur.coerceAtLeast(0)).aVideo()

private fun nombreDeParte(c: String) = when (c) {
    "intro" -> "intro"; "outro" -> "cierre"; "preview" -> "avance"; "filler" -> "relleno"; "sponsor" -> "patrocinio"
    "selfpromo" -> "autopromoción"; "interaction" -> "recordatorio"; "music_offtopic" -> "parte sin música"; else -> "parte"
}

internal fun tiempo(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.Controles(
    titulo: String, autor: String, soloBarra: Boolean, filas: List<FilaTele>, enFilas: Boolean, onEnFilas: (Boolean) -> Unit, pos: Long, dur: Long, vivo: Boolean, adelantando: Boolean,
    botonPausa: FocusRequester, botonOpciones: FocusRequester, onAdelantar: (Int) -> Unit, onOpciones: () -> Unit, onComentarios: () -> Unit, onCanal: (String, String) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val r = Reproductor
    val id = r.actual?.videoId ?: return
    val ficha = Sesion.ficha
    if (!soloBarra && !enFilas) Column(Modifier.align(Alignment.TopStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Pal.Velo, Color.Transparent))).padding(start = Margen, end = Margen, top = 20.dp, bottom = 24.dp)) {
        Text(titulo, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val subido by androidx.compose.runtime.produceState<String?>(null, id) { value = null; value = com.mochi.tube.data.Subido.paraMostrar(id) { Sesion.ficha?.date } }
        Text(listOfNotNull(autor.ifBlank { null }, subido?.ifEmpty { null }, ficha?.likes?.takeIf { l -> l.any { it.isDigit() } }?.let { "$it me gusta" }, r.calidadActual).joinToString(" · "), color = Pal.MutedImagen, fontSize = Letra.Detalle)
    }
    Column(
        Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Sombra).padding(top = 64.dp, bottom = if (filas.isEmpty() || soloBarra) 16.dp else 0.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (adelantando && !vivo && r.storyboard != null) CuadroPrevio(pos, Modifier.padding(horizontal = Margen).width(200.dp).aspectRatio(16f / 9f).clip(Forma.Chica))
        val foco = remember { MutableInteractionSource() }
        val enfocada by foco.collectIsFocusedAsState()
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Margen).focusRing(foco, Forma.Completa).background(com.mochi.diseno.colorFoco(if (enfocada) Color.White.copy(alpha = 0.15f) else Color.Transparent), Forma.Completa).onPreviewKeyEvent { e ->
                // Con el foco en la barra, ← → adelanta.
                val lado = if (e.key == Key.DirectionLeft) -1 else if (e.key == Key.DirectionRight) 1 else 0
                if (lado == 0) false else { if (e.type == KeyEventType.KeyDown) onAdelantar(lado * Ajustes.salto); true }
            }.focusable(enabled = !soloBarra && !vivo, interactionSource = foco)
                .semantics { contentDescription = "Va en ${tiempo(pos)} de ${tiempo(dur)}. Izquierda y derecha para moverte" }.padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(if (vivo) "EN VIVO" else tiempo(pos), fontSize = Letra.Detalle)
            ProgressLine(if (vivo) 1f else if (dur > 0) pos.toFloat() / dur else 0f, Modifier.weight(1f), height = if (enfocada) 7.dp else 5.dp)
            if (!vivo) Text(tiempo(dur), fontSize = Letra.Detalle)
        }
        if (soloBarra) return@Column
        Row(Modifier.fillMaxWidth().padding(horizontal = Margen).quedaEnLaFila(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotonRedondo(if (r.reproduciendo) Iconos.Pause else AppIcons.Play, if (r.reproduciendo) "Pausa" else "Seguir", { r.alternar() }, Modifier.focusRequester(botonPausa), principal = true)
            if (Sesion.siguiente != null) BotonRedondo(Iconos.SiguienteLleno, "Siguiente", { Sesion.pasarAlSiguiente(id) })
            BotonRedondo(AppIcons.Settings, "Opciones", onOpciones, Modifier.focusRequester(botonOpciones))
            if (Yt.conCuenta() && ficha != null) {
                val megusta = ficha.likeStatus == 1
                BotonRedondo(if (megusta) Iconos.CorazonLleno else Iconos.Like, if (megusta) "Te gusta" else "Me gusta", {
                    scope.launch {
                        if (intentar { Yt.meGusta(id, !megusta) }.isSuccess) Sesion.cambiarFicha(id) { it.copy(likeStatus = if (megusta) 0 else 1) }
                        else toast(ctx, "No pude guardarlo. Prueba de nuevo")
                    }
                }, activo = megusta)
            }
            // Seguir un canal también se puede sin usuario: queda guardado en esta tele.
            if ((Yt.conCuenta() || Yt.local) && ficha != null) {
                val canal = ficha.channelId
                if (canal != null) BotonRedondo(if (ficha.subscribed) AppIcons.Check else AppIcons.Plus, if (ficha.subscribed) "Suscrito" else "Suscribirme", {
                    scope.launch {
                        if (intentar { Yt.suscribir(canal, !ficha.subscribed, ficha.author, ficha.authorImage); if (Yt.local) com.mochi.tube.ui.EstadoSubs.limpiar() }.isSuccess) Sesion.cambiarFicha(id) { it.copy(subscribed = !ficha.subscribed) }
                        else toast(ctx, "No pude guardarlo. Prueba de nuevo")
                    }
                }, activo = ficha.subscribed)
            }
            if (Yt.conCuenta() || Yt.local) BotonRedondo(if (Yt.local && com.mochi.tube.data.Locales.guardado(id)) com.mochi.tube.ui.AppIcons.GuardadoLleno else com.mochi.tube.ui.AppIcons.Guardar, "Guardar", { com.mochi.tube.ui.Guardar.video = videoDe(id, titulo, autor, dur) })
            if (ficha?.commentsKey != null) BotonRedondo(com.mochi.tube.ui.AppIcons.Chat, "Comentarios", onComentarios)
            ficha?.channelId?.let { c -> BotonRedondo(AppIcons.Library, "Ir al canal", { onCanal(c, ficha.author) }) }
        }
        if (filas.isNotEmpty()) FilasDelVideo(filas, enFilas, onEnFilas)
    }
}

/** Detrás de la barra, los botones y las filas: una sola sombra que crece de a poco, sin borde, y deja ver el video hasta abajo. */
private val Sombra = Brush.verticalGradient(0f to Color.Transparent, 0.2f to Pal.Bg.copy(alpha = 0.22f), 0.4f to Pal.Bg.copy(alpha = 0.52f), 0.65f to Pal.Bg.copy(alpha = 0.72f), 1f to Pal.Bg.copy(alpha = 0.82f))

/**
 * Las recomendaciones debajo de los botones. Mientras no bajas, solo asoma la primera, para no tapar el video; al bajar suben y se
 * recorren una debajo de otra, con el video andando atrás.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilasDelVideo(filas: List<FilaTele>, abiertas: Boolean, onAbiertas: (Boolean) -> Unit) {
    val lista = remember(filas) { LazyListState() }
    val quieta = LocalMotion.current.reduce
    val alto by animateDpAsState(if (abiertas) 330.dp else 72.dp, if (quieta) snap() else tween(220), label = "filas")
    val avisa by rememberUpdatedState(onAbiertas)
    // Al volver a los botones se parte de nuevo desde la primera fila.
    LaunchedEffect(abiertas, lista) { if (!abiertas) lista.scrollToItem(0) }
    // La fila enfocada queda siempre arriba, con su nombre a la vista.
    val arriba = with(LocalDensity.current) { 44.dp.toPx() }
    val espec = remember(arriba) { object : BringIntoViewSpec { override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = offset - arriba } }
    // Perder el foco un instante no es salir: pasa cuando una fila cambia sus siluetas por los videos.
    var conFoco by remember { mutableStateOf(false) }
    LaunchedEffect(conFoco) { if (!conFoco) delay(200); avisa(conFoco) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides espec) {
        LazyColumn(Modifier.fillMaxWidth().height(alto).onFocusChanged { conFoco = it.hasFocus }.focusGroup(), lista,
            contentPadding = PaddingValues(bottom = 150.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(filas, key = { i, _ -> i }) { _, f -> FilaVideos(f, Tamano.CHICA) }
        }
    }
}

/** Los comentarios del video, para leer: con ↑ ↓ se recorren y OK muestra entero uno largo. Escribir se hace en el celular. */
@Composable
private fun ComentariosTele(id: String, clave: String, onCerrar: () -> Unit) {
    val c = com.mochi.tube.ui.ComentariosGuardados
    val scope = rememberCoroutineScope()
    val lista = remember { LazyListState() }
    LaunchedEffect(id) { c.primera(id, clave) }
    LaunchedEffect(lista) {
        androidx.compose.runtime.snapshotFlow { lista.layoutInfo.let { (it.visibleItemsInfo.lastOrNull()?.index ?: 0) >= it.totalItemsCount - 4 } }.collect { if (it && c.siguiente != null && !c.cargando) c.mas() }
    }
    com.mochi.diseno.Hoja(onDismissRequest = onCerrar, compacta = false, title = { Text("Comentarios") }, text = {
        LazyColumn(Modifier.fillMaxWidth().height(330.dp), lista, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(c.items, key = { _, k -> k.id }) { _, k ->
                var entero by remember { mutableStateOf(false) }
                com.mochi.diseno.FocoSurface({ entero = !entero }, Modifier.fillMaxWidth(), shape = Forma.Portada, color = Pal.CardStrong) {
                    Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        com.mochi.tube.ui.RedImagen(k.foto, Modifier.size(32.dp).clip(Forma.Completa), anchoMax = 120)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(listOfNotNull(k.autor, k.fecha, k.likes?.let { "$it me gusta" }).filter { it.isNotBlank() }.joinToString(" · "), color = Pal.Muted, fontSize = Letra.Detalle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(k.texto, fontSize = Letra.Texto, maxLines = if (entero) 12 else 4, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            when {
                c.cargando -> item { Text("Cargando…", color = Pal.Muted, fontSize = Letra.Texto) }
                c.fallo -> item { GhostButton("No cargaron. Reintentar", AppIcons.Refresh, onClick = { scope.launch { if (c.items.isEmpty()) { c.empezado = false; c.primera(id, clave) } else c.mas() } }) }
                c.items.isEmpty() -> item { Text("Todavía no hay comentarios", color = Pal.Muted, fontSize = Letra.Texto) }
            }
        }
    }, confirmButton = { com.mochi.diseno.BotonTexto(onClick = onCerrar) { Text("Cerrar") } })
}

/** Las hojas del reproductor: opciones (y cada una de ellas) y capítulos. */
@Composable
private fun Hojas(cual: String, ir: (String) -> Unit) {
    val r = Reproductor
    val p = r.player ?: return ir("")
    if (cual == "comentarios") {
        val id = r.actual?.videoId; val clave = Sesion.ficha?.commentsKey
        if (id == null || clave == null) return ir("")
        ComentariosTele(id, clave) { ir("") }
        return
    }
    if (cual == "capitulos") {
        val ahora = r.capitulos.lastOrNull { it.ms <= p.currentPosition }
        HojaMenu("Capítulos", r.capitulos.map { c -> Accion(c.titulo.ifBlank { tiempo(c.ms) }, elegida = c == ahora, detalle = tiempo(c.ms)) { p.seekTo(c.ms); ir("") } }) { ir("") }
        return
    }
    val o = opcionesDeVideo(p, p.currentTracks)
    val e = com.mochi.tube.ui.EstiloSubtitulos
    if (cual == e.NOMBRE) {
        HojaMenu(e.NOMBRE, e.TAMANOS.mapIndexed { i, n -> Accion(n, elegida = Ajustes.subTamano == i) { Ajustes.cambiarSubTamano(i) } } +
            Accion("Fondo", detalle = e.FONDOS[Ajustes.subFondo]) { Ajustes.cambiarSubFondo(1 - Ajustes.subFondo) } +
            Accion("Altura", detalle = e.ALTURAS[Ajustes.subAltura]) { Ajustes.cambiarSubAltura(1 - Ajustes.subAltura) }) { ir("Subtítulos") }
        return
    }
    val paginas = listOf("Calidad" to o.calidades, "Subtítulos" to o.subtitulos, "Pista de audio" to o.audios, "Velocidad" to o.velocidades, "Temporizador" to o.dormir)
    val abierta = paginas.firstOrNull { it.first == cual }
    if (abierta != null) HojaMenu(abierta.first, abierta.second.map { x -> Accion(x.nombre, elegida = x.elegida) { x.aplicar(); ir("") } } +
        (if (cual == "Subtítulos" && o.hayTexto) listOf(Accion(e.NOMBRE, detalle = e.TAMANOS[Ajustes.subTamano]) { ir(e.NOMBRE) }) else emptyList())) { ir("opciones") }
    else HojaMenu("Opciones", paginas.filter { it.second.size > 1 && !(it.first == "Velocidad" && p.isCurrentMediaItemLive) }
        .map { (n, l) -> Accion(n, detalle = l.firstOrNull { it.elegida }?.nombre.orEmpty()) { ir(n) } } +
        (if (r.admiteVolumenEstable) listOf(Accion("Volumen estable", elegida = Ajustes.volumenEstable) { Ajustes.cambiarVolumenEstable(!Ajustes.volumenEstable); r.aplicarVolumenEstable() }) else emptyList()) +
        Accion("Repetir este video", elegida = r.repetir) { r.cambiarRepetir(!r.repetir); ir("") }) { ir("") }
}
