package com.mochi.tube.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.mochi.diseno.Accion
import com.mochi.diseno.BotonTexto
import com.mochi.diseno.Forma
import com.mochi.diseno.Hoja
import com.mochi.diseno.HojaConfirmar
import com.mochi.diseno.HojaMenu
import com.mochi.diseno.Letra
import com.mochi.diseno.coloresCampo
import com.mochi.diseno.tecladoConOk
import com.mochi.diseno.tecladoOpciones
import com.mochi.diseno.toast
import com.mochi.tube.data.Aparato
import com.mochi.tube.data.Locales
import com.mochi.tube.data.Perfil
import com.mochi.tube.data.Yt
import com.mochi.tube.data.intentar
import com.mochi.tube.ui.tele.EstadoTele
import kotlinx.coroutines.launch

/** Cambiar de cuenta: las de YouTube y las de este aparato, que no tienen usuario. La misma hoja en el celular y en la tele. */
object Cuentas {
    var abierta by mutableStateOf(false)
    val aqui get() = if (Aparato.esTele) "En esta tele" else "En este celular"
    const val SIN_USUARIO = "Para dar me gusta, entra con tu cuenta de YouTube"

    /** Antes de cambiar de cuenta, de salir o de entrar: lo que se está viendo se cierra y se anota en la cuenta que lo estaba viendo. */
    suspend fun soltarVideo() {
        if (Aparato.esTele) EstadoTele.cerrarVideo() else com.mochi.tube.player.Reproductor.cerrar()
        com.mochi.tube.player.Reproductor.esperarGuardado()
    }

    /** Nada de la cuenta anterior queda a la vista: todo se pide de nuevo. */
    suspend fun recargar() {
        EstadoTele.olvidar("historial"); EstadoTele.olvidar("listas"); EstadoTele.olvidar("lista:" + Locales.LUEGO)
        EstadoSubs.limpiar(); EstadoShorts.vaciar(); EstadoBiblio.vaciar(); EstadoInicio.vaciar()
        EstadoBiblio.cargar(true); EstadoInicio.cargar(true)
        com.mochi.tube.player.Sesion.reintentarFicha() // «Me gusta» y «Suscrito» del video abierto
    }
}

@Composable
fun HojaCuentas(onVincular: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var youtube by remember { mutableStateOf<List<Yt.Youtube>>(emptyList()) }
    // null = nada; un perfil sin id = una cuenta nueva.
    var nombrar by remember { mutableStateOf<Perfil?>(null) }
    var borrar by remember { mutableStateOf<Perfil?>(null) }
    LaunchedEffect(Cuentas.abierta) { if (Cuentas.abierta) youtube = intentar { Yt.cuentasDeYoutube() }.getOrDefault(emptyList()) }
    fun usar(nombre: String, cambio: suspend () -> Unit) {
        Cuentas.abierta = false
        scope.launch { if (intentar { Cuentas.soltarVideo(); cambio() }.isSuccess) { toast(ctx, "Ahora estás con $nombre"); Cuentas.recargar() } else toast(ctx, "No pude cambiar de cuenta. Prueba de nuevo") }
    }
    if (Cuentas.abierta) HojaMenu("Cuentas", buildList {
        youtube.forEach { y -> add(Accion(y.nombre, AppIcons.User, elegida = !Yt.local && y.elegida, detalle = "YouTube") { if (Yt.local || !y.elegida) usar(y.nombre) { Yt.elegirCuenta(y) } else Cuentas.abierta = false }) }
        Locales.perfiles.forEach { p -> add(Accion(p.nombre, AppIcons.User, elegida = Yt.local && p.id == Locales.actual.id, detalle = Cuentas.aqui) {
            if (Yt.local && p.id == Locales.actual.id) Cuentas.abierta = false else usar(p.nombre) { Locales.elegir(p); if (!Yt.local) Yt.elegirCuenta(null) }
        }) }
        if (Locales.caben) add(Accion("Crear una cuenta sin usuario", com.mochi.diseno.AppIcons.Plus) { Cuentas.abierta = false; nombrar = Perfil("", "") })
        add(Accion("Entrar con otra cuenta de YouTube".takeIf { youtube.isNotEmpty() } ?: "Entrar con tu cuenta de YouTube", AppIcons.Logo) { Cuentas.abierta = false; onVincular() })
        if (Yt.local) {
            add(Accion("Cambiar el nombre de «${Locales.actual.nombre}»", com.mochi.diseno.AppIcons.Settings) { Cuentas.abierta = false; nombrar = Locales.actual })
            if (Locales.perfiles.size > 1) add(Accion("Borrar «${Locales.actual.nombre}»", com.mochi.diseno.AppIcons.Borrar, peligro = true) { Cuentas.abierta = false; borrar = Locales.actual })
        }
    }) { Cuentas.abierta = false }
    nombrar?.let { p -> HojaNombre(p, { nombrar = null }) { n ->
        nombrar = null
        if (p.id.isNotEmpty()) Locales.renombrar(p, n)
        else usar(n) { checkNotNull(Locales.crear(n)); if (!Yt.local) Yt.elegirCuenta(null) }
    } }
    borrar?.let { p -> HojaConfirmar("¿Borrar «${p.nombre}»?", "Se borra lo que vio, sus canales y lo que guardó. No se puede recuperar.", "Borrar", { borrar = null }) {
        borrar = null; scope.launch { Cuentas.soltarVideo(); Locales.borrar(p); Cuentas.recargar() }
    } }
}

@Composable
private fun HojaNombre(p: Perfil, onCerrar: () -> Unit, onListo: (String) -> Unit) {
    var texto by remember { mutableStateOf(p.nombre) }
    val nueva = p.id.isEmpty()
    Hoja(onDismissRequest = onCerrar, escribe = true, title = { Text(if (nueva) "Una cuenta sin usuario" else "Cambiar el nombre") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (nueva) Text("Guarda aquí lo que ves, tus canales y lo que dejas para después. Puedes leer los comentarios y ver los me gusta. Para opinar hace falta una cuenta de YouTube.", color = com.mochi.diseno.Pal.Muted, fontSize = Letra.Texto)
                TextField(texto, { texto = it.replace('\n', ' ').take(24) }, Modifier.fillMaxWidth().tecladoConOk(), singleLine = true, placeholder = { Text("Nombre") },
                    keyboardOptions = tecladoOpciones(ImeAction.Done), colors = coloresCampo(), shape = Forma.Portada)
            }
        },
        confirmButton = { BotonTexto(onClick = { Locales.limpio(texto).takeIf { it.isNotEmpty() }?.let(onListo) }) { Text(if (nueva) "Crear" else "Guardar") } },
        dismissButton = { BotonTexto(onClick = onCerrar) { Text("Cancelar") } })
}
