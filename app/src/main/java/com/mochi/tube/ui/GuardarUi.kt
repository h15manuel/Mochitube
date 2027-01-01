package com.mochi.tube.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.mochi.diseno.Accion
import com.mochi.diseno.BotonTexto
import com.mochi.diseno.Hoja
import com.mochi.diseno.HojaConfirmar
import com.mochi.diseno.HojaMenu
import com.mochi.diseno.toast
import com.mochi.tube.data.Locales
import com.mochi.tube.data.Video
import com.mochi.tube.data.VideoLocal
import com.mochi.tube.data.Yt
import com.mochi.tube.data.intentar
import kotlinx.coroutines.launch

/** «Guardar en…»: las listas de la cuenta puesta, sea de YouTube o local. La misma hoja en el celular y en la tele. */
object Guardar {
    var video by mutableStateOf<Video?>(null)
    /** Una lista local de la que se pidieron las opciones. */
    var lista by mutableStateOf<String?>(null)
    /** Crear una lista vacía, sin partir de un video. */
    var crear by mutableStateOf(false)
}

@Composable
fun HojasDeListas(onSeFue: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var nueva by remember { mutableStateOf<Video?>(null) }
    var cambiar by remember { mutableStateOf<String?>(null) }
    var borrar by remember { mutableStateOf<String?>(null) }
    Guardar.video?.let { v ->
        val id = v.id ?: return@let
        fun cerrar() { Guardar.video = null }
        if (Yt.local) {
            val yo = VideoLocal(id, v.title, v.author, v.durationMs)
            // Ver más tarde está siempre, aunque todavía no tenga nada.
            val b = Locales.biblioteca
            val l = (if (b.lista(Locales.LUEGO) == null) listOf(com.mochi.tube.data.ListaLocal(Locales.LUEGO, com.mochi.tube.data.Biblioteca.NOMBRE_LUEGO)) else emptyList()) + b.listas
            // En el celular «Crear» va primero: con muchas listas quedaba fuera de la pantalla. En la tele el foco parte en la primera lista.
            val crear = Accion("Crear una lista", com.mochi.diseno.AppIcons.Plus) { cerrar(); nueva = v }
            val tele = com.mochi.tube.data.Aparato.esTele
            HojaMenu("Guardar en…", (if (tele) emptyList() else listOf(crear)) + l.map { x -> Accion(x.nombre, if (x.id == Locales.LUEGO) AppIcons.Reloj else AppIcons.Lista, elegida = x.tiene(id), detalle = x.videos.size.takeIf { it > 0 }?.toString()) {
                Locales.ponerEn(x.id, yo, !x.tiene(id))
                if (!x.tiene(id) && Locales.biblioteca.lista(x.id)?.tiene(id) != true) toast(ctx, "«${x.nombre}» está llena")
            } } + (if (tele) listOf(crear) else emptyList()), ::cerrar)
        } else {
            var l by remember(id) { mutableStateOf<List<Yt.ListaGuardar>?>(null) }; var fallo by remember(id) { mutableStateOf(false) }
            LaunchedEffect(id) { intentar { Yt.listasPara(id) }.onSuccess { l = it }.onFailure { fallo = true } }
            val x = l
            if (x.isNullOrEmpty()) Hoja(onDismissRequest = ::cerrar, compacta = true, title = { Text("Guardar en…") }, text = { Text(if (fallo) "No pude traer tus listas. Prueba de nuevo en un ratito" else if (x == null) "Trayendo tus listas…" else "Todavía no tienes listas", color = com.mochi.diseno.Pal.Muted) })
            else HojaMenu("Guardar en…", x.map { a -> Accion(a.nombre, AppIcons.Lista, elegida = a.tiene) {
                val si = !a.tiene
                l = l?.map { if (it.id == a.id) it.copy(tiene = si) else it }
                scope.launch { intentar { Yt.guardarEn(a.id, id, si) }.onFailure { l = l?.map { if (it.id == a.id) it.copy(tiene = !si) else it }; toast(ctx, "No pude cambiar la lista. Prueba de nuevo") } }
            } }, ::cerrar)
        }
    }
    nueva?.let { v -> HojaNombre("", "Una lista nueva", "Crear", 60, { nueva = null }) { n ->
        nueva = null
        val l = Locales.crearLista(n)
        if (l == null) toast(ctx, "Ya tienes demasiadas listas: borra una para crear otra") else { Locales.ponerEn(l, VideoLocal(v.id!!, v.title, v.author, v.durationMs), true); toast(ctx, "Guardado en «${n.trim()}»") }
    } }
    if (Guardar.crear) HojaNombre("", "Una lista nueva", "Crear", 60, { Guardar.crear = false }) { n ->
        Guardar.crear = false
        toast(ctx, if (Locales.crearLista(n) == null) "Ya tienes demasiadas listas: borra una para crear otra" else "Creaste «${n.trim()}». Mantén ${if (com.mochi.tube.data.Aparato.esTele) "OK" else "apretado"} en un video para guardarlo ahí")
    }
    Guardar.lista?.let { id ->
        HojaMenu(Locales.biblioteca.lista(id)?.nombre ?: "Lista", listOf(
            Accion("Cambiar el nombre", com.mochi.diseno.AppIcons.Settings) { Guardar.lista = null; cambiar = id },
            Accion("Borrar la lista", com.mochi.diseno.AppIcons.Borrar, peligro = true) { Guardar.lista = null; borrar = id })) { Guardar.lista = null }
    }
    cambiar?.let { id -> HojaNombre(Locales.biblioteca.lista(id)?.nombre.orEmpty(), "Cambiar el nombre", "Guardar", 60, { cambiar = null }) { n -> cambiar = null; Locales.renombrarLista(id, n) } }
    borrar?.let { id -> HojaConfirmar("¿Borrar «${Locales.biblioteca.lista(id)?.nombre ?: "la lista"}»?", if (Locales.actual.con.isEmpty()) "Los videos siguen en YouTube; lo que se borra es la lista." else "Se borra también en los aparatos donde se sincroniza.", "Borrar", { borrar = null }) { borrar = null; Locales.borrarLista(id); onSeFue() } }
}
