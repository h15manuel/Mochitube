package com.mochi.tube.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mochi.diseno.Accion
import com.mochi.diseno.FocoSurface
import com.mochi.diseno.Forma
import com.mochi.diseno.HojaMenu
import com.mochi.diseno.Letra
import com.mochi.diseno.Pal as Colores
import com.mochi.tube.data.Aparato
import com.mochi.tube.data.Locales
import com.mochi.tube.data.MisGustos
import com.mochi.tube.data.Video
import com.mochi.tube.data.Yt
import com.mochi.tube.data.intentar

/** Sacar algo de las recomendaciones, con vuelta atrás. El mismo camino en el celular y en la tele. */
object NoMeInteresa {
    class Hecho(val id: String, val texto: String, val volver: () -> Unit)
    var hecho by mutableStateOf<Hecho?>(null)

    fun sirve(v: Video) = v.kind == Video.Kind.VIDEO && v.id != null
    /** Un canal que sigues se deja de seguir; no se esconde. */
    fun sirveCanal(v: Video) = sirve(v) && !(Yt.local && Locales.sigue(v.channelId))

    fun video(v: Video) { ocultar(v.id ?: return, v.title, "No te lo vuelvo a recomendar") }

    /** Del historial de una cuenta sin usuario. Lo de YouTube se maneja en YouTube. */
    fun sirveHistorial(v: Video) = sirve(v) && Yt.local && Locales.enHistorial(v.id)
    fun sacarDelHistorial(v: Video) {
        val id = v.id ?: return
        val era = Locales.biblioteca.vistos.firstOrNull { it.id == id } ?: return
        val cuenta = Locales.actual.id
        Locales.sacarVisto(id); com.mochi.tube.player.Reproductor.noAnotar(id, true)
        hecho = Hecho(id, "Quitado del historial") { if (Yt.local && Locales.actual.id == cuenta) { Locales.vio(era); com.mochi.tube.player.Reproductor.noAnotar(id, false) } }
    }

    /** false = no se supo de qué canal es. */
    suspend fun canal(v: Video): Boolean {
        val f = if (v.channelId == null) intentar { Yt.ficha(v.id!!) }.getOrNull() else null
        val id = v.channelId ?: f?.channelId ?: return false
        val nombre = v.author.ifBlank { f?.author.orEmpty() }
        ocultar(id, nombre, "No te recomiendo más ${nombre.ifBlank { "este canal" }}")
        return MisGustos.actuales.ocultos.any { it.id == id }
    }

    private fun ocultar(id: String, nombre: String, texto: String) { MisGustos.ocultar(id, nombre); val poner = Pagina.sacarOcultos(); hecho = Hecho(id, texto) { MisGustos.perdonar(id); poner() }; com.mochi.tube.player.Sesion.revisar() }
    fun deshacer() { hecho?.volver?.invoke(); hecho = null }
}

/** «Deshacer»: en el celular, una barrita por unos segundos; en la tele, una hoja, para llegar con el control. */
@Composable
fun AvisoDeshacer(modifier: Modifier = Modifier) {
    val h = NoMeInteresa.hecho ?: return
    if (Aparato.esTele) { HojaMenu(h.texto, listOf(Accion("Listo", com.mochi.diseno.AppIcons.Check) { NoMeInteresa.hecho = null }, Accion("Deshacer", com.mochi.diseno.AppIcons.Refresh) { NoMeInteresa.deshacer() })) { NoMeInteresa.hecho = null }; return }
    LaunchedEffect(h) { kotlinx.coroutines.delay(6_000); if (NoMeInteresa.hecho === h) NoMeInteresa.hecho = null }
    FocoSurface({ NoMeInteresa.deshacer() }, modifier.fillMaxWidth(), shape = Forma.Portada, color = Colores.CardStrong) {
        Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(h.texto, Modifier.weight(1f), fontSize = Letra.Texto, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("Deshacer", color = Colores.Sakura, fontWeight = FontWeight.Bold, fontSize = Letra.Texto, modifier = Modifier.padding(start = 12.dp))
        }
    }
}

/** Lo que elegiste no ver, para perdonarlo. En Ajustes, en los dos aparatos. */
@Composable
fun HojaOcultos(onCerrar: () -> Unit) {
    val l = MisGustos.actuales.ocultos
    com.mochi.diseno.Hoja(onDismissRequest = onCerrar, compacta = false, title = { Text("Lo que no te recomiendo") }, text = {
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            item { Text("Vale solo en Mochi Tube: a YouTube no se le avisa.", color = Colores.Muted, fontSize = Letra.Detalle) }
            if (l.isEmpty()) item { Text("Nada por ahora. Mantén apretado un video y elige «No me interesa».", color = Colores.Muted, fontSize = Letra.Texto) }
            items(l.size, key = { l[it].id }) { i ->
                FocoSurface({ MisGustos.perdonar(l[i].id) }, Modifier.fillMaxWidth(), shape = Forma.Portada, color = Colores.CardStrong) {
                    Row(Modifier.heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                            Text(l[i].nombre.ifBlank { "Sin nombre" }, fontSize = Letra.Texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (l[i].canal) "Canal" else "Video", color = Colores.Muted, fontSize = Letra.Detalle)
                        }
                        Text("Perdonar", color = Colores.Sakura, fontSize = Letra.Detalle, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        }
    }, confirmButton = { com.mochi.diseno.BotonTexto(onClick = onCerrar) { Text("Cerrar") } })
}
