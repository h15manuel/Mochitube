package com.mochi.tube.ui.tele

import androidx.activity.compose.BackHandler
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mochi.diseno.Accion
import com.mochi.diseno.AnimeBackground
import com.mochi.diseno.AppIcons
import com.mochi.diseno.AvisoCorto
import com.mochi.diseno.EmptyNote
import com.mochi.diseno.FocoSurface
import com.mochi.diseno.Forma
import com.mochi.diseno.GhostButton
import com.mochi.diseno.HojaMenu
import com.mochi.diseno.Letra
import com.mochi.diseno.LocalMotion
import com.mochi.diseno.Pal
import com.mochi.diseno.Pill
import com.mochi.diseno.PrimaryButton
import com.mochi.diseno.SectionTitle
import com.mochi.diseno.elegirAlEnfocar
import com.mochi.diseno.enFila
import com.mochi.diseno.focusRing
import com.mochi.diseno.quedaEnLaFila
import com.mochi.diseno.toast
import com.mochi.diseno.tonoLimpio
import com.mochi.diseno.volverAlElegido
import com.mochi.tube.data.Ajustes
import com.mochi.tube.data.Cola
import com.mochi.tube.data.Red
import com.mochi.tube.data.Video
import com.mochi.tube.data.Yt
import com.mochi.tube.data.intentar
import com.mochi.tube.player.Reproductor
import com.mochi.tube.ui.EstadoBiblio
import com.mochi.tube.ui.EstadoInicio
import com.mochi.tube.ui.EstadoSubs
import com.mochi.tube.ui.RedImagen
import com.mochi.tube.ui.colorDe
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** La app en la tele: la barra arriba, la sección pasando por debajo y el video encima de todo. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun TeleApp() {
    val e = EstadoTele
    val conCuenta = Yt.conCuenta()
    val menu = remember { FocusRequester() }
    // La cuenta llega unos segundos después de abrir: lo que se cargó sin ella se vuelve a pedir.
    LaunchedEffect(conCuenta) {
        if (conCuenta && EstadoInicio.cargadoSinCuenta) EstadoInicio.cargar(true)
        if (conCuenta && EstadoBiblio.sinCuenta) EstadoBiblio.cargar(true)
    }
    LaunchedEffect(com.mochi.tube.data.Locales.biblioteca, Yt.local) { if (Yt.local) { e.olvidarListasLocales(); EstadoBiblio.cargar(true) } }
    val contenido = remember { FocusRequester() }
    var conFoco by remember { mutableStateOf(false) }
    var pedirMenu by remember { mutableStateOf(1) }
    // Al abrir la app y al volver a Inicio, el foco parte en el menú (después de que la pantalla se arma).
    LaunchedEffect(pedirMenu) { delay(120); if (!e.encima) runCatching { menu.requestFocus() } }
    // Nunca queda la pantalla sin foco: al volver del video va a la tarjeta de donde saliste; si lo que tenía el foco
    // desapareció (cambió la página, terminó de cargar), a lo primero que haya.
    // Al abrir una página o volver de ella, el foco va a su contenido (Android lo mandaba a «Inicio»). Si cambiaste de
    // sección desde el menú, se queda en el menú.
    var paginasAntes by remember { mutableStateOf(e.pila.size) }
    LaunchedEffect(e.pila.size) {
        val antes = paginasAntes
        paginasAntes = e.pila.size
        if (e.pila.size == antes || (conFoco && com.mochi.diseno.TeclaTele.horizontal())) return@LaunchedEffect
        // Al volver, la tarjeta de donde saliste toma el foco sola; si ya no está, a lo primero de la pantalla.
        val aSuTarjeta = e.recuperar != null
        delay(if (aSuTarjeta) 700 else 150)
        if ((!aSuTarjeta || e.recuperar != null) && !e.encima) { e.recuperar = null; runCatching { contenido.requestFocus() } }
    }
    // Al cerrar el video, Android le da el foco a lo primero que encuentra: se lo devuelve a tu tarjeta igual.
    LaunchedEffect(e.encima) { if (!e.encima) e.volver?.let { v -> repeat(3) { delay(90); runCatching { v.requestFocus() } } } }
    LaunchedEffect(conFoco, e.encima, e.menu == null) {
        if (conFoco || e.encima || e.menu != null) return@LaunchedEffect
        delay(80); e.volver?.let { runCatching { it.requestFocus() } }
        delay(250)
        repeat(12) { n -> runCatching { (if (n == 11) menu else contenido).requestFocus() }; delay(300) }
    }
    // El video se cerró por su cuenta (se apagó el Short, terminó la sesión): se vuelve a la lista.
    LaunchedEffect(Reproductor.actual == null) { if (Reproductor.actual == null) e.viendo = false }
    BackHandler(!e.encima && (e.pila.isNotEmpty() || e.tab != TabTele.INICIO)) {
        if (!e.atras()) { e.irA(TabTele.INICIO); pedirMenu++ }
    }
    val guardados = rememberSaveableStateHolder()
    val pagina = e.pila.lastOrNull()
    val pantalla = (pagina ?: e.tab).toString()
    AnimeBackground(e.tinte, 0.8f, LocalMotion.current.reduce, alto = 0.55f, pantalla = "$pantalla#${e.alaBarra}") {
        // Con el video encima, lo de abajo sigue armado (para volver al mismo lugar) pero no se dibuja.
        Box(Modifier.fillMaxSize().drawWithContent { if (!e.encima) drawContent() }.onFocusChanged { conFoco = it.hasFocus }
            .focusProperties { onEnter = { if (e.encima) cancelFocusChange() } }.focusGroup()) {
            // ↑ desde lo primero de la pantalla vuelve a la barra, a la sección abierta.
            val mover = androidx.compose.ui.platform.LocalFocusManager.current
            Box(Modifier.fillMaxSize().onKeyEvent { k ->
                if (k.type != KeyEventType.KeyDown || k.key != Key.DirectionUp || pagina != null) false
                else { if (!mover.moveFocus(androidx.compose.ui.focus.FocusDirection.Up)) runCatching { menu.requestFocus() }; true }
            }.focusRequester(contenido).focusGroup()) { guardados.SaveableStateProvider(pantalla) {
                when (pagina) {
                    is PaginaTele.Canal -> CanalTele(pagina)
                    is PaginaTele.Lista -> ListaDeVideos(pagina.video.title, remember(pagina, pagina.video.playlistId?.let { com.mochi.tube.data.Locales.biblioteca.lista(it) }) {
                        // Una lista local cambia mientras se mira: con otro contenido es otra página.
                        e.pagina("lista:" + clave(pagina.video) + (pagina.video.playlistId?.let { com.mochi.tube.data.Locales.biblioteca.lista(it) }?.let { ":" + it.hashCode() } ?: "")) { Yt.abrirLista(pagina.video) }
                    }, deLista = true, partir = pagina.video.kind == Video.Kind.PLAYLIST, local = pagina.video.playlistId?.takeIf { com.mochi.tube.data.Locales.esLista(it) })
                    is PaginaTele.Seccion -> ListaDeVideos(pagina.s.nombre, e.seccion(pagina.s).pagina, deLista = false)
                    PaginaTele.Cuenta -> CuentaTele { if (e.pila.lastOrNull() == PaginaTele.Cuenta) e.atras() }
                    PaginaTele.Ajustes -> AjustesPortada()
                    is PaginaTele.Grupo -> AjustesPagina(pagina.g)
                    null -> when (e.tab) {
                        TabTele.INICIO -> InicioTele()
                        TabTele.SUBS -> SubsTele(conCuenta)
                        TabTele.BUSCAR -> BuscarTele()
                        TabTele.TU -> TuTele(conCuenta)
                    }
                }
            } }
            if (pagina == null) BarraTele(e.tab, e.bajada, menu) { runCatching { contenido.requestFocus() } }
        }
        if (e.oyendo && com.mochi.tube.musica.Musica.actual != null) MusicaTele() else if (e.viendo && Reproductor.actual != null && !Reproductor.musica) ReproductorTele()
        AvisoCorto(Modifier.align(Alignment.TopCenter))
    }
    MenuDelVideo()
    val ctx = LocalContext.current
    com.mochi.tube.ui.HojasDeListas { if ((e.pila.lastOrNull() as? PaginaTele.Lista)?.video?.playlistId?.let { com.mochi.tube.data.Locales.esLista(it) } == true) e.atras() }
    com.mochi.tube.ui.VentanaCuentas({ EstadoTele.entrar(PaginaTele.Cuenta) }) { (ctx as? android.app.Activity)?.moveTaskToBack(true) }
}

