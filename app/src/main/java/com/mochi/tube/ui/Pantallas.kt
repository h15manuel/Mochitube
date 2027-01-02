package com.mochi.tube.ui

import com.mochi.tube.data.intentar
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mochi.tube.data.Ajustes
import com.mochi.tube.data.Fila
import com.mochi.tube.data.Video
import com.mochi.tube.data.Yt
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ------------------------------------------------------------ Piezas comunes

/** Foto de la cuenta vinculada (o un círculo con el ícono de persona), arriba a la derecha como en Mochy. */
@Composable
fun AvatarCuenta(onClick: () -> Unit, tam: Dp = 44.dp) {
    val src = remember { MutableInteractionSource() }
    val c = EstadoBiblio.cuenta
    Box(
        Modifier.size(tam).aplastar(src, 0.9f).clip(CircleShape).background(Pal.CardStrong).clickable(src, null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (c?.foto != null) RedImagen(c.foto, Modifier.fillMaxSize(), anchoMax = 200)
        else if (Yt.local) ImagenCuenta(com.mochi.tube.data.Locales.actual, Modifier.fillMaxSize())
        else Icon(AppIcons.User, null, Modifier.size(tam * 0.45f), tint = Pal.Muted)
    }
}

/** Encabezado de pestaña de Mochy: título enorme en negrita y la foto de la cuenta a la derecha. */
@Composable
fun Encabezado(titulo: String, sub: String? = null, accion: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.headlineLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, color = Pal.Muted, fontSize = 13.sp)
        }
        accion?.invoke()
    }
}

/** Para que algo dentro de una lista con márgenes llegue de borde a borde (la portada de Inicio, las bandejas de chips). */
fun Modifier.sangrado(margen: Dp): Modifier = layout { m, c ->
    val extra = margen.roundToPx() * 2
    val pl = m.measure(c.copy(minWidth = (c.minWidth + extra).coerceAtLeast(0), maxWidth = c.maxWidth + extra))
    layout(pl.width - extra, pl.height) { pl.place(-margen.roundToPx(), 0) }
}

/**
 * Barra de arriba que aparece al bajar (como en Mochy: título de la pestaña sobre un degradado negro, con la foto de la
 * cuenta). [visible] la muestra con un fundido.
 */
@Composable
fun BarraArriba(titulo: String, visible: Boolean, onCuenta: () -> Unit) {
    val a by animateFloatAsState(if (visible) 1f else 0f, tween(280), label = "barraarriba")
    if (a <= 0.01f) return
    Box(
        Modifier.fillMaxWidth().graphicsLayer { alpha = a }
            .background(Brush.verticalGradient(0f to Color.Black, 0.7f to Color.Black.copy(alpha = 0.9f), 1f to Color.Transparent))
            .statusBarsPadding().padding(start = 22.dp, end = 20.dp, top = 10.dp, bottom = 18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(titulo, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.05).em, modifier = Modifier.weight(1f)
                .graphicsLayer { translationY = (1f - a) * 16.dp.toPx() })
            AvatarCuenta(onCuenta, 40.dp)
        }
    }
}

// ------------------------------------------------------------ Inicio

/** Inicio: las filas que arma YouTube (recomendados, música, en vivo…) como chips y el feed debajo. */
object EstadoInicio {
    var filas by mutableStateOf<List<Fila>>(emptyList())
    var elegida by mutableStateOf(0)
    var cargando by mutableStateOf(false)
    var cargado by mutableStateOf(false)
    /** Si la última carga fue sin cuenta (al abrir en frío la cuenta llega unos segundos después). */
    var cargadoSinCuenta = false
    val paginas = HashMap<String, Pagina>()

    suspend fun cargar(forzar: Boolean = false, conservar: Boolean = false) {
        if (cargando || (cargado && !forzar)) return
        cargando = true
        val g = generacion
        try {
            cargadoSinCuenta = !Yt.conCuenta()
            // intentar (no runCatching): si cambias de pestaña a medio cargar, Inicio no queda vacío y «cargado».
            val f = intentar { Yt.inicio() }.getOrDefault(emptyList())
            if (g != generacion) return // cambiaste de cuenta a medio cargar
            // Al refrescar sin internet se queda lo que ya había.
            if (f.isEmpty() && conservar && filas.isNotEmpty()) return
            // Sin cuenta, el Inicio de YouTube puede venir vacío: se muestran las tendencias.
            val l = f.ifEmpty { intentar { Yt.tendencias() }.getOrDefault(emptyList()) }.ifEmpty { listOfNotNull(intentar { Yt.paraEmpezar() }.getOrNull()) }
            if (g != generacion) return
            filas = l
            paginas.clear(); elegida = 0; usoFilas = false
            cargado = true
        } finally { if (g == generacion) cargando = false }
        cargarShorts(forzar)
    }

    /** Sube al cambiar de cuenta: lo que se pidió con la anterior se bota al llegar. */
    private var generacion = 0
    fun vaciar() { generacion++; cargando = false; cargado = false; filas = emptyList(); paginas.clear(); elegida = 0; shorts = emptyList(); filaShorts = null; pidiendoShorts = false; finShorts = false }

    private var usoFilas = false

    /** «Recomendados» no termina: primero suma las demás filas que ya llegaron y después le pide a YouTube un Inicio nuevo. */
    private suspend fun otraTanda(): Fila? {
        val l = if (!usoFilas && filas.size > 1) filas.drop(1) else Yt.inicio()
        usoFilas = true
        return soloVideos(l)
    }

    /** En la tele las demás filas ya están a la vista más abajo: se pide directo un Inicio nuevo. */
    internal suspend fun inicioNuevo(): Fila? = soloVideos(Yt.inicio())

    private fun soloVideos(l: List<Fila>) = l.flatMap { it.items }.filter { it.kind == Video.Kind.VIDEO }.takeIf { it.isNotEmpty() }?.let { Fila("", it, null) }

    /** Shorts recomendados para tu cuenta, para los estantes de Recomendados (se piden más al bajar). */
    var shorts by mutableStateOf<List<Video>>(emptyList()); private set
    private var filaShorts: com.mochi.tube.data.ShortsYt.Tanda? = null
    private var pidiendoShorts = false
    private var finShorts = false

    suspend fun cargarShorts(forzar: Boolean = false) {
        if (pidiendoShorts || (filaShorts != null && !forzar)) return
        pidiendoShorts = true
        val g = generacion
        try {
            val f = EstadoShorts.tanda(null)
            if (g != generacion) return
            if (f != null || forzar) { filaShorts = f; shorts = nuevosShorts(emptyList(), f?.items.orEmpty(), Ajustes.shortsVistos); finShorts = f?.sigue == null }
        } finally { if (g == generacion) pidiendoShorts = false }
    }

    suspend fun masShorts() {
        val f = filaShorts ?: return cargarShorts()
        if (pidiendoShorts || finShorts) return
        pidiendoShorts = true
        val g = generacion
        try {
            val n = EstadoShorts.tanda(f.sigue)
            if (g != generacion) return
            if (n != null) { filaShorts = n; shorts = shorts + nuevosShorts(shorts, n.items, Ajustes.shortsVistos); finShorts = n.sigue == null }
        } finally { if (g == generacion) pidiendoShorts = false }
    }

