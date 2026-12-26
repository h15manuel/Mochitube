package com.mochi.tube.ui.tele

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mochi.diseno.EmptyNote
import com.mochi.diseno.Forma
import com.mochi.diseno.GhostButton
import com.mochi.diseno.Letra
import com.mochi.diseno.Pal
import com.mochi.diseno.ProgressLine
import com.mochi.diseno.SectionTitle
import com.mochi.diseno.anilloPortada
import com.mochi.diseno.clickFoco
import com.mochi.diseno.enFila
import com.mochi.diseno.entraDondeEstaba
import com.mochi.diseno.quedaEnLaFila
import com.mochi.diseno.rememberMemoriaFila
import com.mochi.tube.data.Red
import com.mochi.tube.data.Video
import com.mochi.tube.ui.Pagina
import com.mochi.tube.ui.RedImagen
import kotlinx.coroutines.launch

/** Margen de las pantallas de la tele (algunas recortan los bordes). */
val Margen = 40.dp
private val AnchoTarjeta = 212.dp

internal fun clave(v: Video) = v.id ?: v.playlistId ?: v.channelId ?: v.title

/** Miniatura con título y canal. OK la abre; OK mantenido abre su menú. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TarjetaVideo(v: Video, modifier: Modifier = Modifier, ancho: Dp? = AnchoTarjeta, onClick: () -> Unit = { EstadoTele.abrir(v) }) {
    val source = remember { MutableInteractionSource() }
    val foco = remember { FocusRequester() }
    val propia = clave(v)
    // Desde el reproductor no se cambia: al salir hay que volver a la tarjeta de la pantalla, no a un sugerido.
    fun recordar() { if (!EstadoTele.viendo) { EstadoTele.volver = foco; EstadoTele.ultimaClave = propia } }
    val recuperar = EstadoTele.recuperar == propia
    LaunchedEffect(recuperar) { if (recuperar) { kotlinx.coroutines.delay(60); runCatching { foco.requestFocus() }; EstadoTele.recuperar = null } }
    val detalle = listOf(v.author, v.info).filter { it.isNotBlank() }.joinToString(" · ")
    Column(
        modifier.then(if (ancho != null) Modifier.width(ancho) else Modifier.fillMaxWidth()).focusRequester(foco)
            .semantics(mergeDescendants = true) { contentDescription = listOf(v.title, detalle, v.badge.orEmpty()).filter { it.isNotBlank() }.joinToString(". ") }
            .combinedClickable(interactionSource = source, indication = null,
                onLongClick = { recordar(); EstadoTele.menu = v }, onClick = { recordar(); onClick() }),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).anilloPortada(source, Forma.Chica).clip(Forma.Chica).background(Pal.CardStrong)) {
            RedImagen(v.thumb, Modifier.fillMaxSize(), anchoMax = 480, vacio = Pal.CardStrong)
            val marca = if (v.live) "EN VIVO" else v.badge
            if (!marca.isNullOrBlank()) Text(marca, fontSize = Letra.Detalle, maxLines = 1,
                modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(Forma.Completa).background(Pal.Velo).padding(horizontal = 8.dp, vertical = 2.dp))
            if (v.watched in 1..100) ProgressLine(v.watched / 100f, Modifier.align(Alignment.BottomStart), height = 4.dp)
        }
        Text(v.title, style = MaterialTheme.typography.labelLarge, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
        Text(detalle, color = Pal.Muted, fontSize = Letra.Detalle, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Una fila de videos. Al entrar con ↑ ↓ el foco cae donde estabas; ← y → no se salen de ella. */
@Composable
fun FilaVideos(fila: FilaTele) {
    val p = fila.pagina
    val scope = rememberCoroutineScope()
    LaunchedEffect(p, Red.vuelta) { p.primera(forzar = p.error) }
    if (p.listo && p.items.isEmpty() && !p.error) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionTitle(fila.titulo, Modifier.padding(horizontal = Margen))
        when {
            p.items.isEmpty() && p.error -> EmptyNote("No pude cargar «${fila.titulo}»", "Revisa el internet y prueba de nuevo.", Modifier.padding(horizontal = Margen)) {
                GhostButton("Reintentar", null, onClick = { scope.launch { p.primera(true) } })
            }
            // Mientras carga también es una parada del control: si no, el foco se saltaba la fila.
            p.items.isEmpty() -> FilaCargando(fila.titulo)
            else -> {
                val memoria = rememberMemoriaFila()
                LazyRow(
                    Modifier.fillMaxWidth().entraDondeEstaba(memoria, clave(p.items.first())).quedaEnLaFila(), state = p.estado,
                    contentPadding = PaddingValues(horizontal = Margen, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    itemsIndexed(p.items, key = { _, v -> clave(v) }) { i, v ->
                        if (i >= p.items.size - 4) LaunchedEffect(p.items.size) { p.mas() }
                        TarjetaVideo(v, Modifier.enFila(memoria, clave(v)))
                    }
                }
            }
        }
    }
}

@Composable
private fun FilaCargando(titulo: String) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().padding(horizontal = Margen, vertical = 8.dp).semantics { contentDescription = "Cargando $titulo" }.clickFoco(Forma.Chica) {},
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) { repeat(4) { Box(Modifier.width(AnchoTarjeta).aspectRatio(16f / 9f).clip(Forma.Chica).background(Pal.Card)) } }
}

/** Videos en cuatro columnas (Suscripciones, un canal, una lista). */
@Composable
fun GrillaVideos(p: Pagina, titulo: String, vacio: String, onAbrir: (Video) -> Unit = { EstadoTele.abrir(it) }) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(p, Red.vuelta) { p.primera(forzar = p.error) }
    LazyVerticalGrid(
        GridCells.Fixed(4), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Margen, end = Margen, top = 8.dp, bottom = Margen),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "titulo", span = { GridItemSpan(maxLineSpan) }) { Text(titulo, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        if (p.items.isEmpty()) item(key = "nota", span = { GridItemSpan(maxLineSpan) }) {
            when {
                p.error -> EmptyNote("No pude cargar los videos", "Revisa el internet y prueba de nuevo.") { GhostButton("Reintentar", null, onClick = { scope.launch { p.primera(true) } }) }
                p.listo -> EmptyNote("Todavía no hay nada", vacio)
                else -> FilaCargando(titulo)
            }
        }
        itemsIndexed(p.items, key = { _, v -> clave(v) }) { i, v ->
            if (i >= p.items.size - 6) LaunchedEffect(p.items.size) { p.mas() }
            TarjetaVideo(v, ancho = null, onClick = { onAbrir(v) })
        }
    }
}
