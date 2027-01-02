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
    val vistos = if (Yt.local) Locales.biblioteca.vistos else emptyList()
    fun lista() = Partir.conAvance(p.items.filter(Partir::sirve), vistos)
    val l = remember(p.items.toList(), vistos) { lista() }
    var cortada by remember(p) { mutableStateOf(false) }; var ocupado by remember(p) { mutableStateOf(false) }
    // Puede que ibas más allá de la primera página: se mira hasta el tope antes de decir «desde el principio».
    LaunchedEffect(p, p.listo) { if (p.listo && Partir.desde(lista()) == null) cortada = p.completar(Partir.TOPE) }
    if (l.isEmpty()) return
    val i = Partir.desde(l)
    BotonAparato(if (i == null) "Ver desde el principio" else "Seguir", AppIcons.Play, true, {
        if (i == null && cortada) toast(ctx, "Solo miré los primeros ${Partir.TOPE} videos")
        Cola.poner(titulo, l); abrir(l[i ?: 0])
    }, primero)
    if (l.size > 1) BotonAparato("Mezclar", AppIcons.Mezclar, false, {
        if (!ocupado) scope.launch {
            ocupado = true
            try {
                val mas = p.completar(Partir.TOPE); val m = Partir.mezclar(lista())
                if (mas) toast(ctx, "Mezclando los primeros ${Partir.TOPE}")
                m.firstOrNull()?.let { Cola.poner(titulo, m); abrir(it) }
            } finally { ocupado = false }
        }
    })
}