    /** Los chips: las filas que arma YouTube para tu cuenta y, después, las secciones generales (como la app de YouTube). */
    val nombres: List<String> get() = filas.map { it.title.ifBlank { "Para ti" } } + Yt.Seccion.entries.map { it.nombre }

    fun pagina(i: Int): Pagina? {
        filas.getOrNull(i)?.let { fila -> return paginas.getOrPut("$i-${fila.title}") { Pagina(renovar = if (i == 0) ::otraTanda else null, recomienda = true) { fila } } }
        val s = Yt.Seccion.entries.getOrNull(i - filas.size) ?: return null
        if (filas.isEmpty()) return null
        return paginas.getOrPut("s-${s.name}") { Pagina(recomienda = true) { Yt.seccion(s) } }
    }
}

@Composable
fun InicioScreen(onOpen: (Video) -> Unit, onBuscar: () -> Unit, onCuenta: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { EstadoInicio.cargar(); EstadoBiblio.cargar() }
    // Si Inicio se cargó antes de que apareciera la cuenta, se vuelve a pedir con la cuenta (tus recomendaciones).
    val conCuenta = Yt.conCuenta()
    LaunchedEffect(conCuenta) { if (conCuenta && EstadoInicio.cargado && EstadoInicio.cargadoSinCuenta) EstadoInicio.cargar(true) }
    // Volvió internet y el Inicio había quedado vacío: se recarga solo.
    LaunchedEffect(com.mochi.tube.data.Red.vuelta) {
        if (com.mochi.tube.data.Red.vuelta > 0 && EstadoInicio.cargado && EstadoInicio.filas.isEmpty()) EstadoInicio.cargar(true)
    }
    val e = EstadoInicio
    val pagina = e.pagina(e.elegida)
    val estilo = Ajustes.estiloInicio
    // Recomendados (la primera fila) lleva estantes de Shorts como YouTube: los Shorts que vengan mezclados en el feed
    // y los recomendados para tu cuenta. Los videos normales siguen en la lista; los Shorts van solo en los estantes.
    val conEstantes = Ajustes.shortsEnInicio && e.elegida == 0 && e.filas.isNotEmpty()
    val poolShorts = if (!conEstantes || pagina == null) emptyList()
        else (pagina.items.filter { it.shorts && it.kind == Video.Kind.VIDEO && it.id != null } + e.shorts).distinctBy { it.id }
    if (conEstantes && pagina != null) {
        val normales = pagina.items.count { !it.shorts }
        // Se piden Shorts por adelantado: los que entran en lo cargado y un estante más.
        LaunchedEffect(normales, poolShorts.size) {
            if (poolShorts.size < (estantesShorts(normales) + 1) * PorEstante) e.masShorts()
        }
    }
    Box(Modifier.fillMaxSize()) {
        when {
            !e.cargado || (e.cargando && e.filas.isEmpty()) -> Column(Modifier.statusBarsPadding().padding(horizontal = 20.dp)) {
                Encabezado("Inicio") { AvatarCuenta(onCuenta) }
                Cargando()
            }
            pagina == null -> Column(Modifier.statusBarsPadding().padding(horizontal = 20.dp)) {
                Encabezado("Inicio") { AvatarCuenta(onCuenta) }
                if (!Yt.conCuenta()) EmptyNote("Busca algo para empezar", "Inicio aprende de lo que ves en este celular. Con tu cuenta de YouTube aparece también lo que ya te recomienda.") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryButton("Buscar", AppIcons.Search, onBuscar)
                        GhostButton("Reintentar", AppIcons.Refresh, { scope.launch { e.cargar(true) } })
                    }
                } else EmptyNote("YouTube no responde ahora", "Revisa la conexión y prueba de nuevo en un ratito.") {
                    GhostButton("Reintentar", AppIcons.Refresh, { scope.launch { e.cargar(true) } })
                }
            }
            else -> {
                val estado = pagina.estado
                val conBarra by remember(estilo) { derivedStateOf { estado.firstVisibleItemIndex > 0 || (estilo != 0 && estado.firstVisibleItemScrollOffset > 120) } }
                androidx.compose.runtime.key(e.elegida, estilo) {
                    FeedVertical(
                        pagina, onOpen, vacio = { EmptyNote("Nada por aquí", "Prueba con otra fila.") }, modifier = Modifier.fillMaxSize(),
                        // Solo «Recomendados» (la fila larga) salta los de la portada; en las filas cortas se veían
                        // los 5 en la portada y la lista quedaba vacía.
                        estilo = estilo, saltar = if (estilo == 0 && e.elegida == 0) minOf(EnPortada, pagina.items.size) else 0, arriba = 0.dp,
                        alRefrescar = { e.cargar(true, conservar = true) },
                        filtro = if (conEstantes) ({ v: Video -> !v.shorts }) else null, shorts = poolShorts,
                    ) {
                        item(key = "cabecera", contentType = "cabecera") {
                            if (estilo == 0) Portada(pagina.items.take(EnPortada).filter { it.kind == Video.Kind.VIDEO && !(conEstantes && it.shorts) }, e.nombres.getOrNull(e.elegida), onOpen, onCuenta, Modifier.sangrado(20.dp))
                            else CabeceraBrillo(pagina.items.take(2).mapNotNull { it.thumb }, onCuenta, Modifier.sangrado(20.dp),
                                if (estilo == 1) "Empieza a ver" else "Vuelve a entrar")
                        }
                        item(key = "filas", contentType = "chips") {
                            BandejaChips(e.nombres, e.elegida, { e.elegida = it },
                                Modifier.sangrado(20.dp), padding = PaddingValues(horizontal = 20.dp))
                        }
                    }
                }
                BarraArriba("Inicio", conBarra, onCuenta)
            }
        }
    }
}

/** Cuántos videos van en la portada deslizable de «Mochyy». */
private const val EnPortada = 5

/**
 * La portada grande del estilo «Mochyy», como la de Netflix: los primeros recomendados a pantalla completa, que se
 * pasan deslizando de lado (con puntitos abajo). La imagen se mueve lento de un lado a otro y se acerca un poco,
 * aprovechando que la miniatura es más ancha que la portada. Logo arriba a la izquierda y la cuenta a la derecha.
 */
