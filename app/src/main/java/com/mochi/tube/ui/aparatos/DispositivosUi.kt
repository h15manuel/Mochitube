package com.mochi.tube.ui.aparatos

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mochi.diseno.Accion
import com.mochi.diseno.AppIcons
import com.mochi.diseno.BotonTexto
import com.mochi.diseno.FocoSurface
import com.mochi.diseno.Forma
import com.mochi.diseno.GhostButton
import com.mochi.diseno.Hoja
import com.mochi.diseno.HojaConfirmar
import com.mochi.diseno.HojaMenu
import com.mochi.diseno.Letra
import com.mochi.diseno.Pal
import com.mochi.diseno.PrimaryButton
import com.mochi.diseno.ProgressLine
import com.mochi.diseno.RoundIconButton
import com.mochi.diseno.coloresCampo
import com.mochi.diseno.tecladoConOk
import com.mochi.diseno.tecladoOpciones
import com.mochi.tube.data.Aparato
import com.mochi.tube.enlace.Dispositivos
import com.mochi.tube.enlace.Remoto
import com.mochi.tube.enlace.Vinculado
import com.mochi.tube.ui.tele.Formas
import com.mochi.tube.ui.tele.Tonos
import com.mochi.tube.ui.tele.tiempo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.mochi.tube.ui.AppIcons as Iconos

/** Tus aparatos conectados y el botón para sumar otro. La misma página en el celular y en la tele. */
@Composable
fun DispositivosPagina() {
    val d = Dispositivos
    val tele = Aparato.esTele
    var tocado by remember { mutableStateOf<Vinculado?>(null) }
    var quitar by remember { mutableStateOf<Vinculado?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.fillMaxWidth().clip(Forma.Tarjeta).background(Pal.Card)) {
            Box(Modifier.align(Alignment.TopEnd).offset(x = 30.dp, y = (-26).dp).size(140.dp).clip(Formas.Galleta).background(Tonos.Celeste))
            Column(Modifier.padding(24.dp).padding(end = 90.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (tele) "Maneja esta tele con tu celular" else "Manda videos a tu tele", style = MaterialTheme.typography.titleLarge)
                Text("Con Mochi Tube en los dos y el mismo Wi-Fi. Se conectan una sola vez y nada sale de tu casa.", color = Pal.Muted, fontSize = Letra.Detalle)
                PrimaryButton(if (tele) "Conectar un celular" else "Conectar mi tele", AppIcons.Plus, onClick = { d.abrirVentana() }, modifier = Modifier.padding(top = 6.dp))
            }
        }
        d.vinculados.forEach { v ->
            FocoSurface({ tocado = v }, Modifier.fillMaxWidth(), shape = Forma.Tarjeta, color = Pal.Card) {
                Row(Modifier.heightIn(min = 68.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Icon(if (v.tele) AppIcons.Tv else Iconos.User, contentDescription = null, modifier = Modifier.size(22.dp))
                    Text(v.nombre, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Conectado", color = Pal.Muted, fontSize = Letra.Detalle)
                }
            }
        }
    }
    if (tele && d.vinculados.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(Forma.Tarjeta).background(Pal.Card).padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        com.mochi.diseno.ToggleRow("Recibir videos con la app cerrada", "Mandas un video y Mochi Tube se pone adelante, aunque estés en otra app", d.cerrada, onChange = d::cambiarCerrada)
        if (d.cerrada) PermisoAdelante()
    }
    // Solo para quien tiene el conector de IA en su celular: los demás ni lo ven.
    val ctx = androidx.compose.ui.platform.LocalContext.current
    if (remember { com.mochi.tube.data.ProveedorIA.hayPuente(ctx) }) Box(Modifier.fillMaxWidth().padding(top = 12.dp).clip(Forma.Tarjeta).background(Pal.Card).padding(horizontal = 20.dp, vertical = 14.dp)) {
        com.mochi.diseno.ToggleRow("Permitir que la IA controle esta app", "Qué suena, cola, tele, subtítulos, volumen estable, grupos y lo que no te recomiendo. Nunca tu cuenta, tu historial ni tus claves", com.mochi.tube.data.Ajustes.ia, onChange = com.mochi.tube.data.Ajustes::cambiarIa)
    }
    var encender by remember { mutableStateOf<Vinculado?>(null) }
    encender?.let { v -> HojaEncender(v) { encender = null } }
    tocado?.let { v -> HojaMenu(v.nombre, listOfNotNull(
        if (!v.tele) null else if (d.control.permitido(v.id)) Accion("Dejar de encenderla desde aquí", AppIcons.Tv) { tocado = null; d.control.olvidar(v.id) }
        else Accion("Permitir encenderla", AppIcons.Tv, detalle = "Paso 2 de 2") { tocado = null; encender = v },
        Accion("Quitar este aparato", AppIcons.Borrar, peligro = true) { tocado = null; quitar = v })) { tocado = null } }
    quitar?.let { v -> HojaConfirmar("¿Quitar «${v.nombre}»?", "Para volver a usarlo hay que conectarlo de nuevo.", "Quitar", { quitar = null }) { d.desvincular(v.id); quitar = null } }
    if (d.anadiendo) HojaConectar()
}

/** Android solo deja que la pantalla se abra sola con el permiso «Mostrar sobre otras apps». Si ya está, no se ve nada. */
@Composable
internal fun PermisoAdelante() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var puede by remember { mutableStateOf(com.mochi.tube.musica.Musica.puedeAbrirse()) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { puede = com.mochi.tube.musica.Musica.puedeAbrirse(); onPauseOrDispose { } }
    if (!puede) FocoSurface({
        runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${ctx.packageName}"))) }
            .onFailure { com.mochi.diseno.toast(ctx, "Esta tele no deja cambiarlo desde aquí") }
    }, Modifier.fillMaxWidth(), shape = Forma.Portada, color = Pal.CardStrong) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text("Que la pantalla se abra sola", fontWeight = FontWeight.SemiBold, fontSize = Letra.Texto)
            Text("Android pide un permiso: activa «Mostrar sobre otras apps». Sin él, hay que abrir Mochi Tube a mano", color = Pal.Muted, fontSize = Letra.Detalle)
        }
    }
}

