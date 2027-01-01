package com.mochi.tube.ui

import com.mochi.tube.data.intentar
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochi.tube.data.Video
import com.mochi.tube.data.Yt
import com.mochi.tube.player.Reproductor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Lista de Shorts: la fila de YouTube y lo que se va sumando al bajar. */
object EstadoShorts {
    var items by mutableStateOf<List<Video>>(emptyList())
    var cargando by mutableStateOf(false)
    var pagina by mutableIntStateOf(0)
    /** Cambia cuando la lista empieza de nuevo: el pager parte otra vez desde el primero. */
    var generacion by mutableIntStateOf(0); private set
    /** El próximo ingreso conserva la lista: la abrió un Short tocado en otra pantalla, o vienes de mirar un canal. */
    var conservar = false
    private var sigue: String? = null
    private var pidiendo = false
    val gustados = mutableSetOf<String>()
    /** El Short no cabe sobre la barra de pestañas (pantalla baja): la barra se vuelve translúcida. */
    var barraTranslucida by mutableStateOf(false)

    /** YouTube no respondió (sin internet): se muestra «Reintentar» en vez de «No hay Shorts». */
    var fallo by mutableStateOf(false); private set

    /** La próxima tanda: la que sigue, una nueva si se acabó o, si YouTube cambió algo, la lista del motor. */
    suspend fun tanda(sigue: String?): com.mochi.tube.data.ShortsYt.Tanda? {
        val yt = com.mochi.tube.data.ShortsYt
        if (sigue != null) intentar { yt.seguir(sigue) }.getOrNull()?.takeIf { it.items.isNotEmpty() }?.let { return it }
        intentar { yt.primera() }.onFailure { android.util.Log.w("MochiTube", "Shorts recomendados: ${com.mochi.tube.player.Fallas.causa(it)}") }.getOrNull()?.takeIf { it.items.isNotEmpty() }?.let { return it }
        return intentar { Yt.shorts() }.getOrNull()?.let { com.mochi.tube.data.ShortsYt.Tanda(it.items, null) }
    }

    suspend fun cargar(forzar: Boolean = false) {
        // Si se abrió un Short tocado en otra pantalla, la lista tiene ese y los de su estante: igual se piden más.
        if (cargando || (items.size > 1 && !forzar)) return
        cargando = true
        try {
            val t = tanda(null)
            fallo = t == null
            if (t == null) return
            val nuevos = nuevosShorts(if (forzar) emptyList() else items, t.items, com.mochi.tube.data.Ajustes.shortsVistos)
                .ifEmpty { nuevosShorts(if (forzar) emptyList() else items, t.items, emptySet()) }
            sigue = t.sigue
            if (forzar) { items = nuevos; pagina = 0; generacion++ } else items = items + nuevos
        } finally { cargando = false }
    }

    /** Pide más hasta que llegue alguno que no hayas visto (a veces una tanda entera viene repetida). */
    suspend fun mas() {
        if (pidiendo || cargando) return
        pidiendo = true
        try {
            repeat(4) {
                val t = tanda(sigue) ?: return
                sigue = t.sigue
                val nuevos = nuevosShorts(items, t.items, com.mochi.tube.data.Ajustes.shortsVistos)
                if (nuevos.isNotEmpty()) { items = items + nuevos; return }
            }
        } finally { pidiendo = false }
    }

    /** Al entrar a Shorts: sigue con los que no has visto, en vez de mostrar otra vez los mismos. */
    fun alEntrar() {
        if (conservar) return
        renovar()
    }

    /** Cambió la cuenta: los recomendados y los corazones eran de la otra. */
    fun vaciar() { items = emptyList(); sigue = null; gustados.clear(); conservar = false; pagina = 0; generacion++ }

    fun renovar() {
        val vistos = com.mochi.tube.data.Ajustes.shortsVistos
        items = items.filter { it.id !in vistos }
        pagina = 0; generacion++
    }

