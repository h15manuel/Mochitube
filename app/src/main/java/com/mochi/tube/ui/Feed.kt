package com.mochi.tube.ui

import com.mochi.tube.data.intentar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.mochi.tube.data.Fila
import com.mochi.tube.data.Video
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Lista de videos que se sigue cargando sola al llegar abajo (como YouTube). Vive fuera de la pantalla para que al
 * cambiar de pestaña no se pierda lo cargado ni dónde estabas.
 */
class Pagina(
    /** De dónde sale otra tanda cuando YouTube dice que no hay más (Inicio no termina nunca); null = la lista tiene final. */
    private val renovar: (suspend () -> Fila?)? = null,
    /** Son recomendaciones: lo que elegiste no ver no entra, y sale al momento de ocultarlo. */
    private val recomienda: Boolean = false,
    private val pedir: suspend () -> Fila?,
) {
    init { if (recomienda) abiertas += java.lang.ref.WeakReference(this) }
    private fun sirve(v: Video) = !recomienda || com.mochi.tube.data.MisGustos.pasa(v)

    val items = mutableStateListOf<Video>()
    var cargando by mutableStateOf(false); private set
    var error by mutableStateOf(false); private set
    var listo by mutableStateOf(false); private set
    /** Falló la página siguiente (se corta la conexión): se muestra «Reintentar» al final, no se da por terminada. */
    var errorMas by mutableStateOf(false); private set
    private var ultima: Fila? = null
    private var fin = false
    private var agotada = false
    val estado = LazyListState()

    suspend fun primera(forzar: Boolean = false) {
        if (cargando || (listo && !forzar)) return
        cargando = true; error = false
        try {
            // intentar (no runCatching): si sales de la pantalla a medio cargar, no queda marcada como «sin respuesta».
            val f = intentar { pedir() }.getOrNull()
            if (f == null && items.isEmpty()) error = true
            if (f != null) { items.clear(); items.addAll(f.items.filter(::sirve).distinctBy { clave(it) }); error = false; errorMas = false }
            ultima = f; fin = f?.raw?.nextPageKey.isNullOrBlank(); agotada = false; listo = true
        } finally { cargando = false }
    }

    suspend fun mas() {
        var f = ultima ?: return
        if (cargando || agotada || (fin && renovar == null)) return
        cargando = true; errorMas = false
        try {
            // Una tanda puede venir entera repetida: se sigue pidiendo (con tope) hasta que llegue algo nuevo.
            repeat(4) {
                val r = intentar { if (fin) renovar?.invoke() else com.mochi.tube.data.Yt.seguir(f) }
                if (r.isFailure) { errorMas = true; return } // error de red: se puede reintentar
                val sig = r.getOrNull()
                if (sig == null) {
                    // YouTube contestó que no hay más: se empieza otra tanda, si esta lista tiene de dónde.
                    if (fin || renovar == null) { fin = true; agotada = true; return }
                    fin = true
                } else {
                    val ya = items.map { clave(it) }.toHashSet()
                    val nuevos = sig.items.filter { clave(it) !in ya && sirve(it) }.distinctBy { clave(it) }
                    items.addAll(nuevos)
                    ultima = sig; f = sig
                    fin = sig.raw?.nextPageKey.isNullOrBlank()
                    if (nuevos.isNotEmpty() || (fin && renovar == null)) return
                }
            }
            agotada = true
        } finally { cargando = false }
    }

    /** Pide páginas hasta tener [tope] videos, o lo que haya si se corta. True si la lista sigue más allá. */
    suspend fun completar(tope: Int): Boolean {
        while (items.size < tope) {
            while (cargando) kotlinx.coroutines.delay(60)
            val antes = items.size; mas()
            if (errorMas || items.size == antes) break
        }
        return items.size > tope || items.size == tope && !agotada && !(fin && renovar == null)
    }

    private fun clave(v: Video) = v.id ?: v.playlistId ?: v.channelId ?: v.title

    companion object {
        private val abiertas = mutableListOf<java.lang.ref.WeakReference<Pagina>>()
        /** Saca de lo que está a la vista lo que ya no se recomienda. Devuelve cómo ponerlo de vuelta donde estaba. */
        fun sacarOcultos(): () -> Unit {
            abiertas.removeAll { it.get() == null }
            val sacados = abiertas.mapNotNull { it.get() }.flatMap { p -> p.items.withIndex().filter { !p.sirve(it.value) }.map { Triple(p, it.index, it.value) } }
            sacados.forEach { (p, _, v) -> p.items.remove(v) }
            return { sacados.forEach { (p, i, v) -> if (p.items.none { p.clave(it) == p.clave(v) }) p.items.add(i.coerceAtMost(p.items.size), v) } }
        }
    }
}