/** Encontrar el otro aparato, comparar el número y listo. */
@Composable
private fun HojaConectar() {
    val d = Dispositivos
    val tele = Aparato.esTele
    val v = d.vinculo
    val recien = d.recien
    var porDireccion by remember { mutableStateOf(false) }
    if (porDireccion && v == null && recien == null) { HojaDireccion { porDireccion = false }; return }
    val foco = remember { FocusRequester() }
    LaunchedEffect(v?.numero, v?.yaDijeSi, recien) { if (v != null || recien != null) { delay(150); runCatching { foco.requestFocus() } } }
    var tarda by remember { mutableStateOf(false) }
    LaunchedEffect(d.cercanos.isEmpty()) { tarda = false; if (d.cercanos.isEmpty()) { delay(15_000); tarda = true } }
    Hoja(
        onDismissRequest = { d.cerrarVentana() },
        title = { Text(if (recien != null) "¡Listo!" else if (v != null) "¿Es el mismo número?" else if (tele) "Conectar un celular" else "Conectar mi tele") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    recien != null -> Text(if (tele) "$recien ya puede mandar videos a esta tele." else "Ya puedes mandar videos a $recien: abre uno y toca «Ver en la tele».", color = Pal.Muted, fontSize = Letra.Texto)
                    v != null -> {
                        Text("Mira la pantalla de ${v.nombre}: tiene que mostrar este número. Si no muestra ninguno, di que no.", color = Pal.Muted, fontSize = Letra.Texto)
                        Text(v.numero.chunked(3).joinToString(" "), fontSize = Letra.Pantalla, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).semantics { contentDescription = v.numero.toList().joinToString(" ") })
                        if (v.yaDijeSi) Esperando("Falta que lo confirmes en ${v.nombre}")
                    }
                    tele -> {
                        Text("En tu celular abre Mochi Tube › Configuración › Dispositivos › Conectar mi tele, y elige:", color = Pal.Muted, fontSize = Letra.Texto)
                        Text(d.nombre, style = MaterialTheme.typography.headlineSmall)
                        Esperando("Esperando a tu celular")
                        d.aviso?.let { Text(it, color = Pal.Sakura, fontSize = Letra.Detalle) }
                        com.mochi.tube.enlace.Cercanos.miDireccion()?.let { Text("Si no aparece, escribe esta dirección en el celular: $it", color = Pal.Muted, fontSize = Letra.Detalle) }
                    }
                    else -> {
                        Text("En la tele abre Mochi Tube › Ajustes › Conectar un celular.", color = Pal.Muted, fontSize = Letra.Texto)
                        val lista = d.cercanos.filter { it.nombre != null && it.tele }
                        lista.forEach { c ->
                            FocoSurface({ d.vincular(c) }, Modifier.fillMaxWidth(), shape = Forma.Portada, color = Pal.CardStrong) {
                                Row(Modifier.heightIn(min = 60.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Icon(AppIcons.Tv, contentDescription = null, modifier = Modifier.size(22.dp))
                                    Text(c.nombre!!, fontWeight = FontWeight.SemiBold, fontSize = Letra.Texto, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("Conectar", color = Pal.Sakura, fontSize = Letra.Detalle)
                                }
                            }
                        }
                        if (lista.isEmpty()) {
                            if (!tarda) Esperando("Buscando tu tele…")
                            else {
                                Text("No encontré tu tele. Revisa que las dos estén en el mismo Wi-Fi y que en la tele esté abierta esa pantalla.", fontSize = Letra.Texto)
                                GhostButton("Buscar de nuevo", AppIcons.Refresh, onClick = { tarda = false; d.buscarDeNuevo() })
                            }
                        }
                        d.aviso?.let { Text(it, color = Pal.Sakura, fontSize = Letra.Detalle) }
                        BotonTexto(onClick = { porDireccion = true }, modifier = Modifier.fillMaxWidth()) { Text("Escribir la dirección de la tele") }
                    }
                }
            }
        },
        confirmButton = {
            when {
                recien != null -> BotonTexto(onClick = { d.cerrarVentana() }, modifier = Modifier.focusRequester(foco)) { Text("Listo") }
                v != null -> if (!v.yaDijeSi) BotonTexto(onClick = { d.responder(true) }) { Text("Sí, es el mismo") }
                else -> BotonTexto(onClick = { d.cerrarVentana() }) { Text("Cerrar") }
            }
        },
        // El foco parte en «No»: un OK apurado no conecta a nadie.
        dismissButton = if (v != null && recien == null) ({ BotonTexto(onClick = { d.responder(false) }, modifier = Modifier.focusRequester(foco)) { Text(if (v.yaDijeSi) "Cancelar" else "No") } }) else null,
    )
}