    /**
     * Abrir un Short tocado en otra pantalla: va primero en la lista. [siguientes] (los otros del estante de Inicio)
     * van detrás, así al deslizar se sigue con ellos y después con los recomendados.
     */
    fun empezarCon(v: Video, siguientes: List<Video> = emptyList()) {
        // Si ya estaba en la lista con sus datos (título, canal), se usa ese (un enlace trae solo el ID).
        val v = items.firstOrNull { it.id == v.id && it.title.isNotBlank() } ?: v
        items = (listOf(v) + siguientes.filter { it.id != null } + items).distinctBy { it.id }
        pagina = 0; generacion++; conservar = true
    }
}

/** Lo que suma una tanda: con ID, sin repetir (el pager usa el ID como clave y uno repetido cerraba la app) y sin lo ya visto. */
internal fun nuevosShorts(ya: List<Video>, llegaron: List<Video>, vistos: Set<String>): List<Video> {
    val estan = ya.mapNotNull { it.id }.toHashSet()
    return llegaron.filter { v -> v.id != null && v.id !in vistos && estan.add(v.id) }
}

/**
 * Shorts a pantalla completa: se pasan deslizando para arriba, cada uno se repite, tocar pausa, doble toque da
 * «Me gusta» con un corazón que salta, y mantener apretado lo pone a 2×.
 */
@Composable
fun ShortsScreen(onCanal: (String, String) -> Unit) {
    val e = EstadoShorts
    remember { e.alEntrar(); true }
    LaunchedEffect(e.generacion) { e.conservar = false; if (e.items.size < 2) e.cargar() }
    val pedidos = rememberCoroutineScope()
    LaunchedEffect(com.mochi.tube.data.Red.vuelta) {
        if (com.mochi.tube.data.Red.vuelta > 0 && e.fallo && e.items.isEmpty()) e.cargar(true)
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when {
            e.items.isEmpty() && e.cargando -> Box(Modifier.align(Alignment.Center)) { Cargando() }
            e.items.isEmpty() && e.fallo -> Box(Modifier.align(Alignment.Center).padding(24.dp)) {
                val alcance = rememberCoroutineScope()
                SinConexion({ alcance.launch { e.cargar(true) } })
            }
            e.items.isEmpty() -> Box(Modifier.align(Alignment.Center).padding(24.dp)) {
                EmptyNote("No hay Shorts ahora", if (Yt.conCuenta()) "Prueba de nuevo en un ratito." else "Prueba de nuevo en un ratito, o entra con tu cuenta de YouTube para ver los que te recomienda.")
            }
            else -> androidx.compose.runtime.key(e.generacion) {
                val pager = rememberPagerState(initialPage = e.pagina.coerceIn(0, e.items.lastIndex)) { e.items.size }
                LaunchedEffect(pager, e.items) {
                    snapshotFlow { pager.settledPage }.collect { p ->
                        e.pagina = p
                        val v = e.items.getOrNull(p) ?: return@collect
                        com.mochi.tube.data.Ajustes.vioShort(v.id!!)
                        com.mochi.tube.enlace.Remoto.sonaraAqui()
                        Reproductor.abrir(v.id, v.title, v.author, v.thumb, short = true)
                        // Mientras suena este, se preparan los 3 que siguen (y el anterior), así el salto es inmediato.
                        Reproductor.precargarShorts(p, (listOf(p + 1, p + 2, p + 3, p - 1)).mapNotNull { i -> e.items.getOrNull(i)?.id?.let { i to it } })
                        // Aparte, para que pasar al siguiente nunca espere a que lleguen más.
                        if (p >= e.items.size - 6) pedidos.launch { e.mas() }
                    }
                }
                VerticalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { e.items[it].id!! }) { p ->
                    PaginaShort(e.items[p], p == pager.settledPage) { id, n -> e.conservar = true; onCanal(id, n) }
                }
            }
        }
        // (Sin título «Shorts»: la pestaña de abajo ya dice dónde estás y así el video sube.)
    }
}

