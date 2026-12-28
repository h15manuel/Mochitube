package com.mochi.tube.ui.tele

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.mochi.diseno.Accion
import com.mochi.diseno.AppIcons
import com.mochi.diseno.AvisoCorto
import com.mochi.diseno.EmptyNote
import com.mochi.diseno.FocoSurface
import com.mochi.diseno.Forma
import com.mochi.diseno.GhostButton
import com.mochi.diseno.HojaConfirmar
import com.mochi.diseno.HojaMenu
import com.mochi.diseno.Letra
import com.mochi.diseno.Pal
import com.mochi.diseno.Pill
import com.mochi.diseno.PrimaryButton
import com.mochi.diseno.ToggleRow
import com.mochi.diseno.coloresCampo
import com.mochi.diseno.quedaEnLaFila
import com.mochi.diseno.tecladoConOk
import com.mochi.diseno.tecladoOpciones
import com.mochi.diseno.toast
import com.mochi.diseno.volverAlElegido
import com.mochi.tube.data.Actualizador
import com.mochi.tube.data.Ajustes
import com.mochi.tube.data.Cola
import com.mochi.tube.data.Red
import com.mochi.tube.data.Yt
import com.mochi.tube.data.intentar
import com.mochi.tube.player.Reproductor
import com.mochi.tube.ui.EstadoBiblio
import com.mochi.tube.ui.EstadoInicio
import com.mochi.tube.ui.EstadoSubs
import com.mochi.tube.ui.RedImagen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
/** La app en la tele: menú arriba, la sección debajo y el video encima de todo. */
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
    val contenido = remember { FocusRequester() }
    var conFoco by remember { mutableStateOf(false) }
    var pedirMenu by remember { mutableStateOf(1) }
    // Al abrir la app y al volver a Inicio, el foco parte en el menú (después de que la pantalla se arma).
    LaunchedEffect(pedirMenu) { delay(120); if (!e.viendo) runCatching { menu.requestFocus() } }
    // Nunca queda la pantalla sin foco: al volver del video va a la tarjeta de donde saliste; si lo que tenía el foco
    // desapareció (cambió la página, terminó de cargar), a lo primero que haya.
    // Al abrir una página o volver de ella, el foco va a su contenido (Android lo mandaba a «Inicio»). Si cambiaste de
    // sección desde el menú, se queda en el menú.
    var paginasAntes by remember { mutableStateOf(e.pila.size) }
    LaunchedEffect(e.pila.size) {
        val antes = paginasAntes
        paginasAntes = e.pila.size
        if (e.pila.size == antes || (conFoco && com.mochi.diseno.TeclaTele.horizontal())) return@LaunchedEffect
        delay(150)
        if (e.recuperar == null && !e.viendo) runCatching { contenido.requestFocus() }
    }
    // Al cerrar el video, Android le da el foco a lo primero que encuentra: se lo devuelve a tu tarjeta igual.
    LaunchedEffect(e.viendo) { if (!e.viendo) e.volver?.let { v -> repeat(3) { delay(90); runCatching { v.requestFocus() } } } }
    LaunchedEffect(conFoco, e.viendo, e.menu == null) {
        if (conFoco || e.viendo || e.menu != null) return@LaunchedEffect
        delay(80); e.volver?.let { runCatching { it.requestFocus() } }
        delay(250)
        repeat(12) { n -> runCatching { (if (n == 11) menu else contenido).requestFocus() }; delay(300) }
    }
    // El video se cerró por su cuenta (se apagó el Short, terminó la sesión): se vuelve a la lista.
    LaunchedEffect(Reproductor.actual == null) { if (Reproductor.actual == null) e.viendo = false }
    BackHandler(!e.viendo && (e.pila.isNotEmpty() || e.tab != TabTele.INICIO)) {
        if (!e.atras()) { e.irA(TabTele.INICIO); pedirMenu++ }
    }
    val guardados = rememberSaveableStateHolder()
    Box(Modifier.fillMaxSize().background(Pal.Bg)) {
        // Con el video encima, lo de abajo sigue armado (para volver al mismo lugar) pero no se dibuja.
        Column(Modifier.fillMaxSize().drawWithContent { if (!e.viendo) drawContent() }.onFocusChanged { conFoco = it.hasFocus }
            .focusProperties { onEnter = { if (e.viendo) cancelFocusChange() } }.focusGroup()) {
            Row(
                Modifier.fillMaxWidth().padding(start = Margen, end = Margen, top = 20.dp, bottom = 8.dp).volverAlElegido(menu).quedaEnLaFila(),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                TabTele.entries.forEach { t ->
                    Pill(t.nombre, e.tab == t, onClick = { e.irA(t) }, icono = t.icono, alEnfocar = true,
                        modifier = if (e.tab == t) Modifier.focusRequester(menu) else Modifier)
                }
            }
            val pagina = e.pila.lastOrNull()
            Box(Modifier.fillMaxSize().focusRequester(contenido).focusGroup()) { guardados.SaveableStateProvider((pagina ?: e.tab).toString()) {
                when (pagina) {
                    is PaginaTele.Canal -> CanalTele(pagina)
                    is PaginaTele.Lista -> {
                        val p = remember(pagina) { e.pagina("lista:" + clave(pagina.video)) { pagina.video.raw?.let { Yt.abrirGrupo(it) } } }
                        GrillaVideos(p, pagina.video.title, "Esta lista está vacía.") { v -> Cola.poner(pagina.video.title, p.items.toList()); e.abrir(v) }
                    }
                    PaginaTele.Cuenta -> CuentaTele { if (e.pila.lastOrNull() == PaginaTele.Cuenta) e.atras() }
                    null -> when (e.tab) {
                        TabTele.INICIO -> InicioTele()
                        TabTele.SUBS -> if (conCuenta) GrillaVideos(EstadoSubs.pagina, "Suscripciones", "Cuando tus canales suban algo, aparece aquí.")
                            else SinCuenta("Entra con tu cuenta para ver los videos nuevos de tus canales.")
                        TabTele.BUSCAR -> BuscarTele()
                        TabTele.TU -> TuTele()
                        TabTele.AJUSTES -> AjustesTele()
                    }
                }
            } }
        }
        if (e.viendo && Reproductor.actual != null) ReproductorTele()
        AvisoCorto(Modifier.align(Alignment.TopCenter))
    }
    MenuDelVideo()
}

