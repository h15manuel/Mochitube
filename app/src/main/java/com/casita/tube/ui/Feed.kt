package com.casita.tube.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.casita.tube.data.Fila
import com.casita.tube.data.Video
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Lista de videos que se sigue cargando sola al llegar abajo (como YouTube). Vive fuera de la pantalla para que al
 * cambiar de pestaña no se pierda lo cargado ni dónde estabas.
 */
class Pagina(private val pedir: suspend () -> Fila?) {
    val items = mutableStateListOf<Video>()
    var cargando by mutableStateOf(false); private set
    var error by mutableStateOf(false); private set
    var listo by mutableStateOf(false); private set
    /** Falló la página siguiente (se corta la conexión): se muestra «Reintentar» al final, no se da por terminada. */
    var errorMas by mutableStateOf(false); private set
    private var ultima: Fila? = null
    private var fin = false
    val estado = LazyListState()

    suspend fun primera(forzar: Boolean = false) {
        if (cargando || (listo && !forzar)) return
        cargando = true; error = false
        val f = runCatching { pedir() }.getOrNull()
        if (f == null && items.isEmpty()) error = true
        if (f != null) { items.clear(); items.addAll(f.items.distinctBy { clave(it) }); error = false; errorMas = false }
        ultima = f; fin = f?.raw?.nextPageKey.isNullOrBlank(); listo = true; cargando = false
    }

    suspend fun mas() {
        val f = ultima ?: return
        if (cargando || fin) return
        cargando = true; errorMas = false
        val r = runCatching { com.casita.tube.data.Yt.seguir(f) }
        val sig = r.getOrNull()
        if (sig != null) {
            val ya = items.map { clave(it) }.toHashSet()
            items.addAll(sig.items.filter { clave(it) !in ya })
            ultima = sig
            fin = sig.raw?.nextPageKey.isNullOrBlank()
        } else if (r.isFailure) errorMas = true // error de red: se puede reintentar
        else fin = true // YouTube contestó que no hay más
        cargando = false
    }

    private fun clave(v: Video) = v.id ?: v.playlistId ?: v.channelId ?: v.title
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
        ) { ListaFeed(pagina, onOpen, vacio, Modifier.fillMaxSize(), estado, estilo, saltar, arriba, filtro, cabecera) }
    } else ListaFeed(pagina, onOpen, vacio, modifier, estado, estilo, saltar, arriba, filtro, cabecera)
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
    cabecera: LazyListScope.() -> Unit,
) {
    LaunchedEffect(pagina) { pagina.primera() }
    val alcance = androidx.compose.runtime.rememberCoroutineScope()
    // Volvió internet: si esta lista había quedado en error, se recarga sola.
    LaunchedEffect(pagina, com.casita.tube.data.Red.vuelta) {
        if (com.casita.tube.data.Red.vuelta > 0 && pagina.error && pagina.items.isEmpty()) pagina.primera(true)
    }
    LaunchedEffect(pagina, estado) {
        snapshotFlow { estado.layoutInfo.let { (it.visibleItemsInfo.lastOrNull()?.index ?: 0) >= it.totalItemsCount - 4 } }
            .distinctUntilChanged()
            .collect { if (it && pagina.listo) pagina.mas() }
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
            pagina.items.isEmpty() && (pagina.cargando || !pagina.listo) -> item { Cargando() }
            // Sin internet no es «no hay videos»: se avisa y se puede reintentar.
            pagina.items.isEmpty() && pagina.error -> item { SinConexion({ alcance.launch { pagina.primera(true) } }) }
            pagina.items.isEmpty() -> item { vacio() }
            // Con filtro puede no quedar nada de lo que llegó: mejor «Sin resultados» que la pantalla en blanco.
            filtro != null && pagina.listo && pagina.items.none(filtro) -> item { vacio() }
            else -> {
                val lista = (if (saltar > 0) pagina.items.drop(saltar) else pagina.items).let { l -> if (filtro != null) l.filter(filtro) else l }
                // En horizontal (o pantallas anchas) van varias por fila: así no se pierde todo en una sola tarjeta gigante.
                val cols = columnasFeed(estilo, ancho)
                if (cols == 1 && estilo == 1) itemsIndexed(lista, key = { i, v -> "${v.id ?: v.playlistId ?: v.channelId}-$i" }) { i, v ->
                    androidx.compose.foundation.layout.Box(Modifier.appear(i % 6)) { FilaVideo(v, onOpen) }
                } else if (cols == 1) itemsIndexed(lista, key = { i, v -> "${v.id ?: v.playlistId ?: v.channelId}-$i" }) { i, v ->
                    TarjetaVideo(v, onOpen, Modifier.appear(i % 6))
                } else itemsIndexed(lista.chunked(cols), key = { i, fila -> "${fila[0].id ?: fila[0].playlistId ?: fila[0].channelId}-c$i" }) { i, fila ->
                    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().appear(i % 6), horizontalArrangement = Arrangement.spacedBy(if (estilo == 2) 12.dp else 16.dp)) {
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
