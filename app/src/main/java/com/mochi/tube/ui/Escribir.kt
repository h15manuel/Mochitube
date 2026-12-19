package com.mochi.tube.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Barra para escribir un comentario o una respuesta: campo en píldora que crece hasta 5 líneas, botón de enviar blanco
 * (apagado si está vacío o pasado del límite), contador cerca del límite y el chip «Respondiendo a …» con su ✕.
 */
@Composable
fun BarraEscribir(
    texto: String,
    onTexto: (String) -> Unit,
    onEnviar: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Agrega un comentario…",
    limite: Int = 10_000,
    enviando: Boolean = false,
    respondiendoA: String? = null,
    onCancelarRespuesta: () -> Unit = {},
    foco: FocusRequester? = null,
    /** Sin cuenta (o comentarios cerrados): en vez del campo, este aviso. */
    aviso: String? = null,
) {
    Column(modifier.fillMaxWidth().background(Color(0xFF141416)).padding(horizontal = 12.dp, vertical = 8.dp)) {
        AnimatedVisibility(respondiendoA != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Row(
                Modifier.padding(bottom = 6.dp).heightIn(min = 36.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF232326)).padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Respondiendo a ${respondiendoA.orEmpty()}", fontSize = 12.5.sp, color = Pal.Text, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onCancelarRespuesta), contentAlignment = Alignment.Center) {
                    Icon(AppIcons.Close, "Cancelar respuesta", Modifier.size(14.dp), tint = Pal.Muted)
                }
            }
        }
        if (aviso != null) {
            Text(aviso, color = Pal.Muted, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 8.dp, vertical = 12.dp))
            return@Column
        }
        val pasado = texto.length > limite
        val puede = texto.isNotBlank() && !pasado && !enviando
        Row(verticalAlignment = Alignment.Bottom) {
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xFF232326))
                    .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(22.dp)).padding(horizontal = 16.dp, vertical = 11.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (texto.isEmpty()) Text(placeholder, color = Pal.Muted, fontSize = 14.sp)
                BasicTextField(
                    texto, onTexto,
                    modifier = Modifier.fillMaxWidth().then(if (foco != null) Modifier.focusRequester(foco) else Modifier),
                    textStyle = TextStyle(color = Pal.Text, fontSize = 14.sp, lineHeight = 19.sp),
                    cursorBrush = SolidColor(Color.White),
                    maxLines = 5,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            }
            Box(
                Modifier.padding(start = 8.dp).size(44.dp).clip(CircleShape).background(if (puede) Color.White else Color(0xFF232326))
                    .clickable(enabled = puede, onClickLabel = "Enviar", onClick = onEnviar),
                contentAlignment = Alignment.Center,
            ) {
                if (enviando) CircularProgressIndicator(Modifier.size(20.dp), color = Pal.Text, strokeWidth = 2.dp)
                else Icon(AppIcons.Enviar, "Enviar", Modifier.size(20.dp), tint = if (puede) Color.Black else Pal.Muted)
            }
        }
        if (texto.length > limite * 8 / 10) Text(
            if (pasado) "Te pasaste por ${texto.length - limite} caracteres" else "${texto.length}/$limite",
            color = if (pasado) Pal.Live else Pal.Muted, fontSize = 11.5.sp, modifier = Modifier.align(Alignment.End).padding(top = 4.dp, end = 52.dp),
        )
    }
}
