package com.mochi.tube.ui

import com.mochi.tube.data.intentar
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.em
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import com.mochi.tube.data.Ajustes
import com.mochi.tube.data.Ficha
import com.mochi.tube.data.Video
import com.mochi.tube.data.Yt
import com.mochi.tube.player.Reproductor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** El video de Media3 dentro de Compose. [controles] = false en la ventana flotante. */
@OptIn(UnstableApi::class)
@Composable
fun VistaVideo(modifier: Modifier, @Suppress("UNUSED_PARAMETER") controles: Boolean = false, rellenar: Boolean = false, textura: Boolean = false,
               /** Fondo transparente y sin ruedita (Shorts): hasta el primer cuadro se ve la miniatura de abajo, no negro. */
               transparente: Boolean = false, onVista: (PlayerView?) -> Unit = {}) {
    val player = Reproductor.player ?: Reproductor.asegurarPlayer()
    // [textura]: TextureView para lo que se anima (hoja, Shorts); SurfaceView (con HDR) en pantalla completa y flotante.
    androidx.compose.runtime.key(textura) { AndroidView(
        factory = { ctx ->
            (if (textura) android.view.LayoutInflater.from(ctx).inflate(com.mochi.tube.R.layout.vista_textura, null) as PlayerView else PlayerView(ctx)).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                setShowBuffering(if (transparente) PlayerView.SHOW_BUFFERING_NEVER else PlayerView.SHOW_BUFFERING_ALWAYS)
                if (transparente) setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                setShowNextButton(false); setShowPreviousButton(false)
                setShowSubtitleButton(true)
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setBackgroundColor(if (transparente) android.graphics.Color.TRANSPARENT else android.graphics.Color.BLACK)
                // Subtítulos legibles: letra blanca sobre una franja oscura suave, un poco más arriba del borde.
                subtitleView?.apply {
                    setApplyEmbeddedStyles(false)
                    setStyle(CaptionStyleCompat(android.graphics.Color.WHITE, 0xA6101018.toInt(), android.graphics.Color.TRANSPARENT,
                        CaptionStyleCompat.EDGE_TYPE_NONE, android.graphics.Color.BLACK, android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)))
                    setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * 1.08f)
                    setBottomPaddingFraction(0.07f)
                }
                this.player = player
                onVista(this)
            }
        },
        onRelease = { it.player = null; onVista(null) }, // suelta el reproductor (si no, retiene la pantalla vieja)
        update = { v ->
            v.resizeMode = if (rellenar) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
            v.player = player
            v.useController = false
        },
        modifier = if (transparente) modifier else modifier.background(Color.Black),
    ) }
}

/** Lo que necesitan las partes del video: la ficha (título, canal, sugeridos), qué sigue y el color de la miniatura. */
@Stable
class DatosVideo(
    val videoId: String,
    val ficha: Ficha?,
    val fichaFallo: Boolean,
    val reintentar: () -> Unit,
    val cambiarFicha: (Ficha) -> Unit,
    val siguiente: Video?,
    val auto: Siguiente?,
    val tint: Color,
)

/**
 * Carga la ficha del video que suena y arma la reproducción automática. Vive UNA sola vez (en la hoja), así la cuenta
 * regresiva no se duplica entre la hoja y la pantalla completa.
 */
@Composable
fun rememberDatosVideo(onOpen: (Video) -> Unit): DatosVideo? {
    val a = Reproductor.actual ?: return null
    // La ficha queda guardada mientras suena el mismo video: al reabrir desde el mini se ve al tiro.
    var ficha by remember(a.videoId) { mutableStateOf(FichaGuardada.de(a.videoId)) }
    var fichaFallo by remember(a.videoId) { mutableStateOf(false) }
    var fichaIntento by remember(a.videoId) { mutableStateOf(0) }
    var tint by remember { mutableStateOf(Color(0xFF3A3A40)) }
    LaunchedEffect(a.videoId, fichaIntento) {
        fichaFallo = false
        if (ficha != null && fichaIntento == 0) return@LaunchedEffect
        ficha = runCatching { Yt.ficha(a.videoId) }.getOrNull()
        ficha?.let { FichaGuardada.guardar(a.videoId, it) }
        fichaFallo = ficha == null
        ficha?.let {
            Reproductor.completarDatos(a.videoId, it.title, it.author)
            if (Reproductor.actual?.videoId == a.videoId) Reproductor.capitulos = com.mochi.tube.data.Enlaces.capitulos(it.description.orEmpty())
        }
    }
    // Color de la miniatura para teñir el fondo del reproductor.
    LaunchedEffect(a.thumb) { a.thumb?.let { com.mochi.tube.data.Imagenes.cargar(it) }?.let { tint = colorDe(it) } }
    // Lo que sigue al terminar: el próximo de la lista de la que vino, o el primer video normal de «A continuación».
    val deLista = com.mochi.tube.data.Enlaces.siguienteEnCola(com.mochi.tube.data.Cola.videos, a.videoId)
    val siguiente = com.mochi.tube.data.Cola.agregados.firstOrNull { it.id != a.videoId } ?: deLista ?: ficha?.suggestions.orEmpty().flatMap { it.items }
        .firstOrNull { it.kind == Video.Kind.VIDEO && !it.shorts && !it.live && !it.upcoming && it.id != a.videoId }
    val auto = rememberSiguienteAuto(siguiente, onOpen, if (deLista != null) com.mochi.tube.data.Cola.nombre else null)
    return DatosVideo(
        a.videoId, ficha, fichaFallo, { fichaIntento++ },
        { f -> ficha = f; FichaGuardada.guardar(a.videoId, f) }, siguiente, auto, tint,
    )
}

