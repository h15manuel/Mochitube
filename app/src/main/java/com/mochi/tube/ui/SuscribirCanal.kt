package com.mochi.tube.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochi.diseno.Pal
import com.mochi.tube.data.Candado
import com.mochi.tube.data.Ficha
import com.mochi.tube.data.Locales
import com.mochi.tube.data.Video
import com.mochi.tube.data.Yt
import com.mochi.tube.data.intentar
import kotlinx.coroutines.launch

/**
 * La suscripción a un canal desde su propia página. La página no dice si ya lo sigues: se lee de la ficha de uno de sus videos,
 * la misma que usa el botón del reproductor. Si no se sabe, no hay botón. Una cuenta sin usuario lo sabe sola, sin preguntar.
 */
class SuscripcionDeCanal(private val canal: String, private val nombre: String) {
    private var ficha by mutableStateOf<Ficha?>(null)
    private var enYoutube by mutableStateOf<Boolean?>(null)
    /** Null = no se sabe todavía. */
    val suscrito: Boolean? get() = if (!sirve(canal)) null else if (Yt.local) Locales.sigue(canal) else Yt.siguiendo[Candado.llaveActiva to canal] ?: enYoutube
    val foto: String? get() = ficha?.authorImage ?: if (Yt.local) Locales.biblioteca.canales.firstOrNull { it.id == canal }?.foto else null
    val seguidores: String? get() = ficha?.subscribers?.takeIf { it.isNotBlank() }
    private var ocupado = false

    suspend fun cargar(videos: List<Video>) {
        if (ficha != null || !sirve(canal) || !Yt.conCuenta() && !Yt.local) return
        for (id in candidatos(videos)) {
            val f = intentar { Yt.ficha(id) }.getOrNull()
            if (f?.channelId == canal) { ficha = f; enYoutube = f.subscribed; return }
        }
    }

    /** True si quedó hecho. */
    suspend fun cambiar(): Boolean {
        val si = !(suscrito ?: return false)
        if (ocupado) return true
        ocupado = true
        try {
            val bien = intentar { Yt.suscribir(canal, si, ficha?.author?.ifBlank { null } ?: nombre, foto) }.isSuccess
            if (bien) { com.mochi.tube.player.Sesion.cambiarCanal(canal, si); if (Yt.local) EstadoSubs.limpiar() }
            return bien
        } finally { ocupado = false }
    }

    companion object {
        /** Una lista («VL…») también se abre en esa página, y no se sigue. */
        internal fun sirve(id: String) = id.startsWith("UC")
        /** Hasta tres: uno hecho entre varios canales puede venir a nombre de otro. */
        internal fun candidatos(videos: List<Video>) = videos.filter { it.kind == Video.Kind.VIDEO && !it.upcoming }.mapNotNull { it.id }.distinct().take(3)
    }
}

/** Una por canal y por cuenta: lo que sigue una no es lo que sigue la otra. */
@Composable
fun recordarSuscripcion(canal: String, nombre: String, videos: List<Video>?): SuscripcionDeCanal {
    val s = remember(canal, Candado.llaveActiva, Yt.local) { SuscripcionDeCanal(canal, nombre) }
    LaunchedEffect(s, videos != null) { if (videos != null) s.cargar(videos) }
    return s
}

/** «Suscribirme» o «Suscrito», igual en el celular y en la tele. */
@Composable
fun BotonSuscribir(s: SuscripcionDeCanal, modifier: Modifier = Modifier) {
    val ya = s.suscrito ?: return
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val cambiar = { scope.launch { if (!s.cambiar()) toast(ctx, "No pude cambiar la suscripción. Prueba de nuevo.") }; Unit }
    BotonAparato(if (ya) "Suscrito" else "Suscribirme", null, !ya, cambiar, modifier, elegido = ya)
}

/** En el celular: la foto, cuántos lo siguen y el botón. */
@Composable
fun FilaSuscribir(s: SuscripcionDeCanal) {
    if (s.suscrito == null) return
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        RedImagen(s.foto, Modifier.size(44.dp).clip(CircleShape), anchoMax = 200)
        Text(s.seguidores?.let(::suscriptores).orEmpty(), Modifier.weight(1f), color = Pal.Muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        BotonSuscribir(s)
    }
}
