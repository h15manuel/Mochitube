package com.mochi.tube.ui

import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochi.tube.data.Imagenes

/** Tarjeta de Mochy (gris muy oscuro, esquinas grandes); se inclina al apretarla si se puede tocar. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    radius: Dp = 24.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) = TarjetaMochy(modifier.animateContentSize(LocalMotion.current.bouncy()), radius, Pal.Card, onClick, content)

/** Imagen de internet (miniatura, avatar). Mientras carga, un bloque de vidrio. */
@Composable
fun RedImagen(url: String?, modifier: Modifier = Modifier, anchoMax: Int = 720, onColor: ((Bitmap) -> Unit)? = null, vacio: Color = Pal.CardStrong) {
    var bmp by remember(url) { mutableStateOf(url?.let { Imagenes.enMemoria(it) }) }
    LaunchedEffect(url) {
        if (url != null && bmp == null) bmp = Imagenes.cargar(url, anchoMax)
        bmp?.let { onColor?.invoke(it) }
    }
    val alpha by animateFloatAsState(if (bmp != null) 1f else 0f, LocalMotion.current.spring(), label = "img")
    Box(modifier.background(vacio)) {
        bmp?.let {
            Image(it.asImageBitmap(), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop, alpha = alpha)
        }
    }
}

/** Botón principal de Mochy: píldora blanca con letra negra. */
@Composable
fun PrimaryButton(text: String, icon: ImageVector?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val src = remember { MutableInteractionSource() }
    Row(
        modifier.heightIn(min = 46.dp).aplastar(src, 0.94f).clip(CircleShape).background(Color.White)
            .clickable(src, null, onClick = onClick).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint = Color.Black); Box(Modifier.size(8.dp)) }
        Text(text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Color.Black, maxLines = 1)
    }
}

/** Botón secundario: píldora gris; elegido = blanca con letra negra (como los chips elegidos de Mochy). */
@Composable
fun GhostButton(text: String?, icon: ImageVector?, onClick: () -> Unit, modifier: Modifier = Modifier, selected: Boolean = false, label: String? = text, aire: Dp = 16.dp) {
    val src = remember { MutableInteractionSource() }
    val fondo = if (selected) Color.White else Color(0xFF26262A)
    val tinta = if (selected) Color.Black else Color.White
    Row(
        modifier.heightIn(min = 42.dp).aplastar(src, 0.94f).clip(CircleShape).background(fondo)
            .clickable(src, null, onClick = onClick)
            .padding(horizontal = if (text == null) 13.dp else aire)
            .semantics { if (label != null) contentDescription = label; this.selected = selected },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(18.dp), tint = tinta)
        if (icon != null && text != null) Box(Modifier.size(8.dp))
        if (text != null) Text(text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, color = tinta)
    }
}

@Composable
fun RoundIconButton(icon: ImageVector, label: String, onClick: () -> Unit, background: Color = Color(0x73000000), size: Dp = 44.dp) {
    val src = remember { MutableInteractionSource() }
    Box(
        Modifier.size(size).aplastar(src, 0.88f).clip(CircleShape).background(background)
            .clickable(src, null, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(size * 0.45f), tint = Pal.Text) }
}

/** Chip seleccionable (filtros, categorías), como los de la Biblioteca de Mochy. */
@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val src = remember { MutableInteractionSource() }
    Box(
        modifier.heightIn(min = 38.dp).aplastar(src, 0.94f).clip(CircleShape)
            .background(if (selected) com.mochi.diseno.Pal.Elegido else com.mochi.diseno.Pal.CardStrong)
            .clickable(src, null, onClick = onClick).padding(horizontal = 16.dp).semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, color = if (selected) Color.White else Color(0xFFD0D0D4)) }
}

@Composable
fun PillRow(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(0.dp), espacio: Dp = 8.dp, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(padding),
        horizontalArrangement = Arrangement.spacedBy(espacio),
        content = content,
    )
}

/** Título de sección de Mochy (gris claro, negrita) con una acción opcional a la derecha. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TituloSeccion(text, Modifier.weight(1f))
        if (action != null && onAction != null) {
            Text(
                action, color = Pal.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(CircleShape).clickable(onClick = onAction).padding(horizontal = 10.dp, vertical = 10.dp),
            )
        }
    }
}

/** Mensaje para cuando no hay nada que mostrar o algo falló. */
@Composable
fun EmptyNote(title: String, body: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    GlassCard(modifier.fillMaxWidth(), radius = 28.dp) {
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(body, color = Pal.Muted, fontSize = 13.sp, lineHeight = 19.sp)
            if (action != null) Box(Modifier.padding(top = 6.dp)) { action() }
        }
    }
}