/** El video a pantalla completa (horizontal, o vertical si el video es vertical). */
@Composable
fun VideoPantallaCompleta(datos: DatosVideo, onPantallaCompleta: (Boolean) -> Unit, onMinimizar: () -> Unit, onSiguiente: (() -> Unit)? = null) {
    val a = Reproductor.actual ?: return
    val chat = com.mochi.tube.data.ChatVivo.abierto && com.mochi.tube.data.ChatVivo.videoId == a.videoId
    Row(Modifier.fillMaxSize().background(Color.Black)) {
    Box(Modifier.weight(1f).fillMaxHeight()) {
        VistaVideo(Modifier.fillMaxSize(), controles = false, rellenar = com.mochi.tube.ui.VistaZoom.activo)
        if (!Reproductor.cargando && Reproductor.error == null) ControlesVideo(true, datos.ficha?.title ?: a.title, onPantallaCompleta, onMinimizar, onSiguiente = onSiguiente)
        // Mientras carga o si falló, igual se puede salir de la pantalla completa sin buscar el gesto.
        else Box(Modifier.padding(20.dp)) { RoundIconButton(AppIcons.Back, "Salir de pantalla completa", { onPantallaCompleta(false) }, Color(0x4D000000), 40.dp) }
        EstadoSobreVideo(Modifier.align(Alignment.Center))
        AvisoSalto(Modifier.align(Alignment.TopCenter).padding(top = 20.dp))
        BotonSaltarParte(Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 72.dp))
        TarjetaSiguiente(datos.auto, Modifier.align(Alignment.BottomEnd).padding(24.dp))
    }
    // Chat en vivo al costado (un tercio), sin tapar el video: el video se achica un poco, como en YouTube.
    androidx.compose.animation.AnimatedVisibility(chat,
        enter = androidx.compose.animation.expandHorizontally() + fadeIn(), exit = androidx.compose.animation.shrinkHorizontally() + fadeOut()) {
        PanelChat(Modifier.fillMaxHeight().width(320.dp).windowInsetsPadding(WindowInsets.displayCutout), lateral = true)
    }
    }
}

/**
 * El video dentro de la hoja: en el mini es la miniatura que se mueve, abierto lleva los controles encima.
 * [controles] solo con la hoja abierta del todo.
 */
@Composable
fun ZonaVideo(
    controles: Boolean,
    onPantallaCompleta: (Boolean) -> Unit,
    onMinimizar: () -> Unit,
    onArrastreAbajo: (Float) -> Unit,
    onSoltarAbajo: (Float) -> Unit,
    onVista: (PlayerView?) -> Unit,
    onSiguiente: (() -> Unit)? = null,
) {
    val a = Reproductor.actual ?: return
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        VistaVideo(Modifier.fillMaxSize(), controles = false, textura = true, onVista = onVista)
        if (controles) {
            if (!Reproductor.cargando && Reproductor.error == null) ControlesVideo(false, a.title, onPantallaCompleta, onMinimizar, onArrastreAbajo = onArrastreAbajo, onSoltarAbajo = onSoltarAbajo, onSiguiente = onSiguiente)
            else Box(Modifier.padding(6.dp)) { RoundIconButton(AppIcons.Chevron, "Minimizar", onMinimizar, Color(0x4D000000), 40.dp) }
            EstadoSobreVideo(Modifier.align(Alignment.Center))
            AvisoSalto(Modifier.align(Alignment.TopCenter).padding(top = 10.dp))
            BotonSaltarParte(Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 60.dp))
        }
    }
}

/**
 * Fondo del reproductor abierto (estilo «Flagship» de Mochy): la miniatura muy desenfocada llenando la pantalla,
 * oscurecida hacia abajo; con modo ambiente, además, la luz con los colores del video.
 */
@Composable
fun FondoReproductor(datos: DatosVideo?, vista: PlayerView?) {
    val a = Reproductor.actual
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (a?.thumb != null && android.os.Build.VERSION.SDK_INT >= 31) {
            RedImagen(a.thumb, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.4f; scaleY = 1.4f; alpha = 0.7f }
                .blur(70.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Rectangle), anchoMax = 240, vacio = Color.Transparent)
        } else if (datos != null) Box(Modifier.fillMaxSize().background(datos.tint.copy(alpha = 0.35f)))
        val ambiente = if (Ajustes.modoAmbiente && !com.mochi.tube.data.Aparato.esTele) rememberAmbiente(vista) else null
        if (ambiente != null) LuzAmbiente(ambiente)
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.15f), 0.35f to Color.Black.copy(alpha = 0.45f), 1f to Color.Black.copy(alpha = 0.92f))))
    }
}

/**
 * Lo de abajo del video en la hoja abierta: título grande + insignia de calidad, canal, acciones, descripción,
 * comentarios y «A continuación». [altoArriba] deja libre el lugar del video. La lista, ya arriba de todo, también baja
 * la hoja (como en Mochy Music y YouTube).
 */
