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
import com.mochi.tube.musica.Verso
import com.mochi.tube.player.Reproductor
import com.mochi.tube.ui.VistaVideo
import com.mochi.tube.ui.colorDe
import kotlinx.coroutines.delay
import com.mochi.tube.ui.AppIcons as Iconos

/**
 * La música que mandó Mochy Music: la carátula, la letra que avanza y la cola, sobre los colores del disco. Se maneja desde el celular
 * o con el control: OK pausa, ← → adelanta, ↓ la cola, y Atrás vuelve a la app con la música sonando.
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
    var controles by remember { mutableStateOf(true) }
    var cola by remember { mutableStateOf(false) }
    var tecla by remember { mutableIntStateOf(0) }
    var conFoco by remember { mutableStateOf(false) }
    var enLista by remember { mutableStateOf(false) }
    var okAbajo by remember { mutableStateOf(false) }
    var pos by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    var imagen by remember { mutableStateOf<Bitmap?>(null) }
    var letra by remember(c.id) { mutableStateOf<List<Verso>>(emptyList()) }
    val video = m.muestraVideo

    LaunchedEffect(c.id) { pos = 0; dur = 0; while (true) { r.player?.takeIf { !r.cargando }?.let { pos = it.currentPosition; dur = it.duration.coerceAtLeast(0) }; delay(200) } }
    LaunchedEffect(c.id) { imagen = m.caratula(c) }
    // Con el video puesto, la letra se calza con él; hasta saber cuánto dura y qué se canta, no se muestra.
    val subs = r.subtitulosDe?.takeIf { it.first == m.video }?.second
    LaunchedEffect(c.id, m.video, subs) {
        letra = emptyList()
        if (m.video == null || m.video == c.id) { delay(300); letra = Letras.de(c).orEmpty(); return@LaunchedEffect }
        if (subs == null) return@LaunchedEffect
        while (r.cargando || (r.player?.duration ?: 0) <= 0) delay(200)
        letra = Letras.paraVideo(c, ((r.player?.duration ?: 0) / 1000).toInt(), subs)
    }
    // Con la música andando, los botones se van y queda lo que se mira.
    LaunchedEffect(controles, tecla, r.reproduciendo, cola) { if (controles && !cola && r.reproduciendo) { delay(6_000); controles = false } }
    val dueno = if (cola) "cola" else if (controles) "botones" else "nada"
    LaunchedEffect(dueno, conFoco) { if (conFoco) return@LaunchedEffect; repeat(8) { delay(60); runCatching { (if (dueno == "cola") primera else if (dueno == "botones") pausa else raiz).requestFocus() }; if (conFoco) return@LaunchedEffect } }
    LaunchedEffect(dueno) { repeat(if (dueno == "cola") 10 else 2) { delay(50); if (dueno == "cola" && enLista) return@LaunchedEffect; runCatching { (if (dueno == "cola") primera else if (dueno == "botones") pausa else raiz).requestFocus() } } }

    fun mover(ms: Long) { val p = r.player ?: return; if (p.duration > 0) { p.seekTo((p.currentPosition + ms).coerceIn(0, p.duration)); pos = p.currentPosition } }
    BackHandler { when { cola -> cola = false; controles && r.reproduciendo -> controles = false; else -> EstadoTele.oyendo = false } }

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
                if (e.key == Key.DirectionDown) { if (baja) cola = true; return@onPreviewKeyEvent true }
                if (dueno == "botones") return@onPreviewKeyEvent false
                when (e.key) {
                    // Se actúa al soltar: así ese mismo OK no aprieta el botón que acaba de aparecer.
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { if (baja) okAbajo = true else if (okAbajo) { okAbajo = false; r.alternar(); controles = true }; true }
                    Key.DirectionLeft -> { if (baja) mover(-10_000); true }
                    Key.DirectionRight -> { if (baja) mover(10_000); true }
                    Key.DirectionUp -> { if (baja) controles = true; true }
                    else -> false
                }
            },
    ) {
        if (video) {
            VistaVideo(Modifier.fillMaxSize())
            if (letra.isNotEmpty() && !cola) VersoSobreElVideo(letra, { pos }, quieta)
            if (controles || cola) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Pal.Bg.copy(alpha = 0.35f), 0.45f to Color.Transparent, 1f to Pal.Bg.copy(alpha = 0.8f))))
        }
        Box(Modifier.fillMaxSize().focusRequester(raiz).focusable(enabled = dueno == "nada").semantics { contentDescription = "${c.titulo}, de ${c.artista}" })
        m.celular?.let { n ->
            Row(Modifier.align(Alignment.TopEnd).padding(top = 22.dp, end = Margen).clip(Forma.Completa).background(Pal.SobreImagen).padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(AppIcons.Antena, contentDescription = null, modifier = Modifier.size(15.dp)); Text(n, fontSize = Letra.Detalle, maxLines = 1)
            }
        }
        val alLado = cola || (!video && letra.isNotEmpty())
        Row(Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 30.dp), horizontalArrangement = if (alLado) Arrangement.spacedBy(56.dp) else Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(if (video && !cola) 520.dp else 340.dp).then(if (video) Modifier.fillMaxHeight() else Modifier), verticalArrangement = if (video) Arrangement.Bottom else Arrangement.Center, horizontalAlignment = if (alLado || video) Alignment.Start else Alignment.CenterHorizontally) {
                if (!video) Caratula(imagen, c, r.reproduciendo || r.cargando, quieta)
                val al = if (alLado || video) TextAlign.Start else TextAlign.Center
                if (!video || controles || cola) {
                    Text(c.titulo, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = al, modifier = Modifier.padding(top = 18.dp))
                    Text(c.artista, color = Pal.MutedImagen, fontSize = Letra.Titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = al, modifier = Modifier.padding(top = 2.dp))
                    Avance({ pos }, if (dur > 0) dur else c.segundos.coerceAtLeast(0) * 1000L)
                    r.error?.let { Text(it, color = Pal.Sakura, fontSize = Letra.Detalle, modifier = Modifier.padding(top = 8.dp)) }
                }
                val alfa by animateFloatAsState(if (controles || cola) 1f else 0f, if (quieta) snap() else tween(260), label = "botones")
                Box(Modifier.padding(top = 14.dp).heightIn(min = 42.dp).graphicsLayer { alpha = alfa }) {
                    if (controles || cola) Row(Modifier.quedaEnLaFila(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BotonRedondo(Iconos.AnteriorLleno, "Anterior", { m.anterior() })
                        BotonRedondo(if (r.reproduciendo) Iconos.Pause else AppIcons.Play, if (r.reproduciendo) "Pausa" else "Seguir", { r.alternar() }, Modifier.focusRequester(pausa), principal = true)
                        if (m.haySiguiente) BotonRedondo(Iconos.SiguienteLleno, "Siguiente", { m.siguiente() })
                        val gusta = m.meGusta(c)
                        BotonRedondo(if (gusta) Iconos.CorazonLleno else Iconos.Corazon, if (gusta) "Te gusta" else "Me gusta", { m.cambiarMeGusta() }, activo = gusta)
                        BotonRedondo(Iconos.Azar, "Al azar", { m.cambiarAzar() }, activo = m.azar)
                        BotonRedondo(Iconos.Repetir, when (m.repetir) { 1 -> "Repite esta"; 2 -> "Repite todo"; else -> "Repetir" }, { m.cambiarRepetir() }, activo = m.repetir != 0)
                    }
                }
            }
            if (alLado) Crossfade(cola, Modifier.weight(1f).fillMaxHeight(), if (quieta) snap() else tween(260), label = "lado") { q -> if (q) Box(Modifier.onFocusChanged { enLista = it.hasFocus }) { ColaDeMusica(primera) { cola = false } } else LaLetra(letra, { pos }, quieta) }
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

/** El verso de ahora queda al medio, grande y claro; los demás, más chicos y tenues. */
@Composable
private fun LaLetra(v: List<Verso>, ms: () -> Long, quieta: Boolean) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val estado = rememberLazyListState()
    val va by remember(v) { derivedStateOf { Letras.lugar(v, ms() + 250) } }
    val medio = maxHeight * 0.4f
    LaunchedEffect(va, v) { if (v.isNotEmpty()) va.coerceAtLeast(0).let { if (quieta || kotlin.math.abs(estado.firstVisibleItemIndex - it) > 12) estado.scrollToItem(it) else estado.animateScrollToItem(it) } }
    LazyColumn(Modifier.fillMaxSize().focusProperties { canFocus = false }, estado, contentPadding = PaddingValues(top = medio, bottom = medio + 60.dp), verticalArrangement = Arrangement.spacedBy(16.dp), userScrollEnabled = false) {
        itemsIndexed(v) { i, x ->
            val esta = i == va
            val alfa by animateFloatAsState(if (esta) 1f else if (i < va) 0.28f else 0.45f, if (quieta) snap() else tween(320), label = "verso")
            val escala by animateFloatAsState(if (esta) 1f else 0.76f, if (quieta) snap() else tween(320), label = "tamano")
            Text(x.texto.ifEmpty { "♪" }, fontSize = Letra.Pantalla, lineHeight = 1.2.em, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = alfa; scaleX = escala; scaleY = escala; transformOrigin = TransformOrigin(0f, 0.5f) })
        }
    }
}

/** Con video, solo el verso de ahora, arriba a la izquierda, sobre una sombra suave. */
@Composable
private fun VersoSobreElVideo(v: List<Verso>, ms: () -> Long, quieta: Boolean) {
    val va by remember(v) { derivedStateOf { Letras.lugar(v, ms() + 250) } }
    val texto = v.getOrNull(va)?.texto.orEmpty()
    Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to Pal.Bg.copy(alpha = 0.5f), 0.6f to Pal.Bg.copy(alpha = 0.25f), 1f to Color.Transparent)).padding(start = 56.dp, end = 320.dp, top = 34.dp, bottom = 56.dp).heightIn(min = 90.dp)) {
        Crossfade(texto, animationSpec = if (quieta) snap() else tween(280), label = "verso") { t -> Text(t, fontSize = Letra.Pantalla, lineHeight = 1.2.em, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis) }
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
                        com.mochi.tube.ui.RedImagen(c.mini?.takeIf { it.startsWith("https://") }, Modifier.size(44.dp).clip(Forma.Chica), anchoMax = 120)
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
            com.mochi.tube.ui.RedImagen(c.caratula, Modifier.size(40.dp).clip(Forma.Completa), anchoMax = 120, vacio = Color.Transparent)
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