/** Paso 2, opcional: el permiso de Android TV para encenderla. La tele muestra un código y se escribe aquí. */
@Composable
private fun HojaEncender(v: Vinculado, onCerrar: () -> Unit) {
    val c = Dispositivos.control
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var permiso by remember { mutableStateOf<com.mochi.tube.enlace.ControlRemoto.Permiso?>(null) }
    var codigo by remember { mutableStateOf("") }
    var aviso by remember { mutableStateOf("") }
    var ocupado by remember { mutableStateOf(false) }
    var listo by remember { mutableStateOf(false) }
    val cerrada = remember { booleanArrayOf(false) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { cerrada[0] = true; permiso?.close() } }
    fun hacer(que: suspend () -> Unit) { if (ocupado) return; ocupado = true; aviso = ""; scope.launch { com.mochi.tube.data.intentar { que() }.onFailure { permiso?.close(); permiso = null; codigo = ""; aviso = "No pude hablar con la tele. Revisa que esté encendida y en el mismo Wi-Fi" }; ocupado = false } }
    Hoja(escribe = permiso != null && !listo, onDismissRequest = onCerrar, title = { Text(if (listo) "¡Listo!" else "Permitir encenderla · 2 de 2") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    listo -> Text("Desde ahora «Ver en la tele» enciende ${v.nombre} y abre Mochi Tube solo.", color = Pal.Muted, fontSize = Letra.Texto)
                    permiso == null -> {
                        Text("Así puedes mandarle un video aunque esté apagada o en otra app. Con la tele encendida, toca «Pedir el código».", color = Pal.Muted, fontSize = Letra.Texto)
                        Text("Es el permiso de control remoto de Google, que deja manejar toda la tele. Mochi Tube lo usa solo para encenderla y abrir un video.", color = Pal.Muted, fontSize = Letra.Detalle)
                    }
                    else -> {
                        Text("Escribe el código de 6 letras y números que muestra la tele:", color = Pal.Muted, fontSize = Letra.Texto)
                        TextField(codigo, { codigo = it.filter { x -> x.isLetterOrDigit() }.uppercase().take(6); aviso = "" }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("4F2A9C") },
                            keyboardOptions = tecladoOpciones(ImeAction.Done), colors = coloresCampo(), shape = Forma.Portada)
                    }
                }
                if (ocupado) Esperando("Hablando con la tele…")
                if (aviso.isNotEmpty()) Text(aviso, color = Pal.Peligro, fontSize = Letra.Detalle)
            }
        },
        confirmButton = {
            when {
                listo -> BotonTexto(onClick = onCerrar) { Text("Listo") }
                permiso == null -> BotonTexto(onClick = { hacer { val h = Dispositivos.teles.firstOrNull { it.id == v.id }?.host ?: throw java.io.IOException(); val p = kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable + kotlinx.coroutines.Dispatchers.IO) { c.empezar(v.id, h) }; if (cerrada[0]) p.close() else permiso = p } }) { Text("Pedir el código") }
                else -> BotonTexto(enabled = codigo.length == 6, onClick = { hacer {
                    if (kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { permiso!!.terminar(codigo) }) listo = true else aviso = "Ese no es el código de la pantalla. Míralo de nuevo"
                } }) { Text("Comprobar") }
            }
        },
        dismissButton = if (listo) null else ({ BotonTexto(onClick = onCerrar) { Text("Ahora no") } }))
}