@Composable
fun CuerpoVideo(
    datos: DatosVideo,
    altoArriba: androidx.compose.ui.unit.Dp,
    onOpen: (Video) -> Unit,
    onCanal: (String, String) -> Unit,
    onMinimizar: () -> Unit,
    onArrastreAbajo: (Float) -> Unit,
    onSoltarAbajo: (Float) -> Unit,
    bajada: () -> Float,
) {
    val a = Reproductor.actual ?: return
    val conexion = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource) =
                if (bajada() > 0f && available.y < 0f && source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput) {
                    onArrastreAbajo(available.y); androidx.compose.ui.geometry.Offset(0f, available.y)
                } else androidx.compose.ui.geometry.Offset.Zero
            override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource) =
                if (available.y > 0f && source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput) {
                    onArrastreAbajo(available.y); androidx.compose.ui.geometry.Offset(0f, available.y)
                } else androidx.compose.ui.geometry.Offset.Zero
            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity =
                if (bajada() > 0f) { onSoltarAbajo(available.y); available } else androidx.compose.ui.unit.Velocity.Zero
        }
    }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val f = datos.ficha
    // Debajo del video: «A continuación» (lo que sugiere YouTube), «Del canal» y «Similares» (búsqueda por el título).
    var pestana by remember(a.videoId) { mutableStateOf(0) }
    var delCanal by remember(a.videoId) { mutableStateOf<List<Video>?>(null) }
    var similares by remember(a.videoId) { mutableStateOf<List<Video>?>(null) }
    // Pestaña que no cargó por un error (sin internet): muestra «Reintentar» en vez de «No encontré…».
    var falloPestana by remember(a.videoId) { mutableStateOf<Int?>(null) }
    var reintentoPestana by remember(a.videoId) { mutableStateOf(0) }
    LaunchedEffect(a.videoId, pestana, f?.channelId, reintentoPestana) {
        if (pestana == 1 && delCanal == null) {
            val id = f?.channelId ?: return@LaunchedEffect
            intentar { Yt.canal(id).firstOrNull()?.items.orEmpty() }
                .onSuccess { l -> delCanal = l.filter { it.id != a.videoId && it.kind == Video.Kind.VIDEO && !it.shorts } }
                .onFailure { falloPestana = 1 }
        }
        if (pestana == 2 && similares == null) {
            val t = f?.title?.takeIf { it.isNotBlank() } ?: a.title
            intentar { Yt.buscar(t).flatMap { it.items } }
                .onSuccess { l -> similares = l.filter { it.id != a.videoId && it.kind == Video.Kind.VIDEO && !it.shorts }.distinctBy { it.id ?: it.title } }
                .onFailure { falloPestana = 2 }
        }
    }
    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(altoArriba))
        // Con el chat abierto, el chat ocupa todo lo de abajo del video (como en YouTube).
        if (com.mochi.tube.data.ChatVivo.abierto && com.mochi.tube.data.ChatVivo.videoId == a.videoId) {
            PanelChat(Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp))
        } else {
        TarjetaSiguiente(datos.auto, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp))
        LazyColumn(
            Modifier.fillMaxSize().nestedScroll(conexion),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                // Título grande en negrita con la insignia de calidad (como «OPUS · 48 kHz» en Mochy), ♡ y ⌃ en círculos.
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(f?.title?.takeIf { it.isNotBlank() } ?: a.title, fontSize = 21.sp, fontWeight = FontWeight.Bold, lineHeight = 25.sp,
                            letterSpacing = (-0.04).em, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Reproductor.calidadActual?.takeIf { it.isNotBlank() }?.let { Insignia(it); Spacer(Modifier.width(8.dp)) }
                            val linea = listOfNotNull(f?.views, f?.date).filter { it.isNotBlank() }.joinToString(" · ")
                            if (linea.isNotBlank()) Text(linea, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    // (Para bajar el video está el ⌄ de los controles y el gesto de tirar hacia abajo: no hace falta otro botón.)
                }
            }
            item { Acciones(a.videoId, f) }
            item {
                CanalFila(f, a.author, onCanal = { id, n -> onCanal(id, n) }, onSuscribir = { si ->
                    val id = f?.channelId ?: return@CanalFila
                    scope.launch {
                        runCatching { Yt.suscribir(id, si) }
                            .onSuccess { datos.cambiarFicha(f.copy(subscribed = si)); toast(ctx, if (si) "Te suscribiste" else "Cancelaste la suscripción") }
                            .onFailure { toast(ctx, "No pude cambiar la suscripción. Prueba de nuevo.") }
                    }
                })
            }
            if (!f?.description.isNullOrBlank()) item { Descripcion(f!!.description!!) }
            // Capítulos (como en YouTube): el cuadro de ese momento, el título y el tiempo; tocar salta ahí.
            val caps = Reproductor.capitulos
            if (caps.size > 1) {
                item { TituloSeccion("Capítulos", Modifier.padding(top = 2.dp)) }
                item {
                    androidx.compose.foundation.lazy.LazyRow(Modifier.sangrado(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp)) {
                        items(caps.size) { i ->
                            val c = caps[i]
                            val src = remember { MutableInteractionSource() }
                            Column(Modifier.width(168.dp).aplastar(src, 0.95f).clickable(src, null) { Reproductor.player?.let { p -> p.seekTo(c.ms); p.play() } }) {
                                if (Reproductor.storyboard != null) CuadroPrevio(c.ms, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(esquinaFila)))
                                else Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(esquinaFila)).background(Pal.CardStrong))
                                Text(c.titulo, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    lineHeight = 17.sp, modifier = Modifier.padding(top = 7.dp))
                                Text(duracion(c.ms).ifEmpty { "0:00" }, fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f))
                            }
                        }
                    }
                }
            }
            // Directos: el chat en vivo (como en YouTube, va antes que los comentarios).
            if (f?.raw?.isLive == true) item(key = "chat") { TarjetaChat(a.videoId) }
            f?.commentsKey?.let { clave -> item { TarjetaComentarios(a.videoId, clave) } }
            if (Reproductor.segmentos.isNotEmpty()) item {
                Text(
                    "SponsorBlock: ${Reproductor.segmentos.size} ${if (Reproductor.segmentos.size == 1) "parte marcada" else "partes marcadas"} para saltar",
                    color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp,
                )
            }
            // La cola que armaste con «Reproducir a continuación» (se puede quitar cada uno).
            val enCola = com.mochi.tube.data.Cola.agregados.filter { it.id != a.videoId }
            if (enCola.isNotEmpty()) {
                item { TituloSeccion("En cola · ${enCola.size}", Modifier.padding(top = 6.dp)) }
                items(enCola, key = { "cola-" + (it.id ?: it.title) }) { v ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { FilaVideo(v) { onOpen(it) } }
                        RoundIconButton(AppIcons.Close, "Quitar de la cola", { com.mochi.tube.data.Cola.quitar(v.id) }, Color.Transparent, 40.dp)
                    }
                }
            }
            val sugeridos = f?.suggestions.orEmpty().flatMap { it.items }.distinctBy { it.id ?: it.playlistId ?: it.title }
            if (sugeridos.isNotEmpty()) {
                item(key = "pestanas") {
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        BandejaChips(listOf("A continuación", "Del canal", "Similares"), pestana, { pestana = it }, Modifier.weight(1f))
                        if (!Reproductor.esShort && Reproductor.player?.isCurrentMediaItemLive != true) {
                            val on = Reproductor.repetir
                            Box(
                                Modifier.padding(start = 8.dp).size(44.dp).clip(CircleShape)
                                    .background(if (on) Color.White else Color(0xFF0E0E10)).border(1.dp, Pal.Border, CircleShape)
                                    .clickable { Reproductor.cambiarRepetir(!on); android.widget.Toast.makeText(ctx, if (!on) "Se repetirá este video" else "Repetir apagado", android.widget.Toast.LENGTH_SHORT).show() },
                                contentAlignment = Alignment.Center,
                            ) { Icon(AppIcons.Repetir, "Repetir video", Modifier.size(20.dp), tint = if (on) Color.Black else Color.White) }
                        }
                    }
                }
                val lista = when (pestana) { 1 -> delCanal; 2 -> similares; else -> sugeridos }
                when {
                    lista == null && falloPestana == pestana -> item(key = "fallo-$pestana") {
                        EmptyNote("No pude cargar estos videos", "Revisa la conexión y prueba de nuevo.") {
                            GhostButton("Reintentar", AppIcons.Refresh, { falloPestana = null; reintentoPestana++ })
                        }
                    }
                    lista == null -> item(key = "cargando-$pestana") { Cargando() }
                    lista.isEmpty() -> item(key = "vacio-$pestana") {
                        Text(if (pestana == 1) "No encontré más videos del canal" else "No encontré videos parecidos", color = Color.White.copy(alpha = 0.55f), fontSize = 13.sp)
                    }
                    else -> items(lista, key = { "$pestana-" + (it.id ?: it.playlistId ?: it.title) }) { v -> FilaVideo(v) { onOpen(it) } }
                }
            } else if (f == null && datos.fichaFallo) item {
                EmptyNote("No pude traer los datos del video", "Revisa la conexión y prueba de nuevo.") {
                    GhostButton("Reintentar", AppIcons.Refresh, datos.reintentar)
                }
            } else if (f == null) item { Cargando() }
        }
        }
    }
}

