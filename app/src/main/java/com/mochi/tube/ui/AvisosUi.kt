package com.mochi.tube.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mochi.diseno.Accion
import com.mochi.diseno.HojaMenu
import com.mochi.tube.avisos.Avisos
import com.mochi.tube.avisos.Criterio
import com.mochi.tube.avisos.Modo
import com.mochi.tube.data.Yt

private fun nombre(m: Modo) = when (m) { Modo.AUTOMATICO -> "Automático"; Modo.SIEMPRE -> "Siempre"; Modo.MENOS -> "Menos" }

/** Configuración › Notificaciones (solo en el celular). */
@Composable
internal fun Notificaciones(onVincular: () -> Unit, onAvisos: () -> Unit) {
    val ctx = LocalContext.current
    var permitido by remember { mutableStateOf(Avisos.permitido()) }
    // Al volver de los ajustes de Android se mira de nuevo.
    LifecycleResumeEffect(Unit) { permitido = Avisos.permitido(); onPauseOrDispose { } }
    fun abrirAndroid() = runCatching { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permitido = Avisos.permitido()
        if (permitido) Avisos.encender(true) else { toast(ctx, "Android tiene bloqueados los avisos de Mochi Tube"); abrirAndroid() }
    }
    GrupoAjustes(null) {
        FilaInterruptorMochy(AppIcons.Campana, "Notificaciones inteligentes", "Videos nuevos de tus suscripciones, menos los canales con la campanita apagada", Avisos.activo) { si ->
            when {
                !si -> Avisos.encender(false)
                !Yt.conCuenta() -> { toast(ctx, "Primero vincula tu cuenta"); onVincular() }
                permitido -> Avisos.encender(true)
                Build.VERSION.SDK_INT >= 33 -> pedir.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> abrirAndroid()
            }
        }
        if (Avisos.activo && !permitido) FilaIr(AppIcons.Info, "Android las tiene bloqueadas", sub = "Toca para permitirlas") { abrirAndroid() }
    }
    Nota("Los canales que más ves avisan al tiro, hasta 5 al día. El resto llega junto en un resumen. Si también usas las de la app de YouTube, te llegarán dobles.")
    if (!Avisos.activo) return
    val h = Avisos.horario; val e = Avisos.estado
    GrupoAjustes("Cuándo") {
        Opciones("Resumen del día", "Llega cerca de esa hora, solo si hay algo nuevo") {
            // Ninguna cae dentro de un horario de silencio: ahí esperaría hasta la mañana.
            listOf(9, 13, 18, 20, 21).forEach { r -> Pill("$r:00", h.resumen == r, { Avisos.cambiarHorario(h.copy(resumen = r)) }) }
        }
        Opciones("Horario de silencio", "Nada llega hasta que termine. Tampoco mientras ves algo en Mochi Tube") {
            listOf(0 to 0, 22 to 7, 23 to 8, 0 to 9).forEach { (d, a) ->
                Pill(if (d == a) "Sin silencio" else "$d:00 a $a:00", h.nocheDesde == d && h.nocheHasta == a, { Avisos.cambiarHorario(h.copy(nocheDesde = d, nocheHasta = a)) })
            }
        }
    }
    var elegido by remember { mutableStateOf<String?>(null) }
    var olvidar by remember { mutableStateOf(false) }
    // Los que tú cambiaste y los que han avisado algo: el resto todavía no tiene nada que ajustar.
    val nombres = (e.canales.values.map { it.nombre } + (e.ultimos + e.esperan).map { it.canal }).distinctBy { Criterio.clave(it) }
        .sortedWith(compareBy({ (e.canales[Criterio.clave(it)]?.modo ?: Modo.AUTOMATICO) == Modo.AUTOMATICO }, { -Criterio.puntaje(e, it) })).take(20)
    if (nombres.isNotEmpty()) GrupoAjustes("Tus canales") {
        nombres.forEach { n ->
            val m = e.canales[Criterio.clave(n)]?.modo ?: Modo.AUTOMATICO
            FilaIr(null, n, valor = nombre(m), sub = if (m == Modo.AUTOMATICO) (if (Criterio.importa(e, n, System.currentTimeMillis())) "Te avisa al tiro" else "Va en el resumen") else null) { elegido = n }
        }
    }
    else Nota("Aquí van a aparecer tus canales cuando lleguen los primeros avisos, para que elijas cuáles avisan más o menos.")
    GrupoAjustes("Lo aprendido") {
        FilaIr(AppIcons.Lista, "Tus avisos", sub = "Los últimos videos que te avisé", onClick = onAvisos)
        FilaIr(AppIcons.Refresh, "Olvidar lo aprendido", sub = "Vuelve a empezar, también con los canales que cambiaste") { olvidar = true }
    }
    Nota("Aprendo de tu historial de YouTube y de lo que haces con los avisos. Todo queda en este celular: no se manda a nadie, tampoco a tus IA.")
    com.mochi.diseno.MochiTema {
        Column {
            elegido?.let { n ->
                val actual = e.canales[Criterio.clave(n)]?.modo ?: Modo.AUTOMATICO
                fun op(m: Modo, detalle: String) = Accion(nombre(m), elegida = m == actual, detalle = detalle) { Avisos.ponerModo(n, m); elegido = null }
                HojaMenu(n, listOf(op(Modo.AUTOMATICO, "Según lo que ves"), op(Modo.SIEMPRE, "Avisa al tiro, sin tope"), op(Modo.MENOS, "Solo en el resumen"))) { elegido = null }
            }
            if (olvidar) HojaMenu("¿Olvidar lo aprendido?", listOf(
                Accion("Olvidar", peligro = true) { Avisos.olvidar(); olvidar = false; toast(ctx, "Listo, empiezo de nuevo") },
                Accion("Cancelar") { olvidar = false })) { olvidar = false }
        }
    }
}