@Composable
private fun Esperando(t: String) = Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Pal.Sakura); Text(t, fontSize = Letra.Texto)
}

@Composable
private fun HojaDireccion(onCerrar: () -> Unit) {
    var texto by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    Hoja(escribe = true, onDismissRequest = onCerrar, title = { Text("Dirección de la tele") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Es la que muestra la tele en «Conectar un celular».", color = Pal.Muted, fontSize = Letra.Texto)
                TextField(texto, { texto = it.take(24); error = false }, Modifier.fillMaxWidth().tecladoConOk(), singleLine = true, placeholder = { Text("192.168.1.5") }, isError = error,
                    keyboardOptions = tecladoOpciones(ImeAction.Done), colors = coloresCampo(), shape = Forma.Portada)
                if (error) Text("Esa no es una dirección de tu casa", color = Pal.Peligro, fontSize = Letra.Detalle)
            }
        },
        confirmButton = { BotonTexto(onClick = { if (Dispositivos.vincularPorDireccion(texto)) onCerrar() else error = true }) { Text("Conectar") } },
        dismissButton = { BotonTexto(onClick = onCerrar) { Text("Cancelar") } })
}

// ------------------------------------------------------------ El celular como control

/** «Ver en la tele»: con una sola tele va directo; con varias se elige; sin ninguna, se va a conectar una. */
object VerEnTele {
    var elegir by mutableStateOf(false)
    var conectar by mutableStateOf(false)
    /** Un video que llegó de un aviso (null = lo que suena aquí). */
    private var video: String? = null
    fun mandar(id: String) { video = id; decidir() }
    fun tocar() { video = null; decidir() }
    fun a(t: com.mochi.tube.enlace.Vinculado) { elegir = false; val id = video; video = null; if (id != null) Remoto.enviar(t, id, 0) else Remoto.verEnTele(t) }
    private fun decidir() { when (Dispositivos.teles.size) { 0 -> conectar = true; 1 -> a(Dispositivos.teles.first()); else -> elegir = true } }
}