/** El nombre a la izquierda, las secciones en una cápsula al centro (solo su ícono; la elegida, con su nombre) y Ajustes a la derecha. */
@Composable
private fun BarraTele(actual: TabTele, oscura: Boolean, menu: FocusRequester, onBajar: () -> Unit) {
    val fondo by animateFloatAsState(if (oscura) 1f else 0f, label = "barra")
    val capsula = lerp(Pal.Bar.copy(alpha = 0.82f), Pal.Bar, fondo)
    val abierta = lerp(Pal.ElegidoSobreImagen, Pal.Alta, fondo)
    val quieta = LocalMotion.current.reduce
    Box(
        Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.60f + 0.35f * fondo), 0.7f to Color.Black.copy(alpha = 0.35f + 0.5f * fondo), 1f to Color.Transparent))
            // El contenido pasa por debajo de la barra y Android no lo veía «más abajo»: ↓ se lleva el foco a mano.
            .onPreviewKeyEvent { k -> if (k.key != Key.DirectionDown) false else { if (k.type == KeyEventType.KeyDown) onBajar(); true } }
            .onFocusChanged { if (it.hasFocus && com.mochi.diseno.TeclaTele.vertical()) EstadoTele.alaBarra++ }
            .volverAlElegido(menu).quedaEnLaFila().padding(start = Margen, end = Margen, top = 16.dp, bottom = 22.dp),
    ) {
        Text("Mochi Tube", fontWeight = FontWeight.Bold, fontSize = Letra.Seccion, modifier = Modifier.align(Alignment.CenterStart))
        Row(Modifier.align(Alignment.Center).background(capsula, Forma.Tarjeta).border(1.dp, Pal.Linea, Forma.Tarjeta).padding(5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TabTele.entries.forEach { t ->
                val elegida = t == actual
                val source = remember { MutableInteractionSource() }
                val encima by source.collectIsFocusedAsState()
                Surface(
                    onClick = { EstadoTele.irA(t) }, shape = Forma.Portada, color = if (encima) Pal.Text else if (elegida) abierta else Color.Transparent, contentColor = if (encima) Pal.Bg else Pal.Text, interactionSource = source,
                    modifier = Modifier.height(44.dp).then(if (elegida) Modifier.focusRequester(menu) else Modifier).elegirAlEnfocar(elegida) { EstadoTele.irA(t) }.focusRing(source, Forma.Portada).semantics { contentDescription = t.nombre },
                ) {
                    Row(Modifier.then(if (quieta) Modifier else Modifier.animateContentSize(androidx.compose.animation.core.spring(1f, 900f))).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(t.icono, contentDescription = null, modifier = Modifier.size(20.dp))
                        if (elegida) Text(t.nombre, fontSize = Letra.Texto, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp).clearAndSetSemantics { })
                    }
                }
            }
        }
        VolverALaMusica(Modifier.align(Alignment.CenterEnd).padding(end = 60.dp))
        val source = remember { MutableInteractionSource() }
        val encima by source.collectIsFocusedAsState()
        Surface(onClick = { EstadoTele.ultimaClave = null; EstadoTele.entrar(PaginaTele.Ajustes) }, shape = Forma.Completa, color = if (encima) Pal.Text else capsula, contentColor = if (encima) Pal.Bg else Pal.Text, interactionSource = source,
            modifier = Modifier.align(Alignment.CenterEnd).size(48.dp).focusRing(source, Forma.Completa).semantics { contentDescription = "Ajustes" }) {
            Box(contentAlignment = Alignment.Center) { Icon(AppIcons.Settings, contentDescription = null, modifier = Modifier.size(20.dp)) }
        }
    }
}

// ------------------------------------------------------------ Inicio

/** Lo que se dice al entrar, según la hora. */
internal fun saludo(hora: Int, nombre: String): Pair<String, String> {
    val n = if (nombre.isBlank()) "" else ", $nombre"
    return when (hora) {
        in 0..4 -> (if (nombre.isBlank()) "¿Todavía en pie? 👀" else "¿Sigues en pie$n? 👀") to "Un video y a dormir, ¿prometido? 💤"
        in 5..11 -> "Buenos días$n ☀️" to "Algo corto para partir el día"
        in 12..19 -> "Buenas tardes$n 👋" to "Aquí hay algo para ti"
        else -> "Buenas noches$n 🌙" to "Hora de descansar un rato"
    }
}