/** Feed vertical de tarjetas grandes con [cabecera] arriba (chips, canales…). */
@Composable
fun FeedVertical(
    pagina: Pagina,
    onOpen: (Video) -> Unit,
    vacio: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    estado: LazyListState = pagina.estado,
    /** Si no es null, se puede tirar la lista hacia abajo para actualizar (como YouTube). */
    alRefrescar: (suspend () -> Unit)? = null,
    /** 0 banners de Mochy, 1 filas compactas, 2 grilla de 2 columnas. */
    estilo: Int = 0,
    /** Cuántos del principio no se muestran (los usa la portada grande de Inicio). */
    saltar: Int = 0,
    arriba: androidx.compose.ui.unit.Dp = 8.dp,
    /** Qué videos mostrar (filtros de Buscar); null = todos. */
    filtro: ((Video) -> Boolean)? = null,
    /** Shorts para los estantes de 4 que van entre los videos (Recomendados de Inicio); vacío = sin estantes. */
    shorts: List<Video> = emptyList(),
    cabecera: LazyListScope.() -> Unit = {},
) {
    if (alRefrescar != null) {
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        var refrescando by androidx.compose.runtime.remember { mutableStateOf(false) }
        @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            isRefreshing = refrescando,
            onRefresh = { scope.launch { refrescando = true; runCatching { alRefrescar() }; refrescando = false } },
            modifier = modifier,
        ) { ListaFeed(pagina, onOpen, vacio, Modifier.fillMaxSize(), estado, estilo, saltar, arriba, filtro, shorts, cabecera) }
    } else ListaFeed(pagina, onOpen, vacio, modifier, estado, estilo, saltar, arriba, filtro, shorts, cabecera)
}

@Composable
private fun ListaFeed(
    pagina: Pagina,
    onOpen: (Video) -> Unit,
    vacio: @Composable () -> Unit,
    modifier: Modifier,
    estado: LazyListState,
    estilo: Int,
    saltar: Int,
    arriba: androidx.compose.ui.unit.Dp,
    filtro: ((Video) -> Boolean)?,
    shorts: List<Video>,
    cabecera: LazyListScope.() -> Unit,
) {
    LaunchedEffect(pagina) { pagina.primera() }
    val alcance = androidx.compose.runtime.rememberCoroutineScope()
    // Volvió internet: si esta lista había quedado en error, se recarga sola.
    LaunchedEffect(pagina, com.mochi.tube.data.Red.vuelta) {
        if (com.mochi.tube.data.Red.vuelta > 0 && pagina.error && pagina.items.isEmpty()) pagina.primera(true)
    }
    LaunchedEffect(pagina, estado) {
        fun cerca() = estado.layoutInfo.let { (it.visibleItemsInfo.lastOrNull()?.index ?: 0) >= it.totalItemsCount - 4 }
        // También mira cuántos hay: si llegaron pocos y sigues cerca del final, pide otra vez (antes se quedaba pegado ahí).
        snapshotFlow { cerca() to (pagina.items.size to pagina.listo) }
            .distinctUntilChanged()
            .collect { (al, cuantos) ->
                if (!al || !cuantos.second) return@collect
                kotlinx.coroutines.delay(100) // que la lista termine de acomodarse antes de decidir
                if (cerca()) pagina.mas()
            }
    }
    val ancho = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    LazyColumn(
        state = estado,
        modifier = modifier,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = arriba, bottom = 190.dp),
        verticalArrangement = Arrangement.spacedBy(if (estilo == 1) 8.dp else 16.dp),
    ) {
        cabecera()
        when {
            pagina.items.isEmpty() && (pagina.cargando || !pagina.listo) -> item { Siluetas(estilo) }
            // Sin internet no es «no hay videos»: se avisa y se puede reintentar.
            pagina.items.isEmpty() && pagina.error -> item { SinConexion({ alcance.launch { pagina.primera(true) } }) }
            pagina.items.isEmpty() -> item { vacio() }
            // Con filtro puede no quedar nada de lo que llegó: mejor «Sin resultados» que la pantalla en blanco.
            filtro != null && pagina.listo && pagina.items.none(filtro) -> item { vacio() }
            else -> {
                val lista = (if (saltar > 0) pagina.items.drop(saltar) else pagina.items).let { l -> if (filtro != null) l.filter(filtro) else l }
                // En horizontal (o pantallas anchas) van varias por fila: así no se pierde todo en una sola tarjeta gigante.
                val cols = columnasFeed(estilo, ancho)
                // Filas de la lista (una tarjeta, o varias lado a lado) y, cada tanto, un estante de 4 Shorts.
                var vistos = 0
                var usados = 0
                var proximo = PrimerEstante
                lista.chunked(cols).forEachIndexed { i, fila ->
                    val v0 = fila[0]
                    item(key = "${v0.id ?: v0.playlistId ?: v0.channelId}-${if (cols == 1) "$i" else "c$i"}", contentType = "v$estilo") {
                        if (cols == 1 && estilo == 1) androidx.compose.foundation.layout.Box(Modifier.appear(i % 6)) { FilaVideo(v0, onOpen) }
                        else if (cols == 1) TarjetaVideo(v0, onOpen, Modifier.appear(i % 6))
                        else androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().appear(i % 6), horizontalArrangement = Arrangement.spacedBy(if (estilo == 2) 12.dp else 16.dp)) {
                            fila.forEach { v ->
                                androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
                                    when (estilo) {
                                        1 -> FilaVideo(v, onOpen)
                                        2 -> TarjetaGrilla(v, onOpen)
                                        else -> TarjetaVideo(v, onOpen)
                                    }
                                }
                            }
                            repeat(cols - fila.size) { androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)) }
                        }
                    }
                    vistos += fila.size
                    if (shorts.isNotEmpty() && vistos >= proximo) {
                        // Solo estantes completos: si todavía no llegaron más Shorts, el siguiente espera.
                        val grupo = shorts.drop(usados).take(PorEstante)
                        if (grupo.size == PorEstante) {
                            val resto = shorts.drop(usados + PorEstante)
                            item(key = "estante-shorts-${grupo[0].id}-$i", contentType = "estante") { EstanteShorts(grupo, resto, onOpen) }
                            usados += PorEstante
                            proximo = vistos + CadaEstante
                        }
                    }
                }
                if (pagina.cargando) item { Cargando() }
                else if (pagina.errorMas) item {
                    val scope = androidx.compose.runtime.rememberCoroutineScope()
                    androidx.compose.foundation.layout.Box(Modifier.fillParentMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                        GhostButton("No cargó lo que sigue · Reintentar", AppIcons.Refresh, { scope.launch { pagina.mas() } })
                    }
                }
            }
        }
    }
}