/** Lo que se escribe (o se dicta) en el celular se busca en la tele. Con varias teles, se elige. */
object BuscarEnTele {
    /** Lo que se va a buscar y todavía no tiene tele. */
    var porElegir by mutableStateOf<String?>(null)
    var escribiendo by mutableStateOf(false)
    fun mandar(texto: String) {
        if (texto.isBlank()) return
        val t = Remoto.tele?.takeIf { Remoto.fase == Remoto.Fase.REMOTO } ?: Dispositivos.teles.singleOrNull()
        if (t != null) Remoto.buscar(t, texto) else if (Dispositivos.teles.isNotEmpty()) porElegir = texto
    }
}

@Composable
private fun HojaBuscarEnTele() {
    BuscarEnTele.porElegir?.let { q -> HojaMenu("¿En qué tele?", Dispositivos.teles.map { t -> Accion(t.nombre, AppIcons.Tv) { BuscarEnTele.porElegir = null; Remoto.buscar(t, q) } }) { BuscarEnTele.porElegir = null } }
    if (!BuscarEnTele.escribiendo) return
    var texto by remember { mutableStateOf("") }
    val cerrar = { BuscarEnTele.escribiendo = false }
    Hoja(escribe = true, onDismissRequest = cerrar, title = { Text("Buscar en la tele") }, text = {
        TextField(texto, { texto = it.replace('\n', ' ').take(100) }, singleLine = true, placeholder = { Text("¿Qué quieres ver?") }, keyboardOptions = tecladoOpciones(ImeAction.Done),
            modifier = Modifier.fillMaxWidth().tecladoConOk(), colors = coloresCampo(), shape = Forma.Portada)
    }, confirmButton = { BotonTexto(onClick = { cerrar(); BuscarEnTele.mandar(texto) }, enabled = texto.isNotBlank()) { Text("Buscar") } },
        dismissButton = { BotonTexto(onClick = cerrar) { Text("Cancelar") } })
}

