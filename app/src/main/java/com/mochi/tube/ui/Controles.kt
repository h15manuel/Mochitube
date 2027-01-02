package com.mochi.tube.ui

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import com.mochi.tube.data.Ajustes
import com.mochi.tube.player.Pistas
import com.mochi.tube.player.Reproductor
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Controles propios del video (en vez de los de Android): barra de progreso con lo cargado y los segmentos de
 * SponsorBlock, play/pausa grande de vidrio, doble toque a los costados para ±10 s, «EN VIVO» y ajustes del video en
 * una hoja de abajo. Se esconden solos a los 3 s mientras suena; todo se mueve con resortes (como Mochi Music).
 */
@OptIn(UnstableApi::class)
@Composable
fun ControlesVideo(
    pantallaCompleta: Boolean,
    titulo: String,
    onPantallaCompleta: (Boolean) -> Unit,
    onMinimizar: () -> Unit,
    modifier: Modifier = Modifier,
    onArrastreAbajo: (Float) -> Unit = {},
    onSoltarAbajo: (Float) -> Unit = {},
    /** El siguiente video (⏭ al lado de play, como en YouTube); null si no hay. */
    onSiguiente: (() -> Unit)? = null,
) {
    val motion = LocalMotion.current
    val player = Reproductor.player
    // Posición, cargado y duración: se leen 5 veces por segundo.
    var pos by remember { mutableLongStateOf(0L) }
    var buf by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    var vivo by remember { mutableStateOf(false) }
    var atrasDelVivo by remember { mutableStateOf(false) }
    var cargandoBuffer by remember { mutableStateOf(false) }
    val alaVista = rememberAlaVista()
    LaunchedEffect(player) {
        while (true) {
            if (!alaVista()) { delay(1000); continue }
            player?.let { p ->
                pos = p.currentPosition; buf = p.bufferedPosition; dur = p.duration.coerceAtLeast(0L)
                vivo = p.isCurrentMediaItemLive
                atrasDelVivo = vivo && p.currentLiveOffset != C.TIME_UNSET && p.currentLiveOffset > Ajustes.umbralAtrasVivo
                cargandoBuffer = p.playbackState == Player.STATE_BUFFERING
            }
            delay(200)
        }
    }
    var visibles by remember { mutableStateOf(true) }
    var toque by remember { mutableIntStateOf(0) }
    var arrastrando by remember { mutableStateOf(false) }
    var arrastre by remember { mutableFloatStateOf(0f) }
    var hoja by remember { mutableStateOf(false) }
    val reproduciendo = Reproductor.reproduciendo
    val terminado = Reproductor.terminado
    // Al terminar, los controles aparecen solos (antes quedaba el último cuadro congelado sin nada).
    LaunchedEffect(terminado) { if (terminado) visibles = true }
    LaunchedEffect(visibles, toque, reproduciendo, arrastrando, hoja) {
        if (visibles && reproduciendo && !arrastrando && !hoja) { delay(4500); visibles = false }
    }
    // Doble toque: lado (-1 / 1), segundos acumulados y una marca para reiniciar la animación.
    var saltoLado by remember { mutableIntStateOf(0) }
    var saltoSeg by remember { mutableIntStateOf(0) }
    var saltoMarca by remember { mutableIntStateOf(0) }
    LaunchedEffect(saltoMarca) { if (saltoMarca > 0) { delay(750); saltoLado = 0; saltoSeg = 0 } }

    val capa by animateFloatAsState(if (visibles) 1f else 0f, motion.spring(), label = "capa")

    val ctx = androidx.compose.ui.platform.LocalContext.current
    val vibra = androidx.compose.ui.platform.LocalHapticFeedback.current
    val actividad = ctx as? android.app.Activity
    val audio = remember { ctx.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager }
    // Cartelito arriba al centro mientras dura un gesto (2×, brillo, volumen, adelantar, zoom).
    var cartel by remember { mutableStateOf<Pair<ImageVector?, String>?>(null) }
    var cartelMarca by remember { mutableIntStateOf(0) }
    var rapido by remember { mutableStateOf(false) }
    var velAntes by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(cartelMarca, rapido) { if (cartel != null && !rapido) { delay(900); cartel = null } }
    fun avisar(i: ImageVector?, t: String) { cartel = i to t; cartelMarca++ }

    // Pantalla bloqueada (pantalla completa): los toques no hacen nada salvo el candado del centro.
    val bloqueado = pantallaCompleta && Bloqueo.activo
    var verCandado by remember { mutableStateOf(true) }
    // Al salir de pantalla completa se desbloquea (la próxima vez empieza libre).
    LaunchedEffect(pantallaCompleta) { if (!pantallaCompleta) Bloqueo.activo = false }
    // Bloqueada: los controles se esconden (solo queda el candado cuando tocas).
    LaunchedEffect(bloqueado) { if (bloqueado) { visibles = false; verCandado = true } }
    LaunchedEffect(verCandado, bloqueado) { if (verCandado && bloqueado) { delay(4000); verCandado = false } }
    BoxWithConstraints(
        modifier.fillMaxSize().pointerInput(bloqueado) {
            if (!bloqueado) return@pointerInput
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    val c = e.changes.firstOrNull() ?: continue
                    val centro = Offset(size.width / 2f, size.height / 2f)
                    if (verCandado && (c.position - centro).getDistance() < 60.dp.toPx()) continue
                    if (c.pressed && !c.previousPressed) verCandado = true
                    e.changes.forEach { it.consume() }
                }
            }
        }.pointerInput(player) {
            detectTapGestures(
                onTap = { visibles = !visibles; toque++ },
                onDoubleTap = { o ->
                    val tercio = size.width / 3f
                    val p = player ?: return@detectTapGestures
                    when {
                        o.x < tercio -> { p.seekTo((p.currentPosition - Ajustes.salto * 1000L).coerceAtLeast(0)); if (saltoLado != -1) saltoSeg = 0; saltoLado = -1; saltoSeg += Ajustes.salto; saltoMarca++ }
                        o.x > tercio * 2 -> { p.seekTo(p.currentPosition + Ajustes.salto * 1000L); if (saltoLado != 1) saltoSeg = 0; saltoLado = 1; saltoSeg += Ajustes.salto; saltoMarca++ }
                        else -> { Reproductor.alternar(); visibles = true; toque++ }
                    }
                },
                // Mantener apretado: 2× mientras no soltás (como YouTube).
                onLongPress = {
                    val p = player
                    if (p != null && !p.isCurrentMediaItemLive) {
                        velAntes = p.playbackParameters.speed; p.setPlaybackSpeed(2f); rapido = true; visibles = false
                        vibra.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        cartel = AppIcons.Adelante to "2×"
                    }
                },
                onPress = {
                    tryAwaitRelease()
                    if (rapido) { player?.setPlaybackSpeed(velAntes); rapido = false; cartel = null }
                },
            )
        }.pointerInput(player, pantallaCompleta) {
            // Arrastres: abajo minimiza (sigue el dedo), arriba pantalla completa; de costado adelanta o atrasa; en
            // pantalla completa, a la izquierda el brillo, a la derecha el volumen, al medio hacia abajo sale; pellizcar = zoom.
            val slop = viewConfiguration.touchSlop
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                tracker.addPosition(down.uptimeMillis, down.position)
                var modo = 0 // 0 nada, 1 adelantar, 2 brillo, 3 volumen, 4 vertical ventana, 5 vertical completa, 6 zoom, -1 otro
                var total = Offset.Zero
                var zoomAcum = 1f
                var base = 0L; var corrimiento = 0L
                var valor = 0f
                val p = player
                while (true) {
                    val ev = awaitPointerEvent()
                    if (ev.changes.none { it.pressed }) break
                    if (ev.changes.count { it.pressed } >= 2) {
                        if (pantallaCompleta && (modo == 0 || modo == 6)) {
                            modo = 6; zoomAcum *= ev.calculateZoom(); ev.changes.forEach { it.consume() }
                        }
                        continue
                    }
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (modo == 0 && ch.isConsumed) modo = -1
                    if (modo == -1 || modo == 6) continue
                    val d = ch.positionChange()
                    tracker.addPosition(ch.uptimeMillis, ch.position)
                    total += d
                    if (modo == 0 && total.getDistance() > slop) {
                        modo = when {
                            // En pantalla completa, lo que empieza pegado al borde de arriba o de abajo es del sistema (bajar las
                            // notificaciones, la barra de gestos): el video no se mueve ni sale de pantalla completa, como en YouTube.
                            pantallaCompleta && (down.position.y < 44.dp.toPx() || down.position.y > size.height - 32.dp.toPx()) -> -1
                            // Con «Adelantar y retroceder» apagado (Control por gestos), deslizar de lado no hace nada.
                            kotlin.math.abs(total.x) > kotlin.math.abs(total.y) * 1.2f -> if (!Ajustes.gestosAdelantar || p == null || p.isCurrentMediaItemLive || p.duration <= 0) -1 else 1
                            !pantallaCompleta -> 4
                            // Con «Brillo y volumen» apagado (Control por gestos), los bordes hacen lo del medio.
                            Ajustes.gestosBrilloVolumen && down.position.x < size.width * 0.3f -> 2
                            Ajustes.gestosBrilloVolumen && down.position.x > size.width * 0.7f -> 3
                            else -> 5
                        }
                        when (modo) {
                            1 -> { base = p!!.currentPosition; corrimiento = 0L }
                            2 -> valor = actividad?.window?.attributes?.screenBrightness?.takeIf { it >= 0f } ?: 0.5f
                            3 -> valor = audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC).toFloat() /
                                audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        }
                    }
                    if (modo <= 0) continue
                    ch.consume()
                    when (modo) {
                        1 -> {
                            val dur = p!!.duration
                            val ventana = dur.coerceAtMost(120_000L).coerceAtLeast(30_000L)
                            corrimiento += (d.x / size.width * ventana).toLong()
                            val destino = (base + corrimiento).coerceIn(0L, dur)
                            val dif = (destino - base) / 1000
                            avisar(if (dif >= 0) AppIcons.Adelante else AppIcons.Atras, (if (dif >= 0) "+" else "−") + duracion(kotlin.math.abs(dif) * 1000).ifEmpty { "0:00" } + "  ·  " + duracion(destino).ifEmpty { "0:00" })
                        }
                        2 -> {
                            valor = (valor - d.y / (size.height * 0.8f)).coerceIn(0.01f, 1f)
                            actividad?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = valor } }
                            avisar(AppIcons.Sol, "Brillo ${(valor * 100).roundToInt()} %")
                        }
                        3 -> {
                            valor = (valor - d.y / (size.height * 0.8f)).coerceIn(0f, 1f)
                            val max = audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
                            audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, (valor * max).roundToInt(), 0)
                            avisar(AppIcons.Audio, "Volumen ${(valor * 100).roundToInt()} %")
                        }
                        4 -> onArrastreAbajo(d.y)
                    }
                }
                val vel = tracker.calculateVelocity().y
                when (modo) {
                    1 -> { p?.seekTo((base + corrimiento).coerceIn(0L, p.duration)); toque++ }
                    4 -> if (total.y < -48.dp.toPx()) { onSoltarAbajo(0f); onPantallaCompleta(true) } else onSoltarAbajo(vel)
                    5 -> if (total.y > 80.dp.toPx() || vel > 1500f) onPantallaCompleta(false)
                    6 -> when {
                        zoomAcum > 1.08f -> { VistaZoom.activo = true; avisar(AppIcons.Expandir, "Zoom para llenar") }
                        zoomAcum < 0.93f -> { VistaZoom.activo = false; avisar(AppIcons.Contraer, "Original") }
                    }
                }
            }
        },
    ) {
        val ancho = maxWidth
        // Sombra arriba y abajo para que se lean los controles sobre cualquier video.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = capa }.background(
            Brush.verticalGradient(0f to Color(0x8C000000), 0.3f to Color(0x1A000000), 0.65f to Color(0x1A000000), 1f to Color(0xB3000000)),
        ))
        // Estadísticas del directo (⚙ › Estadísticas, o mantener apretado «EN VIVO»): siempre a la vista, aunque se escondan los controles.
        if (vivo && Ajustes.estadisticasVivo) {
            // En pantalla completa (o si el video es alto) el recuadro entero; en el reproductor chico, una franja arriba.
            val compacto = !pantallaCompleta || maxHeight < 300.dp
            EstadisticasVivo(
                Modifier.align(Alignment.TopStart).padding(start = if (compacto) 10.dp else 32.dp, end = if (compacto) 10.dp else 0.dp,
                    top = if (compacto) (if (pantallaCompleta) 72.dp else 46.dp) else 76.dp),
                compacto = compacto, atenuado = visibles,
            )
        }

        AnimatedVisibility(cartel != null, Modifier.align(Alignment.TopCenter).padding(top = if (pantallaCompleta) 28.dp else 14.dp),
            enter = fadeIn(motion.spring()) + scaleIn(motion.bouncy(), 0.8f), exit = fadeOut(motion.spring()) + scaleOut(motion.spring(), 0.8f)) {
            val c = cartel
            Row(
                Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xD9141416)).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                c?.first?.let { Icon(it, null, Modifier.size(18.dp), tint = Pal.Sakura) }
                Text(c?.second ?: "", fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
            }
        }

        // ±10 s del doble toque: medio óvalo de vidrio del lado tocado.
        AnimatedVisibility(saltoLado != 0, Modifier.fillMaxHeight().width(ancho * 0.38f).align(if (saltoLado < 0) Alignment.CenterStart else Alignment.CenterEnd),
            enter = fadeIn(motion.spring()), exit = fadeOut(motion.spring())) {
            val izq = saltoLado < 0
            Box(
                Modifier.fillMaxSize().clip(if (izq) RoundedCornerShape(topEndPercent = 50, bottomEndPercent = 50) else RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50))
                    .background(Color(0x2EFFFFFF)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (izq) "‹‹" else "››", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    AnimatedContent(saltoSeg, transitionSpec = { (scaleIn(motion.bouncy()) + fadeIn()) togetherWith fadeOut() }, label = "seg") {
                        Text("$it s", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Arriba: minimizar (o salir de pantalla completa) y, en pantalla completa, el título.
        Row(
            Modifier.fillMaxWidth().align(Alignment.TopStart).graphicsLayer { alpha = capa }
                // En pantalla completa, lejos del borde y del recorte de la cámara: pegado al borde, Android se quedaba
                // con el primer toque (mostraba sus barras) y había que tocar de nuevo.
                .then(if (pantallaCompleta) Modifier.windowInsetsPadding(WindowInsets.displayCutout) else Modifier)
                .padding(horizontal = if (pantallaCompleta) 28.dp else 6.dp, vertical = if (pantallaCompleta) 22.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // En pantalla completa la flecha responde siempre (aunque los controles estén escondidos): salir no tiene
            // que costar dos toques.
            BotonVidrio(if (pantallaCompleta) AppIcons.Back else AppIcons.Chevron, if (pantallaCompleta) "Salir de pantalla completa" else "Minimizar", if (pantallaCompleta) 48.dp else 40.dp, visibles || (pantallaCompleta && !bloqueado)) {
                if (pantallaCompleta) onPantallaCompleta(false) else onMinimizar()
            }
            if (pantallaCompleta) Text(titulo, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
            else Spacer(Modifier.weight(1f))
            // Chat en vivo (solo en directos): abre o cierra el panel (abajo en vertical, al costado en pantalla completa).
            val idVivo = Reproductor.actual?.videoId
            if (vivo && idVivo != null) {
                BotonVidrio(AppIcons.Chat, if (com.mochi.tube.data.ChatVivo.abierto) "Ocultar chat" else "Mostrar chat", if (pantallaCompleta) 48.dp else 40.dp, visibles) {
                    if (com.mochi.tube.data.ChatVivo.abierto) com.mochi.tube.data.ChatVivo.ocultar() else com.mochi.tube.data.ChatVivo.abrir(idVivo)
                    toque++
                }
                Spacer(Modifier.width(8.dp))
            }
            BotonVidrio(AppIcons.Settings, "Ajustes del video", if (pantallaCompleta) 48.dp else 40.dp, visibles) { hoja = true; toque++ }
        }

        // Centro: play/pausa (o la ruedita si está cargando).
        Row(
            Modifier.align(Alignment.Center).graphicsLayer { alpha = capa; val s = 0.85f + 0.15f * capa; scaleX = s; scaleY = s },
            horizontalArrangement = Arrangement.spacedBy(if (pantallaCompleta) 48.dp else 28.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Sin botones de ±10 s: eso ya lo hace el doble toque a los costados (como en YouTube).
            val conSiguiente = onSiguiente != null && !vivo
            if (conSiguiente) Spacer(Modifier.size(44.dp))
            val grande = if (pantallaCompleta) 76.dp else 64.dp
            if (cargandoBuffer && !reproduciendo) {
                // Mientras carga se ve solo la ruedita del sistema que dibuja el video (no una segunda encima).
                Spacer(Modifier.size(grande))
            } else {
                val src = remember { MutableInteractionSource() }
                // Solo es tocable cuando se ve: escondido, el toque al centro del video tiene que mostrar los controles.
                Surface(
                    shape = CircleShape, color = Pal.Vidrio, contentColor = Pal.Bg,
                    modifier = Modifier.size(grande).pressScale(src)
                        .then(if (visibles) Modifier.clickable(src, null) { Reproductor.alternar(); toque++ } else Modifier)
                        .semantics { contentDescription = if (terminado) "Volver a ver" else if (reproduciendo) "Pausa" else "Reproducir" },
                ) {
                    AnimatedContent(if (terminado) 2 else if (reproduciendo) 1 else 0, transitionSpec = {
                        (scaleIn(motion.bouncy(), 0.6f) + fadeIn()) togetherWith (scaleOut(motion.spring(), 0.6f) + fadeOut())
                    }, label = "play", contentAlignment = Alignment.Center) { suena ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(when (suena) { 2 -> AppIcons.Refresh; 1 -> AppIcons.Pause; else -> AppIcons.Play }, null, Modifier.size(grande * 0.42f))
                        }
                    }
                }
            }
            if (conSiguiente) BotonVidrio(AppIcons.SiguienteLleno, "Siguiente video", 44.dp, visibles) { onSiguiente?.invoke(); toque++ }
        }

        // Abajo: tiempos / EN VIVO, pantalla completa y la barra.
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .then(if (pantallaCompleta) Modifier.windowInsetsPadding(WindowInsets.displayCutout) else Modifier)
            .padding(horizontal = if (pantallaCompleta) 28.dp else 0.dp, vertical = if (pantallaCompleta) 16.dp else 0.dp)) {
            Row(
                Modifier.fillMaxWidth().graphicsLayer { alpha = capa }.padding(horizontal = if (pantallaCompleta) 4.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (vivo) {
                    Surface(
                        shape = RoundedCornerShape(12.dp), color = if (atrasDelVivo) Color(0x33FFFFFF) else Pal.Live, contentColor = if (atrasDelVivo) Pal.Text else Color(0xFF2A0710),
                        modifier = if (visibles) Modifier.combinedClickable(
                            onClickLabel = if (atrasDelVivo) "Ir al directo" else null,
                            onLongClickLabel = "Mostrar estadísticas",
                            onLongClick = { Ajustes.cambiarEstadisticasVivo(!Ajustes.estadisticasVivo); toque++ },
                        ) { player?.seekToDefaultPosition(); toque++ } else Modifier,
                    ) {
                        Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(if (atrasDelVivo) Pal.Live else Color(0xFF2A0710)))
                            Text(if (atrasDelVivo) "  Ir al directo" else "  EN VIVO", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    val mostrar = if (arrastrando) (arrastre * dur).toLong() else pos
                    Text(duracion(mostrar).ifEmpty { "0:00" }, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    Text("  /  ${duracion(dur)}", fontSize = 12.5.sp, color = Pal.Text.copy(alpha = 0.7f))
                }
                Spacer(Modifier.weight(1f))
                BotonVidrio(if (pantallaCompleta) AppIcons.Contraer else AppIcons.Expandir, "Pantalla completa", 36.dp, visibles, fondo = Color.Transparent) {
                    onPantallaCompleta(!pantallaCompleta)
                }
            }
            if (!vivo || dur > 0) Box(Modifier.graphicsLayer { alpha = if (pantallaCompleta) capa else 1f }) {
                BarraProgreso(
                    fraccion = if (dur > 0) pos.toFloat() / dur else 0f,
                    cargado = if (dur > 0) buf.toFloat() / dur else 0f,
                    duracionMs = dur,
                    visibles = visibles,
                    onArrastre = { f -> arrastrando = true; arrastre = f; visibles = true },
                    onSoltar = { f -> arrastrando = false; player?.seekTo((f * dur).toLong()); toque++ },
                )
            }
        }
        if (bloqueado) {
            // Mientras está bloqueada, los controles no se ven; un toque muestra el candado para desbloquear.
            AnimatedVisibility(verCandado, Modifier.align(Alignment.Center), enter = fadeIn() + scaleIn(motion.bouncy(), 0.8f), exit = fadeOut()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(64.dp).clip(CircleShape).background(Color.White).clickable { Bloqueo.activo = false; visibles = true; toque++ }
                            .semantics { contentDescription = "Desbloquear la pantalla" },
                        contentAlignment = Alignment.Center,
                    ) { Icon(AppIcons.Candado, null, Modifier.size(28.dp), tint = Color.Black) }
                    Text("Toca el candado para desbloquear", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                }
            }
        }
    }
    if (hoja) AjustesVideo(pantallaCompleta) { hoja = false }
}

/** «Bloquear pantalla» en pantalla completa (como YouTube): evita toques sin querer. */
object Bloqueo { var activo by mutableStateOf(false) }

/** Un cuadro de la grilla de miniaturas de YouTube (storyboard) para el momento [ms]. */
@Composable
internal fun CuadroPrevio(ms: Long, modifier: Modifier) {
    val sb = Reproductor.storyboard ?: return
    val t = runCatching { sb.groupSize }.getOrNull() ?: return
    val cols = t.colCount.coerceAtLeast(1); val filas = t.rowCount.coerceAtLeast(1)
    val cadaUno = t.durationEachMS.coerceAtLeast(1)
    val grupo = sb.groupDurationMS.takeIf { it > 0 } ?: (cadaUno * cols * filas)
    val img = (ms / grupo).toInt()
    val idx = ((ms % grupo) / cadaUno).toInt().coerceIn(0, cols * filas - 1)
    val url = remember(img) { runCatching { sb.getGroupUrl(img) }.getOrNull() } ?: return
    var bmp by remember(url) { mutableStateOf(com.mochi.tube.data.Imagenes.enMemoria(url)) }
    LaunchedEffect(url) { if (bmp == null) bmp = com.mochi.tube.data.Imagenes.cargar(url, 2400) }
    val imagen = remember(bmp) { bmp?.asImageBitmap() }
    Box(modifier.background(Color.Black)) {
        if (imagen != null) Canvas(Modifier.fillMaxSize()) {
            val tw = imagen.width / cols; val th = imagen.height / filas
            drawImage(imagen, srcOffset = IntOffset((idx % cols) * tw, (idx / cols) * th), srcSize = androidx.compose.ui.unit.IntSize(tw, th),
                dstSize = androidx.compose.ui.unit.IntSize(size.width.roundToInt(), size.height.roundToInt()))
        }
    }
}

/** Pellizcar en pantalla completa: llenar la pantalla (recorta los bordes) o ver el video entero. */
object VistaZoom { var activo by mutableStateOf(false) }

/** Botón redondo de vidrio oscuro que se apaga con los controles. */
@Composable
private fun BotonVidrio(icono: ImageVector, nombre: String, tam: Dp, activo: Boolean, fondo: Color = Color(0x4D000000), onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    // Escondido NO es tocable (antes un botón desactivado igual se quedaba con el toque y el video no respondía).
    Box(
        Modifier.size(tam).pressScale(src).clip(CircleShape).background(fondo)
            .then(if (activo) Modifier.clickable(src, null, onClick = onClick).semantics { contentDescription = nombre } else Modifier),
        contentAlignment = Alignment.Center,
    ) { Icon(icono, null, Modifier.size(tam * 0.5f), tint = Pal.Text) }
}

/** −10 / +10 s: flecha circular con el número adentro. */
@Composable
private fun BotonSalto(adelante: Boolean, activo: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Box(
        Modifier.size(52.dp).pressScale(src).clip(CircleShape)
            .clickable(interactionSource = src, indication = androidx.compose.foundation.LocalIndication.current, enabled = activo, onClick = onClick)
            .semantics { contentDescription = if (adelante) "Adelantar 10 segundos" else "Atrasar 10 segundos" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (adelante) AppIcons.Adelante else AppIcons.Atras, null, Modifier.size(34.dp))
        Text("10", fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.offset(y = 1.dp))
    }
}

/**
 * Barra de progreso: fina con los controles escondidos (como YouTube), más gruesa con ellos y gruesa al arrastrar.
 * Gris claro = cargado; verde = partes que SponsorBlock saltea; sakura = lo que ya viste.
 */
@Composable
private fun BarraProgreso(
    fraccion: Float,
    cargado: Float,
    duracionMs: Long,
    visibles: Boolean,
    onArrastre: (Float) -> Unit,
    onSoltar: (Float) -> Unit,
) {
    val motion = LocalMotion.current
    var arrastrando by remember { mutableStateOf(false) }
    var f by remember { mutableFloatStateOf(0f) }
    val alto by animateDpAsState(if (arrastrando) 6.dp else if (visibles) 4.dp else 2.5.dp, motion.bouncy(), label = "alto")
    val bolita by animateDpAsState(if (arrastrando) 9.dp else if (visibles) 6.5.dp else 0.dp, motion.bouncy(), label = "bolita")
    val actual = if (arrastrando) f else fraccion.coerceIn(0f, 1f)
    val segmentos = Reproductor.segmentos
    val capitulos = Reproductor.capitulos
    val densidad = LocalDensity.current
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(26.dp)
            .pointerInput(duracionMs) {
                detectTapGestures { o -> val x = (o.x / size.width).coerceIn(0f, 1f); onSoltar(x) }
            }
            .pointerInput(duracionMs) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> arrastrando = true; f = (o.x / size.width).coerceIn(0f, 1f); onArrastre(f) },
                    onDragEnd = { arrastrando = false; onSoltar(f) },
                    onDragCancel = { arrastrando = false },
                    onHorizontalDrag = { ch, d -> ch.consume(); f = (f + d / size.width).coerceIn(0f, 1f); onArrastre(f) },
                )
            },
        contentAlignment = Alignment.BottomStart,
    ) {
        val anchoPx = with(densidad) { maxWidth.toPx() }
        // Burbuja con el tiempo (y el capítulo, si el video tiene) mientras arrastras.
        if (arrastrando && duracionMs > 0) {
            val msArrastre = (f * duracionMs).toLong()
            val cap = capitulos.lastOrNull { it.ms <= msArrastre }?.titulo?.takeIf { it.isNotBlank() }
            val conCuadro = Reproductor.storyboard != null
            val anchoBurbuja = if (conCuadro) 172.dp else if (cap != null) 200.dp else 56.dp
            Column(
                Modifier
                    // La barra mide 26 dp: sin esto la burbuja de dos líneas quedaba cortada (se perdía el tiempo).
                    .wrapContentHeight(align = Alignment.Bottom, unbounded = true)
                    .offset { IntOffset((f * anchoPx - anchoBurbuja.toPx() / 2).roundToInt().coerceIn(0, (anchoPx - anchoBurbuja.toPx()).roundToInt().coerceAtLeast(0)), (-34).dp.roundToPx()) }
                    .widthIn(max = anchoBurbuja)
                    .clip(RoundedCornerShape(10.dp)).background(Color(0xE61A1B22)).padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // El cuadro del video en ese punto (como YouTube), sacado de la grilla de miniaturas.
                if (conCuadro) CuadroPrevio(msArrastre, Modifier.padding(top = 4.dp, bottom = 4.dp).fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)))
                if (cap != null) Text(cap, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Pal.Text.copy(alpha = 0.85f))
                Text(duracion(msArrastre).ifEmpty { "0:00" }, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        Canvas(Modifier.fillMaxWidth().height(20.dp)) {
            val h = alto.toPx()
            val y = size.height - h / 2f - (if (visibles || arrastrando) 6.dp.toPx() else 0f)
            val r = CornerRadius(h / 2f)
            fun tramo(desde: Float, hasta: Float, c: Color) {
                val a = (desde.coerceIn(0f, 1f) * size.width); val b = (hasta.coerceIn(0f, 1f) * size.width)
                if (b > a) drawRoundRect(c, Offset(a, y - h / 2f), Size(b - a, h), r)
            }
            tramo(0f, 1f, Color(0x40FFFFFF))
            tramo(0f, cargado, Color(0x66FFFFFF))
            if (duracionMs > 0) segmentos.forEach { s -> tramo(s.startMs.toFloat() / duracionMs, s.endMs.toFloat() / duracionMs, Pal.Ok.copy(alpha = 0.85f)) }
            // Partes opcionales (intro, cierre…): en amarillo suave; se saltan con el botón.
            if (duracionMs > 0) Reproductor.opcionales.forEach { s -> tramo(s.startMs.toFloat() / duracionMs, s.endMs.toFloat() / duracionMs, Color(0xB3F7E3B5)) }
            tramo(0f, actual, Pal.Sakura)
            // Capítulos: un cortecito en la barra donde empieza cada uno (como YouTube).
            if (duracionMs > 0) capitulos.drop(1).forEach { c ->
                val x = c.ms.toFloat() / duracionMs * size.width
                drawRect(Color.Black.copy(alpha = 0.85f), Offset(x - 1.dp.toPx(), y - h / 2f - 1f), Size(2.dp.toPx(), h + 2f))
            }
            val br = bolita.toPx()
            if (br > 0.5f) {
                drawCircle(Color(0x40F7CFE0), br * 1.8f, Offset(actual * size.width, y))
                drawCircle(Pal.Sakura, br, Offset(actual * size.width, y))
            }
        }
    }
}

/** Una opción de una pista (calidad, audio o subtítulo). */
internal data class Opcion(val nombre: String, val elegida: Boolean, val aplicar: () -> Unit)

/** Todo lo que se puede elegir del video que suena. Lo usan la hoja del teléfono y las opciones de la tele. */
internal class OpcionesVideo(val calidades: List<Opcion>, val audios: List<Opcion>, val subtitulos: List<Opcion>, val velocidades: List<Opcion>, val dormir: List<Opcion>, val hayTexto: Boolean)

private fun vel(v: Float) = (if (v % 1f == 0f) v.toInt().toString() else v.toString().replace('.', ',')) + "×" + if (v == 1f) " (normal)" else ""

@OptIn(UnstableApi::class)
internal fun opcionesDeVideo(p: androidx.media3.exoplayer.ExoPlayer, pistas: androidx.media3.common.Tracks): OpcionesVideo {
    val params = p.trackSelectionParameters
    // Calidad: una opción por altura.
    val grupoVideo = pistas.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
    // Una opción por calidad: altura, 60 fps y HDR (como YouTube: «1080p60 HDR»).
    fun esHdr(f: androidx.media3.common.Format) = f.colorInfo?.colorTransfer.let { it == C.COLOR_TRANSFER_ST2084 || it == C.COLOR_TRANSFER_HLG }
    fun nombre(f: androidx.media3.common.Format): String {
        val h = com.mochi.tube.data.Enlaces.calidad(f.width, f.height)
        return "${h}p" + (if (f.frameRate > 40f) "60" else "") + (if (esHdr(f)) " HDR" else "") +
            (if (h >= 2160) " 4K" else if (h >= 1440) " 2K" else "")
    }
    val alturas = grupoVideo.flatMap { g -> (0 until g.length).filter { g.isTrackSupported(it) }.map { i -> Triple(g.getTrackFormat(i), g, i) } }
        .filter { it.first.height > 0 }
        .sortedWith(compareByDescending<Triple<androidx.media3.common.Format, androidx.media3.common.Tracks.Group, Int>> { minOf(it.first.height, it.first.width) }
            .thenByDescending { it.first.frameRate }.thenByDescending { esHdr(it.first) }.thenByDescending { it.first.bitrate })
        .distinctBy { nombre(it.first) }
    val gruposVideo = grupoVideo.map { it.mediaTrackGroup }.toSet()
    val forzada = params.overrides.values.firstOrNull { it.type == C.TRACK_TYPE_VIDEO && it.mediaTrackGroup in gruposVideo }?.let { o -> nombre(o.mediaTrackGroup.getFormat(o.trackIndices.first())) }
    // La que se ve de verdad (en automática todas figuran elegidas; en directos la primera es la más baja).
    val sonando = p.videoFormat?.takeIf { it.height > 0 }?.let { nombre(it) }
    val calidades = listOf(Opcion(if (forzada == null && sonando != null) "Automática ($sonando)" else "Automática", forzada == null) {
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO).build()
    }) + alturas.map { (f, g, i) ->
        Opcion(nombre(f), forzada == nombre(f)) {
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i)).build()
        }
    }

    // Audio: una opción por idioma (original, doblajes).
    val grupoAudio = pistas.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
    val audios = grupoAudio.map { g ->
        val f = g.getTrackFormat(0)
        val nombre = f.label ?: f.labels.firstOrNull()?.value ?: f.language?.let { Pistas.nombreIdioma(it) + if (f.roleFlags and C.ROLE_FLAG_MAIN != 0) " (original)" else "" } ?: "Pista de audio"
        Opcion(nombre, g.isSelected) {
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, 0)).build()
        }
    }.distinctBy { it.nombre }

    // Subtítulos.
    val grupoTexto = pistas.groups.filter { it.type == C.TRACK_TYPE_TEXT }
    val textoApagado = params.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
    val subtitulos = listOf(Opcion("Desactivados", textoApagado || grupoTexto.none { it.isSelected }) {
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
    }) + grupoTexto.mapIndexed { n, g ->
        val f = g.getTrackFormat(0)
        val nombre = f.label ?: f.labels.firstOrNull()?.value ?: f.language?.let { Pistas.nombreIdioma(it) } ?: "Subtítulos ${n + 1}"
        Opcion(nombre, !textoApagado && g.isSelected) {
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, 0)).build()
        }
    }.sortedBy { it.nombre.contains("automátic") }

    val ahoraDormir = Reproductor.dormirA
    val dormirOpciones = listOf(
        Opcion("Desactivado", ahoraDormir == null) { Reproductor.dormir(null) },
        Opcion("Al terminar el video", ahoraDormir == -1L) { Reproductor.dormir(0) },
    ) + listOf(15, 30, 45, 60, 90).map { m -> Opcion("En $m minutos", false) { Reproductor.dormir(m) } }

    val velocidades = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).map { v -> Opcion(vel(v), Ajustes.velocidad == v) { Reproductor.velocidad(v) } }
    return OpcionesVideo(calidades, audios, subtitulos, velocidades, dormirOpciones, grupoTexto.isNotEmpty())
}