@Composable
private fun InicioTele() {
    val scope = rememberCoroutineScope()
    val e = EstadoTele
    LaunchedEffect(Red.vuelta) { EstadoInicio.cargar(EstadoInicio.cargado && EstadoInicio.filas.isEmpty()) }
    LaunchedEffect(Yt.conCuenta()) { EstadoBiblio.cargar() }
    val filas = remember(EstadoInicio.filas) { e.filasDeInicio(EstadoInicio.filas) }
    // Sin cuenta, YouTube no arma un Inicio propio: la portada y las filas salen de las secciones generales.
    val primera = filas.firstOrNull() ?: e.secciones.first()
    LaunchedEffect(primera, EstadoInicio.cargado) { if (EstadoInicio.cargado) primera.pagina.primera() }
    val ideas = primera.pagina.items.filter { it.kind == Video.Kind.VIDEO && !it.shorts && !it.upcoming && !it.live && it.id != null }.sortedBy { it.watched > 0 }.take(6)
    val seguir = EstadoBiblio.historial.filter { minutosQueQuedan(it) != null && !it.shorts }.take(15)
    ListaTele(arriba = 0.dp, espacio = 20.dp) {
        item(key = "portada") { PortadaTele(ideas, cargando = !EstadoInicio.cargado || !primera.pagina.listo && !primera.pagina.error) }
        if (primera.pagina.error) item(key = "nota") {
            EmptyNote("YouTube no responde ahora", "Revisa el internet y prueba de nuevo.", Modifier.padding(horizontal = Margen)) {
                GhostButton("Reintentar", null, onClick = { scope.launch { EstadoInicio.cargar(true); primera.pagina.primera(true) } })
            }
        }
        if (seguir.isNotEmpty()) item(key = "seguir") { FilaDe("Seguir viendo", seguir) }
        if (EstadoInicio.cargado && !Yt.conCuenta()) item(key = "entra") { Invitacion("Que Inicio sea tuyo", "Con tu cuenta de YouTube aparece lo que te gusta. Sin ella, Inicio aprende de lo que ves en esta tele.") }
        // Se turnan los dos tamaños, para que ninguna pantalla sea igual a la anterior.
        filas.forEachIndexed { i, f ->
            item(key = System.identityHashCode(f)) { FilaVideos(f, if (i % 2 == 0) Tamano.GRANDE else Tamano.NORMAL) }
            if (i == 0) item(key = "shorts") { FilaShorts(EstadoInicio.shorts) { EstadoInicio.masShorts() } }
        }
        if (filas.isEmpty()) item(key = "shorts") { FilaShorts(EstadoInicio.shorts) { EstadoInicio.masShorts() } }
        itemsIndexed(e.secciones.filter { it !== primera || filas.isNotEmpty() }, key = { _, f -> "s-" + f.titulo }) { i, f -> FilaVideos(f, if ((i + filas.size) % 2 == 0) Tamano.GRANDE else Tamano.NORMAL) }
    }
}

/** Dónde empieza la imagen de la portada y cuánto tarda en verse entera, como parte del ancho de la pantalla. */
private const val INICIO_IMAGEN = 0.22f
private const val BORDE_IMAGEN = 0.38f

/** La portada: una idea grande que se funde hacia el saludo y el título. Con ← → en las puntas se pasa a otra idea, que entra de lado. */
@Composable
private fun PortadaTele(ideas: List<Video>, cargando: Boolean) {
    var elegida by remember { mutableIntStateOf(0) }
    val cual = elegida.coerceIn(0, (ideas.size - 1).coerceAtLeast(0))
    val cal = remember { java.util.Calendar.getInstance() }
    val nombre = Ajustes.apodo.ifBlank { (EstadoBiblio.cuenta?.nombre ?: if (Yt.local) com.mochi.tube.data.Locales.actual.nombre.takeIf { it != "Invitado" } else null)?.substringBefore(' ').orEmpty().replaceFirstChar { it.uppercase() } }
    val (hola, frase) = saludo(cal.get(java.util.Calendar.HOUR_OF_DAY), nombre)
    val fecha = remember { java.text.SimpleDateFormat("EEEE d 'de' MMMM", java.util.Locale("es", "CL")).format(cal.time).replaceFirstChar { it.uppercase() } }
    val quieta = LocalMotion.current.reduce
    val lejos = with(androidx.compose.ui.platform.LocalDensity.current) { 140.dp.roundToPx() }
    val entra: androidx.compose.animation.AnimatedContentTransitionScope<Int>.() -> androidx.compose.animation.ContentTransform = {
        val lado = if (targetState > initialState) lejos else -lejos
        val curva = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f); val ms = if (quieta) 0 else 380
        ((slideInHorizontally(tween(ms, easing = curva)) { lado } + fadeIn(tween(ms, easing = curva))) togetherWith fadeOut(tween(if (quieta) 0 else 120))).using(null)
    }
    // Las de al lado se traen antes, para que entren ya con su imagen.
    LaunchedEffect(cual, ideas) { for (i in listOf(cual + 1, cual - 1)) ideas.getOrNull(i)?.thumb?.let { com.mochi.tube.data.Imagenes.cargar(it, 640) } }
    Box(Modifier.fillMaxWidth().height(392.dp)) {
        if (ideas.isNotEmpty()) AnimatedContent(cual, Modifier.align(Alignment.TopEnd).fillMaxWidth(1f - INICIO_IMAGEN).height(372.dp)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; clip = true }
            .drawWithContent {
                drawContent()
                // Bajo el texto la imagen va más oscura: sobre una clara o con letras, el título no se leía.
                drawRect(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.78f), 0.3f to Color.Black.copy(alpha = 0.62f), 0.56f to Color.Transparent))
                drawRect(Brush.horizontalGradient(0f to Color.Transparent, BORDE_IMAGEN / (1f - INICIO_IMAGEN) to Color.Black, 1f to Color.Black), blendMode = BlendMode.DstIn)
                drawRect(Brush.verticalGradient(0f to Color.Black, 0.55f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
            }, entra, label = "imagen de la portada") { i -> ideas.getOrNull(i)?.let { v ->
                // Muchas imágenes traen sus propias franjas negras arriba y abajo: se agranda lo justo para dejarlas fuera.
                var agranda by remember(v.id) { mutableFloatStateOf(1f) }
                Miniatura(v, Modifier.fillMaxSize().graphicsLayer { scaleX = agranda; scaleY = agranda }, grande = true) { b ->
                    EstadoTele.tinte = tinteVivo(b, Tonos.Rosa)
                    agranda = sinFranjas(b.width, b.height, 749f / 372f) { x, y -> b.getPixel(x, y) }
                }
            } }
        Column(Modifier.padding(start = Margen, top = BajoLaBarra).widthIn(max = 450.dp)) {
            // La imagen llega hasta detrás del texto: una sombra suave lo mantiene legible sobre una clara.
            val sombra = Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 2f), 14f)
            val chica = com.mochi.diseno.letra(color = Pal.MutedImagen, fontSize = Letra.Detalle).copy(shadow = sombra)
            Text(fecha, style = chica)
            Text(hola, style = MaterialTheme.typography.headlineSmall.copy(shadow = sombra))
            Text(frase, style = chica)
            androidx.compose.foundation.layout.Spacer(Modifier.height(24.dp))
            if (ideas.isEmpty()) {
                if (cargando) repeat(2) { i -> Box(Modifier.padding(bottom = 10.dp).width(if (i == 0) 380.dp else 240.dp).height(30.dp).clip(Forma.Completa).background(Pal.CardStrong)) }
                else Text("Baja para elegir algo", style = MaterialTheme.typography.headlineMedium)
            } else {
                AnimatedContent(cual, transitionSpec = entra, label = "texto de la portada") { i ->
                    val v = ideas.getOrNull(i) ?: return@AnimatedContent
                    Column {
                        var unaLinea by remember { mutableStateOf(false) }
                        Text(v.title, style = MaterialTheme.typography.headlineMedium.copy(shadow = sombra), maxLines = 2, overflow = TextOverflow.Ellipsis, onTextLayout = { unaLinea = it.lineCount == 1 })
                        Text(linea(v), style = chica, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                        // Un título corto ocupa lo mismo que uno largo: así los botones no saltan al pasar de idea.
                        if (unaLinea) Text("", style = MaterialTheme.typography.headlineMedium)
                    }
                }
                // Los botones no se mueven: el foco se queda donde estaba.
                fun Modifier.pasa(tecla: Key, paso: Int) = onPreviewKeyEvent { k ->
                    if (k.key != tecla || ideas.size < 2) false
                    else { if (k.type == KeyEventType.KeyDown && k.nativeKeyEvent.repeatCount == 0) elegida = (cual + paso).coerceIn(0, ideas.size - 1); true }
                }
                Row(Modifier.padding(top = 18.dp).quedaEnLaFila(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val foco = remember { FocusRequester() }
                    PrimaryButton("Ver ahora", AppIcons.Play, onClick = { EstadoTele.volver = foco; EstadoTele.ultimaClave = null; EstadoTele.abrir(ideas[cual]) }, modifier = Modifier.focusRequester(foco).pasa(Key.DirectionLeft, -1))
                    GhostButton("Más", AppIcons.More, onClick = { EstadoTele.menu = ideas[cual] }, modifier = Modifier.pasa(Key.DirectionRight, 1))
                }
            }
        }
        if (ideas.size > 1) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp).semantics { contentDescription = "Idea ${cual + 1} de ${ideas.size}" }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ideas.indices.forEach { i -> Punto(i == cual, quieta) }
        }
    }
}

