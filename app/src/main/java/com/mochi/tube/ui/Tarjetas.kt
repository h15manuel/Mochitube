package com.mochi.tube.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mochi.tube.data.Ajustes
import com.mochi.tube.data.Video

/** Esquinas de las miniaturas (Personalizar › Bordes de miniatura; Mochy usa 25 dp). */
val esquinaMiniatura: Dp get() = Ajustes.esquinas.dp
/** Esquinas de las miniaturas chicas de las filas (Mochy: 56 % de las grandes, máximo 20 dp). */
val esquinaFila: Dp get() = (Ajustes.esquinas * 0.56f).coerceIn(0f, 20f).dp

/** Etiqueta sobre la miniatura: duración, «EN VIVO», «Pronto» o lista. */
@Composable
private fun Etiqueta(v: Video, modifier: Modifier) {
    val (texto, color) = when {
        v.live -> "EN VIVO" to Pal.Live
        v.upcoming -> "Pronto" to Color(0xB3000000)
        v.kind == Video.Kind.PLAYLIST -> (v.badge?.takeIf { it.isNotBlank() } ?: "Lista") to Color(0xB3000000)
        v.durationMs > 0 -> duracion(v.durationMs) to Color(0xB3000000)
        !v.badge.isNullOrBlank() -> v.badge to Color(0xB3000000)
        else -> return
    }
    Text(
        texto, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White, letterSpacing = 0.sp,
        modifier = modifier.clip(RoundedCornerShape(8.dp)).background(color).padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

/** Miniatura 16:9 con su etiqueta y la línea blanca de lo que ya viste. */
@Composable
fun Miniatura(v: Video, modifier: Modifier = Modifier, radius: Dp = esquinaMiniatura, etiqueta: Boolean = true) {
    Box(modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(radius))) {
        RedImagen(v.thumb, Modifier.fillMaxSize())
        if (etiqueta) Etiqueta(v, Modifier.align(Alignment.BottomEnd).padding(8.dp))
        if (v.watched in 1..100) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.25f))) {
            Box(Modifier.fillMaxWidth(v.watched / 100f).fillMaxSize().background(Color.White))
        }
    }
}

/** Oscuro arriba, donde va el texto, y transparente desde la mitad (el banner de video de Mochy). */
private val VeloArriba = Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.66f), 0.3f to Color.Black.copy(alpha = 0.34f), 0.6f to Color.Transparent)

/**
 * Banner de video de Mochy (estilo «Mochyy»): la miniatura grande con esquinas redondas y el título encima, arriba a la
 * izquierda, sobre un velo oscuro. Se inclina hacia el dedo al apretarla.
 */
