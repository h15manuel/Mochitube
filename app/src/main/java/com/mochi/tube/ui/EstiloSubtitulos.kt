package com.mochi.tube.ui

import android.graphics.Typeface
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import com.mochi.tube.data.Ajustes

/** Cómo se leen los subtítulos en este aparato: los mismos nombres, opciones y medidas que en Mochi Play. Lo elegido vive en [Ajustes]. */
@OptIn(UnstableApi::class)
object EstiloSubtitulos {
    const val NOMBRE = "Cómo se ven"
    val TAMANOS = listOf("Chicos", "Normales", "Grandes")
    val FONDOS = listOf("Con fondo", "Sin fondo")
    val ALTURAS = listOf("Abajo", "Más arriba")
    private val escala = listOf(0.82f, 1.08f, 1.45f)

    /** Alto de la letra y margen de abajo, como parte del alto del video. */
    fun letra(tamano: Int) = SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * (escala.getOrNull(tamano) ?: escala[1])
    fun margen(altura: Int) = if (altura == 1) 0.17f else 0.07f

    fun vestir(v: SubtitleView, tamano: Int, fondo: Int, altura: Int) {
        val franja = fondo == 0
        v.setApplyEmbeddedStyles(false)
        v.setStyle(CaptionStyleCompat(android.graphics.Color.WHITE, if (franja) 0xA6101018.toInt() else android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT,
            if (franja) CaptionStyleCompat.EDGE_TYPE_NONE else CaptionStyleCompat.EDGE_TYPE_OUTLINE, android.graphics.Color.BLACK, Typeface.create("sans-serif-medium", Typeface.NORMAL)))
        v.setFractionalTextSize(letra(tamano))
        v.setBottomPaddingFraction(margen(altura))
    }
}

/** Un video de mentira con las mismas proporciones que usa el reproductor. */
@Composable
fun MuestraSubtitulo(modifier: Modifier = Modifier.fillMaxWidth()) {
    BoxWithConstraints(Modifier.then(modifier).aspectRatio(16f / 9f).clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(listOf(Color(0xFF8FA7C4), Color(0xFFE8C9B0), Color(0xFF4A3B52))))) {
        val alto = maxHeight
        val letra = with(LocalDensity.current) { (alto * EstiloSubtitulos.letra(Ajustes.subTamano)).toSp() }
        Box(Modifier.fillMaxSize().padding(bottom = alto * EstiloSubtitulos.margen(Ajustes.subAltura)), contentAlignment = Alignment.BottomCenter) {
            Text("Así se van a leer", color = Color.White, style = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = letra,
                shadow = if (Ajustes.subFondo == 1) Shadow(Color.Black, Offset.Zero, 6f) else null),
                modifier = Modifier.background(if (Ajustes.subFondo == 0) Color(0xA6101018) else Color.Transparent).padding(horizontal = 4.dp))
        }
    }
}