@Composable
private fun InicioTele() {
    val scope = rememberCoroutineScope()
    LaunchedEffect(Red.vuelta) { EstadoInicio.cargar(EstadoInicio.cargado && EstadoInicio.filas.isEmpty()) }
    val filas = remember(EstadoInicio.filas) { EstadoTele.filasDeInicio(EstadoInicio.filas) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = Margen), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Sin cuenta, YouTube no arma un Inicio propio: no es una falla, se ofrecen las secciones generales.
        if (EstadoInicio.cargado && EstadoInicio.filas.isEmpty() && !Yt.conCuenta()) item(key = "entra") { SinCuenta("Así Inicio te muestra videos para ti. Mientras tanto, puedes mirar lo de abajo.") }
        else if (EstadoInicio.cargado && EstadoInicio.filas.isEmpty()) item(key = "nota") {
            EmptyNote("YouTube no responde ahora", "Revisa el internet y prueba de nuevo.", Modifier.padding(horizontal = Margen)) {
                GhostButton("Reintentar", null, onClick = { scope.launch { EstadoInicio.cargar(true) } })
            }
        }
        items(filas, key = { "${it.titulo}-${System.identityHashCode(it)}" }) { FilaVideos(it) }
    }
}

@Composable
private fun CanalTele(c: PaginaTele.Canal) {
    val scope = rememberCoroutineScope()
    var filas by remember(c.id) { mutableStateOf<List<FilaTele>?>(null) }
    var intento by remember { mutableStateOf(0) }
    LaunchedEffect(c.id, intento) { filas = null; filas = EstadoTele.aFilas(intentar { Yt.canal(c.id) }.getOrDefault(emptyList()), "Videos") }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = Margen), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item(key = "nombre") { Text(c.nombre, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = Margen)) }
        val f = filas
        if (f == null) item(key = "carga") { Text("Cargando…", color = Pal.Muted, modifier = Modifier.padding(horizontal = Margen)) }
        else if (f.isEmpty()) item(key = "nota") {
            EmptyNote("No pude cargar este canal", "Revisa el internet y prueba de nuevo.", Modifier.padding(horizontal = Margen)) { GhostButton("Reintentar", null, onClick = { scope.launch { intento++ } }) }
        } else items(f, key = { System.identityHashCode(it) }) { FilaVideos(it) }
    }
}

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
    var sugerencias by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(b.buscado, Red.vuelta) {
        if (b.buscado.isEmpty()) return@LaunchedEffect
        filas = null
        filas = EstadoTele.aFilas(intentar { Yt.buscar(b.buscado) }.getOrDefault(emptyList()), "Resultados")
    }
    LaunchedEffect(b.texto) {
        if (b.texto.isBlank() || b.texto == b.buscado) { sugerencias = emptyList(); return@LaunchedEffect }
        delay(300); sugerencias = intentar { Yt.sugerenciasBusqueda(b.texto) }.getOrDefault(emptyList()).distinct().take(6)
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = Margen), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item(key = "campo") {
            TextField(
                b.texto, { b.texto = it.replace('\n', ' ').take(100) }, Modifier.fillMaxWidth().padding(horizontal = Margen).tecladoConOk(), singleLine = true,
                shape = Forma.Completa, colors = coloresCampo(), placeholder = { Text("¿Qué quieres ver? Aprieta OK para escribir", color = Pal.Muted) },
                keyboardOptions = tecladoOpciones(ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { teclado?.hide(); b.buscar(b.texto) }),
            )
        }
        val opciones = sugerencias.ifEmpty { if (b.buscado.isEmpty()) Ajustes.busquedas.take(6) else emptyList() }
        items(opciones, key = { "s-$it" }) { s -> FilaTexto(s, null) { teclado?.hide(); b.buscar(s) } }
        val f = filas
        if (f == null) item(key = "carga") { Text("Buscando «${b.buscado}»…", color = Pal.Muted, modifier = Modifier.padding(horizontal = Margen)) }
        else if (f.isEmpty() && b.buscado.isNotEmpty()) item(key = "nada") { EmptyNote("No encontré nada", "Prueba con otras palabras o revisa el internet.", Modifier.padding(horizontal = Margen)) }
        else items(f, key = { System.identityHashCode(it) }) { FilaVideos(it) }
    }
}

