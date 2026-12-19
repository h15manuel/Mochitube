package com.mochi.tube.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import com.mochi.tube.data.Ajustes
import com.mochi.tube.player.Reproductor
import kotlinx.coroutines.delay
import java.util.Locale

/** Lo que muestra el recuadro de estadísticas del directo (se lee del reproductor dos veces por segundo). */
private data class Medida(
    val latenciaMs: Long?,
    val bufferMs: Long,
    val objetivoMs: Long?,
    val velocidad: Float?,
    val calidad: String?,
    val bitrate: Int?,
    val conexion: Long?,
    val perdidos: Int,
)

private fun seg(ms: Long) = String.format(Locale("es", "CL"), "%.1f s", ms / 1000f)
private fun mbps(bps: Long) = String.format(Locale("es", "CL"), "%.1f Mbps", bps / 1_000_000f)

/**
 * Estadísticas del directo, como las de Twitch: cuánto vas atrás del streamer, cuánto video hay cargado por delante,
 * a qué velocidad va (un poco más rápido mientras se acerca al vivo), calidad, conexión y cuadros perdidos.
 * La latencia es la que mide el reproductor contra la hora del directo; la del streamer real suma 1–3 s de YouTube
 * (lo que tarda en procesar la señal), que no se puede ver desde acá.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun EstadisticasVivo(modifier: Modifier = Modifier, compacto: Boolean = false, atenuado: Boolean = false) {
    val p = Reproductor.player ?: return
    val ctx = LocalContext.current
    var m by remember { mutableStateOf<Medida?>(null) }
    LaunchedEffect(p) {
        var offAntes = -1L; var horaAntes = 0L
        val medidor = androidx.media3.exoplayer.upstream.DefaultBandwidthMeter.getSingletonInstance(ctx)
        while (true) {
            val ahora = android.os.SystemClock.elapsedRealtime()
            // Velocidad real: cuánto se acercó al vivo en el último medio segundo (ExoPlayer acelera un poco para alcanzarlo).
            // Con la posición no sirve: en los directos salta cuando avanza la ventana.
            val off = p.currentLiveOffset
            val vel = if (offAntes >= 0 && off != C.TIME_UNSET && p.isPlaying && ahora > horaAntes)
                (1f + (offAntes - off).toFloat() / (ahora - horaAntes)).takeIf { it in 0.8f..1.2f } else null
            offAntes = if (off != C.TIME_UNSET) off else -1L; horaAntes = ahora
            val f = p.videoFormat
            m = Medida(
                latenciaMs = p.currentLiveOffset.takeIf { it != C.TIME_UNSET && it >= 0 },
                bufferMs = p.totalBufferedDuration,
                objetivoMs = Reproductor.controlVivo.objetivoMs.takeIf { it != C.TIME_UNSET && it > 0 },
                velocidad = vel,
                calidad = f?.takeIf { it.height > 0 }?.let { "${minOf(it.width, it.height)}p" + if (it.frameRate > 40f) "60" else "" },
                bitrate = f?.bitrate?.takeIf { it > 0 },
                conexion = medidor.bitrateEstimate.takeIf { it > 0 },
                perdidos = Reproductor.cuadrosPerdidos,
            )
            delay(500)
        }
    }
    val d = m ?: return
    // Verde cerca del vivo, ámbar a media distancia, rojo lejos (con un símbolo, para no depender solo del color).
    val (simbolo, color) = when {
        d.latenciaMs == null -> "" to Pal.Text
        d.latenciaMs < 5_000 -> "● " to Color(0xFF7BE0A0)
        d.latenciaMs < 15_000 -> "▲ " to Color(0xFFFFC857)
        else -> "✕ " to Pal.Live
    }
    val vel = d.velocidad?.let { v -> String.format(Locale("es", "CL"), "%.2f×", v) }
    if (compacto) {
        // Vertical: el video mide ~216 dp de alto y el recuadro completo no cabía. Franja de una línea arriba, bajo los
        // botones: lo importante primero y el resto deslizando de lado. Con los controles a la vista se atenúa (no se mueve).
        // Con los controles a la vista se esconde (el ▶ del centro tapaba los valores); vuelve cuando se van.
        val alfa by androidx.compose.animation.core.animateFloatAsState(if (atenuado) 0f else 0.92f, label = "alfa")
        Row(
            modifier.fillMaxWidth().heightIn(min = 40.dp).graphicsLayer { alpha = alfa }
                .clip(RoundedCornerShape(10.dp)).background(Color(0xCC000000)).padding(start = 10.dp)
                .semantics { contentDescription = "Estadísticas del directo. Latencia ${d.latenciaMs?.let { seg(it) } ?: "desconocida"}, buffer ${seg(d.bufferMs)}" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Celda("Latencia", d.latenciaMs?.let { simbolo + seg(it) } ?: "—", color)
                Celda("Buffer", seg(d.bufferMs))
                Celda("Velocidad", vel ?: "—")
                Celda("Calidad", d.calidad ?: "—")
                Celda("Objetivo", d.objetivoMs?.let { seg(it) } ?: "YouTube")
                d.conexion?.let { Celda("Conexión", mbps(it)) }
                Celda("Perdidos", d.perdidos.toString())
                Spacer(Modifier.width(8.dp))
            }
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).clickable { Ajustes.cambiarEstadisticasVivo(false) }, contentAlignment = Alignment.Center) {
                Icon(AppIcons.Close, "Cerrar estadísticas", Modifier.size(16.dp), tint = Pal.Muted)
            }
        }
        return
    }
    val alfaCard by androidx.compose.animation.core.animateFloatAsState(if (atenuado) 0f else 1f, label = "alfaCard")
    Column(
        modifier.widthIn(max = 230.dp).graphicsLayer { alpha = alfaCard }.clip(RoundedCornerShape(14.dp)).background(Color(0xCC000000))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 10.dp)
            .semantics { contentDescription = "Estadísticas del directo. Latencia ${d.latenciaMs?.let { seg(it) } ?: "desconocida"}" },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Estadísticas", fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(18.dp)).clickable { Ajustes.cambiarEstadisticasVivo(false) }, contentAlignment = Alignment.Center) {
                Icon(AppIcons.Close, "Cerrar estadísticas", Modifier.size(16.dp), tint = Pal.Muted)
            }
        }
        Fila("Latencia", d.latenciaMs?.let { simbolo + seg(it) } ?: "—", color)
        Fila("Buffer", seg(d.bufferMs))
        Fila("Objetivo", d.objetivoMs?.let { seg(it) + " (${Ajustes.nombreLatencia.lowercase()})" } ?: "el de YouTube")
        Fila("Velocidad", d.velocidad?.let { v ->
            String.format(Locale("es", "CL"), "%.2f×", v) + when { v > 1.01f -> " · alcanzando"; v < 0.99f -> " · esperando"; else -> "" }
        } ?: "—")
        Fila("Calidad", listOfNotNull(d.calidad, d.bitrate?.let { mbps(it.toLong()) }).joinToString(" · ").ifEmpty { "—" })
        d.conexion?.let { Fila("Conexión", "≈ " + mbps(it)) }
        Fila("Cuadros perdidos", d.perdidos.toString())
    }
}

@Composable
private fun Celda(etiqueta: String, valor: String, color: Color = Pal.Text) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(etiqueta, fontSize = 10.sp, color = Color(0xFFB8B8C0), maxLines = 1)
        Text(valor, fontSize = 12.sp, color = color, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
    }
}

@Composable
private fun Fila(etiqueta: String, valor: String, color: Color = Pal.Text) {
    Row(Modifier.padding(end = 8.dp)) {
        Text(etiqueta, fontSize = 11.5.sp, color = Pal.Muted, modifier = Modifier.weight(1f).padding(end = 10.dp))
        Text(valor, fontSize = 11.5.sp, color = color, fontWeight = FontWeight.SemiBold,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
    }
}