/**
 * Cuánto agrandar una imagen de [ancho]×[alto], puesta en un marco de proporción [marco], para que no se vean sus franjas negras de arriba y
 * abajo. 1 si no tiene. Una franja son filas enteras casi negras, parecidas en los dos lados; una imagen oscura entera no cuenta.
 */
internal fun sinFranjas(ancho: Int, alto: Int, marco: Float, pixel: (Int, Int) -> Int): Float {
    if (ancho < 32 || alto < 32) return 1f
    fun negra(y: Int) = (1..15).all { k -> val c = pixel(ancho * k / 16, y); maxOf(c shr 16 and 255, c shr 8 and 255, c and 255) < 20 }
    val tope = alto * 3 / 10
    val arriba = (0 until tope).firstOrNull { !negra(it) } ?: return 1f
    val abajo = (0 until tope).firstOrNull { !negra(alto - 1 - it) } ?: return 1f
    val franja = minOf(arriba, abajo)
    if (franja == 0) return 1f
    // Una fila más, por el borde borroso entre la franja y la imagen. Lo que el marco ya recorta no hace falta agrandarlo.
    val util = alto - 2f * (franja + 1)
    val seVe = minOf(alto.toFloat(), ancho / marco)
    return (seVe / util).coerceIn(1f, 1.5f)
}

/** Aparte, para que su animación no rehaga toda la portada en cada cuadro. */
@Composable
private fun Punto(activo: Boolean, quieta: Boolean) {
    val ancho by animateDpAsState(if (activo) 22.dp else 6.dp, tween(if (quieta) 0 else 380), label = "punto")
    Box(Modifier.width(ancho).height(6.dp).clip(Forma.Completa).background(Pal.Text.copy(alpha = if (activo) 1f else 0.35f)))
}

