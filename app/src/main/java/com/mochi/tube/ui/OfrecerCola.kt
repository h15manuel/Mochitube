package com.mochi.tube.ui

import androidx.compose.runtime.Composable
import com.mochi.diseno.Accion
import com.mochi.diseno.AppIcons as Iconos
import com.mochi.diseno.HojaMenu
import com.mochi.tube.data.Candado
import com.mochi.tube.data.Cola
import com.mochi.tube.data.Video
import com.mochi.tube.data.Yt
import com.mochi.tube.enlace.Remoto
import com.mochi.tube.player.Reproductor

/** La app se cerró con videos en la cola: al volver se ofrece seguir, sin que nada parta solo. Con algo sonando, espera. */
@Composable
fun OfrecerCola(onAbrir: (Video) -> Unit) {
    val n = Cola.pendientes.size
    // «Después» es un rato, no para siempre: la cola vence en una semana.
    androidx.compose.runtime.LaunchedEffect(Cola.despues) { if (Cola.despues) { kotlinx.coroutines.delay(30 * 60_000L); Cola.despues = false } }
    if (n == 0 || Cola.despues || !Yt.seSabe || Candado.cerrado || Cuentas.abierta || Reproductor.actual != null || Remoto.fase != Remoto.Fase.LOCAL) return
    HojaMenu(if (n == 1) "Tenías un video en la cola" else "Tenías $n videos en la cola", listOf(
        Accion("Seguir", Iconos.Play, detalle = Cola.pendientes.first().title.take(40)) { Cola.seguir()?.let(onAbrir) },
        Accion("Vaciar la cola", Iconos.Borrar) { Cola.vaciarPendientes() },
        Accion("Después", Iconos.Reloj) { Cola.despues = true },
    )) { Cola.despues = true }
}