@Composable
private fun FilaTexto(texto: String, detalle: String?, onClick: () -> Unit) {
    FocoSurface(onClick, Modifier.fillMaxWidth().padding(horizontal = Margen), shape = Forma.Portada, color = Pal.Card) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(texto, fontSize = Letra.Texto, modifier = Modifier.weight(1f))
            if (detalle != null) Text(detalle, color = Pal.Muted, fontSize = Letra.Detalle)
        }
    }
}

@Composable
private fun SinCuenta(texto: String) {
    EmptyNote("Todavía no entras con tu cuenta", texto, Modifier.padding(horizontal = Margen, vertical = 8.dp)) {
        PrimaryButton("Entrar con tu cuenta de YouTube", null, onClick = { EstadoTele.entrar(PaginaTele.Cuenta) })
    }
}

@Composable
private fun TuTele() {
    if (!Yt.conCuenta()) { SinCuenta("Así ves tu historial, tus listas y los videos de tus canales."); return }
    LaunchedEffect(Unit) { EstadoBiblio.cargar() }
    val historial = remember { FilaTele("Historial", EstadoTele.pagina("historial") { Yt.historial() }) }
    val listas = remember { FilaTele("Tus listas", EstadoTele.pagina("listas") { Yt.listas() }) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = Margen), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item(key = "cuenta") {
            Row(Modifier.padding(horizontal = Margen), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                RedImagen(EstadoBiblio.cuenta?.foto, Modifier.size(56.dp).clip(Forma.Completa), anchoMax = 200, vacio = Pal.CardStrong)
                Text(EstadoBiblio.cuenta?.nombre ?: "Tu cuenta", style = MaterialTheme.typography.headlineSmall)
            }
        }
        item(key = "historial") { FilaVideos(historial) }
        item(key = "listas") { FilaVideos(listas) }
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
        intentar {
            Yt.vincular().collect { c ->
                if (c != null) { codigo = c; return@collect }
                EstadoBiblio.cargar(true); EstadoInicio.cargar(true); EstadoSubs.pagina.primera(true)
                toast(ctx, "Listo, entraste con tu cuenta"); onListo()
            }
        }.onFailure { error = true }
    }
    Row(Modifier.fillMaxSize().padding(horizontal = Margen, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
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

@Composable
private fun AjustesTele() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var elegir by remember { mutableStateOf(false) }
    var salir by remember { mutableStateOf(false) }
    val calidades = listOf(0 to "Automática", 2160 to "4K", 1440 to "1440p", 1080 to "1080p", 720 to "720p", 480 to "480p")
    val a = Actualizador
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = Margen), contentPadding = PaddingValues(top = 8.dp, bottom = Margen), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Ajustes", style = MaterialTheme.typography.headlineSmall) }
        item { FilaAjuste("Calidad máxima", calidades.firstOrNull { it.first == Ajustes.calidadMax }?.second ?: "${Ajustes.calidadMax}p") { elegir = true } }
        item { ToggleRow("Seguir con el próximo video", "Al terminar, espera 5 segundos y sigue solo", Ajustes.autoplay, onChange = Ajustes::cambiarAutoplay) }
        item { ToggleRow("Saltar publicidad dentro de los videos", "Usa SponsorBlock, hecho por la comunidad", Ajustes.sponsorBlock, onChange = Ajustes::cambiarSponsorBlock) }
        item { ToggleRow("Subtítulos", "Mostrarlos cuando el video los tenga", Ajustes.subtitulos, onChange = Ajustes::cambiarSubtitulos) }
        item { ToggleRow("Audio original", "En vez del doblaje automático", Ajustes.audioOriginal, onChange = Ajustes::cambiarAudioOriginal) }
        item { ToggleRow("Volumen parejo", "Sube lo bajo y baja lo fuerte", Ajustes.volumenEstable) { Ajustes.cambiarVolumenEstable(it); Reproductor.aplicarVolumenEstable() } }
        item { ToggleRow("HDR", "Si tu tele lo admite", Ajustes.hdr, onChange = Ajustes::cambiarHdr) }
        item { ToggleRow("Versiones de prueba", "Llegan antes, pero pueden fallar", Ajustes.versionesPrueba, onChange = Ajustes::cambiarVersionesPrueba) }
        item {
            val estado = when (a.estado) {
                Actualizador.Estado.REVISANDO -> "Revisando…"
                Actualizador.Estado.AL_DIA -> "Tienes la última versión"
                Actualizador.Estado.HAY -> "Hay una versión nueva: aprieta OK para instalarla"
                Actualizador.Estado.BAJANDO -> "Bajando… ${(a.progreso * 100).toInt()} %"
                Actualizador.Estado.INSTALANDO -> "Abriendo el instalador…"
                Actualizador.Estado.ERROR -> a.mensaje
                Actualizador.Estado.NADA -> "Versión ${a.buildInstalado(ctx)}"
            }
            FilaAjuste("Buscar actualizaciones", estado) { scope.launch { if (a.nueva != null) a.instalar(ctx) else a.revisar(ctx, forzar = true) } }
        }
        if (Yt.conCuenta()) item { FilaAjuste("Salir de tu cuenta", "") { salir = true } }
        item {
            Text("Diseño basado en Mochy Music, de realidkroo. Motor de SmartTube, de yuliskov. SponsorBlock, de Ajay Ramachandran.",
                color = Pal.Muted, fontSize = Letra.Detalle, modifier = Modifier.padding(top = 10.dp))
        }
    }
    if (elegir) HojaMenu("Calidad máxima", calidades.map { (h, n) -> Accion(n, elegida = Ajustes.calidadMax == h) { Ajustes.cambiarCalidad(h); Reproductor.aplicarPreferencias(); elegir = false } }) { elegir = false }
    if (salir) HojaConfirmar("¿Salir de tu cuenta?", "Tus listas e historial siguen en YouTube.", "Salir", { salir = false }) {
        salir = false
        scope.launch {
            intentar { Yt.salir() }
            EstadoTele.olvidar("historial"); EstadoTele.olvidar("listas")
            EstadoBiblio.cargar(true); EstadoInicio.cargar(true)
        }
    }
}

@Composable
private fun FilaAjuste(texto: String, detalle: String, onClick: () -> Unit) {
    FocoSurface(onClick, Modifier.fillMaxWidth(), shape = Forma.Portada, color = Pal.Card) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(texto, fontSize = Letra.Texto, modifier = Modifier.weight(1f))
            Text(detalle, color = Pal.Muted, fontSize = Letra.Detalle)
        }
    }
}

/** OK mantenido sobre un video. */
@Composable
private fun MenuDelVideo() {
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
            if (Yt.conCuenta()) add(Accion("Guardar en Ver más tarde", AppIcons.Reloj) {
                cerrar()
                scope.launch { toast(ctx, if (intentar { Yt.guardarEn("WL", id, true) }.isSuccess) "Guardado en Ver más tarde" else "No pude guardarlo. Prueba de nuevo") }
            })
        }
        val c = v.channelId
        if (c != null && v.kind != com.mochi.tube.data.Video.Kind.CHANNEL) add(Accion("Ir al canal", AppIcons.Library) { cerrar(); EstadoTele.cerrarVideo(); EstadoTele.entrar(PaginaTele.Canal(c, v.author)) })
    }
    HojaMenu(v.title, acciones, ::cerrar)
}