@Composable
private fun Portada(videos: List<Video>, fila: String?, onOpen: (Video) -> Unit, onCuenta: () -> Unit, modifier: Modifier = Modifier) {
    val conf = LocalConfiguration.current
    // En horizontal la portada no puede ser más alta que la pantalla (si no, el título queda afuera).
    val alto = minOf(conf.screenWidthDp.dp * 1.08f, conf.screenHeightDp.dp * 0.92f)
    Box(modifier.fillMaxWidth().height(alto).clipToBounds()) {
        if (videos.isEmpty()) Box(Modifier.align(Alignment.Center)) { Cargando() }
        else {
            val pager = androidx.compose.foundation.pager.rememberPagerState { videos.size }
            androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.fillMaxSize(), key = { videos[it].id ?: "p$it" }) { i ->
                PaginaPortada(videos[i], fila, i == pager.currentPage, onOpen)
            }
            // Puntitos: el de la página actual se estira (como la píldora de la barra).
            if (videos.size > 1) Row(
                Modifier.align(Alignment.BottomEnd).padding(end = 26.dp, bottom = 40.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                videos.indices.forEach { k ->
                    val sel = k == pager.currentPage
                    val w by androidx.compose.animation.core.animateDpAsState(if (sel) 18.dp else 6.dp, androidx.compose.animation.core.spring(dampingRatio = 0.7f, stiffness = 300f), label = "punto")
                    Box(Modifier.height(6.dp).width(w).clip(CircleShape).background(Color.White.copy(alpha = if (sel) 0.95f else 0.35f)))
                }
            }
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 20.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.LogoLleno, "Mochi Tube", Modifier.size(38.dp), tint = Color.White)
            Spacer(Modifier.weight(1f))
            AvatarCuenta(onCuenta)
        }
    }
}

/** Una página de la portada: la miniatura grande en movimiento, el degradado y el texto con «Ver →». */
@Composable
private fun PaginaPortada(v: Video, fila: String?, activa: Boolean, onOpen: (Video) -> Unit) {
    val motion = LocalMotion.current
    // Toda la portada abre el video (como Netflix), no solo la píldora «Ver».
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().clickable { onOpen(v) }) {
        // Miniatura grande (hq720) y, si no está, la que vino.
        var bmp by remember(v.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
        LaunchedEffect(v.id) {
            val id = v.id
            bmp = (if (id != null) com.mochi.tube.data.Imagenes.cargar("https://i.ytimg.com/vi/$id/hq720.jpg", 1280) else null)
                ?: v.thumb?.let { com.mochi.tube.data.Imagenes.cargar(it, 1280) }
        }
        val a by animateFloatAsState(if (bmp != null) 1f else 0f, tween(500), label = "portada")
        // Movimiento lento (efecto «Ken Burns»): va de un lado al otro en ~18 s y vuelve, acercándose un poco.
        val mov = androidx.compose.animation.core.rememberInfiniteTransition(label = "kenburns")
        val f by mov.animateFloat(
            0f, 1f,
            androidx.compose.animation.core.infiniteRepeatable(tween(motion.ms(18_000).coerceAtLeast(1), easing = androidx.compose.animation.core.FastOutSlowInEasing),
                androidx.compose.animation.core.RepeatMode.Reverse),
            label = "kb",
        )
        // La imagen se dibuja más ancha que la portada (16:9 a todo el alto), así hay lugar para moverla sin bordes.
        // 16:9 a todo el alto; si la portada es más ancha que eso (horizontal), a lo ancho y un poco más.
        val anchoImg = maxOf(maxHeight * 16f / 9f, maxWidth * 1.12f)
        val alto = anchoImg * 9f / 16f
        val sobra = ((anchoImg - maxWidth) / 2).coerceAtLeast(0.dp)
        bmp?.let { b ->
            androidx.compose.foundation.Image(
                b.asImageBitmap(), null,
                Modifier.align(Alignment.Center).requiredWidth(anchoImg).requiredHeight(alto).graphicsLayer {
                    alpha = a
                    val t = if (motion.reduce || !activa) 0.5f else f
                    translationX = (t * 2f - 1f) * sobra.toPx() * 0.8f
                    val z = 1.02f + 0.06f * (if (motion.reduce) 0f else t)
                    scaleX = z; scaleY = z
                },
                contentScale = ContentScale.Crop,
            )
        }
        // Oscuro arriba (para el logo) y fundido a negro abajo.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.55f), 0.22f to Color.Transparent, 0.5f to Color.Transparent, 0.8f to Color.Black.copy(alpha = 0.82f), 1f to Color.Black)))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 24.dp, end = 24.dp, bottom = 26.dp).widthIn(max = 560.dp)) {
            Text(listOfNotNull(fila?.takeIf { it.isNotBlank() } ?: "Para ti", com.mochi.tube.data.Enlaces.lineaInfo(v.author, v.info).substringBefore(" · ").takeIf { it.isNotBlank() }).joinToString(" · "),
                color = Color.White.copy(alpha = 0.72f), fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(v.title, fontSize = 27.sp, lineHeight = 31.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.05).em, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
            BotonPildora("Ver", { onOpen(v) }, icono = AppIcons.Flecha)
        }
    }
}

/** Encabezado de los estilos «Lista» y «Grilla»: un brillo con los colores de las 2 primeras miniaturas y el título. */
@Composable
private fun CabeceraBrillo(miniaturas: List<String>, onCuenta: () -> Unit, modifier: Modifier, seccion: String) {
    Box(modifier.fillMaxWidth().clipToBounds()) {
        // Las miniaturas lado a lado y desenfocadas juntas (un solo brillo, sin bordes entre ellas).
        if (android.os.Build.VERSION.SDK_INT >= 31) Row(Modifier.matchParentSize().graphicsLayer { alpha = 0.6f; scaleX = 1.3f; scaleY = 1.3f }
            .blur(70.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Rectangle)) {
            miniaturas.forEach { url -> RedImagen(url, Modifier.weight(1f).fillMaxHeight(), anchoMax = 160, vacio = Color.Transparent) }
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color.Black.copy(alpha = 0.6f), 1f to Color.Black)))
        Column(Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp)) {
            Encabezado("Inicio") { AvatarCuenta(onCuenta) }
            Spacer(Modifier.height(18.dp))
            TituloSeccion(seccion)
        }
    }
}


// ------------------------------------------------------------ Suscripciones

object EstadoSubs {
    var canales by mutableStateOf<List<Video>>(emptyList())
    private fun nueva(): Pagina { val n = com.mochi.tube.data.Locales.Novedades(); return Pagina(renovar = { if (Yt.local) n.mas() else null }) { if (Yt.local) n.primera() else Yt.suscripciones() } }
    var pagina by mutableStateOf(nueva()); private set
    private var elegido by mutableStateOf<String?>(null)
    /** El grupo que se está mirando; null = todos los canales. Si se borró (o cambió la cuenta), vuelve a todos. */
    val grupo get() = elegido?.let { id -> com.mochi.tube.data.MisGustos.actuales.grupos.firstOrNull { it.id == id } }
    fun verGrupo(id: String?) { elegido = id }