/** La barrita con lo que está en la tele (donde va el mini) y, al tocarla, el control completo. */
@Composable
fun BarraRemota(modifier: Modifier = Modifier) {
    val r = Remoto
    var abierta by remember { mutableStateOf(false) }
    if (VerEnTele.elegir) HojaMenu("¿En qué tele?", Dispositivos.teles.map { t -> Accion(t.nombre, AppIcons.Tv) { VerEnTele.a(t) } }) { VerEnTele.elegir = false }
    HojaBuscarEnTele()
    if (r.fase == Remoto.Fase.LOCAL) return
    val e = r.estado; val nombre = r.tele?.nombre.orEmpty()
    val texto = when { r.encendiendo -> "Encendiendo $nombre…"; r.fase == Remoto.Fase.ENVIANDO -> "Abriendo en $nombre…"; r.sinConexion -> "Sin conexión con $nombre"; !e.vista -> "$nombre está en otra cosa"; else -> "En $nombre" }
    FocoSurface({ abierta = true }, modifier.fillMaxWidth(), shape = Forma.Portada, color = Pal.CardStrong) {
        Column {
            Row(Modifier.heightIn(min = 64.dp).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(AppIcons.Tv, contentDescription = null, tint = Pal.Sakura, modifier = Modifier.size(22.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.titulo.ifBlank { texto }, fontWeight = FontWeight.SemiBold, fontSize = Letra.Texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (e.titulo.isNotBlank()) Text(texto, color = Pal.Muted, fontSize = Letra.Detalle, maxLines = 1)
                }
                // Mientras se envía, arrepentirse es un toque.
                if (r.fase == Remoto.Fase.ENVIANDO) RoundIconButton(Iconos.Close, "Cancelar el envío", { r.desconectar() }, Pal.Alta)
                if (r.fase == Remoto.Fase.REMOTO && !r.sinConexion) RoundIconButton(if (e.sonando) Iconos.Pause else AppIcons.Play, if (e.sonando) "Pausar en la tele" else "Seguir en la tele", { r.alternar() }, Pal.Alta)
            }
            if (e.dur > 0 && !e.vivo) ProgressLine(e.ms.toFloat() / e.dur, height = 3.dp)
        }
    }
    if (abierta) Hoja(onDismissRequest = { abierta = false }, title = { Text(texto) }, text = { Control { abierta = false; BuscarEnTele.escribiendo = true } },
        confirmButton = { BotonTexto(onClick = { abierta = false; r.traer() }) { Text(if (r.sinConexion) "Seguir aquí" else "Traer al celular") } },
        dismissButton = { BotonTexto(onClick = { abierta = false; r.desconectar() }) { Text("Soltar la tele") } })
}

@Composable
private fun Control(onBuscar: () -> Unit) {
    val r = Remoto; val e = r.estado
    var arrastre by remember { mutableStateOf<Float?>(null) }
    var vol by remember { mutableStateOf<Float?>(null) }
    val colores = SliderDefaults.colors(thumbColor = Pal.Text, activeTrackColor = Pal.Text, inactiveTrackColor = Pal.Alta)
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(e.titulo.ifBlank { "Cargando…" }, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (e.autor.isNotBlank()) Text(e.autor, color = Pal.Muted, fontSize = Letra.Detalle, maxLines = 1)
        if (e.dur > 0 && !e.vivo) Column {
            val f = arrastre ?: (e.ms.toFloat() / e.dur).coerceIn(0f, 1f)
            Slider(f, { arrastre = it }, onValueChangeFinished = { arrastre?.let { r.ir((it * e.dur).toLong()) }; arrastre = null }, colors = colores, modifier = Modifier.semantics { contentDescription = "Minuto del video" })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(tiempo((f * e.dur).toLong()), color = Pal.Muted, fontSize = Letra.Detalle); Text(tiempo(e.dur), color = Pal.Muted, fontSize = Letra.Detalle) }
        } else if (e.vivo) Text("En vivo", color = Pal.Sakura, fontSize = Letra.Detalle)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Iconos.Atras, "Atrasar 10 segundos", { r.saltar(-10) }, Pal.CardStrong)
            RoundIconButton(if (e.sonando) Iconos.Pause else AppIcons.Play, if (e.sonando) "Pausar" else "Seguir", { r.alternar() }, Pal.Elegido)
            RoundIconButton(Iconos.Adelante, "Adelantar 10 segundos", { r.saltar(10) }, Pal.CardStrong)
            RoundIconButton(Iconos.SiguienteLleno, "Siguiente", { r.siguiente() }, Pal.CardStrong)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(AppIcons.Sonido, contentDescription = null, modifier = Modifier.size(20.dp))
            Slider(vol ?: (e.volumen / 100f), { vol = it }, onValueChangeFinished = { vol?.let { r.volumen((it * 100).toInt()) }; vol = null }, colors = colores, modifier = Modifier.weight(1f).semantics { contentDescription = "Volumen de la tele" })
        }
        if (e.sigue.isNotBlank()) Text("Después: ${e.sigue}", color = Pal.Muted, fontSize = Letra.Detalle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (r.fase == Remoto.Fase.REMOTO && !r.sinConexion) GhostButton("Buscar en la tele", AppIcons.Search, onClick = onBuscar)
        Text("Toca cualquier video en el celular y se abre en la tele.", color = Pal.Muted, fontSize = Letra.Detalle)
    }
}