/** Cuántas tarjetas por fila: 1 en el teléfono vertical; en horizontal 2 (banners o filas) y 4 en la grilla. */
fun columnasFeed(estilo: Int, anchoDp: Int): Int = when {
    anchoDp >= 900 -> if (estilo == 2) 5 else 3
    anchoDp >= 600 -> if (estilo == 2) 4 else 2
    else -> if (estilo == 2) 2 else 1
}

/** Estantes de Shorts en el feed: el primero después de [PrimerEstante] videos y luego uno cada [CadaEstante]. */
const val PrimerEstante = 3
const val CadaEstante = 12
const val PorEstante = 4

/** Cuántos estantes de Shorts entran entre [videos] videos (para saber cuántos Shorts pedir). */
fun estantesShorts(videos: Int): Int = if (videos < PrimerEstante) 0 else 1 + (videos - PrimerEstante) / CadaEstante

/**
 * Estante de Shorts como el de YouTube: título «Shorts» y 4 tarjetas verticales (2×2 en el teléfono, 4 en fila en
 * horizontal). Tocar uno lo abre en la pestaña Shorts y detrás quedan los demás del estante y los que siguen.
 */
@Composable
fun EstanteShorts(grupo: List<Video>, despues: List<Video>, onOpen: (Video) -> Unit, modifier: Modifier = Modifier) {
    val ancho = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val porFila = if (ancho >= 600) PorEstante else 2
    androidx.compose.foundation.layout.Column(modifier.fillMaxWidth().appear(0), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        androidx.compose.foundation.layout.Row(Modifier.padding(start = 4.dp, top = 4.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            androidx.compose.material3.Icon(AppIcons.ShortsLleno, null, Modifier.size(24.dp), tint = androidx.compose.ui.graphics.Color.White)
            androidx.compose.material3.Text("Shorts", fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.03).em, modifier = Modifier.padding(start = 8.dp))
        }
        grupo.chunked(porFila).forEach { fila ->
            androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                fila.forEach { v ->
                    TarjetaShort(v, { s ->
                        // Los del estante después del tocado, luego los anteriores y los que siguen en Inicio.
                        val k = grupo.indexOf(s)
                        com.mochi.tube.ui.EstadoShorts.empezarCon(s, grupo.drop(k + 1) + despues + grupo.take(k))
                        onOpen(s)
                    }, Modifier.weight(1f))
                }
            }
        }
    }
}

/** Un Short en el estante: miniatura vertical 9:16 con el título abajo sobre un degradado. */
@Composable
fun TarjetaShort(v: Video, onOpen: (Video) -> Unit, modifier: Modifier = Modifier) {
    val src = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val forma = androidx.compose.foundation.shape.RoundedCornerShape(esquinaFila + 4.dp)
    androidx.compose.foundation.layout.Box(
        modifier.aspectRatio(9f / 16f).inclinar3D(5f, 0.97f).resaltado(src, esquinaFila + 10.dp, 6.dp).tocarVideo(src, v, onOpen).clip(forma),
    ) {
        RedImagen(v.thumb, Modifier.fillMaxSize(), anchoMax = 480)
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(
            0.55f to androidx.compose.ui.graphics.Color.Transparent, 1f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.78f))))
        androidx.compose.foundation.layout.Column(Modifier.align(androidx.compose.ui.Alignment.BottomStart).padding(horizontal = 12.dp, vertical = 12.dp)) {
            androidx.compose.material3.Text(v.title, color = androidx.compose.ui.graphics.Color.White, fontSize = 14.sp, lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (v.info.isNotBlank()) androidx.compose.material3.Text(com.mochi.tube.data.Enlaces.lineaInfo("", v.info).substringBefore(" · "),
                color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.75f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp))
        }
    }
}