    private val deGrupo = HashMap<String, Pagina>()
    /** Lo que se muestra: todo, o lo nuevo de los canales del grupo, preguntado canal por canal (filtrar lo ya cargado dejaba afuera a los demás). */
    val aLaVista: Pagina get() {
        val g = grupo ?: return pagina
        return deGrupo.getOrPut("${Yt.local} ${g.id} ${g.cuando}") {
            val n = com.mochi.tube.data.Locales.Novedades(g.canales.map { com.mochi.tube.data.CanalLocal(it.id, it.nombre, null) }) { nombre ->
                cargarCanales(); if (canales.isEmpty()) throw java.io.IOException("Sin la lista de canales") // sin ella no se sabe cuál es: se pide de nuevo
                canales.firstOrNull { it.title.trim().equals(nombre, true) }?.raw?.let { Yt.abrirGrupo(it) }
            }
            Pagina(renovar = { n.mas() }) { n.primera() }
        }
    }
    /** Cambió la cuenta o lo que sigue una cuenta local. */
    private var generacion = 0
    fun limpiar() { generacion++; canales = emptyList(); pagina = nueva(); deGrupo.clear() }
    private val cargando = kotlinx.coroutines.sync.Mutex()
    suspend fun cargarCanales() {
        if (canales.isNotEmpty()) return
        cargando.withLock {
            if (canales.isNotEmpty()) return
            val g = generacion; val l = intentar { Yt.canalesSuscritos()?.items }.getOrNull().orEmpty()
            if (g == generacion) canales = l
        }
    }
}

@Composable
fun SuscripcionesScreen(onOpen: (Video) -> Unit, onCuenta: () -> Unit) {
    if (Yt.local && com.mochi.tube.data.Locales.biblioteca.canales.isEmpty()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp)) {
            Encabezado("Suscripciones") { AvatarCuenta({ Cuentas.abierta = true }) }
            EmptyNote("Todavía no sigues ningún canal", "Abre un video y toca «Suscribirme»: sus videos nuevos aparecen aquí, sin necesidad de una cuenta de YouTube.") {
                GhostButton("Entrar con YouTube", AppIcons.User, onCuenta)
            }
        }
        return
    }
    if (!Yt.conCuenta() && !Yt.local) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp)) {
            Encabezado("Suscripciones")
            EmptyNote("Vincula tu cuenta de YouTube", "Así ves los videos nuevos de tus canales, tu historial y tus listas. Se hace con un código, como en la tele.") {
                PrimaryButton("Vincular cuenta", AppIcons.User, onCuenta)
            }
        }
        return
    }
    LaunchedEffect(EstadoSubs.pagina) { EstadoSubs.cargarCanales() }
    val vista = EstadoSubs.aLaVista
    val estado = vista.estado
    val conBarra by remember(vista) { derivedStateOf { estado.firstVisibleItemIndex > 0 } }
    Box(Modifier.fillMaxSize()) {
        FeedVertical(
            vista, onOpen,
            vacio = { EstadoSubs.grupo.let { g -> EmptyNote(if (g == null) "Todavía no hay videos nuevos" else "Nada nuevo en ${g.nombre}", if (g == null) "Cuando tus canales suban algo, aparece aquí." else "Cuando suban algo esos canales, aparece aquí.") } },
            modifier = Modifier.fillMaxSize(),
            alRefrescar = { vista.primera(true) },
            estilo = Ajustes.estiloInicio, arriba = 0.dp,
        ) {
            item(key = "enc") { Box(Modifier.statusBarsPadding()) { Encabezado("Suscripciones") { AvatarCuenta({ Cuentas.abierta = true }) } } }
            if (EstadoSubs.canales.isNotEmpty()) item(key = "canales") {
                LazyRow(Modifier.sangrado(20.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
                    items(EstadoSubs.canales.distinctBy { it.channelId ?: it.title }.filter { c -> EstadoSubs.grupo?.canales?.any { it.id.isNotEmpty() && it.id == c.channelId || it.nombre.equals(c.title, true) } ?: true }, key = { it.channelId ?: it.title }) { CanalRedondo(it, onOpen) }
                }
            }
            if (EstadoSubs.canales.isNotEmpty()) item(key = "grupos") { MochiTemaCelular { GruposChips(Modifier.sangrado(20.dp)) } }
        }
        BarraArriba("Suscripciones", conBarra, { Cuentas.abierta = true })
    }
}

// ------------------------------------------------------------ Buscar

object EstadoBuscar {
    var texto by mutableStateOf("")
    var buscado by mutableStateOf("")
    var resultados by mutableStateOf<Pagina?>(null)
    /** Resultados de cada filtro (Videos, Canales…), pedidos a YouTube ya filtrados; se vacía con cada búsqueda. */
    val porFiltro = HashMap<Int, Pagina>()
    var sugerencias by mutableStateOf<List<String>>(emptyList())
    /** Dos toques en la pestaña Buscar: directo a escribir. */
    var pedirFoco by mutableStateOf(0)
}

/** El texto con la marquita al final. */
internal fun alFinal(t: String) = androidx.compose.ui.text.input.TextFieldValue(t, androidx.compose.ui.text.TextRange(t.length))

/** Las tarjetas de categoría de la portada de Buscar (como «Para ti» de Mochy), teñidas con colores apagados. */
private val Categorias = listOf(
    Triple("Música", Color(0xFF5B4A6E), AppIcons.Audio),
    Triple("En vivo", Color(0xFF6E4A4E), AppIcons.Estable),
    Triple("Videojuegos", Color(0xFF4A566E), AppIcons.Grilla),
    Triple("Noticias", Color(0xFF5E5A48), AppIcons.Info),
    Triple("Deportes", Color(0xFF4A6656), AppIcons.Velocidad),
    Triple("Aprender", Color(0xFF6A5644), AppIcons.Lista),
    Triple("Cocina", Color(0xFF6E5250), AppIcons.Corazon),
    Triple("Podcasts", Color(0xFF4E5E6E), AppIcons.Micro),
)

/** Campo de búsqueda en píldora (#141416), como en Mochy: el de Buscar y el de la página de un canal. [acciones]: lo que va después de «Borrar». */
@Composable
private fun CampoBusqueda(texto: String, onTexto: (String) -> Unit, ayuda: String, onBuscar: () -> Unit, foco: FocusRequester, modifier: Modifier = Modifier, acciones: @Composable () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp).clip(CircleShape).background(Pal.Card).padding(start = 20.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            if (texto.isEmpty()) Text(ayuda, color = Pal.Placeholder, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // Si el texto cambia desde afuera (una sugerencia, la voz), la marquita queda al final y no donde ibas escribiendo.
            var campo by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue()) }
            BasicTextField(
                campo.takeIf { it.text == texto } ?: alFinal(texto), { campo = it; onTexto(it.text) }, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Pal.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium),
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onBuscar() }),
                modifier = Modifier.fillMaxWidth().focusRequester(foco),
            )
        }
        if (texto.isNotEmpty()) RoundIconButton(AppIcons.Close, "Borrar", { onTexto(""); runCatching { foco.requestFocus() } }, Color.Transparent, 40.dp)
        acciones()
    }
}

