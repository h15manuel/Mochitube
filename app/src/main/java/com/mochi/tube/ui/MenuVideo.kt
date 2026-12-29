package com.mochi.tube.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochi.tube.data.Cola
import com.mochi.tube.data.Video
import com.mochi.tube.data.Yt
import kotlinx.coroutines.launch

/** El video del menú de toque largo (null = cerrado). */
object EstadoMenu {
    var video by mutableStateOf<Video?>(null)
}

/**
 * Menú de un video (toque largo en una tarjeta, como en YouTube), con el estilo de Mochy: la miniatura y el título
 * arriba y filas con ícono en círculo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuVideo(onOpen: (Video) -> Unit, onCanal: (String, String) -> Unit) {
    val v = EstadoMenu.video ?: return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    fun cerrar() { EstadoMenu.video = null }
    com.mochi.diseno.AchicarFondo()
    ModalBottomSheet(onDismissRequest = ::cerrar, containerColor = Pal.Card, contentColor = Pal.Text) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(88.dp)) { Miniatura(v, radius = esquinaFila, etiqueta = false) }
                Column(Modifier.padding(start = 14.dp)) {
                    Text(v.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 18.sp)
                    Text(com.mochi.tube.data.Enlaces.lineaInfo(v.author, v.info).substringBefore(" · "), fontSize = 12.5.sp, color = Pal.Muted, maxLines = 1)
                }
            }
            Spacer(Modifier.height(4.dp))
            FilaMenuVideo(AppIcons.Play, "Ver ahora") { cerrar(); onOpen(v) }
            if (com.mochi.tube.player.Reproductor.actual != null) {
                FilaMenuVideo(AppIcons.Skip, "Reproducir a continuación") {
                    Cola.agregarSiguiente(v); cerrar(); toast(ctx, "Suena después del video actual")
                }
                FilaMenuVideo(AppIcons.Lista, "Agregar a la cola") {
                    Cola.agregarAlFinal(v); cerrar(); toast(ctx, "Agregado al final de la cola")
                }
            }
            val rem = com.mochi.tube.enlace.Remoto
            if (rem.fase == com.mochi.tube.enlace.Remoto.Fase.REMOTO && v.id != null && !v.shorts) FilaMenuVideo(com.mochi.diseno.AppIcons.Tv, "Agregar a la cola de la tele") {
                rem.agregar(v.id, v.title, v.author); cerrar(); toast(ctx, "Agregado a la cola de la tele")
            }
            if (rem.fase == com.mochi.tube.enlace.Remoto.Fase.REMOTO && v.id != null && !v.shorts) FilaMenuVideo(AppIcons.Play, "Ver en este celular") { cerrar(); rem.soltarEnPausa(); onOpen(v) }
            FilaMenuVideo(AppIcons.Reloj, "Guardar en Ver más tarde") {
                val id = v.id ?: return@FilaMenuVideo
                cerrar()
                if (!Yt.conCuenta()) { toast(ctx, "Vincula tu cuenta para guardar videos"); return@FilaMenuVideo }
                scope.launch {
                    runCatching { Yt.guardarEn("WL", id, true) }
                        .onSuccess { toast(ctx, "Guardado en «Ver más tarde»") }
                        .onFailure { toast(ctx, "No pude guardarlo. Prueba de nuevo.") }
                }
            }
            FilaMenuVideo(AppIcons.Share, "Compartir") {
                cerrar()
                val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "https://youtu.be/${v.id}")
                ctx.startActivity(Intent.createChooser(i, "Compartir video"))
            }
            v.channelId?.let { canal -> FilaMenuVideo(AppIcons.User, "Ir al canal") { cerrar(); onCanal(canal, v.author) } }
        }
    }
}

@Composable
private fun FilaMenuVideo(icono: ImageVector, texto: String, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().resaltado(src, 22.dp).clickable(src, null, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CirculoIcono(icono, claro = true, tam = 30.dp)
        Text(texto, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 14.dp))
    }
}
