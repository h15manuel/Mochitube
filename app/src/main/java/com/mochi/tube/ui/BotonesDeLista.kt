package com.mochi.tube.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.mochi.tube.data.Aparato
import com.mochi.tube.data.Candado
import com.mochi.tube.data.Cola
import com.mochi.tube.data.Locales
import com.mochi.tube.data.Partir
import com.mochi.tube.data.Video
import com.mochi.tube.data.Yt
import kotlinx.coroutines.launch

/** El mismo botón con las piezas de cada aparato: en la tele, las de Mochi Diseño, que muestran el foco. */
@Composable
fun BotonAparato(texto: String, icono: ImageVector?, principal: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, elegido: Boolean = false) = when {
    Aparato.esTele && principal -> com.mochi.diseno.PrimaryButton(texto, icono, modifier = modifier, onClick = onClick)
    Aparato.esTele -> com.mochi.diseno.GhostButton(texto, icono, modifier = modifier, onClick = onClick)
    principal -> PrimaryButton(texto, icono, onClick, modifier)
    else -> GhostButton(texto, icono, onClick, modifier, selected = elegido)
}

/** «Seguir» y «Mezclar» de una lista, iguales en el celular y en la tele. [primero]: lo que lleva el botón principal (el foco, en la tele). */
@Composable
fun BotonesDeLista(titulo: String, p: Pagina, abrir: (Video) -> Unit, primero: Modifier = Modifier) {
    val scope = rememberCoroutineScope(); val ctx = LocalContext.current
    fun vistosYa() = if (Yt.local) Locales.biblioteca.vistos else Partir.vistosDe(Candado.llaveActiva)
    fun lista() = Partir.conAvance(p.items.filter(Partir::sirve), vistosYa())
    val vistos = vistosYa()
    val l = remember(p.items.toList(), vistos) { lista() }
    var ocupado by remember(p) { mutableStateOf(false) }
    // Puede que ibas más allá de la primera página: se mira hasta el tope antes de decir «desde el principio».
    LaunchedEffect(p, p.listo) { if (p.listo && Partir.desde(lista()) == null) p.completar(Partir.TOPE) }
    if (l.isEmpty()) return
    val i = Partir.desde(l)
    BotonAparato(if (i == null) "Desde el principio" else "Seguir", AppIcons.Play, true, {
        if (!ocupado) scope.launch {
            ocupado = true
            try {
                // Lo que falte por mirar se mira ahora: si ibas más allá de lo cargado, no parte del primero.
                val mas = Partir.desde(lista()) == null && p.completar(Partir.TOPE)
                val x = lista(); val d = Partir.desde(x)
                if (d == null && mas) toast(ctx, "Solo miré los primeros ${Partir.TOPE} videos")
                if (x.isNotEmpty()) { Cola.poner(titulo, x); abrir(x[d ?: 0]) }
            } finally { ocupado = false }
        }
    }, primero)
    if (l.size > 1) BotonAparato("Mezclar", AppIcons.Mezclar, false, {
        if (!ocupado) scope.launch {
            ocupado = true
            try {
                val mas = p.completar(Partir.TOPE); val m = Partir.mezclar(lista())
                if (p.errorMas) toast(ctx, "Se cortó la conexión: mezclando los ${m.size} que alcancé a cargar") else if (mas) toast(ctx, "Mezclando los primeros ${Partir.TOPE}")
                m.firstOrNull()?.let { Cola.poner(titulo, m); abrir(it) }
            } finally { ocupado = false }
        }
    })
}