@Composable
fun BuscarScreen(onOpen: (Video) -> Unit, onCuenta: () -> Unit = {}) {
    val e = EstadoBuscar
    val foco = remember { FocusRequester() }
    val teclado = LocalSoftwareKeyboardController.current
    val ctx = LocalContext.current
    fun buscar(q: String) {
        val t = q.trim(); if (t.isEmpty()) return
        e.texto = t; e.buscado = t; e.sugerencias = emptyList()
        Ajustes.recordarBusqueda(t)
        e.resultados = Pagina { Yt.buscar(t).let { filas -> filas.firstOrNull()?.copy(items = filas.flatMap { it.items }) } }
        e.porFiltro.clear()
        teclado?.hide()
    }
    val dictar = rememberDictado { buscar(it) }
    LaunchedEffect(e.texto) {
        if (e.texto.isBlank() || e.texto == e.buscado) { e.sugerencias = emptyList(); return@LaunchedEffect }
        delay(250)
        e.sugerencias = runCatching { Yt.sugerenciasBusqueda(e.texto) }.getOrDefault(emptyList()).take(8)
    }
    LaunchedEffect(e.pedirFoco) { if (e.pedirFoco > 0) runCatching { foco.requestFocus(); teclado?.show() } }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Box(Modifier.padding(horizontal = 20.dp)) { Encabezado("Buscar") { AvatarCuenta(onCuenta) } }
        CampoBusqueda(e.texto, { e.texto = it }, "Videos, canales, música…", { buscar(e.texto) }, foco, Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
            if (e.texto.isEmpty() && dictar != null) RoundIconButton(AppIcons.Micro, "Buscar por voz", dictar, Color.Transparent, 40.dp)
            // Con una tele conectada, lo escrito se puede buscar allá.
            if (e.texto.isNotBlank() && com.mochi.tube.enlace.Dispositivos.teles.isNotEmpty())
                RoundIconButton(com.mochi.diseno.AppIcons.Tv, "Buscar en la tele", { teclado?.hide(); com.mochi.tube.ui.aparatos.BuscarEnTele.mandar(e.texto) }, Color.Transparent, 40.dp)
        }
        if (e.sugerencias.isNotEmpty()) {
            LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 190.dp)) {
                items(e.sugerencias) { s ->
                    FilaTexto(AppIcons.Search, s, { buscar(s) }) {
                        // ↖ como en YouTube: pone la sugerencia en el campo para seguir escribiendo.
                        RoundIconButton(AppIcons.Completar, "Completar con «$s»", { e.texto = "$s " }, Color.Transparent, 40.dp)
                    }
                }
            }
            return@Column
        }
        val r = e.resultados
        if (r == null || e.texto.isEmpty()) {
            // Portada: recientes (solo en este teléfono) y categorías (4 por fila en horizontal).
            val colsCategorias = if (LocalConfiguration.current.screenWidthDp >= 600) 4 else 2
            LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 190.dp)) {
                if (Ajustes.busquedas.isNotEmpty()) {
                    item { SeccionConLinea("Recientes", "Borrar todo", Ajustes::borrarBusquedas) }
                    items(Ajustes.busquedas.take(6), key = { "r-$it" }) { s ->
                        FilaTexto(AppIcons.History, s, { buscar(s) }) {
                            RoundIconButton(AppIcons.Close, "Quitar «$s» de recientes", { Ajustes.olvidarBusqueda(s) }, Color.Transparent, 40.dp)
                        }
                    }
                }
                item { SeccionConLinea("Para ti", null, null) }
                items(Categorias.chunked(colsCategorias), key = { "c-${it[0].first}" }) { par ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        par.forEach { (nombre, color, icono) -> TarjetaCategoria(nombre, color, icono, Modifier.weight(1f)) { buscar(nombre) } }
                    }
                }
            }
        } else {
            // Filtros como en YouTube: cada uno se le pide a YouTube ya filtrado (antes se filtraba solo lo que había
            // llegado, y como en la primera tanda casi nunca vienen canales, «Canales» quedaba vacío).
            var filtro by remember(e.buscado) { mutableStateOf(0) }
            val filtros = listOf("Todo", "Videos", "Canales", "Listas", "En vivo")
            BandejaChips(filtros, filtro, { filtro = it }, padding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp))
            val opciones = when (filtro) {
                1 -> com.liskovsoft.mediaserviceinterfaces.data.SearchOptions.TYPE_VIDEO
                2 -> com.liskovsoft.mediaserviceinterfaces.data.SearchOptions.TYPE_CHANNEL
                3 -> com.liskovsoft.mediaserviceinterfaces.data.SearchOptions.TYPE_PLAYLIST
                4 -> com.liskovsoft.mediaserviceinterfaces.data.SearchOptions.FEATURE_LIVE
                else -> 0
            }
            val buscado = e.buscado
            val pag = if (opciones == 0) r else e.porFiltro.getOrPut(filtro) {
                Pagina { Yt.buscar(buscado, opciones).let { filas -> filas.firstOrNull()?.copy(items = filas.flatMap { it.items }) } }
            }
            androidx.compose.runtime.key(e.buscado, filtro) {
                FeedVertical(pag, onOpen, vacio = { EmptyNote("Sin resultados", "Prueba con otras palabras.") }, modifier = Modifier.weight(1f), estilo = 1, arriba = 14.dp,
                    filtro = when (filtro) {
                        1 -> { v -> v.kind == Video.Kind.VIDEO && !v.live && !v.shorts }
                        // Canales y Listas ya vienen filtrados por YouTube (las listas traen el ID de su primer video y
                        // parecían videos: se descartaban todas).
                        4 -> { v -> v.live }
                        else -> null
                    })
            }
        }
    }
}

/** Título de sección grande con una línea debajo (las secciones de Buscar en Mochy). */
@Composable
private fun SeccionConLinea(titulo: String, accion: String?, onAccion: (() -> Unit)?) {
    Column(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(titulo, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.05).em, modifier = Modifier.weight(1f))
            if (accion != null && onAccion != null) Text(accion, color = Pal.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(CircleShape).clickable(onClick = onAccion).padding(horizontal = 10.dp, vertical = 8.dp))
        }
        Divisor(Modifier.padding(top = 12.dp))
    }
}