/** Invitación a entrar con la cuenta: una tarjeta con su forma de color, no un aviso de error. */
@Composable
private fun Invitacion(titulo: String, texto: String) {
    Box(Modifier.fillMaxWidth().padding(horizontal = Margen).clip(Forma.Tarjeta).background(Pal.Card)) {
        Box(Modifier.matchParentSize()) { Box(Modifier.align(Alignment.TopEnd).offset(x = 40.dp, y = (-36).dp).size(210.dp).clip(Formas.Galleta).background(Tonos.Rosa.copy(alpha = 0.6f))) }
        Column(Modifier.padding(28.dp).widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(titulo, style = MaterialTheme.typography.headlineSmall)
            Text(texto, color = Pal.Muted, fontSize = Letra.Texto)
            GhostButton("Entrar con tu cuenta de YouTube", null, onClick = { EstadoTele.entrar(PaginaTele.Cuenta) }, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun TituloGrande(t: String, modifier: Modifier = Modifier) = Text(t, style = MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = modifier.padding(horizontal = Margen))

/** El color de arriba toma el de la primera imagen de la pantalla. */
@Composable
private fun TinteDe(url: String?, respaldo: Color) {
    LaunchedEffect(url) { EstadoTele.tinte = (if (url == null) null else com.mochi.tube.data.Imagenes.cargar(url, 480))?.let { tinteVivo(it, respaldo) } ?: respaldo }
}

/** Una imagen gris no da color: se usa el de la sección, para que ninguna pantalla quede en negro plano. */
private fun tinteVivo(b: android.graphics.Bitmap, respaldo: Color): Color {
    val c = tonoLimpio(colorDe(b).toArgb())
    val (h, s, l) = com.mochi.diseno.aHsl(c)
    return if (s < 0.12f) respaldo else Color(com.mochi.diseno.deHsl(h, s.coerceAtLeast(0.40f), l.coerceAtLeast(0.28f)))
}

// ------------------------------------------------------------ Suscripciones

@Composable
private fun SubsTele(conCuenta: Boolean) {
    if (!conCuenta && (!Yt.local || com.mochi.tube.data.Locales.biblioteca.canales.isEmpty())) {
        ListaTele {
            item { TituloGrande("Suscripciones") }
            item { Invitacion("Tus canales, todos juntos", "Abre un video y elige «Suscribirme»: lo nuevo de ese canal aparece aquí. O entra con tu cuenta y trae los que ya sigues.") }
            item { FilaVideos(EstadoTele.seccion(Yt.Seccion.EN_VIVO), Tamano.GRANDE) }
        }
        return
    }
    val p = EstadoSubs.aLaVista
    val scope = rememberCoroutineScope()
    LaunchedEffect(p, Red.vuelta) { p.primera(forzar = p.error) }
    LaunchedEffect(p) { EstadoSubs.cargarCanales() }
    val grupo = EstadoSubs.grupo
    val vivos = p.items.filter { it.live }
    val nuevos = p.items.filter { !it.live && !it.upcoming && !it.shorts }
    TinteDe((vivos.firstOrNull() ?: nuevos.firstOrNull())?.thumb, Tonos.Violeta)
    ListaTele {
        item(key = "titulo") { TituloGrande("Suscripciones") }
        val canales = EstadoSubs.canales.filter { !it.thumb.isNullOrBlank() && it.title.isNotBlank() }.distinctBy { clave(it) }
        if (canales.isNotEmpty()) item(key = "canales") {
            FilaTelePura(clave(canales.first()), espacio = 14.dp) { m -> items(canales, key = { clave(it) }) { CirculoCanal(it, Modifier.enFila(m, clave(it))) } }
        }
        val grupos = com.mochi.tube.data.MisGustos.actuales.grupos
        if (grupos.isNotEmpty()) item(key = "grupos") {
            val ids = listOf<String?>(null) + grupos.map { it.id }
            FilaTelePura("grupo-", espacio = 8.dp) { m -> items(ids, key = { "grupo-${it.orEmpty()}" }) { id -> Pill(grupos.firstOrNull { it.id == id }?.nombre ?: "Todos", grupo?.id == id, onClick = { EstadoSubs.verGrupo(id) }, modifier = Modifier.enFila(m, "grupo-${id.orEmpty()}")) } }
        }
        when {
            p.items.isEmpty() && p.error -> item(key = "nota") { EmptyNote("No pude cargar tus canales", "Revisa el internet y prueba de nuevo.", Modifier.padding(horizontal = Margen)) { GhostButton("Reintentar", null, onClick = { scope.launch { p.primera(true) } }) } }
            p.items.isEmpty() && !p.listo -> item(key = "carga") { FilaCargando("lo nuevo", Tamano.GRANDE) }
            p.items.isEmpty() -> item(key = "nada") { EmptyNote("Todavía no hay videos nuevos", "Cuando tus canales suban algo, aparece aquí.", Modifier.padding(horizontal = Margen)) }
        }
        if (vivos.isNotEmpty()) item(key = "vivo") { FilaDe("En vivo ahora", vivos, Tamano.GRANDE) }
        if (nuevos.isNotEmpty()) item(key = "nuevo") { FilaDe("Lo nuevo", nuevos.take(10), if (vivos.isEmpty()) Tamano.GRANDE else Tamano.NORMAL) }
        if (nuevos.size > 10) item(key = "antes") { FilaDe("Un poco antes", nuevos.drop(10).take(12), if (vivos.isEmpty()) Tamano.NORMAL else Tamano.GRANDE) }
        if (nuevos.size > 22) item(key = "mas") { FilaDe("Más de tus canales", nuevos.drop(22), alFinal = { p.mas() }) }
        else if (nuevos.isNotEmpty()) item(key = "pide") { LaunchedEffect(p.items.size) { p.mas() } } // pocos para llenar la última fila: se pide más al tiro
    }
}

// ------------------------------------------------------------ Un canal, una lista, una sección

@Composable
private fun CanalTele(c: PaginaTele.Canal) {
    var filas by remember(c.id) { mutableStateOf<List<FilaTele>?>(null) }
    var intento by remember { mutableIntStateOf(0) }
    LaunchedEffect(c.id, intento) { filas = null; filas = EstadoTele.aFilas(intentar { Yt.canal(c.id) }.getOrDefault(emptyList()), "Videos") }
    val foto = EstadoSubs.canales.firstOrNull { it.channelId == c.id || it.title == c.nombre }?.thumb
    val primero = filas?.firstOrNull()?.pagina?.items?.firstOrNull()
    TinteDe(foto ?: primero?.thumb, Tonos.Azul)
    val suscripcion = com.mochi.tube.ui.recordarSuscripcion(c.id, c.nombre, filas?.flatMap { it.pagina.items })
    val busca = remember(c.id) { com.mochi.tube.ui.BuscarEnCanal.de(c.id) }
    val lupa = remember { FocusRequester() }; val scope = rememberCoroutineScope()
    val cerrar = { busca.cerrar(); scope.launch { delay(60); runCatching { lupa.requestFocus() } }; Unit }
    androidx.activity.compose.BackHandler(busca.abierta) { cerrar() }
    val halladas = busca.pagina
    LaunchedEffect(halladas, Red.vuelta) { halladas?.let { p -> val nueva = !p.listo || p.error; p.primera(forzar = p.error); if (nueva) p.items.firstOrNull()?.let { EstadoTele.recuperar = clave(it) } } } // al volver, el foco va a donde estaba
    ListaTele(arriba = 28.dp) {
        item(key = "nombre") {
            Row(Modifier.padding(horizontal = Margen), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                BotonAtras { if (busca.abierta) cerrar() else EstadoTele.atras() }
                if (foto != null || primero != null) RedImagen(foto ?: primero?.thumb, Modifier.size(84.dp).clip(Forma.Completa), anchoMax = 240, vacio = Pal.CardStrong)
                Text(c.nombre, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                com.mochi.tube.ui.BotonSuscribir(suscripcion)
                if (com.mochi.tube.ui.SuscripcionDeCanal.sirve(c.id)) BotonRedondo(AppIcons.Search, "Buscar en este canal", { if (busca.abierta) cerrar() else busca.abrir() }, Modifier.focusRequester(lupa), activo = busca.abierta)
            }
        }
        if (busca.abierta) item(key = "campo") {
            val dictar = com.mochi.tube.ui.rememberDictado { busca.texto = it; busca.buscar() }
            Row(Modifier.padding(horizontal = Margen), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CampoTele(busca.texto, "Buscar en ${c.nombre}", { busca.texto = it.replace('\n', ' ').take(100) }, Modifier.weight(1f), AppIcons.Search, ImeAction.Search) { busca.buscar() }
                if (dictar != null) BotonRedondo(com.mochi.tube.ui.AppIcons.Micro, "Buscar por voz", dictar)
            }
        }
        val f = filas
        if (halladas != null) {
            if (halladas.items.isEmpty()) item(key = "nada") {
                when {
                    halladas.error -> EmptyNote("No pude buscar en este canal", "Revisa el internet y prueba de nuevo.", Modifier.padding(horizontal = Margen)) { GhostButton("Reintentar", null, onClick = { scope.launch { halladas.primera(true) } }) }
                    halladas.listo -> EmptyNote("No encontré nada con «${busca.buscado}»", "Prueba con otras palabras.", Modifier.padding(horizontal = Margen))
                    else -> FilaCargando("los videos", Tamano.GRANDE)
                }
            }
            val pares = halladas.items.chunked(2)
            itemsIndexed(pares, key = { _, par -> "h" + clave(par.first()) }) { i, par ->
                if (i >= pares.size - 2) LaunchedEffect(halladas.items.size) { halladas.mas() }
                Row(Modifier.fillMaxWidth().padding(horizontal = Margen - 10.dp).quedaEnLaFila(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    par.forEach { v -> VideoEnLista(v, Modifier.weight(1f)) { EstadoTele.abrir(v) } }
                    if (par.size == 1) Box(Modifier.weight(1f))
                }
            }
        } else if (f == null) item(key = "carga") { FilaCargando("los videos", Tamano.GRANDE) }
        else if (f.isEmpty()) item(key = "nota") {
            EmptyNote("No pude cargar este canal", "Revisa el internet y prueba de nuevo.", Modifier.padding(horizontal = Margen)) { GhostButton("Reintentar", null, onClick = { intento++ }) }
        } else itemsIndexed(f, key = { _, x -> System.identityHashCode(x) }) { i, x -> FilaVideos(x, if (i % 2 == 0) Tamano.GRANDE else Tamano.NORMAL) }
    }
}

@Composable
private fun ListaDeVideos(titulo: String, p: com.mochi.tube.ui.Pagina, deLista: Boolean, local: String? = null, partir: Boolean = false) {
    val scope = rememberCoroutineScope()
    com.mochi.tube.ui.MenuSabeDeLista(local)
    LaunchedEffect(p, Red.vuelta) { p.primera(forzar = p.error) }
    val abrir = { v: Video -> if (deLista) Cola.poner(titulo, p.items.toList()); EstadoTele.abrir(v) }
    TinteDe(p.items.firstOrNull()?.thumb, Tonos.Agua)
    ListaTele(arriba = 28.dp, espacio = 12.dp) {
        item(key = "titulo") {
            Row(Modifier.padding(horizontal = Margen), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                BotonAtras { EstadoTele.atras() }
                Text(local?.let { com.mochi.tube.data.Locales.biblioteca.lista(it)?.nombre } ?: titulo, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (local != null && local != com.mochi.tube.data.Locales.LUEGO) GhostButton("Opciones", AppIcons.More, onClick = { com.mochi.tube.ui.Guardar.lista = local })
            }
        }
        if (partir && p.items.isNotEmpty()) item(key = "partir") {
            // Al entrar, el foco va a «Seguir»; al volver de un video abierto desde aquí, también.
            val foco = remember { FocusRequester() }; var puesto by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(Unit) { if (!puesto) { puesto = true; delay(150); runCatching { foco.requestFocus() } } }
            Row(Modifier.padding(horizontal = Margen), horizontalArrangement = Arrangement.spacedBy(12.dp)) { com.mochi.tube.ui.BotonesDeLista(titulo, p, { EstadoTele.volver = foco; EstadoTele.abrir(it) }, Modifier.focusRequester(foco)) }
        }
        if (p.items.isEmpty()) item(key = "nota") {
            when {
                p.error -> EmptyNote("No pude cargar los videos", "Revisa el internet y prueba de nuevo.", Modifier.padding(horizontal = Margen)) { GhostButton("Reintentar", null, onClick = { scope.launch { p.primera(true) } }) }
                p.listo -> EmptyNote("Todavía no hay nada", "Lo que guardes aquí va a aparecer en esta pantalla.", Modifier.padding(horizontal = Margen))
                else -> FilaCargando(titulo, Tamano.GRANDE)
            }
        }
        p.items.firstOrNull()?.let { v -> item(key = "primero") { VideoDestacado(v, if (partir) "El primero" else if (deLista) "Parte por aquí" else "Lo primero", onClick = { abrir(v) }) } }
        val resto = p.items.drop(1).chunked(2)
        itemsIndexed(resto, key = { _, par -> clave(par.first()) }) { i, par ->
            if (i >= resto.size - 2) LaunchedEffect(p.items.size) { p.mas() }
            Row(Modifier.fillMaxWidth().padding(horizontal = Margen - 10.dp).quedaEnLaFila(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                par.forEach { v -> VideoEnLista(v, Modifier.weight(1f)) { abrir(v) } }
                if (par.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

// ------------------------------------------------------------ Buscar

/** Lo que se está buscando (se conserva al cambiar de sección). */
object BusquedaTele {
    var texto by mutableStateOf("")
    var buscado by mutableStateOf("")
    fun buscar(t: String) { val q = t.trim(); if (q.isEmpty()) return; texto = q; buscado = q; Ajustes.recordarBusqueda(q) }
}

@Composable
private fun BuscarTele() {
    val b = BusquedaTele
    val teclado = LocalSoftwareKeyboardController.current
    var filas by remember { mutableStateOf<List<FilaTele>?>(emptyList()) }
    var primero by remember { mutableStateOf<Video?>(null) }
    var sugerencias by remember { mutableStateOf<List<String>>(emptyList()) }
    var fallo by remember { mutableStateOf(false) }; var intento by remember { mutableIntStateOf(0) }
    LaunchedEffect(b.buscado, intento, Red.vuelta) {
        fallo = false
        if (b.buscado.isEmpty()) { filas = emptyList(); primero = null; return@LaunchedEffect }
        filas = null; primero = null
        val r = intentar { Yt.buscar(b.buscado) }.getOrElse { fallo = true; emptyList() }
        primero = r.firstOrNull()?.items?.firstOrNull { it.kind == Video.Kind.VIDEO && !it.shorts }
        // El primero ya va en grande arriba: no se repite abajo. Y el título largo de YouTube sobra.
        filas = EstadoTele.aFilas(r.mapIndexed { i, f -> if (i == 0) f.copy(title = "Más resultados", items = f.items.filter { it.id == null || it.id != primero?.id }) else f }, "Más resultados")
        // Lo que tenía el foco (la búsqueda reciente) ya no está: pasa al primer resultado.
        primero?.let { EstadoTele.recuperar = clave(it) }
    }
    LaunchedEffect(b.texto) {
        if (b.texto.isBlank()) { sugerencias = emptyList(); b.buscado = ""; return@LaunchedEffect }
        if (b.texto == b.buscado) { sugerencias = emptyList(); return@LaunchedEffect }
        delay(300); sugerencias = intentar { Yt.sugerenciasBusqueda(b.texto) }.getOrDefault(emptyList()).distinct().take(8)
    }
    TinteDe(primero?.thumb, Tonos.Azul)
    ListaTele {
        item(key = "titulo") { TituloGrande("Buscar") }
        item(key = "campo") {
            val dictar = com.mochi.tube.ui.rememberDictado { b.buscar(it) }
            Row(Modifier.padding(horizontal = Margen), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CampoTele(b.texto, "¿Qué quieres ver?", { b.texto = it.replace('\n', ' ').take(100) }, Modifier.weight(1f), AppIcons.Search, ImeAction.Search) { b.buscar(b.texto) }
                if (dictar != null) BotonRedondo(com.mochi.tube.ui.AppIcons.Micro, "Buscar por voz", dictar)
            }
        }
        val opciones = sugerencias.ifEmpty { if (b.buscado.isEmpty()) Ajustes.busquedas.take(8) else emptyList() }
        if (opciones.isNotEmpty()) item(key = "opciones") {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (sugerencias.isEmpty()) SectionTitle("Hace poco buscaste", Modifier.padding(horizontal = Margen))
                FilaTelePura(opciones.first(), espacio = 8.dp) { m -> items(opciones, key = { it }) { s -> Pill(s, false, onClick = { teclado?.hide(); b.buscar(s) }, modifier = Modifier.enFila(m, s)) } }
            }
        }
        val f = filas
        when {
            b.buscado.isEmpty() -> item(key = "categorias") { Categorias() }
            f == null -> item(key = "carga") { FilaCargando("resultados", Tamano.GRANDE) }
            fallo -> item(key = "fallo") {
                val foco = remember { FocusRequester() }
                LaunchedEffect(Unit) { delay(150); runCatching { foco.requestFocus() } }
                EmptyNote("YouTube no responde ahora", "Revisa el internet y prueba de nuevo.", Modifier.padding(horizontal = Margen)) { GhostButton("Reintentar", null, modifier = Modifier.focusRequester(foco), onClick = { intento++ }) }
            }
            f.isEmpty() -> item(key = "nada") { EmptyNote("No encontré nada con «${b.buscado}»", "Prueba con otras palabras.", Modifier.padding(horizontal = Margen)) }
            else -> {
                primero?.let { v -> item(key = "primero") { VideoDestacado(v, "Lo que más se parece") } }
                itemsIndexed(f, key = { _, x -> System.identityHashCode(x) }) { i, x -> FilaVideos(x, if (i % 2 == 0) Tamano.NORMAL else Tamano.GRANDE) }
            }
        }
    }
}

/** Las secciones de YouTube como tarjetas de color con una portada inclinada en la esquina. */
@Composable
private fun Categorias() {
    val tonos = listOf(Tonos.Violeta, Tonos.Azul, Tonos.Agua, Tonos.Rojo, Tonos.Celeste, Tonos.Verde)
    Column(Modifier.padding(horizontal = Margen), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Para mirar un rato", style = MaterialTheme.typography.titleLarge)
        Yt.Seccion.entries.chunked(3).forEach { fila ->
            Row(Modifier.quedaEnLaFila(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                fila.forEach { s ->
                    val p = EstadoTele.seccion(s).pagina
                    LaunchedEffect(p) { p.primera() }
                    FocoSurface({ EstadoTele.ultimaClave = null; EstadoTele.entrar(PaginaTele.Seccion(s)) }, Modifier.weight(1f).height(124.dp), shape = Forma.Tarjeta, color = tonos[s.ordinal % tonos.size]) {
                        Box(Modifier.fillMaxSize().clip(Forma.Tarjeta)) {
                            p.items.firstOrNull { !it.shorts }?.let { v ->
                                Miniatura(v, Modifier.align(Alignment.BottomEnd).offset(x = 26.dp, y = 18.dp).rotate(14f).width(150.dp).aspectRatio(16f / 9f).clip(Forma.Portada))
                            }
                            Text(s.nombre, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(20.dp))
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------ Tú

@Composable
private fun TuTele(conCuenta: Boolean) {
    if (Yt.local) {
        TuLocal(); return
    }
    if (!conCuenta) {
        ListaTele {
            item { TituloGrande("Tú") }
            item { Invitacion("Este es tu lugar", "Con tu cuenta aquí ves lo que dejaste a medias, tu historial y tus listas.") }
            item { FilaVideos(EstadoTele.seccion(Yt.Seccion.MUSICA), Tamano.GRANDE) }
        }
        return
    }
    LaunchedEffect(Unit) { EstadoBiblio.cargar() }
    val historial = remember { FilaTele("Lo que viste", EstadoTele.pagina("historial") { Yt.historial() }) }
    val listas = remember { FilaTele("Tus listas", EstadoTele.pagina("listas") { Yt.listas() }) }
    val cuenta = EstadoBiblio.cuenta
    TinteDe(cuenta?.foto, Tonos.Agua)
    ListaTele {
        item(key = "cuenta") {
            Box(Modifier.fillMaxWidth().padding(horizontal = Margen).clip(Forma.Tarjeta).background(Pal.Card)) {
                Box(Modifier.matchParentSize()) { Box(Modifier.align(Alignment.TopEnd).offset(x = 40.dp, y = (-40).dp).size(190.dp).clip(Formas.Galleta).background(EstadoTele.tinte)) }
                Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    RedImagen(cuenta?.foto, Modifier.size(88.dp).clip(Forma.Completa), anchoMax = 300, vacio = Pal.CardStrong)
                    Column {
                        Text(Ajustes.apodo.ifBlank { cuenta?.nombre?.split(' ')?.joinToString(" ") { x -> x.replaceFirstChar { it.uppercase() } } ?: "Tu cuenta" }, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        // Solo si ya hay un dato de verdad: lo cuenta esta tele, no tu cuenta.
                        val horas = Ajustes.segundosVistos / 3600
                        Text(if (horas >= 1) "Llevas $horas ${if (horas == 1L) "hora" else "horas"} viendo en esta tele" else "Tu rincón en la tele", color = Pal.Muted, fontSize = Letra.Texto)
                        GhostButton("Cambiar de cuenta", null, onClick = { com.mochi.tube.ui.Cuentas.abierta = true }, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
        item(key = "historial") { FilaVideos(historial) }
        item(key = "listas") { FilaVideos(listas, Tamano.GRANDE) }
    }
}

/** «Tú» con una cuenta que vive solo en esta tele. */
@Composable
private fun TuLocal() {
    val p = com.mochi.tube.data.Locales.actual
    TinteDe(EstadoBiblio.historial.firstOrNull()?.thumb, Tonos.Agua)
    ListaTele {
        item(key = "cuenta") {
            Box(Modifier.fillMaxWidth().padding(horizontal = Margen).clip(Forma.Tarjeta).background(Pal.Card)) {
                Box(Modifier.matchParentSize()) { Box(Modifier.align(Alignment.TopEnd).offset(x = 40.dp, y = (-40).dp).size(190.dp).clip(Formas.Galleta).background(EstadoTele.tinte)) }
                Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    com.mochi.tube.ui.ImagenCuenta(p, Modifier.size(88.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(p.nombre, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (p.con.isEmpty()) "Vive solo en esta tele, sin usuario de YouTube" else "La misma que en tu celular, sin usuario de YouTube", color = Pal.Muted, fontSize = Letra.Texto)
                        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GhostButton("Cambiar de cuenta", null, onClick = { com.mochi.tube.ui.Cuentas.abierta = true })
                            GhostButton("Crear una lista", AppIcons.Plus, onClick = { com.mochi.tube.ui.Guardar.crear = true })
                        }
                    }
                }
            }
        }
        if (EstadoBiblio.historial.isEmpty() && EstadoBiblio.listas.isEmpty()) item(key = "nada") { EmptyNote("Aquí queda lo que veas", "Tu historial y lo que guardes para después aparecen en esta pantalla.", Modifier.padding(horizontal = Margen)) }
        if (EstadoBiblio.historial.isNotEmpty()) item(key = "historial") { FilaDe("Lo que viste", EstadoBiblio.historial.take(60)) }
        if (EstadoBiblio.listas.isNotEmpty()) item(key = "listas") { FilaDe("Tus listas", EstadoBiblio.listas, Tamano.GRANDE) }
    }
}

/** Entrar con la cuenta de YouTube: un código que se escribe en el celular. La app nunca ve la contraseña. */
@Composable
private fun CuentaTele(onListo: () -> Unit) {
    val ctx = LocalContext.current
    var codigo by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf(false) }
    var intento by remember { mutableStateOf(0) }
    LaunchedEffect(intento) {
        codigo = null; error = false
        com.mochi.tube.ui.Cuentas.soltarVideo()
        intentar {
            Yt.vincular().collect { c ->
                if (c != null) { codigo = c; return@collect }
                com.mochi.tube.ui.Cuentas.recargar()
                toast(ctx, "Listo, entraste con tu cuenta"); onListo()
            }
        }.onFailure { error = true }
    }
    Row(Modifier.fillMaxSize().padding(horizontal = Margen, vertical = 48.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Entrar con tu cuenta de YouTube", style = MaterialTheme.typography.headlineMedium)
            if (error) EmptyNote("YouTube no dio un código ahora", "Espera un momento y prueba de nuevo.") { GhostButton("Probar de nuevo", null, onClick = { intento++ }) }
            else {
                Text("1. En tu celular, apunta la cámara al cuadrado o entra a yt.be/activate")
                Text("2. Elige tu cuenta y escribe este código:")
                Text(codigo ?: "Pidiendo el código…", style = MaterialTheme.typography.displayLarge, color = if (codigo == null) Pal.Muted else Pal.Sakura)
                Text("Esta pantalla se cierra sola cuando termines.", color = Pal.Muted, fontSize = Letra.Detalle)
                GhostButton("Cancelar", null, onClick = onListo)
            }
        }
        if (!error) CodigoQr("https://yt.be/activate", Modifier.size(220.dp))
    }
}

/** OK mantenido sobre un video. */
@Composable
internal fun MenuDelVideo() {
    com.mochi.tube.ui.AvisoDeshacer()
    com.mochi.tube.ui.OfrecerCola(EstadoTele::abrir)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()   // antes del return: guardar sigue aunque el menú ya se cerró
    val v = EstadoTele.menu ?: return
    fun cerrar() { EstadoTele.menu = null }
    val id = v.id
    val acciones = buildList {
        add(Accion("Ver ahora", AppIcons.Play) { cerrar(); EstadoTele.abrir(v) })
        if (v.kind == com.mochi.tube.data.Video.Kind.VIDEO && id != null) {
            add(Accion("Ver a continuación", AppIcons.Avanza) { cerrar(); Cola.agregarSiguiente(v); toast(ctx, "Va después del video actual") })
            add(Accion("Agregar a la cola", AppIcons.Plus) { cerrar(); Cola.agregarAlFinal(v); toast(ctx, "Agregado al final de la cola") })
            if (Yt.conCuenta() || Yt.local) {
                val quitar = com.mochi.tube.ui.EstadoMenu.quitarDe(v)
                quitar.forEach { l -> add(Accion("Quitar de «${l.nombre}»", if (l.id == com.mochi.tube.data.Locales.LUEGO) AppIcons.Reloj else com.mochi.tube.ui.AppIcons.Lista) { cerrar(); com.mochi.tube.ui.EstadoMenu.quitar(v, l); toast(ctx, "Quitado de «${l.nombre}»") }) }
                if (quitar.none { it.id == com.mochi.tube.data.Locales.LUEGO }) add(Accion("Guardar en Ver más tarde", AppIcons.Reloj) { cerrar(); scope.launch { toast(ctx, if (intentar { Yt.guardarLuego(v) }.isSuccess) "Guardado en Ver más tarde" else "No pude guardarlo. Prueba de nuevo") } })
                add(Accion("Guardar en una lista…", com.mochi.tube.ui.AppIcons.Lista) { cerrar(); com.mochi.tube.ui.Guardar.video = v })
            }
        }
        val n = com.mochi.tube.ui.NoMeInteresa
        if (n.sirveHistorial(v)) add(Accion("Quitar del historial", AppIcons.Reloj) { cerrar(); n.sacarDelHistorial(v) })
        if (n.sirve(v)) add(Accion("No me interesa", com.mochi.tube.ui.AppIcons.Close) { cerrar(); n.video(v) })
        if (n.sirveCanal(v)) add(Accion("No recomendar este canal", com.mochi.tube.ui.AppIcons.Close) { cerrar(); scope.launch { if (!n.canal(v)) toast(ctx, "No pude saber de qué canal es") } })
        val c = v.channelId
        if (c != null && v.kind != com.mochi.tube.data.Video.Kind.CHANNEL) add(Accion("Ir al canal", AppIcons.Library) { cerrar(); EstadoTele.cerrarVideo(); EstadoTele.entrar(PaginaTele.Canal(c, v.author)) })
    }
    HojaMenu(v.title, acciones, ::cerrar)
}
