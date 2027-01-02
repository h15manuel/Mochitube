package com.mochi.tube.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mochi.diseno.BotonTexto
import com.mochi.diseno.FocoSurface
import com.mochi.diseno.Forma
import com.mochi.diseno.Hoja
import com.mochi.diseno.HojaConfirmar
import com.mochi.diseno.Letra
import com.mochi.diseno.Pal as Colores
import com.mochi.diseno.coloresCampo
import com.mochi.diseno.tecladoConOk
import com.mochi.diseno.tecladoOpciones
import com.mochi.tube.data.CanalDeGrupo
import com.mochi.tube.data.GrupoCanales
import com.mochi.tube.data.MisGustos

/** Suscripciones: «Todos», tus grupos y el botón para hacer uno. Aquí se arman; en la tele se usan. */
@Composable
fun GruposChips(modifier: Modifier = Modifier) {
    val grupos = MisGustos.actuales.grupos
    val g = EstadoSubs.grupo
    var nuevo by remember { mutableStateOf(false) }
    var editar by remember { mutableStateOf<GrupoCanales?>(null) }
    LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)) {
        if (grupos.isNotEmpty()) item(key = "todos") { com.mochi.diseno.Pill("Todos", g == null, { EstadoSubs.verGrupo(null) }) }
        items(grupos, key = { it.id }) { x -> com.mochi.diseno.Pill(x.nombre, g?.id == x.id, { EstadoSubs.verGrupo(x.id) }) }
        if (g != null) item(key = "editar") { com.mochi.diseno.Pill("Cambiar", false, { editar = g }) }
        item(key = "nuevo") { com.mochi.diseno.Pill(if (grupos.isEmpty()) "Agrupar canales" else "Nuevo grupo", false, { nuevo = true }) }
    }
    if (nuevo) HojaGrupo(null) { nuevo = false }
    editar?.let { e -> HojaGrupo(e) { editar = null } }
}

@Composable
private fun HojaGrupo(g: GrupoCanales?, onCerrar: () -> Unit) {
    var nombre by remember { mutableStateOf(g?.nombre.orEmpty()) }
    var elegidos by remember { mutableStateOf(g?.canales.orEmpty()) }
    var borrar by remember { mutableStateOf(false) }
    var buscar by remember { mutableStateOf("") }
    // Los que ya estaban van aunque hoy no aparezcan entre tus suscripciones.
    val canales = remember { (EstadoSubs.canales.filter { it.title.isNotBlank() }.map { CanalDeGrupo(it.channelId.orEmpty(), com.mochi.tube.data.Gustos.limpio(it.title, 80)) }.filter { it.nombre.isNotEmpty() } + g?.canales.orEmpty()).distinctBy { it.clave }.sortedBy { it.nombre.lowercase() } }
    if (borrar && g != null) return HojaConfirmar("¿Borrar el grupo «${g.nombre}»?", "Sigues suscrito a todos sus canales.", "Borrar", { borrar = false }) { MisGustos.borrarGrupo(g.id); onCerrar() }
    Hoja(onDismissRequest = onCerrar, compacta = false, title = { Text(if (g == null) "Nuevo grupo" else "Cambiar grupo") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TextField(nombre, { nombre = it.replace('\n', ' ').take(30) }, singleLine = true, placeholder = { Text("Nombre, como «Noticias»") }, keyboardOptions = tecladoOpciones(ImeAction.Done),
                modifier = Modifier.fillMaxWidth().tecladoConOk(), colors = coloresCampo(), shape = Forma.Portada)
            // Con muchos canales, encontrarlos bajando es eterno. Los elegidos van primero.
            if (canales.size > 12) TextField(buscar, { buscar = it.replace('\n', ' ').take(40) }, singleLine = true, placeholder = { Text("Buscar entre ${canales.size} canales") }, leadingIcon = { Icon(com.mochi.diseno.AppIcons.Search, null, Modifier.size(18.dp)) },
                keyboardOptions = tecladoOpciones(ImeAction.Done), modifier = Modifier.fillMaxWidth().tecladoConOk(), colors = coloresCampo(), shape = Forma.Portada)
            val inicial = remember { g?.canales.orEmpty().mapTo(hashSetOf()) { it.clave } }
            val lista = canales.filter { buscar.isBlank() || it.nombre.contains(buscar.trim(), true) }.sortedByDescending { it.clave in inicial }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = if (canales.size > 12) 280.dp else 340.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(lista, key = { it.clave }) { c ->
                    val si = elegidos.any { it.clave == c.clave }
                    FocoSurface({ elegidos = if (si) elegidos.filter { it.clave != c.clave } else elegidos + c }, Modifier.fillMaxWidth().semantics { contentDescription = c.nombre + if (si) ", elegido" else "" }, shape = Forma.Portada, color = if (si) Colores.Alta else Colores.CardStrong) {
                        Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(c.nombre, Modifier.weight(1f), fontSize = Letra.Texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (si) Icon(com.mochi.diseno.AppIcons.Check, null, Modifier.size(18.dp), tint = Colores.Sakura)
                        }
                    }
                }
            }
            if (g != null) BotonTexto(onClick = { borrar = true }, peligro = true) { Text("Borrar este grupo") }
        }
    }, confirmButton = {
        BotonTexto(onClick = {
            val id = g?.id ?: MisGustos.crearGrupo(nombre)
            if (id != null) { MisGustos.ponerGrupo(GrupoCanales(id, nombre, elegidos)); EstadoSubs.verGrupo(id) }
            onCerrar()
        }, enabled = nombre.isNotBlank() && elegidos.isNotEmpty() && (g != null || MisGustos.actuales.grupos.size < com.mochi.tube.data.Gustos.TOPE_GRUPOS)) { Text("Guardar") }
    }, dismissButton = { BotonTexto(onClick = onCerrar) { Text("Cancelar") } })
}