/** Fila de texto con ícono en círculo (sugerencias y recientes). */
@Composable
private fun FilaTexto(icono: ImageVector, texto: String, onClick: () -> Unit, derecha: (@Composable () -> Unit)? = null) {
    val src = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().resaltado(src, 22.dp, 4.dp).clickable(src, null, onClick = onClick).heightIn(min = 54.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CirculoIcono(icono, tam = 36.dp)
        Text(texto, Modifier.padding(start = 14.dp).weight(1f), fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        derecha?.invoke()
    }
}

/** Tarjeta de categoría: teñida, con el nombre a la izquierda y un ícono de trazo gigante cortado en el borde. */
@Composable
private fun TarjetaCategoria(nombre: String, color: Color, icono: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Box(
        modifier.height(96.dp).inclinar3D(6f, 0.96f).clip(RoundedCornerShape(22.dp))
            .background(Brush.horizontalGradient(listOf(color, color.copy(alpha = 0.75f))))
            .resaltado(src, 22.dp).clickable(src, null, onClick = onClick),
    ) {
        Icon(icono, null, Modifier.align(Alignment.CenterEnd).offset(x = 18.dp).size(86.dp).rotate(-12f), tint = Color.White.copy(alpha = 0.22f))
        Text(nombre, Modifier.align(Alignment.CenterStart).padding(start = 18.dp, end = 50.dp), fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
            lineHeight = 20.sp, letterSpacing = (-0.04).em)
    }
}

// ------------------------------------------------------------ Tú (biblioteca, perfil y ajustes, como la pestaña Mochy)

object EstadoBiblio {
    var historial by mutableStateOf<List<Video>>(emptyList())
    var listas by mutableStateOf<List<Video>>(emptyList())
    var cuenta by mutableStateOf<Yt.Cuenta?>(null)
    var cargado by mutableStateOf(false)
    /** No se pudo traer el historial ni las listas (sin internet): se muestra «Reintentar» en vez de una biblioteca vacía. */
    var fallo by mutableStateOf(false); private set
    /** La última carga fue sin cuenta: si la cuenta aparece después (arranque en frío), se recarga. */
    var sinCuenta = false
    /** Sube al cambiar de cuenta: lo que llegue de la anterior se bota. */
    private var generacion = 0
    fun vaciar() { generacion++; cuenta = null; historial = emptyList(); listas = emptyList() }
    suspend fun cargar(forzar: Boolean = false) {
        if (cargado && !forzar) return
        cargado = true; fallo = false
        if (!Yt.conCuenta()) {
            cuenta = null; sinCuenta = true
            historial = if (Yt.local) Yt.historial()?.items.orEmpty() else emptyList(); listas = if (Yt.local) Yt.listas()?.items.orEmpty() else emptyList()
            return
        }
        sinCuenta = false
        val g = generacion
        try {
            val c = intentar { Yt.cuenta() }.getOrNull()
            if (g != generacion) return
            cuenta = c
            val h = intentar { Yt.historial()?.items }
            val l = intentar { Yt.listas()?.items }
            if (g != generacion) return
            historial = h.getOrNull().orEmpty()
            listas = l.getOrNull().orEmpty()
            fallo = h.isFailure && l.isFailure
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            cargado = false // saliste a medio cargar: se vuelve a pedir al entrar de nuevo
            throw e
        }
    }
}

@Composable
fun BibliotecaScreen(onOpen: (Video) -> Unit, onVincular: () -> Unit, onHistorial: () -> Unit, onAjustes: () -> Unit, onAcerca: () -> Unit = onAjustes) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { EstadoBiblio.cargar() }
    val conCuenta = Yt.conCuenta()
    LaunchedEffect(conCuenta) { if (conCuenta && EstadoBiblio.cargado && EstadoBiblio.sinCuenta) EstadoBiblio.cargar(true) }
    // Lo de una cuenta local cambia aquí mismo mientras ves videos.
    LaunchedEffect(com.mochi.tube.data.Locales.biblioteca, Yt.local) { if (Yt.local) EstadoBiblio.cargar(true) }
    val e = EstadoBiblio
    val estado = rememberLazyListState()
    val ctx = LocalContext.current
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
    // En horizontal el contenido queda centrado con un ancho cómodo (como Mochy en pantallas anchas).
    val lado = ((LocalConfiguration.current.screenWidthDp - 760) / 2).coerceAtLeast(0).dp
    // Todas tus listas de una vez, sin deslizar de lado.
    var verListas by remember { mutableStateOf(false) }
    if (verListas) MochiTemaCelular { com.mochi.diseno.HojaMenu("Tus listas",
        (if (Yt.local) listOf(com.mochi.diseno.Accion("Crear una lista", com.mochi.diseno.AppIcons.Plus) { verListas = false; Guardar.crear = true }) else emptyList()) +
            e.listas.distinctBy { it.playlistId ?: it.title }.map { l -> com.mochi.diseno.Accion(l.title, AppIcons.Lista, detalle = l.badge?.replace(Regex("(?<=\\d),(?=\\d{3})"), ".")) { verListas = false; onOpen(l) } }) { verListas = false } }
    LazyColumn(
        Modifier.fillMaxSize(), state = estado,
        contentPadding = PaddingValues(start = lado, end = lado, bottom = 190.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "hoja") { HojaPerfil(onVincular) }
        if (e.fallo) item(key = "fallo") {
            EmptyNote("No pude traer tu biblioteca", "Revisa la conexión y prueba de nuevo.", Modifier.padding(horizontal = 20.dp)) {
                GhostButton("Reintentar", AppIcons.Refresh, { scope.launch { EstadoBiblio.cargar(true) } })
            }
        }
        item(key = "tiempo") {
            // Tarjeta «Tiempo total» de Mochy: números gigantes y la etiqueta monoespaciada a la derecha.
            TarjetaMochy(Modifier.fillMaxWidth().padding(horizontal = 20.dp), radio = 30.dp, color = Color(0xFF141416)) {
                val s = Ajustes.segundosDeLaCuenta
                Row(Modifier.padding(start = 24.dp, end = 22.dp, top = 22.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    NumeroGigante((s / 3600).toString(), "h")
                    Box(Modifier.padding(horizontal = 14.dp).width(2.dp).height(50.dp).background(Color.White.copy(alpha = 0.5f)))
                    NumeroGigante(((s % 3600) / 60).toString(), "m")
                    Spacer(Modifier.weight(1f))
                    Text("Tiempo total\nviendo", fontFamily = Mono, color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, lineHeight = 18.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
                Spacer(Modifier.height(6.dp))
            }
        }
        if (e.historial.isNotEmpty()) {
            item(key = "seguir-t") { TituloSeccion("Seguir viendo", Modifier.padding(horizontal = 22.dp), onClick = onHistorial) }
            item(key = "seguir") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(15.dp), contentPadding = PaddingValues(horizontal = 20.dp)) {
                    items(e.historial.distinctBy { it.id ?: it.title }.take(20), key = { it.id ?: it.title }) { TarjetaChica(it, onOpen) }
                }
            }
        }
        if (e.cuenta != null || Yt.local) item(key = "contadores") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TarjetaContador("Historial", e.historial.size.toString(), e.historial.take(2).mapNotNull { it.thumb }, Modifier.weight(1f), onHistorial)
                TarjetaContador("Tus listas", e.listas.size.toString(), e.listas.take(2).mapNotNull { it.thumb }, Modifier.weight(1f)) { verListas = true }
            }
        }
        if (Yt.local) item(key = "listas-crear") { Box(Modifier.padding(horizontal = 20.dp)) { GhostButton("Crear una lista", com.mochi.diseno.AppIcons.Plus, { Guardar.crear = true }) } }
        if (e.listas.isNotEmpty()) {
            item(key = "listas-t") { TituloSeccion("Tus listas", Modifier.padding(horizontal = 22.dp)) { verListas = true } }
            item(key = "listas") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(15.dp), contentPadding = PaddingValues(horizontal = 20.dp)) {
                    items(e.listas.distinctBy { it.playlistId ?: it.title }, key = { it.playlistId ?: it.title }) { TarjetaChica(it, onOpen, 200.dp) }
                }
            }
        }
        item(key = "version") {
            TarjetaMochy(Modifier.fillMaxWidth().padding(horizontal = 20.dp), radio = 30.dp, color = Color(0xFF141416)) {
                Row(Modifier.padding(horizontal = 24.dp, vertical = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                    val act = com.mochi.tube.data.Actualizador
                    val ctxV = LocalContext.current
                    val alcanceV = rememberCoroutineScope()
                    Column(Modifier.weight(1f)) {
                        Text(when (act.estado) {
                            com.mochi.tube.data.Actualizador.Estado.HAY -> "Hay versión nueva: compilación ${act.nueva?.build}"
                            com.mochi.tube.data.Actualizador.Estado.BAJANDO -> "Bajando… ${(act.progreso * 100).toInt()} %"
                            com.mochi.tube.data.Actualizador.Estado.INSTALANDO -> "Instalando…"
                            com.mochi.tube.data.Actualizador.Estado.ERROR -> act.mensaje
                            else -> "Versión y acerca de la app"
                        }, color = if (act.estado == com.mochi.tube.data.Actualizador.Estado.HAY) Pal.Sakura else Color.White.copy(alpha = 0.75f),
                            fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(version, fontSize = 48.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.05).em, lineHeight = 52.sp)
                    }
                    // Con versión nueva pendiente (también si se canceló o falló) queda el botón para reintentar.
                    if (act.nueva != null && act.estado != com.mochi.tube.data.Actualizador.Estado.INSTALANDO)
                        BotonPildora(if (act.estado == com.mochi.tube.data.Actualizador.Estado.BAJANDO) "Bajando" else "Actualizar",
                            { alcanceV.launch { act.instalar(ctxV) } }, claro = true)
                    else BotonPildora("Acerca de", onAcerca)
                }
            }
        }
        item(key = "aj-t") { Text("Ajustes", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 26.dp, top = 6.dp)) }
        item(key = "aj") {
            TarjetaMochy(Modifier.fillMaxWidth().padding(horizontal = 20.dp), radio = 28.dp, onClick = onAjustes) {
                Row(Modifier.heightIn(min = 76.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    CirculoIcono(AppIcons.Settings, claro = true, tam = 44.dp)
                    Text("Abrir ajustes", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 16.dp))
                }
            }
        }
    }
}