@Composable
private fun PaginaShort(v: Video, actual: Boolean, onCanal: (String, String) -> Unit) {
    val ctx = LocalContext.current
    val vibra = androidx.compose.ui.platform.LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val suena = actual && Reproductor.actual?.videoId == v.id
    val horizontal = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    var gustado by remember(v.id) { mutableStateOf(v.id in EstadoShorts.gustados) }
    var corazon by remember { mutableStateOf<Offset?>(null) }
    var corazonMarca by remember { mutableIntStateOf(0) }
    var rapido by remember { mutableStateOf(false) }
    var pausaVisible by remember { mutableStateOf(false) }
    var progreso by remember { mutableFloatStateOf(0f) }
    val alaVista = rememberAlaVista()
    LaunchedEffect(suena) {
        while (suena) {
            if (!alaVista()) { delay(1000); continue }
            Reproductor.player?.let { p -> if (p.duration > 0) progreso = p.currentPosition.toFloat() / p.duration }
            delay(100)
        }
    }
    /** Una cuenta sin usuario ve los números, pero no opina. */
    fun puedeOpinar(): Boolean { val si = Yt.conCuenta(); if (!si) toast(ctx, Cuentas.SIN_USUARIO); return si }
    fun darGusto() {
        val id = v.id ?: return
        if (!puedeOpinar()) return
        if (!gustado) {
            gustado = true; EstadoShorts.gustados += id
            scope.launch { runCatching { Yt.meGusta(id, true) }.onFailure { gustado = false; EstadoShorts.gustados -= id; toast(ctx, "No pude guardarlo. Prueba de nuevo.") } }
        }
    }

    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(v.id) {
            detectTapGestures(
                onTap = {
                    Reproductor.alternar()
                    pausaVisible = true
                },
                onDoubleTap = { o -> if (Yt.conCuenta()) { corazon = o; corazonMarca++ }; darGusto(); vibra.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress) },
                onLongPress = { Reproductor.player?.setPlaybackSpeed(2f); rapido = true; vibra.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress) },
                onPress = { tryAwaitRelease(); if (rapido) { Reproductor.player?.setPlaybackSpeed(1f); rapido = false } },
            )
        },
    ) {
        // Dónde va el video, según el tamaño de CADA pantalla: el Short (9:16) a todo el ancho, pegado bajo la barra de
        // estado. Si cabe entero sobre la barra de pestañas, termina ahí (la barra no lo tapa); si la pantalla es más
        // baja, usa todo el alto y la barra de pestañas se vuelve translúcida (solo en Shorts).
        val arribaSis = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val abajoSis = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val reservaBarra = AltoBarra + 16.dp + abajoSis
        val altoVideo = maxWidth * 16f / 9f
        val cabe = !horizontal && arribaSis + altoVideo + reservaBarra <= maxHeight
        // Distancia del borde de abajo del video al borde de la pantalla: ahí van la línea de progreso y los textos.
        val bajoVideo = when { horizontal -> abajoSis; cabe -> maxHeight - arribaSis - altoVideo; else -> reservaBarra }
        if (actual) SideEffect { EstadoShorts.barraTranslucida = !horizontal && !cabe }
        val zona = when {
            horizontal -> Modifier.fillMaxSize()
            cabe -> Modifier.padding(top = arribaSis).fillMaxWidth().height(altoVideo)
            else -> Modifier.fillMaxSize()
        }
        Box(zona) {
            // Mientras carga (o en los vecinos) se ve la miniatura, con la forma del Short (9:16) y entera.
            if (horizontal) RedImagen(v.thumb, Modifier.fillMaxHeight().aspectRatio(9f / 16f).align(Alignment.Center), anchoMax = 720)
            else RedImagen(v.thumb, Modifier.fillMaxWidth().aspectRatio(9f / 16f).align(Alignment.Center), anchoMax = 720)
            // El video entero, sin recortar (agrandarlo para llenar se comía los costados).
            if (suena) VistaVideo(Modifier.fillMaxSize(), rellenar = false, textura = true, transparente = true)
        }

        // Sombra en la parte de abajo del video, para leer el título.
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = bajoVideo).fillMaxWidth().height(260.dp)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000)))))

        // Pausa grande que se apaga sola.
        LaunchedEffect(pausaVisible, Reproductor.reproduciendo) { if (pausaVisible && Reproductor.reproduciendo) { delay(500); pausaVisible = false } }
        // El ▶ solo si sigue detenido medio segundo (al arrancar un Short no parpadea).
        var detenido by remember(v.id) { mutableStateOf(false) }
        LaunchedEffect(suena, Reproductor.reproduciendo, Reproductor.cargando) {
            detenido = false
            if (suena && !Reproductor.reproduciendo && !Reproductor.cargando) { delay(500); detenido = true }
        }
        AnimatedVisibility(detenido, Modifier.align(Alignment.Center),
            enter = scaleIn(LocalMotion.current.bouncy(), 0.6f) + fadeIn(), exit = scaleOut(LocalMotion.current.spring(), 0.6f) + fadeOut()) {
            Box(Modifier.size(76.dp).clip(CircleShape).background(Color(0x66000000)), contentAlignment = Alignment.Center) {
                Icon(AppIcons.Play, null, Modifier.size(34.dp), tint = Color.White)
            }
        }
        if (rapido) Row(
            Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 56.dp).clip(RoundedCornerShape(20.dp))
                .background(Color(0xD9141416)).padding(horizontal = 14.dp, vertical = 6.dp),
        ) { Text("2×  ▸▸", fontWeight = FontWeight.Bold, fontSize = 13.sp) }

        // Corazón del doble toque: salta donde tocaste y se va para arriba.
        corazon?.let { o -> CorazonQueSalta(o, corazonMarca) { corazon = null } }

        // Botones a la derecha.
        Column(
            Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = bajoVideo + 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Números de «Me gusta» y «No me gusta» (Return YouTube Dislike), como en YouTube.
            var votos by remember(v.id) { mutableStateOf<com.mochi.tube.data.Dislikes.Votos?>(null) }
            var noGusta by remember(v.id) { mutableStateOf(false) }
            LaunchedEffect(v.id, actual) { if (actual && votos == null) v.id?.let { votos = com.mochi.tube.data.Dislikes.votosDe(it) } }
            val vt = votos
            BotonShort(if (gustado) AppIcons.CorazonLleno else AppIcons.Corazon,
                vt?.let { com.mochi.tube.data.Dislikes.corto(it.likes + if (gustado) 1 else 0) } ?: if (gustado) "Te gusta" else "Me gusta",
                if (gustado) Pal.Live else Color.White) {
                if (gustado) {
                    gustado = false; v.id?.let { id -> EstadoShorts.gustados -= id
                        scope.launch { runCatching { Yt.meGusta(id, false) }.onFailure { gustado = true; EstadoShorts.gustados += id; toast(ctx, "No pude guardarlo. Prueba de nuevo.") } } }
                } else darGusto()
            }
            BotonShort(AppIcons.NoMeGusta, vt?.let { com.mochi.tube.data.Dislikes.corto(it.dislikes + if (noGusta) 1 else 0) } ?: "No me gusta",
                if (noGusta) Color(0xFFB0B0B4) else Color.White) {
                val id = v.id ?: return@BotonShort
                if (!puedeOpinar()) return@BotonShort
                noGusta = !noGusta
                if (noGusta && gustado) { gustado = false; EstadoShorts.gustados -= id }
                val si = noGusta
                scope.launch { runCatching { Yt.noMeGusta(id, si) }.onFailure { noGusta = !si; toast(ctx, "No pude guardarlo. Prueba de nuevo.") } }
            }
            // Comentarios: la clave sale de la ficha del Short (las listas de Shorts no la traen); se pide al tocar.
            var hojaComentarios by remember(v.id) { mutableStateOf<String?>(null) }
            var pidiendoClave by remember(v.id) { mutableStateOf(false) }
            BotonShort(AppIcons.Chat, "Comentarios", Color.White) {
                val id = v.id ?: return@BotonShort
                if (pidiendoClave) return@BotonShort
                pidiendoClave = true
                scope.launch {
                    val clave = runCatching { Yt.ficha(id)?.commentsKey }.getOrNull()
                    pidiendoClave = false
                    if (clave == null) toast(ctx, "Este Short tiene los comentarios desactivados (o no cargaron).") else hojaComentarios = clave
                }
            }
            hojaComentarios?.let { clave -> v.id?.let { id -> HojaComentarios(id, clave) { hojaComentarios = null } } }
            BotonShort(AppIcons.Share, "Compartir", Color.White) {
                runCatching {
                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, "https://youtube.com/shorts/${v.id}"), "Compartir"))
                }
            }
        }

        // Título y canal abajo.
        Column(
            Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 80.dp, bottom = bajoVideo + 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                autorShort(v.author).takeIf { it != "@" } ?: "", fontWeight = FontWeight.Bold, fontSize = 15.sp,
                modifier = Modifier.clip(RoundedCornerShape(10.dp))
                    .then(v.channelId?.let { id -> Modifier.clickable(onClickLabel = "Abrir el canal") { onCanal(id, v.author) } } ?: Modifier),
            )
            Text(v.title, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp)
        }

        // Progreso finito abajo.
        Box(Modifier.align(Alignment.BottomStart).padding(bottom = bajoVideo).fillMaxWidth().height(2.dp).background(Color(0x33FFFFFF))) {
            Box(Modifier.fillMaxWidth(progreso.coerceIn(0f, 1f)).height(2.dp).background(Pal.Sakura))
        }
    }
}