private fun opcionesLatencia() = listOf(
    0 to "Baja (lo más cerca del streamer)",
    1 to "Normal (la que pide YouTube)",
    2 to "Alta (más buffer, menos cortes)",
).map { (n, t) -> Opcion(t, Ajustes.latenciaVivo == n) { if (Ajustes.latenciaVivo != n) { Ajustes.cambiarLatenciaVivo(n); Reproductor.aplicarLatencia() } } }

/**
 * Hoja de abajo con los ajustes del video que suena, como lista (Calidad, Velocidad, Subtítulos, Pista de audio,
 * Volumen estable, Modo ambiente). Cada fila abre su página con las opciones; se cambia con un deslizamiento suave.
 */
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@OptIn(UnstableApi::class)
@Composable
private fun AjustesVideo(pantallaCompleta: Boolean, onCerrar: () -> Unit) {
    val p = Reproductor.player ?: return onCerrar()
    var version by remember { mutableIntStateOf(0) } // sube al elegir algo, para volver a leer las pistas
    var pagina by remember { mutableStateOf("") }
    val pistas = remember(version, p.currentTracks) { p.currentTracks }

    val o = opcionesDeVideo(p, pistas)
    val calidades = o.calidades; val audios = o.audios; val subtitulos = o.subtitulos; val velocidades = o.velocidades; val dormirOpciones = o.dormir

    ModalBottomSheet(onDismissRequest = onCerrar, containerColor = Color(0xFF141416), contentColor = Pal.Text,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        AnimatedContent(
            pagina,
            transitionSpec = {
                val ida = targetState != ""
                (androidx.compose.animation.slideInHorizontally(spring(dampingRatio = 0.85f, stiffness = 500f)) { if (ida) it / 3 else -it / 3 } + fadeIn()) togetherWith
                    (androidx.compose.animation.slideOutHorizontally(spring(dampingRatio = 0.85f, stiffness = 500f)) { if (ida) -it / 3 else it / 3 } + fadeOut())
            },
            label = "ajustes-video",
        ) { pag ->
            // Se puede desplazar: en horizontal la hoja es baja y las últimas opciones quedaban fuera.
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                fun elegir(o: Opcion) { o.aplicar(); version++; pagina = "" }
                when (pag) {
                    "calidad" -> PaginaOpciones("Calidad", calidades, { pagina = "" }, ::elegir,
                        nota = if (calidades.size <= 2) "YouTube dio una sola calidad para este video." else "Automática elige según tu conexión. El tope por defecto está en Ajustes › Reproducción.")
                    "velocidad" -> PaginaOpciones("Velocidad", velocidades, { pagina = "" }, ::elegir)
                    "subtitulos" -> {
                        PaginaOpciones("Subtítulos", subtitulos, { pagina = "" }, ::elegir, nota = if (!o.hayTexto) "Este video no tiene subtítulos." else null)
                        if (o.hayTexto) Column(Modifier.padding(horizontal = 22.dp, vertical = 8.dp)) { OpcionesSubtitulos() }
                    }
                    "latencia" -> PaginaOpciones("Latencia del directo", opcionesLatencia(), { pagina = "" }, ::elegir,
                        nota = "Baja va lo más cerca posible del streamer, pero necesita buena conexión: si se corta seguido, usa Normal o Alta. " +
                            "Alta va unos 30 s atrás con todo eso cargado, así aguanta cortes de red. El cambio vuelve a abrir el directo.")
                    "dormir" -> PaginaOpciones("Temporizador", dormirOpciones, { pagina = "" }, ::elegir,
                        nota = "Pausa el video a la hora elegida. Útil para dormirse viendo algo.")
                    "gestos" -> {
                        Row(Modifier.fillMaxWidth().clickable { pagina = "" }.heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(AppIcons.Back, "Volver", Modifier.padding(8.dp).size(20.dp), tint = Pal.Text)
                            Text("Control por gestos", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        }
                        FilaInterruptor(AppIcons.Sol, "Brillo y volumen", "En pantalla completa, desliza arriba o abajo por el borde izquierdo o derecho", Ajustes.gestosBrilloVolumen, Ajustes::cambiarGestosBrilloVolumen)
                        FilaInterruptor(AppIcons.Adelante, "Adelantar y retroceder", "Desliza a la derecha o a la izquierda sobre el video", Ajustes.gestosAdelantar, Ajustes::cambiarGestosAdelantar)
                        Text("Si los apagas, el doble toque para saltar sigue funcionando.", Modifier.padding(horizontal = 26.dp, vertical = 10.dp), color = Pal.Muted, fontSize = 12.sp, lineHeight = 16.sp)
                    }
                    "audio" -> PaginaOpciones("Pista de audio", audios, { pagina = "" }, ::elegir,
                        nota = "Por defecto suena el idioma original del creador, sin doblajes automáticos.")
                    else -> {
                        if (calidades.size > 1) FilaMenu(AppIcons.Calidad, "Calidad", (calidades.firstOrNull { it.elegida } ?: calidades.first()).nombre) { pagina = "calidad" }
                        if (!p.isCurrentMediaItemLive) FilaMenu(AppIcons.Velocidad, "Velocidad", vel(Ajustes.velocidad).substringBefore(" ")) { pagina = "velocidad" }
                        FilaMenu(AppIcons.Subtitulos, "Subtítulos", if (!o.hayTexto) "No hay" else (subtitulos.firstOrNull { it.elegida } ?: subtitulos.first()).nombre) { pagina = "subtitulos" }
                        if (audios.size > 1) FilaMenu(AppIcons.Audio, "Pista de audio", audios.firstOrNull { it.elegida }?.nombre ?: "Original") { pagina = "audio" }
                        if (p.isCurrentMediaItemLive) {
                            FilaMenu(AppIcons.Velocidad, "Latencia del directo", Ajustes.nombreLatencia) { pagina = "latencia" }
                            FilaInterruptor(AppIcons.Calidad, "Estadísticas", "Latencia con el streamer, buffer y conexión", Ajustes.estadisticasVivo, Ajustes::cambiarEstadisticasVivo)
                        }
                        FilaMenu(AppIcons.Luna, "Temporizador", textoDormir()) { pagina = "dormir" }
                        if (pantallaCompleta) FilaMenu(AppIcons.Candado, "Bloquear pantalla", "Evita toques sin querer") { Bloqueo.activo = true; onCerrar() }
                        if (!p.isCurrentMediaItemLive && !Reproductor.esShort) FilaInterruptor(AppIcons.Refresh, "Repetir video", "Vuelve a empezar al terminar", Reproductor.repetir) { Reproductor.cambiarRepetir(it) }
                        if (Reproductor.admiteVolumenEstable) FilaInterruptor(AppIcons.Estable, "Volumen estable", "Empareja lo fuerte y lo bajo", Ajustes.volumenEstable) {
                            Ajustes.cambiarVolumenEstable(it); Reproductor.aplicarVolumenEstable()
                        }
                        FilaInterruptor(AppIcons.Ambiente, "Modo ambiente", "Luz con los colores del video", Ajustes.modoAmbiente, Ajustes::cambiarModoAmbiente)
                        FilaMenu(AppIcons.Adelante, "Control por gestos", textoGestos()) { pagina = "gestos" }
                    }
                }
            }
        }
    }
}