/** Texto girado 90°: se mide acostado y ocupa su lugar de pie (así no se corta con letra grande). */
private fun Modifier.vertical(): Modifier = layout { m, c ->
    val p = m.measure(androidx.compose.ui.unit.Constraints())
    layout(p.height, p.width) {
        p.placeWithLayer(-(p.width - p.height) / 2, (p.width - p.height) / 2) { rotationZ = 90f }
    }
}

/** Número enorme con su unidad chica al lado («68h»). */
@Composable
private fun NumeroGigante(n: String, unidad: String) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(n, fontSize = 54.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.04).em, lineHeight = 56.sp)
        Text(unidad, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 2.dp, bottom = 6.dp))
    }
}

/**
 * Hoja de arriba de la pestaña «Tú» (la de la pestaña Mochy): grilla de puntos, un logo gigante de fondo, el saludo y la
 * tarjeta de identidad con la foto de la cuenta, el nombre, desde cuándo usas la app y el lomo «TARJETA».
 */
@Composable
private fun HojaPerfil(onVincular: () -> Unit) {
    val c = EstadoBiblio.cuenta
    val local = if (Yt.local) com.mochi.tube.data.Locales.actual else null
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp)).background(Color(0xFF1A1A1C)).grillaPuntos(),
    ) {
        Icon(AppIcons.Logo, null, Modifier.align(Alignment.TopEnd).offset(x = 70.dp, y = 10.dp).size(260.dp), tint = Color.White.copy(alpha = 0.05f))
        Column(Modifier.statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 28.dp)) {
            Icon(AppIcons.LogoLleno, "Mochi Tube", Modifier.size(44.dp), tint = Color.White)
            Text(
                if (c != null) "¡Hola de nuevo, ${c.nombre.substringBefore(' ')}!" else if (local != null && local.nombre != "Invitado") "¡Hola, ${local.nombre}!" else "¡Hola! Te damos la bienvenida",
                fontSize = 25.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.05).em, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 18.dp, bottom = 20.dp),
            )
            // Tarjeta de identidad.
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Color(0xFF2E2E31))
                // El lomo llega hasta abajo, mida lo que mida la tarjeta.
                .drawBehind { val w = 34.dp.toPx(); drawRect(Color(0xFF242427), androidx.compose.ui.geometry.Offset(size.width - w, 0f), androidx.compose.ui.geometry.Size(w, size.height)) }.clickable(onClickLabel = "Cambiar de cuenta") { Cuentas.abierta = true }) {
                Row(Modifier.weight(1f).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(84.dp).clip(CircleShape).background(Pal.CardStrong), contentAlignment = Alignment.Center) {
                        if (c?.foto != null) RedImagen(c.foto, Modifier.fillMaxSize(), anchoMax = 240)
                        else if (local != null) ImagenCuenta(local, Modifier.fillMaxSize())
                        else Icon(AppIcons.User, null, Modifier.size(34.dp), tint = Pal.Muted)
                    }
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(if (local != null) (if (local.con.isEmpty()) "SOLO EN ESTE CELULAR" else "EN TUS APARATOS") else "CUENTA DE YOUTUBE", fontFamily = Mono, fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
                        Text(c?.nombre ?: local?.nombre ?: "Cargando…", fontSize = 21.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.04).em, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                        val desde = remember { java.text.SimpleDateFormat("dd-MM-yyyy", java.util.Locale.getDefault()).format(java.util.Date(Ajustes.desde)) }
                        // La fecha es de cuando se instaló la app: no dice nada de una cuenta sin usuario.
                        if (local == null) Text("desde el $desde", fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.75f), modifier = Modifier.padding(top = 2.dp))
                        Text("Cambiar de cuenta", color = Pal.Sakura, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                    }
                }
                // El lomo vertical «TARJETA».
                Box(Modifier.width(34.dp).heightIn(min = 120.dp).align(Alignment.CenterVertically), contentAlignment = Alignment.Center) {
                    Text("TARJETA", fontFamily = Mono, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.5f), maxLines = 1,
                        softWrap = false, modifier = Modifier.vertical())
                }
            }
            // Debajo y a todo el ancho: al lado de la foto el texto salía cortado.
            if (local != null) PrimaryButton("Entrar con tu cuenta de YouTube", AppIcons.User, onVincular, Modifier.fillMaxWidth().padding(top = 12.dp))
        }
    }
}