@Composable
private fun BotonShort(icono: androidx.compose.ui.graphics.vector.ImageVector, texto: String, tinte: Color, onClick: () -> Unit) {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val motion = LocalMotion.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        androidx.compose.material3.Surface(
            onClick = onClick, shape = CircleShape, color = Color(0x40000000), interactionSource = src,
            modifier = Modifier.size(48.dp).pressScale(src),
        ) {
            Box(contentAlignment = Alignment.Center) {
                androidx.compose.animation.AnimatedContent(icono, transitionSpec = {
                    (scaleIn(motion.bouncy(), 0.4f) + fadeIn()) togetherWith fadeOut()
                }, label = "icono") { i -> Icon(i, texto, Modifier.size(26.dp), tint = tinte) }
            }
        }
        Text(texto, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun CorazonQueSalta(o: Offset, marca: Int, onFin: () -> Unit) {
    val escala = remember(marca) { Animatable(0.3f) }
    val subida = remember(marca) { Animatable(0f) }
    val alfa = remember(marca) { Animatable(1f) }
    LaunchedEffect(marca) {
        launch { escala.animateTo(1.15f, spring(dampingRatio = 0.45f, stiffness = 500f)) }
        delay(450)
        launch { subida.animateTo(-140f, spring(dampingRatio = 1f, stiffness = 120f)) }
        alfa.animateTo(0f, spring(dampingRatio = 1f, stiffness = 120f))
        onFin()
    }
    Icon(
        AppIcons.CorazonLleno, null, tint = Pal.Live,
        modifier = Modifier.offset { IntOffset((o.x - 48.dp.toPx()).roundToInt(), (o.y - 48.dp.toPx() + subida.value).roundToInt()) }
            .size(96.dp).graphicsLayer { scaleX = escala.value; scaleY = escala.value; alpha = alfa.value; rotationZ = -12f },
    )
}

/** YouTube a veces junta «Nombre • @usuario»: se muestra solo el @usuario (o el nombre con @ si no viene). */
internal fun autorShort(a: String): String {
    val partes = a.split("•").map { it.trim() }.filter { it.isNotEmpty() }
    val handle = partes.firstOrNull { it.startsWith("@") }
    return handle ?: ("@" + (partes.firstOrNull() ?: a).removePrefix("@"))
}
