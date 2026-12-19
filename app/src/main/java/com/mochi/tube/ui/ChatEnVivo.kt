package com.mochi.tube.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochi.tube.data.ChatVivo
import com.mochi.tube.data.MensajeChat
import kotlinx.coroutines.launch

private val VerdeMod = Color(0xFF7BE0A0)

/** Tarjeta «Chat en vivo» en el reproductor abierto (en lugar de Comentarios en los directos): el último mensaje de muestra. */
@Composable
fun TarjetaChat(videoId: String) {
    // La vista previa también lee el chat (como YouTube); se corta al cerrar el video.
    // (Si se cortó al salir de la app, vuelve a leer al volver: ChatVivo.videoId queda en null.)
    LaunchedEffect(videoId, ChatVivo.videoId) { if (ChatVivo.videoId != videoId) { ChatVivo.abrir(videoId); ChatVivo.abierto = false } }
    val ultimo = ChatVivo.mensajes.lastOrNull { !it.aviso }
    GlassCard(Modifier.fillMaxWidth(), radius = 20.dp, onClick = { ChatVivo.abrir(videoId) }) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(Pal.Live))
                Text("Chat en vivo", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp).weight(1f))
                Icon(AppIcons.Derecha, null, Modifier.size(16.dp), tint = Pal.Muted)
            }
            Text(
                when {
                    ultimo != null -> "${ultimo.autor}: ${ultimo.texto}"
                    ChatVivo.error != null -> ChatVivo.error!!
                    else -> "Conectando al chat…"
                },
                fontSize = 13.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = Pal.Text.copy(alpha = 0.85f), modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/**
 * El chat en vivo (solo lectura). [lateral]: en pantalla completa va a la derecha, translúcido sobre el video.
 * Sigue solo al último mensaje mientras estés abajo; si subes a leer, deja de moverse y aparece «Mensajes nuevos ↓».
 */
@Composable
fun PanelChat(modifier: Modifier = Modifier, lateral: Boolean = false) {
    val estado = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val mensajes = ChatVivo.mensajes
    // ¿Está abajo del todo (o casi)?
    val abajo by remember { derivedStateOf { estado.layoutInfo.let { (it.visibleItemsInfo.lastOrNull()?.index ?: 0) >= it.totalItemsCount - 2 } } }
    // Seguir al último mensaje: sí al abrir; si TÚ subes a leer, no (hasta que vuelvas abajo o toques la píldora).
    // Se decide al terminar cada desplazamiento (no al llegar mensajes: al agregarse varios, «abajo» se ve falso un instante).
    var seguir by remember { mutableStateOf(true) }
    var sinLeer by remember { mutableIntStateOf(0) }
    var ultimoVisto by remember { mutableStateOf<String?>(null) }
    val arrastrando by estado.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(arrastrando, estado.isScrollInProgress) {
        if (arrastrando) seguir = false
        else if (!estado.isScrollInProgress && abajo) { seguir = true; sinLeer = 0 }
    }
    // Por el último mensaje y no por la cantidad: al llegar al tope (300) la cantidad ya no cambia.
    LaunchedEffect(mensajes.lastOrNull()?.id) {
        if (mensajes.isEmpty()) return@LaunchedEffect
        val i = mensajes.indexOfLast { it.id == ultimoVisto }
        val nuevos = if (i < 0) mensajes.size else mensajes.lastIndex - i
        ultimoVisto = mensajes.last().id
        if (seguir) {
            if (nuevos <= 3) estado.animateScrollToItem(mensajes.lastIndex) else estado.scrollToItem(mensajes.lastIndex)
            sinLeer = 0
        } else sinLeer += nuevos
    }

    Column(
        modifier
            .then(if (lateral) Modifier.background(Color(0xB3000000)).border(1.dp, Color.White.copy(alpha = 0.06f))
            else Modifier.clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Color(0xF0141416))),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(Pal.Live))
            Text("Chat en vivo", fontSize = if (lateral) 14.sp else 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp).weight(1f))
            Box(Modifier.size(48.dp).clip(CircleShape).clickable { ChatVivo.ocultar() }, contentAlignment = Alignment.Center) {
                Icon(AppIcons.Close, "Ocultar chat", Modifier.size(18.dp), tint = Pal.Text)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = estado, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(if (lateral) 5.dp else 7.dp),
            ) {
                items(mensajes, key = { it.id }) { m -> FilaChat(m, lateral) }
                if (mensajes.isEmpty()) item {
                    Text(ChatVivo.error ?: "Conectando al chat…", color = Pal.Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 12.dp))
                }
            }
            androidx.compose.animation.AnimatedVisibility(sinLeer > 0 && !seguir, Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
                enter = scaleIn(LocalMotion.current.bouncy(), 0.8f) + fadeIn(), exit = scaleOut(LocalMotion.current.spring(), 0.8f) + fadeOut()) {
                Text(
                    "${if (sinLeer > 99) "99+" else sinLeer} mensajes nuevos ↓", color = Color.Black, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.heightIn(min = 40.dp).clip(CircleShape).background(Color.White)
                        .clickable { seguir = true; sinLeer = 0; scope.launch { estado.scrollToItem(mensajes.lastIndex.coerceAtLeast(0)) } }
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                )
            }
            // Arriba, sobre la lista: el estado de la conexión (si se cortó).
            if (ChatVivo.error != null && mensajes.isNotEmpty()) Text(
                ChatVivo.error!!, color = Pal.Text, fontSize = 12.sp,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp).clip(CircleShape).background(Color(0xE6232326)).padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        // Escribir en el chat no se puede con la cuenta vinculada (YouTube solo lo deja desde una sesión web).
        Text("Solo lectura: YouTube no deja escribir en el chat desde la cuenta vinculada.", color = Pal.Muted, fontSize = 11.5.sp, lineHeight = 15.sp,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp))
    }
}

