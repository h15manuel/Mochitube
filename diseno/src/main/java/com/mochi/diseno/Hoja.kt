package com.mochi.diseno

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.launch

/** Dentro de una hoja, el botón que confirma es el blanco (uno por hoja). */
internal val LocalPrincipal = compositionLocalOf { false }

/**
 * Lo único que se abre encima de una pantalla: menús, preguntas y formularios. En el teléfono sube desde abajo y se cierra
 * arrastrándola, tocando afuera o con Atrás; en la tele (y con el teléfono acostado) aparece centrada. Es una ventana
 * propia: el foco del control no se escapa y al cerrar vuelve a donde estaba.
 */
@Composable
fun Hoja(
    onDismissRequest: () -> Unit,
    /** Hay algo que escribir: ni tocar afuera ni arrastrar la cierran (se perdería). Se sale con Cancelar o con Atrás. */
    escribe: Boolean = false,
    /** Un menú: más angosta, con menos aire y sin botones abajo. */
    compacta: Boolean = false,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit = {},
    dismissButton: (@Composable () -> Unit)? = null,
) {
    val tele = anchoTele()
    val conf = LocalConfiguration.current
    val centrada = tele || conf.screenWidthDp > conf.screenHeightDp
    val quieta = LocalMotion.current.reduce
    val cerrar by rememberUpdatedState(onDismissRequest)
    Dialog(onDismissRequest = { cerrar() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val ventana = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            ventana?.setDimAmount(0.62f)
            ventana?.setWindowAnimations(if (quieta) R.style.HojaQuieta else if (centrada) android.R.style.Animation_Dialog else R.style.Hoja)
        }
        if (!centrada && !compacta) AchicarFondo()
        val foco = remember { FocusRequester() }
        // Tele: si la hoja se abrió con OK todavía apretado, ese OK no elige nada: hay que soltarlo y volver a apretar.
        var okLimpio by remember { androidx.compose.runtime.mutableStateOf(false) }
        // Tele: el foco parte en la primera opción (en una pregunta, la que no cambia nada).
        LaunchedEffect(Unit) { if (tele) { kotlinx.coroutines.delay(120); runCatching { foco.requestFocus() } } }
        var bajada by remember { mutableFloatStateOf(0f) }
        var alto by remember { mutableFloatStateOf(1f) }
        val vuelve = androidx.compose.runtime.rememberCoroutineScope()
        val vuelta = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
        // Hacia arriba no hay más hoja: cede un poquito, como un elástico.
        val arrastre = rememberDraggableState { d -> vuelta[0]?.cancel(); bajada = (bajada + if (bajada < 0f || bajada + d < 0f) d * 0.18f else d).coerceAtLeast(-60f) }
        Box(
            Modifier.fillMaxSize()
                // Tocar afuera cierra. No es una parada del control ni del lector de pantalla: para eso está Atrás.
                .then(if (escribe) Modifier else Modifier.pointerInput(Unit) { detectTapGestures { cerrar() } })
                .statusBarsPadding().imePadding(),
            contentAlignment = if (centrada) Alignment.Center else Alignment.BottomCenter,
        ) {
            // Un aviso con la hoja abierta tiene que verse por encima de ella.
            AvisoVisible(Modifier.align(Alignment.TopCenter).zIndex(1f))
            val forma = if (centrada) Forma.Tarjeta else RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            Column(
                Modifier
                    .then(if (!tele) Modifier else Modifier.onPreviewKeyEvent { e ->
                        if (e.key != Key.DirectionCenter && e.key != Key.Enter && e.key != Key.NumPadEnter) false
                        else { if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) okLimpio = true; !okLimpio }
                    })
                    .padding(top = 24.dp, bottom = if (centrada) 24.dp else 0.dp)
                    .widthIn(max = if (compacta && centrada) 400.dp else if (tele) 520.dp else 560.dp).fillMaxWidth()
                    .onSizeChanged { alto = it.height.toFloat().coerceAtLeast(1f) }
                    .graphicsLayer {
                        // Al rebotar no se despega de abajo: se estira un poquito.
                        if (bajada >= 0f) translationY = bajada
                        else { transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f); scaleY = 1f - bajada / alto }
                    }
                    .clip(forma).background(Pal.HojaFondo).then(if (tele) Modifier.border(1.dp, Pal.Linea, forma) else Modifier)
                    // Lo de adentro no cierra la hoja al tocarlo.
                    .pointerInput(Unit) { detectTapGestures { } }
                    .then(
                        if (centrada) Modifier else Modifier.draggable(
                            arrastre, Orientation.Vertical, enabled = !escribe,
                            onDragStopped = { v ->
                                if (v > 1200f || bajada > alto * 0.3f) cerrar() else if (quieta) bajada = 0f
                                else vuelta[0] = vuelve.launch { androidx.compose.animation.core.animate(bajada, 0f, v, androidx.compose.animation.core.spring(0.7f, 380f)) { x, _ -> bajada = x } }
                            },
                        ).navigationBarsPadding(),
                    )
                    .focusRequester(foco).focusGroup()
                    .then(if (compacta) Modifier.padding(start = 14.dp, end = 14.dp, top = if (centrada) 16.dp else 10.dp, bottom = 14.dp) else Modifier.padding(start = 20.dp, end = 20.dp, top = if (centrada) 24.dp else 10.dp, bottom = 20.dp)),
            ) {
                if (!centrada && !escribe) androidx.compose.foundation.Canvas(Modifier.align(Alignment.CenterHorizontally).padding(bottom = if (compacta) 10.dp else 16.dp).size(width = 36.dp, height = 4.dp).clearAndSetSemantics {}) {
                    // Al bajarla con el dedo, la rayita se dobla en flecha: «suelta y se cierra».
                    val dobla = (bajada / (alto * 0.3f)).coerceIn(0f, 1f) * 7.dp.toPx(); val g = 4.dp.toPx(); val m = size.height / 2
                    val medio = androidx.compose.ui.geometry.Offset(size.width / 2, m + dobla)
                    for (x in listOf(g / 2, size.width - g / 2)) drawLine(Pal.Alta, androidx.compose.ui.geometry.Offset(x, m), medio, g, androidx.compose.ui.graphics.StrokeCap.Round)
                }
                CompositionLocalProvider(LocalContentColor provides Pal.Text, LocalTextStyle provides if (compacta) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge, content = title)
                CompositionLocalProvider(LocalContentColor provides Pal.Text) {
                    Box(Modifier.weight(1f, fill = false).padding(top = if (compacta) 10.dp else 14.dp)) { text() }
                }
                if (!compacta) Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                    dismissButton?.invoke()
                    CompositionLocalProvider(LocalPrincipal provides (dismissButton != null), content = confirmButton)
                }
            }
        }
    }
}