/** Insignia con borde, como la de formato de audio de Mochy («1080p60»). */
@Composable
fun Insignia(texto: String) {
    Text(
        texto, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.85f), maxLines = 1,
        modifier = Modifier.border(1.2.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(7.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** Botón redondo de vidrio (♡, ⌃ del reproductor de Mochy). */
@Composable
fun CirculoVidrio(icono: ImageVector, nombre: String, onClick: () -> Unit, activo: Boolean = false) {
    val src = remember { MutableInteractionSource() }
    Box(
        Modifier.size(42.dp).aplastar(src).clip(CircleShape).background(if (activo) Color.White else Color.White.copy(alpha = 0.16f))
            .clickable(src, null, onClick = onClick).semantics { contentDescription = nombre },
        contentAlignment = Alignment.Center,
    ) { Icon(icono, null, Modifier.size(19.dp), tint = if (activo) Color.Black else Color.White) }
}

/**
 * Lo que se ve en el mini reproductor (la miniatura la pone la hoja a la izquierda): título en negrita, canal,
 * ▶/⏸ que cambia con un «pop» y ⏭ para el siguiente. Cada botón muestra un círculo de luz al apretarlo.
 */
@Composable
fun MiniContenido(onSiguiente: (() -> Unit)?) {
    val a = Reproductor.actual ?: return
    var progreso by remember { mutableStateOf(0f) }
    val alaVista = rememberAlaVista()
    LaunchedEffect(a.videoId) {
        while (true) {
            if (alaVista()) Reproductor.player?.let { p -> progreso = if (p.duration > 0 && !p.isCurrentMediaItemLive) (p.currentPosition.toFloat() / p.duration).coerceIn(0f, 1f) else 0f }
            delay(1000)
        }
    }
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize().padding(start = 8.dp + 86.dp + 12.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(a.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, letterSpacing = (-0.04).em)
                Text(a.author, fontSize = 13.sp, color = Pal.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BotonMini(if (Reproductor.reproduciendo) "Pausa" else "Reproducir", { Reproductor.alternar() }) {
                androidx.compose.animation.AnimatedContent(Reproductor.reproduciendo, transitionSpec = {
                    (fadeIn(tween(160)) + androidx.compose.animation.scaleIn(tween(220), initialScale = 0.6f)) togetherWith
                        (fadeOut(tween(120)) + androidx.compose.animation.scaleOut(tween(160), targetScale = 0.6f))
                }, label = "playpausa") { r -> Icon(if (r) AppIcons.PausaGrande else AppIcons.PlayGrande, null, Modifier.size(21.dp), tint = Color.White) }
            }
            if (onSiguiente != null) BotonMini("Siguiente", onSiguiente) { Icon(AppIcons.SiguienteLleno, null, Modifier.size(22.dp), tint = Color.White) }
        }
        if (progreso > 0f) Box(Modifier.align(Alignment.BottomStart).padding(horizontal = 18.dp).fillMaxWidth().height(2.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))) {
            Box(Modifier.fillMaxWidth(progreso).fillMaxSize().background(Color.White.copy(alpha = 0.7f)))
        }
    }
}

@Composable
private fun BotonMini(nombre: String, onClick: () -> Unit, icono: @Composable () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val apretado by src.collectIsPressedAsState()
    val luz by animateFloatAsState(if (apretado) 1f else 0f, tween(if (apretado) 60 else 260), label = "luzmini")
    Box(
        Modifier.size(44.dp).aplastar(src, 0.85f).clip(CircleShape).background(Pal.Luz.copy(alpha = 0.1f * luz))
            .clickable(src, null, onClick = onClick).semantics { contentDescription = nombre },
        contentAlignment = Alignment.Center,
    ) { icono() }
}

@Composable
private fun EstadoSobreVideo(modifier: Modifier) {
    val err = Reproductor.error
    when {
        err != null -> Surface(
            onClick = { Reproductor.reintentar() }, shape = RoundedCornerShape(18.dp), color = Color(0xD9141416),
            modifier = modifier.padding(24.dp),
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                // Con letra grande el mensaje no puede tapar «Reintentar»: máximo 3 líneas.
                Text(err, textAlign = TextAlign.Center, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text("Reintentar", color = Pal.Sakura, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
        // La ruedita del sistema (la misma que muestra el video al cargar), así nunca hay dos a la vez.
        Reproductor.cargando -> AndroidView({ android.widget.ProgressBar(it) }, modifier.size(48.dp))
    }
}

/** «Salteé Patrocinios» durante 2,5 s cuando SponsorBlock salta algo. */
@Composable
private fun AvisoSalto(modifier: Modifier) {
    val s = Reproductor.salto
    // Se guía por la hora del salto: al girar o volver a la app no reaparece ni queda pegado.
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(s) {
        val falta = if (s == null) 0L else 2500L - (System.currentTimeMillis() - s.second)
        if (falta > 0) { visible = true; delay(falta) }
        visible = false
    }
    AnimatedVisibility(visible, modifier, enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it }) {
        Row(
            Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xD9141416)).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcons.Skip, null, Modifier.size(14.dp), tint = Pal.Sakura)
            Text("Saltado: ${s?.first ?: ""}", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun Acciones(videoId: String, f: Ficha?) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // 0 nada, 1 me gusta, 2 no me gusta (como YouTube: uno saca al otro).
    var estado by remember(videoId, f) { mutableStateOf(f?.likeStatus ?: 0) }
    var guardar by remember { mutableStateOf(false) }
    fun cambiar(nuevo: Int) {
        if (!Yt.conCuenta()) { toast(ctx, "Vincula tu cuenta en Biblioteca para calificar videos"); return }
        val antes = estado; estado = nuevo
        scope.launch {
            runCatching {
                when {
                    nuevo == 1 -> Yt.meGusta(videoId, true)
                    nuevo == 2 -> Yt.noMeGusta(videoId, true)
                    antes == 1 -> Yt.meGusta(videoId, false)
                    antes == 2 -> Yt.noMeGusta(videoId, false)
                }
            }.onSuccess { FichaGuardada.cambiar(videoId) { it.copy(likeStatus = nuevo) } }
                .onFailure { estado = antes; toast(ctx, "No pude guardarlo. Prueba de nuevo.") }
        }
    }
    // Con los números de «Me gusta» y «No me gusta» la fila no entra en un teléfono común («Guardar» quedaba cortado):
    // bajo 400 dp de ancho útil, Compartir y Guardar van solo con ícono.
    val compacta = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp /
        androidx.compose.ui.platform.LocalDensity.current.fontScale < 400f
    PillRow {
        GhostButton(f?.likes?.takeIf { it.isNotBlank() } ?: "Me gusta", AppIcons.Like, { cambiar(if (estado == 1) 0 else 1) },
            selected = estado == 1, label = "Me gusta")
        // El número de «No me gusta» (Return YouTube Dislike), siempre: con letra grande se achican Compartir y Guardar.
        var dislikes by remember(videoId) { mutableStateOf<Long?>(null) }
        LaunchedEffect(videoId) { dislikes = com.mochi.tube.data.Dislikes.de(videoId) }
        GhostButton(dislikes?.let { com.mochi.tube.data.Dislikes.corto(it) }, AppIcons.NoMeGusta,
            { cambiar(if (estado == 2) 0 else 2) }, selected = estado == 2, label = "No me gusta")
        GhostButton(if (compacta) null else "Compartir", AppIcons.Share, {
            val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "https://youtu.be/$videoId")
            ctx.startActivity(Intent.createChooser(i, "Compartir video"))
        }, label = "Compartir")
        GhostButton(if (compacta) null else "Guardar", AppIcons.Guardar, {
            if (!Yt.conCuenta()) toast(ctx, "Vincula tu cuenta en Biblioteca para guardar videos") else guardar = true
        }, label = "Guardar")
    }
    if (guardar) GuardarEnLista(videoId) { guardar = false }
}

/** Hoja para guardar el video en «Ver más tarde» o en tus listas (tocar agrega o saca). */
@kotlin.OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun GuardarEnLista(videoId: String, onCerrar: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var listas by remember { mutableStateOf<List<Yt.ListaGuardar>?>(null) }
    var fallo by remember { mutableStateOf(false) }
    LaunchedEffect(videoId) {
        listas = runCatching { Yt.listasPara(videoId) }.onFailure { fallo = true }.getOrNull()
    }
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onCerrar, containerColor = Color(0xFF141416), contentColor = Pal.Text) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text("Guardar en…", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp))
            val l = listas
            when {
                fallo -> Text("No pude traer tus listas. Prueba de nuevo en un ratito.", color = Pal.Muted, fontSize = 13.sp, modifier = Modifier.padding(22.dp))
                l == null -> Cargando()
                l.isEmpty() -> Text("Todavía no tienes listas.", color = Pal.Muted, fontSize = 13.sp, modifier = Modifier.padding(22.dp))
                else -> Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    l.forEach { lista ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                val si = !lista.tiene
                                listas = l.map { if (it.id == lista.id) it.copy(tiene = si) else it }
                                scope.launch {
                                    runCatching { Yt.guardarEn(lista.id, videoId, si) }
                                        .onSuccess { toast(ctx, if (si) "Guardado en «${lista.nombre}»" else "Lo saqué de «${lista.nombre}»") }
                                        .onFailure { listas = listas?.map { if (it.id == lista.id) it.copy(tiene = !si) else it }; toast(ctx, "No pude cambiar la lista. Prueba de nuevo.") }
                                }
                            }.padding(horizontal = 22.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(if (lista.tiene) AppIcons.GuardadoLleno else AppIcons.Guardar, null, Modifier.size(22.dp), tint = if (lista.tiene) Pal.Sakura else Pal.Text)
                            Text(lista.nombre, Modifier.padding(start = 16.dp).weight(1f), fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun CanalFila(f: Ficha?, autor: String, onCanal: (String, String) -> Unit, onSuscribir: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    GlassCard(Modifier.fillMaxWidth(), radius = 22.dp, onClick = f?.channelId?.let { id -> { onCanal(id, f.author.ifBlank { autor }) } }) {
        @Composable fun Boton(m: Modifier = Modifier) {
            val ff = f ?: return
            if (ff.channelId == null) return
            if (ff.subscribed) GhostButton("Suscrito", null, { onSuscribir(false) }, m, selected = true)
            else PrimaryButton("Suscribirme", null, {
                if (!Yt.conCuenta()) toast(ctx, "Vincula tu cuenta en Biblioteca para suscribirte") else onSuscribir(true)
            }, m)
        }
        // Con letra o pantalla grandes el botón se come el nombre del canal («ja…»): entonces va abajo, a lo ancho.
        androidx.compose.foundation.layout.BoxWithConstraints {
            val apilado = maxWidth / androidx.compose.ui.platform.LocalDensity.current.fontScale < 270.dp
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    RedImagen(f?.authorImage, Modifier.size(44.dp).clip(CircleShape), anchoMax = 200)
                    Column(Modifier.weight(1f)) {
                        Text(f?.author?.ifBlank { null } ?: autor, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        f?.subscribers?.takeIf { it.isNotBlank() }?.let { Text(suscriptores(it), color = Pal.Muted, fontSize = 12.sp, maxLines = 2, lineHeight = 15.sp, overflow = TextOverflow.Ellipsis) }
                    }
                    if (!apilado) Boton()
                }
                if (apilado) Boton(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Descripcion(texto: String) {
    val ctx = LocalContext.current
    var abierta by remember(texto) { mutableStateOf(false) }
    // Tiempos («00:05») y enlaces tocables: un tiempo salta a ese punto; un enlace de YouTube se abre acá mismo
    // (respetando su «t=»); los otros, en el navegador.
    val conEnlaces = remember(texto) {
        androidx.compose.ui.text.buildAnnotatedString {
            append(texto)
            val estilo = androidx.compose.ui.text.TextLinkStyles(androidx.compose.ui.text.SpanStyle(color = Pal.Sakura, fontWeight = FontWeight.SemiBold))
            com.mochi.tube.data.Enlaces.tramos(texto).forEach { t ->
                addLink(androidx.compose.ui.text.LinkAnnotation.Clickable(t.url ?: "t${t.ms}", estilo) {
                    val ms = t.ms; val url = t.url
                    when {
                        ms != null -> Reproductor.player?.let { p -> p.seekTo(ms); p.play() }
                        url != null -> {
                            val id = com.mochi.tube.data.Enlaces.idDeVideo(url)
                            if (id != null) Reproductor.abrir(id, "", "", "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                                inicioMs = com.mochi.tube.data.Enlaces.segundoInicial(url) * 1000L)
                            else runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        }
                    }
                }, t.desde, t.hasta)
            }
        }
    }
    GlassCard(Modifier.fillMaxWidth(), radius = 20.dp, onClick = { abierta = !abierta }) {
        Column(Modifier.padding(14.dp)) {
            Text(conEnlaces, fontSize = 13.sp, lineHeight = 19.sp, color = Pal.Text.copy(alpha = 0.9f),
                maxLines = if (abierta) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
            Text(if (abierta) "Ver menos" else "Ver más", color = Pal.Sakura, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

/**
 * Vincular la cuenta de Google con un código, como en la tele (no se escribe la contraseña en la app): YouTube da un
 * código y lo ponés en yt.be/activate desde el navegador del teléfono, ya con tu cuenta abierta.
 */
@Composable
fun VincularDialog(onListo: () -> Unit, onCerrar: () -> Unit) {
    val ctx = LocalContext.current
    var codigo by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        runCatching {
            Yt.vincular().collect { c -> if (c == null) { onListo(); return@collect } else codigo = c }
        }.onFailure { error = true }
    }
    Dialog(onDismissRequest = onCerrar) {
        Surface(shape = RoundedCornerShape(28.dp), color = Color(0xF21A1B22), border = androidx.compose.foundation.BorderStroke(1.dp, Pal.Border)) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Vincular cuenta", style = MaterialTheme.typography.headlineSmall)
                when {
                    error -> Text("YouTube no dio un código ahora. Prueba de nuevo en un ratito.", color = Pal.Muted, textAlign = TextAlign.Center, fontSize = 14.sp)
                    codigo == null -> CircularProgressIndicator(color = Pal.Sakura, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
                    else -> {
                        Text("1. Toca «Copiar y abrir».\n2. En la página, elige tu cuenta y pega el código.\n3. Vuelve acá: entra sola.",
                            color = Pal.Muted, fontSize = 13.5.sp, lineHeight = 20.sp)
                        Text(codigo!!, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = Pal.Sakura, letterSpacing = 3.sp,
                            modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Pal.CardStrong).padding(horizontal = 18.dp, vertical = 10.dp))
                        PrimaryButton("Copiar y abrir", null, {
                            (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("código", codigo))
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://yt.be/activate"))) }
                        }, Modifier.fillMaxWidth())
                    }
                }
                Text("Cancelar", color = Pal.Muted, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onCerrar).padding(10.dp))
            }
        }
    }
}

/**
 * Modo ambiente: copia el cuadro del video en chiquito (32×18) una vez por segundo y lo dibuja agrandado y difuminado
 * detrás del reproductor, como una luz con los colores del video que se derrama sobre la página.
 */
@Composable
private fun rememberAmbiente(vista: PlayerView?): androidx.compose.ui.graphics.ImageBitmap? {
    var cuadro by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    val alaVista = rememberAlaVista()
    LaunchedEffect(vista) {
        val sv0 = vista?.videoSurfaceView ?: return@LaunchedEffect
        (sv0 as? android.view.TextureView)?.let { tv ->
            while (true) {
                if (alaVista() && Reproductor.reproduciendo && tv.isAvailable && tv.width > 0) {
                    tv.getBitmap(32, 18)?.let { cuadro = it.asImageBitmap() }
                    delay(1000)
                } else delay(500)
            }
        }
        val sv = sv0 as? android.view.SurfaceView ?: return@LaunchedEffect
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        while (true) {
            if (alaVista() && Reproductor.reproduciendo && sv.holder.surface?.isValid == true && sv.width > 0) {
                val bmp = android.graphics.Bitmap.createBitmap(32, 18, android.graphics.Bitmap.Config.ARGB_8888)
                val listo = kotlinx.coroutines.CompletableDeferred<Boolean>()
                runCatching {
                    android.view.PixelCopy.request(sv, bmp, { r -> listo.complete(r == android.view.PixelCopy.SUCCESS) }, handler)
                }.onFailure { listo.complete(false) }
                if (listo.await()) cuadro = bmp.asImageBitmap()
                delay(1000)
            } else delay(500)
        }
    }
    return cuadro
}

@Composable
private fun LuzAmbiente(cuadro: androidx.compose.ui.graphics.ImageBitmap) {
    androidx.compose.animation.Crossfade(cuadro, animationSpec = androidx.compose.animation.core.tween(900), label = "ambiente") { img ->
        androidx.compose.foundation.Canvas(
            Modifier.fillMaxWidth().height(460.dp)
                .then(if (android.os.Build.VERSION.SDK_INT >= 31) Modifier.blur(48.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded) else Modifier)
                .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen },
        ) {
            drawImage(
                img, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), (size.height * 0.85f).toInt()),
                alpha = 0.75f, filterQuality = androidx.compose.ui.graphics.FilterQuality.Low,
            )
            // Se apaga hacia abajo.
            drawRect(
                androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Black, 0.45f to Color.Black, 1f to Color.Transparent),
                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
            )
        }
    }
}

/** «6.75 M de suscriptores» no entra al lado del botón: queda «6,75 M suscriptores». */
internal fun suscriptores(s: String): String =
    s.replace(" de suscriptores", " suscriptores").replace(Regex("""(\d)\.(\d{1,2})(?=\s*(?:M|K|k|mil)\b)""")) { "${it.groupValues[1]},${it.groupValues[2]}" }

/** Cuenta regresiva de la reproducción automática: [video] a abrir, segundos que [falta], [cancelar]. */
class Siguiente(val video: Video, val falta: Int, val ver: () -> Unit, val cancelar: () -> Unit, val lista: String?)

/**
 * Reproducción automática: al terminar el video cuenta 5 s y abre el primero de «A continuación». Vive en la pantalla del
 * video (no en la lista), así sigue contando aunque la lista esté bajada. Null si no corresponde.
 */
@Composable
private fun rememberSiguienteAuto(siguiente: Video?, onOpen: (Video) -> Unit, lista: String? = null): Siguiente? {
    val a = Reproductor.actual ?: return null
    var cancelado by remember(a.videoId) { mutableStateOf(false) }
    val activo = Reproductor.terminado && Ajustes.autoplay && siguiente != null && !cancelado && !Reproductor.esShort && !Reproductor.dormidoAlTerminar
    var falta by remember(a.videoId) { mutableStateOf(5) }
    LaunchedEffect(activo, siguiente?.id) {
        if (!activo || siguiente == null) return@LaunchedEffect
        falta = 5
        while (falta > 0) { delay(1000); falta-- }
        onOpen(siguiente)
    }
    return if (activo && siguiente != null) Siguiente(siguiente, falta, { onOpen(siguiente) }, { cancelado = true }, lista) else null
}

/** Tarjetita «A continuación en 5 s» con la miniatura: tocarla abre el video ya; «Cancelar» la saca. */
@Composable
private fun TarjetaSiguiente(s: Siguiente?, modifier: Modifier) {
    var ultimo by remember { mutableStateOf(s) }
    if (s != null) ultimo = s
    AnimatedVisibility(s != null, modifier, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
        val x = s ?: ultimo ?: return@AnimatedVisibility
        val v = x.video
        Surface(onClick = x.ver, shape = RoundedCornerShape(16.dp), color = Color(0xEB1C1C1F),
            border = androidx.compose.foundation.BorderStroke(1.dp, Pal.Border),
            modifier = Modifier.widthIn(max = 420.dp).semantics { contentDescription = "Ver ahora: ${v.title}" }) {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(72.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp))) { RedImagen(v.thumb, Modifier.fillMaxSize(), anchoMax = 320) }
                Column(Modifier.padding(horizontal = 10.dp).weight(1f)) {
                    Text(if (x.lista != null) "En ${x.falta} s · ${x.lista}" else "A continuación en ${x.falta} s", color = Pal.Sakura, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(v.title, fontSize = 12.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 16.sp)
                }
                Text("Cancelar", color = Pal.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = x.cancelar).padding(8.dp))
            }
        }
    }
}

/** La última ficha cargada (una sola, la del video que suena), para no pedirla de nuevo al reabrir la hoja. */
private object FichaGuardada {
    private var id: String? = null
    private var ficha: Ficha? = null
    fun de(videoId: String): Ficha? = if (id == videoId) ficha else null
    fun guardar(videoId: String, f: Ficha) { id = videoId; ficha = f }
    /** Me gusta o suscripción cambiados: la copia guardada también, para que al reabrir no vuelva lo viejo. */
    fun cambiar(videoId: String, cambio: (Ficha) -> Ficha) { if (id == videoId) ficha = ficha?.let(cambio) }
}

// ------------------------------------------------------------ Comentarios (leer, escribir y responder)

/** Lo ya cargado de los comentarios del video que suena (no se vuelve a pedir al reabrir la hoja). */
internal object ComentariosGuardados {
    var id: String? = null
    val items = androidx.compose.runtime.mutableStateListOf<com.mochi.tube.data.Comentario>()
    /** Respuestas que escribiste tú, por id del comentario (se muestran aunque YouTube tarde en listarlas). */
    val propias = androidx.compose.runtime.mutableStateMapOf<String, List<com.mochi.tube.data.Comentario>>()
    var siguiente: String? = null
    var fallo by mutableStateOf(false)
    var cargando by mutableStateOf(false)
    var empezado = false

    suspend fun primera(videoId: String, clave: String) {
        if (id == videoId && empezado) return
        id = videoId; items.clear(); propias.clear(); siguiente = null; fallo = false; empezado = true
        pedir(clave)
    }

    suspend fun mas() { siguiente?.let { pedir(it) } }

    /** De qué video es el pedido en curso: si cambiaste de video, la respuesta vieja se descarta. */
    private var pidiendoPara: String? = null

    private suspend fun pedir(clave: String) {
        val para = id
        if (cargando && pidiendoPara == para) return
        cargando = true; pidiendoPara = para; fallo = false
        try {
            val p = intentar { Yt.comentarios(clave) }.getOrNull()
            if (id != para) return // llegaron los comentarios de un video que ya no estás viendo
            if (p == null) fallo = true else { items.addAll(p.items.filter { n -> items.none { it.id == n.id } }); siguiente = p.siguiente }
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            if (id == para && items.isEmpty()) empezado = false // se vuelven a pedir al volver a este video
            throw e
        } finally {
            if (pidiendoPara == para) { cargando = false; pidiendoPara = null }
        }
    }
}

/** Tarjeta «Comentarios» debajo de la descripción con el primero de muestra; tocarla abre la hoja con todos. */
@Composable
private fun TarjetaComentarios(videoId: String, clave: String) {
    var hoja by remember { mutableStateOf(false) }
    var escribir by remember { mutableStateOf(false) }
    LaunchedEffect(videoId) { ComentariosGuardados.primera(videoId, clave) }
    val c = ComentariosGuardados
    val primero = c.items.firstOrNull()
    GlassCard(Modifier.fillMaxWidth(), radius = 20.dp, onClick = { hoja = true }) {
        Column(Modifier.padding(14.dp)) {
            Text("Comentarios", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            when {
                primero != null -> Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    RedImagen(primero.foto, Modifier.size(26.dp).clip(CircleShape), anchoMax = 120)
                    Text(primero.texto, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        color = Pal.Text.copy(alpha = 0.9f), modifier = Modifier.padding(start = 10.dp))
                }
                c.fallo -> Text("No pude traer los comentarios. Toca para reintentar.", color = Pal.Muted, fontSize = 12.5.sp, modifier = Modifier.padding(top = 6.dp))
                c.cargando -> Text("Cargando…", color = Pal.Muted, fontSize = 12.5.sp, modifier = Modifier.padding(top = 6.dp))
                else -> Text("Todavía no hay comentarios.", color = Pal.Muted, fontSize = 12.5.sp, modifier = Modifier.padding(top = 6.dp))
            }
            // «Agrega un comentario…»: abre la hoja con el teclado listo.
            Text("Agrega un comentario…", color = Pal.Muted, fontSize = 13.sp,
                modifier = Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF232326)).clickable { escribir = true; hoja = true }.padding(horizontal = 14.dp, vertical = 11.dp))
        }
    }
    if (hoja) HojaComentarios(videoId, clave, enfocar = escribir) { hoja = false; escribir = false }
}

@kotlin.OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun HojaComentarios(videoId: String, clave: String, enfocar: Boolean = false, onCerrar: () -> Unit) {
    val c = ComentariosGuardados
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    // Escribir: el texto, a quién respondes (null = comentario nuevo) y si se está enviando.
    var texto by remember { mutableStateOf("") }
    var respondiendo by remember { mutableStateOf<com.mochi.tube.data.Comentario?>(null) }
    var enviando by remember { mutableStateOf(false) }
    var estadoArriba by remember { mutableStateOf(false) }
    val foco = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(enfocar) { if (enfocar) { kotlinx.coroutines.delay(350); runCatching { foco.requestFocus() } } }
    fun enviar() {
        val t = texto.trim()
        val padre = respondiendo
        if (t.isEmpty() || enviando) return
        enviando = true
        scope.launch {
            val error = Yt.comentar(videoId, t, padre?.id)
            enviando = false
            if (error != null) { toast(ctx, error); return@launch }
            val mio = com.mochi.tube.data.Comentario("propio-" + System.nanoTime(), t, "Tú", null, "Ahora", null, null, null)
            if (padre == null) { c.items.add(0, mio); estadoArriba = true }
            else c.propias[padre.id] = c.propias[padre.id].orEmpty() + mio
            texto = ""; respondiendo = null
            toast(ctx, if (padre == null) "Comentario publicado" else "Respuesta publicada")
        }
    }
    val estado = androidx.compose.foundation.lazy.rememberLazyListState()
    // También al abrirla desde un Short: si lo guardado es de otro video, se piden los de este.
    LaunchedEffect(videoId) { if (c.id != videoId || c.items.isEmpty()) { c.empezado = false; c.primera(videoId, clave) } }
    // Página siguiente al llegar abajo.
    LaunchedEffect(estado) {
        androidx.compose.runtime.snapshotFlow { estado.layoutInfo.let { (it.visibleItemsInfo.lastOrNull()?.index ?: 0) >= it.totalItemsCount - 3 } }
            .collect { if (it && c.siguiente != null && !c.cargando) c.mas() }
    }
    LaunchedEffect(estadoArriba) { if (estadoArriba) { estado.animateScrollToItem(0); estadoArriba = false } }
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onCerrar, containerColor = Color(0xFF141416), contentColor = Pal.Text,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = enfocar)) {
        Text("Comentarios", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
        LazyColumn(state = estado, modifier = Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 560.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items(c.items, key = { it.id }) { k -> FilaComentario(k, onResponder = { respondiendo = it; runCatching { foco.requestFocus() } }) }
            when {
                c.cargando -> item { Cargando() }
                c.fallo -> item { GhostButton("No cargaron · Reintentar", AppIcons.Refresh, { scope.launch { if (c.items.isEmpty()) { c.empezado = false; c.primera(videoId, clave) } else c.mas() } }) }
                c.items.isEmpty() -> item { Text("Todavía no hay comentarios. ¡Sé el primero!", color = Pal.Muted, fontSize = 13.sp) }
            }
        }
        BarraEscribir(
            texto, { texto = it }, ::enviar,
            Modifier.imePadding(),
            enviando = enviando,
            respondiendoA = respondiendo?.autor?.ifBlank { "un comentario" },
            onCancelarRespuesta = { respondiendo = null },
            foco = foco,
            aviso = if (!Yt.conCuenta()) "Vincula tu cuenta (Tú › Vincular) para comentar" else null,
        )
    }
}

/** Un comentario con su autor, fecha, «me gusta» y, si tiene, sus respuestas desplegables. */
@Composable
private fun FilaComentario(k: com.mochi.tube.data.Comentario, respuesta: Boolean = false, onResponder: ((com.mochi.tube.data.Comentario) -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    var abiertas by remember(k.id) { mutableStateOf(false) }
    var respuestas by remember(k.id) { mutableStateOf<List<com.mochi.tube.data.Comentario>?>(null) }
    var siguiente by remember(k.id) { mutableStateOf<String?>(null) }
    var cargando by remember(k.id) { mutableStateOf(false) }
    fun pedir(clave: String) {
        cargando = true
        scope.launch {
            val p = runCatching { Yt.comentarios(clave) }.getOrNull()
            if (p != null) { respuestas = respuestas.orEmpty() + p.items; siguiente = p.siguiente }
            cargando = false
        }
    }
    Row(Modifier.fillMaxWidth()) {
        RedImagen(k.foto, Modifier.size(if (respuesta) 26.dp else 34.dp).clip(CircleShape), anchoMax = 120)
        Column(Modifier.padding(start = 10.dp).weight(1f)) {
            Text(listOfNotNull(k.autor.takeIf { it.isNotBlank() }, k.fecha?.takeIf { it.isNotBlank() }).joinToString(" · "),
                color = Pal.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(k.texto, fontSize = 13.5.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (k.likes != null) {
                    Icon(AppIcons.Like, null, Modifier.size(13.dp), tint = Pal.Muted)
                    Text(k.likes, color = Pal.Muted, fontSize = 11.5.sp, modifier = Modifier.padding(start = 4.dp, end = 12.dp))
                }
                // «Responder» (solo en comentarios de YouTube, no en los tuyos recién escritos).
                if (!respuesta && onResponder != null && !k.id.startsWith("propio-")) Text("Responder", color = Pal.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(8.dp)).clickable { onResponder(k) }.padding(horizontal = 6.dp, vertical = 9.dp))
            }
            // Tus respuestas a este comentario (al tiro, sin esperar a YouTube).
            ComentariosGuardados.propias[k.id]?.let { mias ->
                Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { mias.forEach { r -> FilaComentario(r, respuesta = true) } }
            }
            val clave = k.claveRespuestas
            if (!respuesta && clave != null && k.respuestas != null) {
                // YouTube a veces ya manda «24 respuestas»: solo se agrega la palabra si llegó el número solo.
                val cuantas = k.respuestas.let { r -> if (r.any { it.isLetter() }) r else "$r ${if (r == "1") "respuesta" else "respuestas"}" }
                Text(if (abiertas) "Ocultar respuestas" else cuantas,
                    color = Pal.Sakura, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(8.dp)).clickable {
                        abiertas = !abiertas
                        if (abiertas && respuestas == null && !cargando) pedir(clave)
                    }.padding(vertical = 4.dp))
                if (abiertas) Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    respuestas.orEmpty().forEach { r -> FilaComentario(r, respuesta = true) }
                    if (cargando) Text("Cargando…", color = Pal.Muted, fontSize = 12.sp)
                    else siguiente?.let { sig ->
                        Text("Más respuestas", color = Pal.Sakura, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { pedir(sig) }.padding(vertical = 4.dp))
                    }
                }
            }
        }
    }
}

/** «Saltar intro», «Saltar cierre»…: aparece mientras el video está en una parte opcional de SponsorBlock. */
@Composable
private fun BotonSaltarParte(modifier: Modifier) {
    val s = Reproductor.opcionalAhora
    var ultimo by remember { mutableStateOf(s) }
    if (s != null) ultimo = s
    AnimatedVisibility(s != null, modifier, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
        val x = s ?: ultimo ?: return@AnimatedVisibility
        val nombre = when (x.category) {
            "intro" -> "intro"; "outro" -> "cierre"; "preview" -> "avance"; "filler" -> "relleno"
            "sponsor" -> "patrocinio"; "selfpromo" -> "autopromoción"; "interaction" -> "recordatorio"
            "music_offtopic" -> "parte sin música"; else -> "parte"
        }
        Surface(onClick = { Reproductor.saltarOpcional() }, shape = RoundedCornerShape(14.dp), color = Color(0xEB1C1C1F),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x80F7E3B5))) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Saltar $nombre", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Icon(AppIcons.Skip, null, Modifier.padding(start = 8.dp).size(14.dp), tint = Color(0xFFF7E3B5))
            }
        }
    }
}