/** Tarjeta de la biblioteca de Mochy: nombre arriba, el número enorme en gris abajo y 2 miniaturas en abanico en la esquina. */
@Composable
private fun TarjetaContador(nombre: String, numero: String, miniaturas: List<String>, modifier: Modifier, onClick: (() -> Unit)?) {
    TarjetaMochy(modifier.height(118.dp), radio = 24.dp, color = Color(0xFF141416), onClick = onClick) {
        Box(Modifier.fillMaxSize()) {
            miniaturas.reversed().forEachIndexed { i, url ->
                val j = miniaturas.size - 1 - i
                RedImagen(url, Modifier.align(Alignment.BottomEnd).offset(x = (14 - j * 26).dp, y = 12.dp).width(78.dp).aspectRatio(16f / 10f)
                    .rotate(if (j == 0) -8f else 10f).clip(RoundedCornerShape(12.dp)), anchoMax = 240)
            }
            Column(Modifier.padding(start = 18.dp, top = 16.dp)) {
                Text(nombre, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(numero, fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.62f), letterSpacing = (-0.04).em, lineHeight = 44.sp)
            }
        }
    }
}

/** Fila con interruptor (la usan otras pantallas viejas); ahora con el interruptor de Mochy. */
@Composable
fun AjusteSwitch(titulo: String, sub: String?, valor: Boolean, onChange: (Boolean) -> Unit) =
    FilaInterruptorMochy(null, titulo, sub, valor, onChange)

// ------------------------------------------------------------ Canal y lista

@Composable
fun CanalScreen(channelId: String, titulo: String, onOpen: (Video) -> Unit, onBack: () -> Unit) {
    var filas by remember(channelId) { mutableStateOf<List<Fila>?>(null) }
    var elegida by remember(channelId) { mutableStateOf(0) }
    val paginas = remember(channelId) { HashMap<Int, Pagina>() }
    var intento by remember(channelId) { mutableStateOf(0) }
    LaunchedEffect(channelId, intento) { filas = null; filas = intentar { Yt.canal(channelId) }.getOrDefault(emptyList()) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        val busca = remember(channelId) { BuscarEnCanal.de(channelId) }
        BarraVolver(titulo, { if (busca.abierta) busca.cerrar() else onBack() }, onBuscar = if (SuscripcionDeCanal.sirve(channelId) && !busca.abierta) busca::abrir else null)
        val f = filas
        FilaSuscribir(recordarSuscripcion(channelId, titulo, f?.flatMap { it.items }))
        if (busca.abierta) {
            val foco = remember { FocusRequester() }; val teclado = LocalSoftwareKeyboardController.current
            androidx.activity.compose.BackHandler { teclado?.hide(); busca.cerrar() }
            LaunchedEffect(Unit) { if (busca.pagina == null) runCatching { foco.requestFocus(); teclado?.show() } }
            CampoBusqueda(busca.texto, { busca.texto = it }, "Buscar en $titulo", { teclado?.hide(); busca.buscar() }, foco, Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                if (busca.texto.isEmpty()) RoundIconButton(AppIcons.Close, "Cerrar la búsqueda", { teclado?.hide(); busca.cerrar() }, Color.Transparent, 40.dp)
            }
        }
        val halladas = busca.pagina
        when {
            halladas != null -> androidx.compose.runtime.key(halladas) {
                FeedVertical(halladas, onOpen, vacio = { EmptyNote("No encontré nada con «${busca.buscado}»", "Prueba con otras palabras.") }, modifier = Modifier.weight(1f), estilo = Ajustes.estiloInicio)
            }
            f == null -> Siluetas(Ajustes.estiloInicio, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            f.isEmpty() -> Box(Modifier.padding(20.dp)) { EmptyNote("No pude abrir el canal", "Revisa la conexión y prueba de nuevo.") { GhostButton("Reintentar", AppIcons.Refresh, { intento++ }) } }
            else -> {
                if (f.size > 1) BandejaChips(f.map { it.title.ifBlank { "Videos" } }, elegida, { elegida = it }, padding = PaddingValues(horizontal = 20.dp, vertical = 6.dp))
                val p = paginas.getOrPut(elegida) { val fila = f[elegida]; Pagina { fila } }
                androidx.compose.runtime.key(elegida) {
                    // Una lista (ID «VL…», como llegan las listas de Buscar) sigue en orden con la reproducción automática.
                    val esLista = channelId.startsWith("VL")
                    if (esLista) FilaBotonesDeLista(titulo, p, onOpen)
                    FeedVertical(p, { v -> if (esLista) com.mochi.tube.data.Cola.poner(titulo, p.items.toList()); onOpen(v) },
                        vacio = { EmptyNote("Nada por aquí", "Este canal no tiene videos en esta sección.") }, modifier = Modifier.weight(1f),
                        estilo = Ajustes.estiloInicio)
                }
            }
        }
    }
}

@Composable
fun ListaScreen(titulo: String, pedir: suspend () -> Fila?, onOpen: (Video) -> Unit, vacio: String = "Cuando le agregues videos, aparecen aquí.", local: String? = null, partir: Boolean = false, onBack: () -> Unit) {
    // Una lista de la cuenta local cambia aquí mismo.
    MenuSabeDeLista(local)
    val suya = local?.let { com.mochi.tube.data.Locales.biblioteca.lista(it) }
    // El historial de una cuenta sin usuario, también: al quitar algo se arma de nuevo.
    val sacados = if (local == null && Yt.local) com.mochi.tube.data.Locales.biblioteca.vistos.count { it.fuera } else 0
    val pagina = remember(titulo, suya, sacados) { Pagina(pedir = pedir) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        BarraVolver(suya?.nombre ?: titulo, onBack, if (local != null && local != com.mochi.tube.data.Locales.LUEGO) ({ Guardar.lista = local }) else null)
        if (partir) FilaBotonesDeLista(suya?.nombre ?: titulo, pagina, onOpen)
        // Lo que abras de acá sigue en orden con la reproducción automática (cola).
        FeedVertical(pagina, { v -> com.mochi.tube.data.Cola.poner(titulo, pagina.items.toList()); onOpen(v) },
            vacio = { EmptyNote("Esta lista está vacía", vacio) }, modifier = Modifier.weight(1f), estilo = 1)
    }
}

/** «Seguir» y «Mezclar» bajo el título; con letra grande, el segundo baja. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FilaBotonesDeLista(titulo: String, p: Pagina, onOpen: (Video) -> Unit) = androidx.compose.foundation.layout.FlowRow(
    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { BotonesDeLista(titulo, p, onOpen) }

/** Botón atrás redondo de Mochy y el título grande al lado. */
@Composable
fun BarraVolver(titulo: String, onBack: () -> Unit, onMas: (() -> Unit)? = null, onBuscar: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        BotonAtras(onBack)
        Text(titulo, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.05).em, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 14.dp).weight(1f))
        if (onBuscar != null) RoundIconButton(AppIcons.Search, "Buscar en este canal", onBuscar, Pal.CardStrong)
        if (onMas != null) Box(Modifier.size(44.dp).clip(CircleShape).background(Pal.CardStrong).clickable(onClickLabel = "Opciones de la lista", onClick = onMas), contentAlignment = Alignment.Center) { Icon(com.mochi.diseno.AppIcons.More, "Opciones", Modifier.size(20.dp)) }
    }
}

/** Atajo de `clickable` para filas de texto y sugerencias. */
fun Modifier.clickableSimple(onClick: () -> Unit): Modifier = this.clickable(onClick = onClick)