@Composable
fun Cargando(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Color.White, trackColor = Color.White.copy(alpha = 0.12f), strokeWidth = 3.dp, modifier = Modifier.size(30.dp))
    }
}

/** Mientras llegan los videos: su silueta, en el lugar donde van a quedar. [estilo] es el de Inicio (1: filas; los demás, tarjetas). */
@Composable
fun Siluetas(estilo: Int = 1, modifier: Modifier = Modifier) {
    val quieta = LocalMotion.current.reduce
    val brillo = if (quieta) null else androidx.compose.animation.core.rememberInfiniteTransition(label = "siluetas")
        .animateFloat(0.55f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(800), androidx.compose.animation.core.RepeatMode.Reverse), label = "brillo")
    @Composable fun Bloque(m: Modifier, radio: Dp) { Box(m.clip(RoundedCornerShape(radio)).background(Color(0xFF232326))) }
    Column(modifier.fillMaxWidth().graphicsLayer { alpha = brillo?.value ?: 1f }.clearAndSetSemantics { contentDescription = "Cargando" }, verticalArrangement = Arrangement.spacedBy(if (estilo == 1) 16.dp else 20.dp)) {
        if (estilo == 1) repeat(6) {
            Row(Modifier.fillMaxWidth().heightIn(min = 98.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Bloque(Modifier.width(150.dp).aspectRatio(16f / 9f), esquinaFila)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) { Bloque(Modifier.fillMaxWidth().height(13.dp), 7.dp); Bloque(Modifier.fillMaxWidth(0.7f).height(13.dp), 7.dp); Bloque(Modifier.fillMaxWidth(0.4f).height(10.dp), 5.dp) }
            }
        } else repeat(3) { Bloque(Modifier.fillMaxWidth().aspectRatio(16f / 9f), esquinaMiniatura) }
    }
}

@Composable
fun ProgressLine(fraction: Float, modifier: Modifier = Modifier, color: Color = Pal.Sakura, height: Dp = 3.dp) {
    Box(modifier.fillMaxWidth().height(height).background(Pal.Track)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(color))
    }
}

fun elegidoFondo(): Color = Color.White
fun elegidoBorde(): BorderStroke = BorderStroke(1.dp, Color.White)

fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

/** 754000 ms → «12:34»; más de una hora → «1:02:34». */
fun duracion(ms: Long): String {
    if (ms <= 0) return ""
    val s = ms / 1000
    val h = s / 3600; val m = (s % 3600) / 60; val ss = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, ss) else "%d:%02d".format(m, ss)
}

/** Color promedio suave de una imagen, para teñir el fondo. */
fun colorDe(b: Bitmap): Color = runCatching {
    val small = Bitmap.createScaledBitmap(b, 8, 8, true)
    var r = 0L; var g = 0L; var bl = 0L
    for (x in 0 until 8) for (y in 0 until 8) {
        val p = small.getPixel(x, y)
        r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; bl += p and 0xFF
    }
    val hsv = FloatArray(3)
    android.graphics.Color.RGBToHSV((r / 64).toInt(), (g / 64).toInt(), (bl / 64).toInt(), hsv)
    hsv[1] = (hsv[1] * 1.1f).coerceAtMost(0.75f); hsv[2] = hsv[2].coerceIn(0.45f, 0.85f)
    Color(android.graphics.Color.HSVToColor(hsv))
}.getOrDefault(Color(0xFF3A3A40))

/**
 * Si la app está a la vista (actividad al menos STARTED). Los bucles que leen el video varias veces por segundo lo
 * miran para descansar con la app en segundo plano o la pantalla apagada (ahorra batería).
 */
@Composable
fun rememberAlaVista(): () -> Boolean {
    val lc = (androidx.compose.ui.platform.LocalContext.current as? androidx.lifecycle.LifecycleOwner)?.lifecycle
    return remember(lc) { { lc?.currentState?.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) ?: true } }
}


/** Aviso cuando YouTube no respondió (sin internet o caído), con «Reintentar». Lo usan el feed, Shorts y canales. */
@Composable
fun SinConexion(onReintentar: () -> Unit, modifier: Modifier = Modifier) {
    EmptyNote("YouTube no responde ahora", "Revisa la conexión y prueba de nuevo en un ratito.", modifier) {
        GhostButton("Reintentar", AppIcons.Refresh, onReintentar)
    }
}