/** Una opción de un menú. [peligro]: borra algo (va al final, en rojo suave, y siempre pregunta). */
class Accion(val texto: String, val icono: ImageVector? = null, val elegida: Boolean = false, val peligro: Boolean = false, val detalle: String? = null, val hacer: () -> Unit)

/** El menú de ⋮ y de mantener apretado: el mismo en toda la app. Se cierra con Atrás, tocando afuera o arrastrándolo. */
@Composable
fun HojaMenu(titulo: String, acciones: List<Accion>, onCerrar: () -> Unit) = Hoja(
    onDismissRequest = onCerrar, compacta = true,
    title = { Text(titulo, maxLines = if (LocalEsTele.current) 1 else 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 6.dp)) },
    text = {
        LazyColumn(Modifier.heightIn(max = 520.dp), contentPadding = PaddingValues(vertical = if (LocalEsTele.current) 10.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { items(acciones) { a -> FilaAccion(a) } }
    },
)

@Composable
private fun FilaAccion(a: Accion) {
    // Con el dedo, 48 es lo mínimo cómodo; con el control basta con que se lea.
    val alto = if (LocalEsTele.current) 44.dp else 48.dp
    FocoSurface(
        onClick = a.hacer, shape = Forma.Chica, modifier = Modifier.fillMaxWidth().semantics { selected = a.elegida },
        color = if (a.peligro) Pal.PeligroFondo else if (a.elegida) Pal.Elegido else Pal.CardStrong, contentColor = if (a.peligro) Pal.Peligro else Pal.Text,
    ) {
        Row(Modifier.heightIn(min = alto).padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (a.icono != null) Icon(a.icono, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(a.texto, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (a.detalle != null) Text(a.detalle, color = Pal.Muted, fontSize = Letra.Detalle, maxLines = 1)
            if (a.elegida) Icon(AppIcons.Check, contentDescription = null, modifier = Modifier.size(16.dp))
        }
    }
}

/** La pregunta antes de borrar. El foco parte en «No». */
@Composable
fun HojaConfirmar(titulo: String, texto: String, boton: String, onCerrar: () -> Unit, onSi: () -> Unit) = Hoja(
    onDismissRequest = onCerrar,
    title = { Text(titulo) },
    text = { Text(texto, color = Pal.Muted) },
    confirmButton = { BotonTexto(onClick = onSi, peligro = true) { Text(boton) } },
    dismissButton = { BotonTexto(onClick = onCerrar) { Text("No, dejarlo") } },
)