@Composable
fun TarjetaVideo(v: Video, onOpen: (Video) -> Unit, modifier: Modifier = Modifier) {
    if (v.kind == Video.Kind.CHANNEL) return TarjetaCanal(v, onOpen, modifier)
    val src = remember { MutableInteractionSource() }
    Box(
        modifier.fillMaxWidth().inclinar3D(5f, 0.975f).resaltado(src, esquinaMiniatura + 6.dp, 6.dp)
            .tocarVideo(src, v, onOpen),
    ) {
        Miniatura(v)
        Box(Modifier.matchParentSize().clip(RoundedCornerShape(esquinaMiniatura)).background(VeloArriba))
        Column(Modifier.padding(start = 18.dp, top = 15.dp, end = 18.dp)) {
            Text(v.title, color = Color.White, fontSize = 15.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.03).em,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            val linea = com.mochi.tube.data.Enlaces.lineaInfo(v.author, v.info)
            if (linea.isNotBlank()) Text(linea, color = Color.White.copy(alpha = 0.72f), fontSize = 13.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** Fila compacta (estilo «Lista» y sugeridos debajo del video): miniatura a la izquierda y el texto a la derecha. */
@Composable
fun FilaVideo(v: Video, onOpen: (Video) -> Unit) {
    if (v.kind == Video.Kind.CHANNEL) return TarjetaCanal(v, onOpen)
    val src = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().resaltado(src, 22.dp, 8.dp).tocarVideo(src, v, onOpen).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(150.dp)) { Miniatura(v, radius = esquinaFila) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(v.title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 18.sp, letterSpacing = (-0.03).em)
            // Autor en una línea y el resto (vistas, fecha) en otra, sin repetir lo que ya dijo el autor.
            val linea = com.mochi.tube.data.Enlaces.lineaInfo(v.author, v.info)
            val resto = linea.substringAfter(" · ", "")
            Text(linea.substringBefore(" · "), color = Pal.Muted, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (resto.isNotBlank()) Text(resto, color = Pal.Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Tarjeta de la grilla (estilo «Grilla»): miniatura y debajo el título en dos líneas y el canal. */
@Composable
fun TarjetaGrilla(v: Video, onOpen: (Video) -> Unit, modifier: Modifier = Modifier) {
    val src = remember { MutableInteractionSource() }
    Column(
        modifier.inclinar3D(5f, 0.97f).resaltado(src, esquinaFila + 6.dp, 6.dp).tocarVideo(src, v, onOpen),
    ) {
        if (v.kind == Video.Kind.CHANNEL) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f), contentAlignment = Alignment.Center) {
                RedImagen(v.thumb, Modifier.fillMaxSize(0.8f).aspectRatio(1f).clip(CircleShape), anchoMax = 240)
            }
        } else Miniatura(v, radius = esquinaFila)
        Text(v.title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp,
            letterSpacing = (-0.03).em, modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 8.dp))
        Text(com.mochi.tube.data.Enlaces.lineaInfo(v.author, v.info).substringBefore(" · "), color = Pal.Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp))
    }
}

/** Tarjeta para carruseles (seguir viendo, listas, sugeridos de canal): la siguiente se asoma por el borde. */
@Composable
fun TarjetaChica(v: Video, onOpen: (Video) -> Unit, ancho: Dp = 236.dp) {
    if (v.kind == Video.Kind.CHANNEL) return CanalRedondo(v, onOpen)
    val src = remember { MutableInteractionSource() }
    Column(
        Modifier.width(ancho).inclinar3D(5f, 0.97f).resaltado(src, esquinaMiniatura + 6.dp, 6.dp).tocarVideo(src, v, onOpen),
    ) {
        Miniatura(v)
        Text(v.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            letterSpacing = (-0.03).em, modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 9.dp))
        Text(com.mochi.tube.data.Enlaces.lineaInfo(v.author, v.info).substringBefore(" · "), color = Pal.Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp, vertical = 1.dp))
    }
}

/** Canal en una búsqueda: avatar redondo, nombre en negrita y datos, en una tarjeta de Mochy. */
@Composable
fun TarjetaCanal(v: Video, onOpen: (Video) -> Unit, modifier: Modifier = Modifier) {
    TarjetaMochy(modifier.fillMaxWidth(), radio = 26.dp, onClick = { onOpen(v) }) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            RedImagen(v.thumb, Modifier.size(60.dp).clip(CircleShape), anchoMax = 200)
            Column(Modifier.weight(1f)) {
                Text(v.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val extra = listOf(v.info, v.badge.orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
                if (extra.isNotBlank()) Text(extra, color = Pal.Muted, fontSize = 12.5.sp, maxLines = 2)
            }
            CirculoIcono(AppIcons.Derecha, tam = 34.dp)
        }
    }
}

/** Canal en la tira de Suscripciones: círculo con el nombre debajo (punto blanco si tiene videos nuevos). */
@Composable
fun CanalRedondo(v: Video, onOpen: (Video) -> Unit) {
    val src = remember { MutableInteractionSource() }
    Column(
        Modifier.width(78.dp).nacePagina().aplastar(src, 0.92f).clickable(src, null) { onOpen(v) }.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            RedImagen(v.thumb, Modifier.size(62.dp).clip(CircleShape), anchoMax = 200)
            if (v.raw?.hasNewContent() == true) {
                Box(Modifier.align(Alignment.TopEnd).size(13.dp).clip(CircleShape).background(Color.Black).padding(2.5.dp).clip(CircleShape).background(Color.White))
            }
        }
        Text(v.title, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            color = Pal.Muted, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Fila de dos tarjetas de grilla (para listas perezosas). */
@Composable
fun FilaGrilla(a: Video, b: Video?, onOpen: (Video) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TarjetaGrilla(a, onOpen, Modifier.weight(1f))
        if (b != null) TarjetaGrilla(b, onOpen, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
    }
}

/** Tocar abre el video; mantener apretado abre el menú (Reproducir a continuación, Ver más tarde, Compartir, canal). */
@Composable
fun Modifier.tocarVideo(src: MutableInteractionSource, v: Video, onOpen: (Video) -> Unit): Modifier {
    val vibra = androidx.compose.ui.platform.LocalHapticFeedback.current
    return this.nacePagina().combinedClickable(
        interactionSource = src, indication = null,
        onLongClick = if (v.kind == Video.Kind.VIDEO && v.id != null) ({
            vibra.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); EstadoMenu.video = v
        }) else null,
    ) { onOpen(v) }
}