/** Tamaño, fondo y altura: lo mismo en Ajustes y en el menú del video; se ve al momento. */
@Composable
internal fun OpcionesSubtitulos() = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Segmentado(EstiloSubtitulos.TAMANOS, Ajustes.subTamano, Ajustes::cambiarSubTamano, Modifier.fillMaxWidth())
    Segmentado(EstiloSubtitulos.FONDOS, Ajustes.subFondo, Ajustes::cambiarSubFondo, Modifier.fillMaxWidth())
    Segmentado(EstiloSubtitulos.ALTURAS, Ajustes.subAltura, Ajustes::cambiarSubAltura, Modifier.fillMaxWidth())
}

@Composable
private fun FilaMenu(icono: ImageVector, titulo: String, valor: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 22.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icono, null, Modifier.size(20.dp), tint = Pal.Text)
        Text(titulo, Modifier.padding(start = 16.dp).weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(valor, color = Pal.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp).widthIn(max = 190.dp))
        Icon(AppIcons.Derecha, null, Modifier.padding(start = 4.dp).size(18.dp), tint = Pal.Muted)
    }
}

@Composable
private fun FilaInterruptor(icono: ImageVector, titulo: String, sub: String, valor: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!valor) }.heightIn(min = 48.dp).padding(horizontal = 22.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icono, null, Modifier.size(20.dp), tint = Pal.Text)
        Column(Modifier.padding(start = 16.dp).weight(1f)) {
            Text(titulo, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, color = Pal.Muted, fontSize = 12.sp)
        }
        InterruptorMochy(valor, onChange)
    }
}