@Composable
private fun FilaChat(m: MensajeChat, lateral: Boolean) {
    val tam = if (lateral) 12.5.sp else 13.5.sp
    if (m.aviso) {
        Text(m.texto, color = Pal.Muted, fontSize = 12.sp, lineHeight = 16.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp))
        return
    }
    val rolTexto = when (m.rol) { 1 -> "dueño del canal"; 2 -> "moderador"; 3 -> "miembro"; else -> null }
    val contenido: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.Top) {
            RedImagen(m.foto, Modifier.padding(top = 1.dp).size(if (lateral) 20.dp else 24.dp).clip(CircleShape), anchoMax = 64)
            Text(
                buildAnnotatedString {
                    val colorAutor = when (m.rol) { 1 -> Pal.Live; 2 -> VerdeMod; 3 -> VerdeMod; else -> Pal.Muted }
                    withStyle(SpanStyle(color = colorAutor, fontWeight = FontWeight.Bold, fontSize = tam * 0.93f)) { append(m.autor) }
                    // Rol con palabra (no solo color): 🔧 moderador, ★ miembro, ✓ verificado.
                    when (m.rol) { 2 -> append(" 🔧"); 3 -> append(" ★") }
                    if (m.verificado) withStyle(SpanStyle(color = Pal.Muted)) { append(" ✓") }
                    append("  ")
                    if (m.monto == null) withStyle(SpanStyle(color = Pal.Text)) { append(m.texto) }
                },
                fontSize = tam, lineHeight = tam * 1.35f, modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
    val descripcion = listOfNotNull(m.autor, rolTexto, m.monto).joinToString(", ") + ": " + m.texto
    if (m.monto != null) {
        // Super Chat: tarjeta con el color que pone YouTube (más oscuro para que se lea) y una franja a la izquierda.
        val base = m.colorMonto?.let { Color(it.toInt() or 0xFF000000.toInt()) } ?: Color(0xFF1E88E5)
        Row(
            Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "Super Chat de $descripcion" }
                .clip(RoundedCornerShape(14.dp)).background(base.copy(alpha = 0.28f)),
        ) {
            Box(Modifier.width(3.dp).heightIn(min = 56.dp).background(base))
            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(m.monto, fontSize = tam, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("  " + m.autor, fontSize = tam * 0.93f, color = Pal.Text.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (m.texto.isNotBlank()) Text(m.texto, fontSize = tam, lineHeight = tam * 1.35f, modifier = Modifier.padding(top = 2.dp))
            }
        }
    } else Box(Modifier.clearAndSetSemantics { contentDescription = descripcion }) { contenido() }
}
