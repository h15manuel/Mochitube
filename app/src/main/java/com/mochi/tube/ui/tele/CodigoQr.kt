package com.mochi.tube.ui.tele

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import com.mochi.diseno.Forma
import com.mochi.diseno.Pal

/** Un código QR para abrir [texto] con la cámara del celular. */
@Composable
fun CodigoQr(texto: String, modifier: Modifier = Modifier) {
    val m = remember(texto) { Encoder.encode(texto, ErrorCorrectionLevel.M).matrix }
    Canvas(modifier.clip(Forma.Portada).background(Pal.Text).padding(16.dp).semantics { contentDescription = "Código para abrir $texto con la cámara del celular" }) {
        val lado = size.minDimension / m.width
        for (y in 0 until m.height) for (x in 0 until m.width) if (m.get(x, y).toInt() == 1)
            // Un poco más grande para que no queden rayitas entre cuadros.
            drawRect(Pal.Bg, Offset(x * lado, y * lado), Size(lado + 0.5f, lado + 0.5f))
    }
}