@Composable
private fun PaginaOpciones(titulo: String, opciones: List<Opcion>, onVolver: () -> Unit, onElegir: (Opcion) -> Unit, nota: String? = null) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onVolver).heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(AppIcons.Back, "Volver", Modifier.padding(8.dp).size(20.dp), tint = Pal.Text)
        Text(titulo, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
    Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
        opciones.forEach { o ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (o.elegida) Color(0x1FF7CFE0) else Color.Transparent)
                    .clickable { onElegir(o) }.heightIn(min = 46.dp).padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                    if (o.elegida) Box(Modifier.size(9.dp).clip(CircleShape).background(Pal.Sakura))
                }
                Text(o.nombre, Modifier.padding(start = 10.dp), fontSize = 15.sp, fontWeight = if (o.elegida) FontWeight.Bold else FontWeight.Normal,
                    color = if (o.elegida) Pal.Sakura else Pal.Text)
            }
        }
    }
    if (nota != null) Text(nota, Modifier.padding(horizontal = 26.dp, vertical = 10.dp), color = Pal.Muted, fontSize = 12.sp, lineHeight = 16.sp)
}

/** Resumen de «Control por gestos» para el menú: cuáles están prendidos. */
private fun textoGestos(): String = when {
    Ajustes.gestosBrilloVolumen && Ajustes.gestosAdelantar -> "Todos"
    Ajustes.gestosBrilloVolumen -> "Brillo y volumen"
    Ajustes.gestosAdelantar -> "Adelantar"
    else -> "Apagados"
}

/** Texto del temporizador para el menú: «Desactivado», «Al terminar» o «Faltan 23 min». */
@Composable
private fun textoDormir(): String {
    val a = Reproductor.dormirA ?: return "Desactivado"
    if (a < 0) return "Al terminar"
    var ahora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(a) { while (true) { ahora = System.currentTimeMillis(); delay(15_000) } }
    val min = ((a - ahora) / 60_000L).coerceAtLeast(0) + 1
    return "Faltan $min min"
}
