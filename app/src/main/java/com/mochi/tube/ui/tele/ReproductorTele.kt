package com.mochi.tube.ui.tele

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.mochi.diseno.Pal
import com.mochi.diseno.PrimaryButton
import com.mochi.diseno.ProgressLine
import com.mochi.diseno.focusRing
import com.mochi.diseno.quedaEnLaFila
import com.mochi.diseno.toast
import com.mochi.tube.data.Ajustes
import com.mochi.tube.data.Fila
import com.mochi.tube.data.Yt
import com.mochi.tube.data.intentar
import com.mochi.tube.player.Reproductor
import com.mochi.tube.player.Sesion
import com.mochi.tube.ui.CuadroPrevio
import com.mochi.tube.ui.EstadoShorts
import com.mochi.tube.ui.Pagina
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
    LaunchedEffect(controles, tecla, r.reproduciendo, hoja) { if (controles && hoja.isEmpty() && r.reproduciendo) { delay(5000); controles = false } }
    // Quién tiene el foco: la cuenta del siguiente, el botón «Saltar», los controles o el video.
    val dueno = when { r.error != null -> "error"; falta != null -> "sigue"; controles -> "controles"; parte != null -> "saltar"; else -> "video" }
    // Si lo enfocado desaparece (cambió el video y se fue la fila de sugeridos), se vuelve a pedir.
    LaunchedEffect(dueno, hoja.isEmpty(), conFoco) {
        if (hoja.isNotEmpty()) return@LaunchedEffect
        repeat(8) {
            delay(60)
            runCatching { when (dueno) { "sigue", "error" -> botonSigue; "controles" -> if (focoEnOpciones) botonOpciones else botonPausa; "saltar" -> botonSaltar; else -> raiz }.requestFocus() }
            if (conFoco) return@LaunchedEffect
        }
    }

    BackHandler {
        when {
            falta != null -> Sesion.cancelarCuenta()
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

        r.error?.let { msg ->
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
            pos = destino ?: pos, dur = dur, vivo = vivo, adelantando = destino != null,
            botonPausa = botonPausa, botonOpciones = botonOpciones, onAdelantar = ::adelantar, onOpciones = { hoja = "opciones" },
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
    titulo: String, autor: String, soloBarra: Boolean, pos: Long, dur: Long, vivo: Boolean, adelantando: Boolean,
    botonPausa: FocusRequester, botonOpciones: FocusRequester, onAdelantar: (Int) -> Unit, onOpciones: () -> Unit, onCanal: (String, String) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val r = Reproductor
    val id = r.actual?.videoId ?: return
    val ficha = Sesion.ficha
    if (!soloBarra) Column(Modifier.align(Alignment.TopStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Pal.Velo, Color.Transparent))).padding(horizontal = Margen, vertical = 28.dp)) {
        Text(titulo, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(listOfNotNull(autor.ifBlank { null }, r.calidadActual).joinToString(" · "), color = Pal.MutedImagen, fontSize = Letra.Detalle)
    }
    Column(
        Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Pal.Velo, Pal.Bg))).padding(top = 48.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (adelantando && !vivo && r.storyboard != null) CuadroPrevio(pos, Modifier.padding(horizontal = Margen).width(200.dp).aspectRatio(16f / 9f).clip(Forma.Chica))
        val foco = remember { MutableInteractionSource() }
        val enfocada by foco.collectIsFocusedAsState()
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Margen).focusRing(foco, Forma.Completa).onPreviewKeyEvent { e ->
                // Con el foco en la barra, ← → adelanta.
                val lado = if (e.key == Key.DirectionLeft) -1 else if (e.key == Key.DirectionRight) 1 else 0
                if (lado == 0) false else { if (e.type == KeyEventType.KeyDown) onAdelantar(lado * Ajustes.salto); true }
            }.focusable(enabled = !soloBarra && !vivo, interactionSource = foco)
                .semantics { contentDescription = "Va en ${tiempo(pos)} de ${tiempo(dur)}. Izquierda y derecha para moverte" }.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(if (vivo) "EN VIVO" else tiempo(pos), fontSize = Letra.Detalle)
            ProgressLine(if (vivo) 1f else if (dur > 0) pos.toFloat() / dur else 0f, Modifier.weight(1f), height = if (enfocada) 8.dp else 6.dp)
            if (!vivo) Text(tiempo(dur), fontSize = Letra.Detalle)
        }
        if (soloBarra) return@Column
        Row(Modifier.fillMaxWidth().padding(horizontal = Margen).quedaEnLaFila(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                val canal = ficha.channelId
                if (canal != null) BotonRedondo(if (ficha.subscribed) AppIcons.Check else AppIcons.Plus, if (ficha.subscribed) "Suscrito" else "Suscribirme", {
                    scope.launch {
                        if (intentar { Yt.suscribir(canal, !ficha.subscribed) }.isSuccess) Sesion.cambiarFicha(id) { it.copy(subscribed = !ficha.subscribed) }
                        else toast(ctx, "No pude guardarlo. Prueba de nuevo")
                    }
                }, activo = ficha.subscribed)
            }
            ficha?.channelId?.let { c -> BotonRedondo(AppIcons.Library, "Ir al canal", { onCanal(c, ficha.author) }) }
        }
        val sugeridos = remember(ficha) {
            ficha?.suggestions.orEmpty().flatMap { it.items }.distinctBy { clave(it) }.takeIf { it.isNotEmpty() }
                ?.let { l -> FilaTele("A continuación", Pagina { Fila("", l, null) }) }
        }
        if (sugeridos != null && !r.esShort) FilaVideos(sugeridos) else Spacer(Modifier.padding(4.dp))
    }
}

/** Las hojas del reproductor: opciones (y cada una de ellas) y capítulos. */
@Composable
private fun Hojas(cual: String, ir: (String) -> Unit) {
    val r = Reproductor
    val p = r.player ?: return ir("")
    if (cual == "capitulos") {
        val ahora = r.capitulos.lastOrNull { it.ms <= p.currentPosition }
        HojaMenu("Capítulos", r.capitulos.map { c -> Accion(c.titulo.ifBlank { tiempo(c.ms) }, elegida = c == ahora, detalle = tiempo(c.ms)) { p.seekTo(c.ms); ir("") } }) { ir("") }
        return
    }
    val o = opcionesDeVideo(p, p.currentTracks)
    val paginas = listOf("Calidad" to o.calidades, "Subtítulos" to o.subtitulos, "Pista de audio" to o.audios, "Velocidad" to o.velocidades, "Temporizador" to o.dormir)
    val abierta = paginas.firstOrNull { it.first == cual }
    if (abierta != null) HojaMenu(abierta.first, abierta.second.map { x -> Accion(x.nombre, elegida = x.elegida) { x.aplicar(); ir("") } }) { ir("opciones") }
    else HojaMenu("Opciones", paginas.filter { it.second.size > 1 && !(it.first == "Velocidad" && p.isCurrentMediaItemLive) }
        .map { (n, l) -> Accion(n, detalle = l.firstOrNull { it.elegida }?.nombre.orEmpty()) { ir(n) } } +
        Accion("Repetir este video", elegida = r.repetir) { r.cambiarRepetir(!r.repetir); ir("") }) { ir("") }
}
