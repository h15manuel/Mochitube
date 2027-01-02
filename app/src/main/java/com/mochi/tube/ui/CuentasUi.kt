package com.mochi.tube.ui

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.DialogWindowProvider
import com.mochi.diseno.Accion
import com.mochi.diseno.BotonTexto
import com.mochi.diseno.FocoSurface
import com.mochi.diseno.Forma
import com.mochi.diseno.Hoja
import com.mochi.diseno.HojaConfirmar
import com.mochi.diseno.HojaMenu
import com.mochi.diseno.Letra
import com.mochi.diseno.LocalMotion
import com.mochi.diseno.Pal
import com.mochi.diseno.ToggleRow
import com.mochi.diseno.coloresCampo
import com.mochi.diseno.tecladoConOk
import com.mochi.diseno.tecladoOpciones
import com.mochi.diseno.toast
import com.mochi.tube.data.Aparato
import com.mochi.tube.data.Candado
import com.mochi.tube.data.Clave
import com.mochi.tube.data.Importar
import com.mochi.tube.data.Locales
import com.mochi.tube.data.Perfil
import com.mochi.tube.data.Yt
import com.mochi.tube.data.intentar
import com.mochi.tube.enlace.Dispositivos
import com.mochi.tube.enlace.Sincro
import com.mochi.tube.ui.tele.EstadoTele
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.mochi.diseno.AppIcons as Iconos

/** Las cuentas de este aparato: las de YouTube y las que no tienen usuario. La misma ventana en el celular y en la tele. */
object Cuentas {
    var abierta by mutableStateOf(false)
    val aqui get() = if (Aparato.esTele) "esta tele" else "este celular"
    const val SIN_USUARIO = "Para dar me gusta, entra con tu cuenta de YouTube"

    /** Una de las cuentas que se pueden elegir. */
    class Una(val nombre: String, val llave: String, val youtube: Yt.Youtube? = null, val local: Perfil? = null) {
        val puesta get() = if (local != null) Yt.local && local.id == Locales.actual.id else !Yt.local && youtube?.elegida == true
    }

    /** El invitado que viene con la app y que nadie ha usado. */
    private fun sinEstrenar(p: Perfil) = p.nombre == Locales.INVITADO && p.imagen.isEmpty() && p.clave.isEmpty() && p.con.isEmpty() && Locales.de(p) == com.mochi.tube.data.Biblioteca()

    suspend fun todas(): List<Una> {
        val l = intentar { Yt.cuentasDeYoutube() }.getOrDefault(emptyList()).map { Una(it.nombre, Candado.llave(it), youtube = it) } + Locales.perfiles.map { Una(it.nombre, Candado.llave(it), local = it) }
        // Habiendo otra, el invitado sin estrenar solo estorba.
        return l.filter { it.local == null || it.puesta || !sinEstrenar(it.local) }.ifEmpty { l }
    }

    /** Siempre queda una: al borrar la última vuelve el invitado, así que borrar ese mismo no haría nada. */
    fun sePuedeBorrar(p: Perfil) = Locales.perfiles.size > 1 || !sinEstrenar(p)

    /** Antes de cambiar de cuenta, de salir o de entrar: lo que se está viendo se cierra y se anota en la cuenta que lo estaba viendo. */
    suspend fun soltarVideo() {
        if (Aparato.esTele) EstadoTele.cerrarVideo() else com.mochi.tube.player.Reproductor.cerrar()
        com.mochi.tube.player.Reproductor.esperarGuardado()
    }

    suspend fun poner(u: Una) {
        soltarVideo()
        if (u.local != null) { Locales.elegir(u.local); if (!Yt.local) Yt.elegirCuenta(null) } else Yt.elegirCuenta(u.youtube)
        Yt.revisarCuenta(); Candado.anotarActiva(u.llave)
    }

    /** Sale de la cuenta de YouTube. Queda puesta una sin usuario: si tiene clave, se pide. */
    suspend fun salir(): Boolean {
        soltarVideo()
        val llave = Candado.llaveActiva
        val bien = intentar { Yt.salir() }.isSuccess
        if (bien) { com.mochi.tube.data.Cola.olvidar(llave); com.mochi.tube.data.Ajustes.olvidarBusquedas(llave); pedirSiHace() }
        recargar(); return bien
    }

    /** La cuenta que quedó puesta sin que nadie la eligiera: con clave, no se abre sola. */
    fun pedirSiHace() { if (Yt.local) Candado.anotarActiva(Candado.llave(Locales.actual)); Candado.abrir(); Candado.cerrar(); if (Candado.cerrado) abierta = true }

    /** Nada de la cuenta anterior queda a la vista: todo se pide de nuevo. */
    suspend fun recargar() {
        EstadoTele.olvidar("historial"); EstadoTele.olvidar("listas"); EstadoTele.olvidarListasLocales()
        EstadoSubs.limpiar(); EstadoShorts.vaciar(); EstadoBiblio.vaciar(); EstadoInicio.vaciar()
        EstadoBiblio.cargar(true); EstadoInicio.cargar(true)
        com.mochi.tube.player.Sesion.reintentarFicha() // «Me gusta» y «Suscrito» del video abierto
    }

    /** Al abrir la app, o al volver después de un buen rato: si la cuenta puesta tiene clave, se pide; si hay varias, se pregunta quién ve. */
    suspend fun alVolver() {
        Candado.cerrar()
        if (Candado.cerrado || !Candado.preguntar) return
        // Al abrir, el motor tarda un poco en decir qué cuentas de YouTube hay.
        repeat(16) { if (!Yt.seSabe) delay(250) }
        // Con una sola cuenta de verdad no hay nada que preguntar.
        val deVerdad = todas()
        if (deVerdad.size > 1) abierta = true
    }
}

private sealed interface Paso {
    data object Elegir : Paso
    /** Escribir la clave de [u] para hacer algo. */
    class Pedir(val u: Cuentas.Una, val al: () -> Unit) : Paso
    class Nueva(val u: Cuentas.Una) : Paso
}

@Composable
fun VentanaCuentas(onVincular: () -> Unit, onSalirDeLaApp: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var editando by remember { mutableStateOf<Cuentas.Una?>(null) }
    var borrar by remember { mutableStateOf<Cuentas.Una?>(null) }
    var olvide by remember { mutableStateOf<Cuentas.Una?>(null) }
    var traer by remember { mutableStateOf<Perfil?>(null) }
    var nueva by remember { mutableStateOf(false) }
    var nombrar by remember { mutableStateOf<Perfil?>(null) }
    var imagen by remember { mutableStateOf<Perfil?>(null) }
    var unir by remember { mutableStateOf<Perfil?>(null) }
    var guardarEn by remember { mutableStateOf<Perfil?>(null) }
    var traerA by remember { mutableStateOf<Perfil?>(null) }
    var leido by remember { mutableStateOf<com.mochi.tube.data.Respaldo.Leido?>(null) }
    val crearRespaldo = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val p = guardarEn; guardarEn = null
        // Se cerró la cuenta (o Android la app) mientras elegías dónde: el archivo quedaría vacío y parecería un respaldo.
        if (uri != null && p == null) { runCatching { android.provider.DocumentsContract.deleteDocument(ctx.contentResolver, uri) }; toast(ctx, "No se guardó el respaldo. Prueba de nuevo") }
        if (uri != null && p != null) scope.launch {
            val x = com.mochi.tube.data.Respaldo.escribir(p, Locales.de(p))
            val bien = intentar { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(x) } } }.isSuccess
            toast(ctx, if (bien) "Respaldo de ${p.nombre} guardado" else "No pude guardarlo ahí. Prueba en otra carpeta")
        }
    }
    val abrirRespaldo = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) traerA = null
        else scope.launch {
            leido = intentar { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                // Un archivo enorme no es un respaldo: se deja de leer al pasar el tope.
                ctx.contentResolver.openInputStream(uri)!!.use { e -> val s = java.io.ByteArrayOutputStream(); val b = ByteArray(65_536); while (s.size() <= com.mochi.tube.data.Respaldo.TOPE) { val n = e.read(b); if (n < 0) break; s.write(b, 0, n) }; com.mochi.tube.data.Respaldo.leer(s.toByteArray()) }
            } }.getOrNull()
            if (leido == null) { traerA = null; toast(ctx, "Ese archivo no es un respaldo de Mochi Tube") }
        }
    }
    // Un video que mandó el celular se ve igual: al cerrarlo, la ventana está ahí.
    if ((Cuentas.abierta || Candado.cerrado) && !(Aparato.esTele && EstadoTele.encima)) {
        var todas by remember { mutableStateOf<List<Cuentas.Una>>(emptyList()) }
        var paso by remember { mutableStateOf<Paso>(Paso.Elegir) }
        var administrar by remember { mutableStateOf(false) }
        // Al cerrarse con clave, lo que había quedado abierto de una cuenta ya no vale.
        LaunchedEffect(Candado.cerrado) { if (Candado.cerrado) { editando = null; borrar = null; olvide = null; nombrar = null; imagen = null; traer = null; unir = null; guardarEn = null; traerA = null; leido = null; nueva = false; paso = Paso.Elegir; administrar = false } }
        LaunchedEffect(Locales.perfiles, Yt.conCuenta(), Yt.local) { todas = Cuentas.todas() }
        fun entrar(u: Cuentas.Una) {
            fun listo() { Candado.abrir(); Cuentas.abierta = false }
            // La de YouTube tarda unos segundos en leerse al abrir: su llave ya se sabe.
            if (u.puesta) return listo()
            scope.launch {
                if (intentar { Cuentas.poner(u) }.isSuccess) { listo(); toast(ctx, "Ahora estás con ${u.nombre}"); Cuentas.recargar() } else toast(ctx, "No pude cambiar de cuenta. Prueba de nuevo")
            }
        }
        /** Con clave, primero se escribe. La que ya está abierta no la vuelve a pedir, salvo para cambiarla o borrarla. */
        fun conClave(u: Cuentas.Una, que: () -> Unit) { if (Candado.tiene(u.llave) && (Candado.cerrado || administrar || !u.puesta)) paso = Paso.Pedir(u) { paso = Paso.Elegir; que() } else que() }
        fun atras() {
            when {
                paso != Paso.Elegir -> paso = Paso.Elegir
                administrar -> administrar = false
                Candado.cerrado -> onSalirDeLaApp()
                else -> Cuentas.abierta = false
            }
        }
        Flotante(::atras, Candado.cerrado) {
            when (val p = paso) {
                is Paso.Pedir -> key(p) {
                    PedirClave(p.u, { p.al() }, { paso = Paso.Elegir }) { if (p.u.local == null || Candado.faltaBorrar(p.u.llave) == 0L) borrar = p.u else olvide = p.u }
                }
                is Paso.Nueva -> NuevaClave(p.u.nombre, { paso = Paso.Elegir }) { n -> scope.launch { Candado.poner(p.u.llave, n); paso = Paso.Elegir; toast(ctx, "Listo: ${p.u.nombre} ahora pide su clave") } }
                Paso.Elegir -> Elegir(todas, administrar,
                    onCuenta = { u -> if (Importar.marcha?.lista == false && !(administrar && u.local != null && u.puesta)) toast(ctx, "Espera a que termine de traer tus cosas de YouTube") else conClave(u) { if (administrar) editando = u else entrar(u) } },
                    onNueva = { nueva = true }, onAdministrar = { administrar = !administrar },
                    onYoutube = { if (Candado.cerrado) toast(ctx, "Primero entra a una cuenta") else { Cuentas.abierta = false; onVincular() } }, onCerrar = ::atras)
            }
        }
        editando?.let { u ->
            val l = u.local
            val conClave = Candado.tiene(u.llave)
            HojaMenu(u.nombre, buildList {
                if (l != null) {
                    add(Accion("Cambiar la imagen", AppIcons.Paleta) { editando = null; imagen = l })
                    add(Accion("Cambiar el nombre", Iconos.Settings) { editando = null; nombrar = l })
                }
                add(Accion(if (conClave) "Cambiar la clave" else "Poner una clave de 4 números", AppIcons.Candado) { editando = null; paso = Paso.Nueva(u) })
                if (conClave) add(Accion("Quitar la clave", AppIcons.Candado) { editando = null; scope.launch { Candado.poner(u.llave, null); toast(ctx, "${u.nombre} ya no pide clave") } })
                if (l != null) {
                    add(Accion("Traer cosas de YouTube", AppIcons.Logo, detalle = "Una copia") { editando = null; traer = l })
                    // En la tele no hay dónde elegir un archivo: se hace en el celular y llega al sincronizar.
                    if (!Aparato.esTele) {
                        add(Accion("Guardar un respaldo", AppIcons.Guardar, detalle = "En un archivo") { editando = null; guardarEn = l })
                        add(Accion("Traer un respaldo", AppIcons.Disco, detalle = "De un archivo") { editando = null; traerA = l; abrirRespaldo.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) })
                    }
                    if (!Aparato.esTele && Dispositivos.teles.isNotEmpty()) add(Accion("Sincronizar con la tele", Iconos.Tv) { editando = null; unir = l })
                    if (l.con.isNotEmpty()) add(Accion("Dejar de sincronizar", Iconos.Tv, detalle = l.con.mapNotNull { id -> Dispositivos.vinculados.firstOrNull { it.id == id }?.nombre }.joinToString(", ").ifEmpty { null }) { editando = null; Sincro.dejar(l); toast(ctx, "Cada aparato se queda con su copia") })
                    if (Cuentas.sePuedeBorrar(l)) add(Accion("Borrar esta cuenta", Iconos.Borrar, peligro = true) { editando = null; borrar = u })
                } else add(Accion("Salir de esta cuenta", Iconos.Borrar, peligro = true) { editando = null; borrar = u })
            }) { editando = null }
        }
        // Sin la clave, borrar una cuenta toma un día: así nadie la borra de pasada, y quien la usa alcanza a escribir su clave y cancelarlo.
        olvide?.let { u ->
            val falta = Candado.faltaBorrar(u.llave)
            if (falta == null) HojaConfirmar("¿Olvidaste la clave?", "La clave no se puede recuperar. Puedes pedir que la cuenta se borre, y mañana a esta hora vuelves aquí a confirmarlo. Si antes alguien entra con la clave, el pedido se cancela.", "Pedir borrarla", { olvide = null }) { Candado.pedirBorrar(u.llave); olvide = null; toast(ctx, "Listo: mañana a esta hora podrás borrarla") }
            else Hoja(onDismissRequest = { olvide = null }, title = { Text("Todavía no se puede borrar") }, text = { Text("Falta${cuantoFalta(falta)}. Si alguien entra con la clave, el pedido se cancela.", color = Pal.Muted) }, confirmButton = { BotonTexto(onClick = { olvide = null }) { Text("Entendido") } })
        }
        borrar?.let { u ->
            fun hecho() { borrar = null; paso = Paso.Elegir }
            if (u.local != null) HojaConfirmar("¿Borrar «${u.nombre}»?", if (u.local.con.isEmpty()) "Se borra lo que vio, sus canales y sus listas. No se puede recuperar." else "Se borra de ${Cuentas.aqui}. En los otros aparatos donde la sincronizaste, sigue.", "Borrar", { borrar = null }) {
                hecho(); scope.launch {
                    val era = u.puesta
                    if (era) Cuentas.soltarVideo()
                    if (Locales.perfiles.size < 2) Locales.crear(Locales.INVITADO)
                    Locales.borrar(u.local); com.mochi.tube.data.Ajustes.olvidarVisto(u.local.id); com.mochi.tube.data.Cola.olvidar(u.llave); com.mochi.tube.data.Ajustes.olvidarBusquedas(u.llave); Yt.revisarCuenta()
                    if (era) { Cuentas.pedirSiHace(); Cuentas.recargar(); Cuentas.abierta = true }
                }
            } else HojaConfirmar("¿Salir de «${u.nombre}»?", "Tus listas e historial siguen en YouTube. Para volver hay que entrar de nuevo con el código.", "Salir", { borrar = null }) {
                hecho(); scope.launch {
                    val era = u.puesta
                    if (era) Cuentas.soltarVideo()
                    intentar { Yt.sacar(u.youtube!!); Candado.poner(u.llave, null); com.mochi.tube.data.Cola.olvidar(u.llave); com.mochi.tube.data.Ajustes.olvidarBusquedas(u.llave) }.onFailure { toast(ctx, "No pude salir. Prueba de nuevo") }
                    todas = Cuentas.todas()
                    if (era) { Cuentas.pedirSiHace(); Cuentas.recargar(); Cuentas.abierta = true }
                }
            }
        }
        nombrar?.let { p -> HojaNombre(p.nombre, "Cambiar el nombre", "Guardar", 24, { nombrar = null }) { n -> nombrar = null; Locales.renombrar(p, n) } }
        imagen?.let { p -> HojaImagen(p) { imagen = null } }
        if (nueva) HojaNueva({ nueva = false }) { n, img ->
            nueva = false
            val p = Locales.crear(n, img)
            if (p == null) toast(ctx, "No pude crearla. Prueba de nuevo") else if (!Candado.cerrado) entrar(Cuentas.Una(p.nombre, Candado.llave(p), local = p))
        }
        traer?.let { p -> HojaTraer(p, { Cuentas.abierta = false; traer = null; onVincular() }) { traer = null } }
        unir?.let { p -> HojaUnir(p) { unir = null } }
        guardarEn?.let { p -> Preguntar("Respaldo de ${p.nombre}", "Lleva lo que vio, sus canales, sus listas y sus grupos. No lleva la clave. Cualquiera que tenga el archivo puede leerlo: guárdalo en un lugar tuyo.", "Elegir dónde", { guardarEn = null }) { crearRespaldo.launch(com.mochi.tube.data.Respaldo.archivo(p)) } }
        val l = leido; val a = traerA
        if (l != null && a != null) Preguntar("¿Sumarlo a ${a.nombre}?", "Es de ${l.nombre}, del ${java.text.SimpleDateFormat("d 'de' MMMM 'de' yyyy", java.util.Locale("es", "CL")).format(java.util.Date(l.cuando))}: ${l.resumen}. No se borra nada de lo que ya hay, pero pueden volver canales y videos que habías quitado.", "Sumar", { leido = null; traerA = null }) {
            leido = null; traerA = null
            val sinLugar = com.mochi.tube.data.Respaldo.sumar(a, l); EstadoSubs.limpiar() // «Tú» se pone al día sola cuando cambia la cuenta; vaciarla la dejaba en blanco si no había nada nuevo
            toast(ctx, if (sinLugar == 0) "Listo: el respaldo ya está en ${a.nombre}" else "Listo, pero $sinLugar listas no cupieron")
        }
    }
    // En la tele: un celular pregunta si una cuenta es la misma.
    Sincro.llegada?.let { HojaLlegada(it) }
}

/** Una pregunta que no borra nada: el botón no va en rojo. */
@Composable
private fun Preguntar(titulo: String, texto: String, boton: String, onCerrar: () -> Unit, onSi: () -> Unit) = Hoja(onDismissRequest = onCerrar, title = { Text(titulo) }, text = { Text(texto, color = Pal.Muted) },
    confirmButton = { BotonTexto(onClick = onSi) { Text(boton) } }, dismissButton = { BotonTexto(onClick = onCerrar) { Text("Cancelar") } })

/** La app queda detrás, oscura y borrosa, y esto flota encima. */
@Composable
private fun Flotante(onAtras: () -> Unit, tapa: Boolean = false, contenido: @Composable () -> Unit) = Dialog(onAtras, DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
    val ventana = (LocalView.current.parent as? DialogWindowProvider)?.window
    val quieta = LocalMotion.current.reduce
    val borrosa = Build.VERSION.SDK_INT >= 31 && !Aparato.esTele
    if (borrosa) com.mochi.diseno.DesenfocarFondo()
    SideEffect { ventana?.setDimAmount(0f); ventana?.setWindowAnimations(0) }
    // Sin desenfoque, lo de atrás se tapa del todo: a medias, sus textos se cruzan con los de aquí. Queda un color suave arriba.
    val tinte = if (Aparato.esTele) EstadoTele.tinte else Color(0xFF2A2A30)
    val p = remember { Animatable(if (quieta) 1f else 0f) }
    LaunchedEffect(Unit) { p.animateTo(1f, spring(0.86f, 420f)) }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = (if (borrosa && !tapa) 0.66f else 1f) * p.value.coerceIn(0f, 1f)))
        .then(if (borrosa) Modifier else Modifier.background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to tinte.copy(alpha = 0.38f * p.value.coerceIn(0f, 1f)), 0.6f to Color.Transparent))), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().systemBarsPadding().graphicsLayer { val s = 0.92f + 0.08f * p.value; scaleX = s; scaleY = s; alpha = p.value.coerceIn(0f, 1f) }, contentAlignment = Alignment.Center) { contenido() }
    }
}

@Composable
private fun Elegir(todas: List<Cuentas.Una>, administrar: Boolean, onCuenta: (Cuentas.Una) -> Unit, onNueva: () -> Unit, onAdministrar: () -> Unit, onYoutube: () -> Unit, onCerrar: () -> Unit) {
    val tele = Aparato.esTele; val conf = LocalConfiguration.current
    val ancha = tele || conf.screenWidthDp > conf.screenHeightDp
    val cols = if (tele) 5 else if (ancha) 4 else 2
    val tam = if (tele) 118.dp else if (ancha) 88.dp else 116.dp
    val foco = remember { FocusRequester() }
    LaunchedEffect(todas.isNotEmpty()) { if (tele && todas.isNotEmpty()) { delay(140); runCatching { foco.requestFocus() } } }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (ancha) 24.dp else 34.dp)) {
        Text(if (administrar) "Administrar cuentas" else "¿Quién va a ver?", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        val puesta = todas.indexOfFirst { it.puesta }.coerceAtLeast(0)
        val lugares: List<Cuentas.Una?> = todas + if (Locales.caben && !Candado.cerrado) listOf(null) else emptyList()
        lugares.chunked(cols).forEachIndexed { f, fila ->
            Row(horizontalArrangement = Arrangement.spacedBy(if (tele) 30.dp else if (ancha) 22.dp else 38.dp), verticalAlignment = Alignment.Top) {
                fila.forEachIndexed { c, u ->
                    val i = f * cols + c
                    if (u == null) Burbuja("Añadir", "Añadir una cuenta", i, tam, onClick = onNueva) { Box(Modifier.fillMaxSize().background(Pal.CardStrong), contentAlignment = Alignment.Center) { Icon(Iconos.Plus, null, Modifier.size(tam * 0.34f)) } }
                    else Burbuja(u.nombre, u.nombre + (if (u.youtube != null) ", cuenta de YouTube" else ", sin usuario") + (if (Candado.tiene(u.llave)) ", con clave" else "") + if (u.puesta) ", es la que está puesta" else "", i, tam,
                        elegida = u.puesta && !administrar, sello = if (administrar) Iconos.Settings else if (Candado.tiene(u.llave)) AppIcons.Candado else if (u.youtube != null) AppIcons.LogoLleno else null,
                        modifier = if (i == puesta) Modifier.focusRequester(foco) else Modifier, onClick = { onCuenta(u) }) {
                        if (u.local != null) ImagenCuenta(u.local, Modifier.fillMaxSize())
                        else if (u.youtube?.foto != null) RedImagen(u.youtube.foto, Modifier.fillMaxSize(), anchoMax = 300)
                        else Box(Modifier.fillMaxSize().background(Pal.Alta), contentAlignment = Alignment.Center) { Icon(AppIcons.User, null, Modifier.size(tam * 0.4f)) }
                    }
                }
            }
        }
        Column(Modifier.width(if (ancha) 340.dp else 320.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (administrar) Box(Modifier.fillMaxWidth().clip(Forma.Portada).background(Pal.Card).padding(horizontal = 14.dp, vertical = 6.dp)) {
                ToggleRow("Preguntar quién ve al abrir", "Si hay más de una cuenta", Candado.preguntar, onChange = Candado::cambiarPreguntar)
            }
            FocoSurface(onAdministrar, Modifier.fillMaxWidth(), shape = Forma.Completa, color = Pal.CardStrong, invierte = true) {
                Text(if (administrar) "Listo" else "Administrar cuentas", Modifier.heightIn(min = 48.dp).padding(vertical = 14.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold, fontSize = Letra.Texto)
            }
            if (!administrar) BotonTexto(onClick = onYoutube) { Text(if (todas.any { it.youtube != null }) "Entrar con otra cuenta de YouTube" else "Entrar con tu cuenta de YouTube") }
            if (!administrar && !Candado.cerrado) BotonTexto(onClick = onCerrar) { Text("Cerrar") }
        }
    }
}

/** Un círculo con su nombre. Entran uno tras otro. */
@Composable
private fun Burbuja(nombre: String, voz: String, lugar: Int, tam: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, elegida: Boolean = false, sello: ImageVector? = null, onClick: () -> Unit, dentro: @Composable () -> Unit) {
    val quieta = LocalMotion.current.reduce
    val p = remember { Animatable(if (quieta) 1f else 0f) }
    LaunchedEffect(Unit) { delay(45L * lugar.coerceAtMost(8)); p.animateTo(1f, spring(0.68f, 380f)) }
    Column(Modifier.width(tam + 12.dp).graphicsLayer { val s = 0.7f + 0.3f * p.value; scaleX = s; scaleY = s; alpha = p.value.coerceIn(0f, 1f) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box {
            FocoSurface(onClick, modifier.size(tam).semantics { contentDescription = voz; selected = elegida }, border = if (elegida) androidx.compose.foundation.BorderStroke(3.dp, Pal.Text) else null, shape = CircleShape, color = Pal.CardStrong) {
                Box(Modifier.fillMaxSize().padding(if (elegida) 6.dp else 0.dp).clip(CircleShape)) { dentro() }
            }
            if (sello != null) Box(Modifier.zIndex(2f).align(Alignment.BottomEnd).offset(x = 2.dp, y = 2.dp).size(tam * 0.27f).clip(CircleShape).background(Pal.Text), contentAlignment = Alignment.Center) { Icon(sello, null, Modifier.size(tam * 0.14f), tint = Color.Black) }
        }
        // El nombre también se toca. No es otra parada del control ni del lector de pantalla: el círculo ya lo dice.
        Text(nombre, Modifier.pointerInput(onClick) { detectTapGestures { onClick() } }.clearAndSetSemantics { }, fontWeight = FontWeight.SemiBold, fontSize = Letra.Titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

// ------------------------------------------------------------ La clave

private fun cuantoFalta(ms: Long): String { val h = (ms + 3_599_999) / 3_600_000; val m = (ms + 59_999) / 60_000; return if (m <= 1) " 1 minuto" else if (m < 60) "n $m minutos" else if (h == 1L) " 1 hora" else "n $h horas" }

@Composable
private fun PedirClave(u: Cuentas.Una, onBien: () -> Unit, onVolver: () -> Unit, onOlvide: (() -> Unit)?) {
    var falta by remember { mutableLongStateOf(Candado.falta(u.llave)) }
    var fallos by remember { mutableIntStateOf(Candado.fallos(u.llave)) }
    val pedido = remember { Candado.faltaBorrar(u.llave) != null }
    LaunchedEffect(falta > 0) { while (falta > 0) { delay(500); falta = Candado.falta(u.llave) } }
    Numeros("La clave de ${u.nombre}",
        if (falta > 0) "Muchos intentos. Espera ${if (falta > 60_000) "${(falta + 59_999) / 60_000} min" else "${(falta + 999) / 1000} s"}" else if (fallos > 0) "Esa no es. Prueba de nuevo" else if (pedido) "Alguien pidió borrar esta cuenta. Con tu clave se cancela" else "Escribe tus 4 números",
        puede = falta <= 0, imagen = u, onVolver = onVolver, olvido = if (fallos >= 3) onOlvide else null) { n ->
        val si = Candado.probar(u.llave, n)
        if (si) onBien() else { fallos = Candado.fallos(u.llave); falta = Candado.falta(u.llave) }
        si
    }
}

@Composable
private fun NuevaClave(nombre: String, onVolver: () -> Unit, onListo: (String) -> Unit) {
    var primera by remember { mutableStateOf<String?>(null) }
    var distinta by remember { mutableStateOf(false) }
    key(primera) {
        Numeros(if (primera == null) "Clave para $nombre" else "Escríbela otra vez", if (distinta) "No eran iguales. Parte de nuevo" else if (primera == null) "Elige 4 números que recuerdes" else "Para estar seguros", puede = true, onVolver = onVolver) { n ->
            val p = primera
            if (p == null) { distinta = false; primera = n } else if (p == n) onListo(n) else { primera = null; distinta = true }
            true
        }
    }
}

/** El teclado de cuatro números: con el dedo, con las flechas del control o con sus teclas de números. */
@Composable
private fun Numeros(titulo: String, sub: String, puede: Boolean, imagen: Cuentas.Una? = null, onVolver: () -> Unit, olvido: (() -> Unit)? = null, onCompleta: suspend (String) -> Boolean) {
    val tele = Aparato.esTele; val conf = LocalConfiguration.current
    val ancha = tele || conf.screenWidthDp > conf.screenHeightDp
    val scope = rememberCoroutineScope(); val foco = remember { FocusRequester() }
    var texto by remember { mutableStateOf("") }
    var mirando by remember { mutableStateOf(false) }
    val sacude = remember { Animatable(0f) }; val quieta = LocalMotion.current.reduce
    LaunchedEffect(Unit) { delay(140); runCatching { foco.requestFocus() } }
    fun toca(n: Int) {
        if (!puede || mirando || texto.length >= 4) return
        texto += n
        if (texto.length == 4) scope.launch {
            mirando = true
            val bien = onCompleta(texto)
            if (!bien && !quieta) for (x in listOf(14f, -12f, 9f, -6f, 0f)) sacude.animateTo(x, spring(1f, 6_000f))
            texto = ""; mirando = false
        }
    }
    @Composable fun Tecla(voz: String, m: Modifier = Modifier, onClick: () -> Unit, c: @Composable () -> Unit) {
        val t = if (ancha) 52.dp else 72.dp
        FocoSurface(onClick, m.size(t).semantics { contentDescription = voz }, enabled = puede || voz == "Volver", shape = CircleShape, color = Pal.CardStrong, invierte = true) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { c() } }
    }
    val arriba: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val u = imagen
            if (u != null) Box(Modifier.size(84.dp).clip(CircleShape)) { if (u.local != null) ImagenCuenta(u.local, Modifier.fillMaxSize()) else RedImagen(u.youtube?.foto, Modifier.fillMaxSize(), anchoMax = 240) }
            Text(titulo, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(sub, color = Pal.Muted, fontSize = Letra.Texto, textAlign = TextAlign.Center)
            Row(Modifier.padding(vertical = 8.dp).graphicsLayer { translationX = sacude.value.dp.toPx() }.semantics { contentDescription = "${texto.length} de 4 números" }, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                repeat(4) { i -> Box(Modifier.size(16.dp).clip(CircleShape).background(if (i < texto.length) Pal.Text else Pal.Alta)) }
            }
            if (olvido != null) BotonTexto(onClick = olvido) { Text("Olvidé la clave") }
        }
    }
    val teclas: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(if (ancha) 10.dp else 16.dp)) {
            listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9)).forEach { l -> Row(horizontalArrangement = Arrangement.spacedBy(if (ancha) 14.dp else 24.dp)) { l.forEach { n -> Tecla("$n", if (n == 5) Modifier.focusRequester(foco) else Modifier, { toca(n) }) { Text("$n", fontSize = Letra.Seccion, fontWeight = FontWeight.SemiBold) } } } }
            Row(horizontalArrangement = Arrangement.spacedBy(if (ancha) 14.dp else 24.dp)) {
                Tecla("Volver", onClick = onVolver) { Icon(Iconos.Back, null, Modifier.size(20.dp)) }
                Tecla("0", onClick = { toca(0) }) { Text("0", fontSize = Letra.Seccion, fontWeight = FontWeight.SemiBold) }
                Tecla("Borrar el último", onClick = { if (!mirando) texto = texto.dropLast(1) }) { Icon(AppIcons.Close, null, Modifier.size(18.dp)) }
            }
        }
    }
    val teclado = Modifier.onPreviewKeyEvent { e -> val n = e.nativeKeyEvent.unicodeChar - '0'.code; if (n !in 0..9) false else { if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) toca(n); true } }
    if (ancha) Row(teclado.padding(24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(64.dp)) { Box(Modifier.width(320.dp), contentAlignment = Alignment.Center) { arriba() }; teclas() }
    else Column(teclado.verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(28.dp)) { arriba(); teclas() }
}

// ------------------------------------------------------------ Nombre e imagen

@Composable
internal fun HojaNombre(antes: String, titulo: String, boton: String, max: Int, onCerrar: () -> Unit, onListo: (String) -> Unit) {
    var texto by remember { mutableStateOf(antes) }
    val foco = remember { FocusRequester() }
    Hoja(onDismissRequest = onCerrar, escribe = true, title = { Text(titulo) }, text = {
        CampoNombre(texto, max, Modifier.focusRequester(foco)) { texto = it }
        LaunchedEffect(Unit) { delay(300); runCatching { foco.requestFocus() } }
    },
        confirmButton = { BotonTexto(onClick = { texto.trim().takeIf { it.isNotEmpty() }?.let(onListo) }) { Text(boton) } }, dismissButton = { BotonTexto(onClick = onCerrar) { Text("Cancelar") } })
}

@Composable
private fun CampoNombre(texto: String, max: Int, modifier: Modifier = Modifier, onTexto: (String) -> Unit) = TextField(texto, { onTexto(it.replace('\n', ' ').take(max)) }, modifier.fillMaxWidth().tecladoConOk(), singleLine = true, placeholder = { Text("Nombre") },
    keyboardOptions = tecladoOpciones(ImeAction.Done), colors = coloresCampo(), shape = Forma.Portada)

@Composable
private fun HojaNueva(onCerrar: () -> Unit, onListo: (String, String) -> Unit) {
    var texto by remember { mutableStateOf("") }
    var cual by remember { mutableIntStateOf((0 until Dibujos.nombres.size).random()) }; var tono by remember { mutableIntStateOf((0 until Dibujos.tonos.size).random()) }
    Hoja(onDismissRequest = onCerrar, escribe = true, title = { Text("Una cuenta sin usuario") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            CampoNombre(texto, 24) { texto = it }
            ElegirDibujo(cual, tono, { cual = it }, { tono = it })
            Text("Guarda lo que ves, tus canales y tus listas. Puedes leer los comentarios y ver los me gusta; para opinar hace falta una cuenta de YouTube.", color = Pal.Muted, fontSize = Letra.Detalle)
        }
    }, confirmButton = { BotonTexto(onClick = { Locales.limpio(texto).takeIf { it.isNotEmpty() }?.let { onListo(it, Dibujos.clave(cual, tono)) } }) { Text("Crear") } }, dismissButton = { BotonTexto(onClick = onCerrar) { Text("Cancelar") } })
}

@Composable
private fun ElegirDibujo(cual: Int, tono: Int, onCual: (Int) -> Unit, onTono: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val cols = if (Aparato.esTele) 6 else 4
        Dibujos.nombres.indices.chunked(cols).forEach { l ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
                l.forEach { i -> FocoSurface({ onCual(i) }, Modifier.size(64.dp).semantics { contentDescription = Dibujos.nombres[i]; selected = i == cual }, border = if (i == cual) androidx.compose.foundation.BorderStroke(3.dp, Pal.Text) else null, shape = CircleShape) { Dibujo(i, tono, Modifier.fillMaxSize().padding(if (i == cual) 5.dp else 0.dp)) } }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            Dibujos.tonos.forEachIndexed { i, h -> FocoSurface({ onTono(i) }, Modifier.size(32.dp).semantics { contentDescription = Dibujos.nombresTonos[i]; selected = i == tono }, border = if (i == tono) androidx.compose.foundation.BorderStroke(3.dp, Pal.Text) else null, shape = CircleShape, color = Color(com.mochi.diseno.deHsl(h, 0.55f, 0.43f))) { Box(Modifier.fillMaxSize()) } }
        }
    }
}

@Composable
private fun HojaImagen(p: Perfil, onCerrar: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val (c0, t0) = remember { Dibujos.de(p.imagen, p.id) }
    var cual by remember { mutableIntStateOf(c0) }; var tono by remember { mutableIntStateOf(t0) }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { val b = com.mochi.tube.data.FotoCuenta.leer(ctx, uri); if (b == null) toast(ctx, "No pude usar esa foto") else { Locales.ponerFoto(p, b); onCerrar() } }
    }
    Hoja(onDismissRequest = onCerrar, title = { Text("La imagen de ${p.nombre}") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            ElegirDibujo(cual, tono, { cual = it }, { tono = it })
            if (!Aparato.esTele) com.mochi.diseno.GhostButton("Elegir una foto", AppIcons.User, onClick = { runCatching { galeria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }.onFailure { toast(ctx, "Este celular no tiene de dónde elegir fotos") } }, modifier = Modifier.fillMaxWidth())
            else Text("Una foto se pone desde el celular, y llega aquí al sincronizar.", color = Pal.Muted, fontSize = Letra.Detalle)
        }
    }, confirmButton = { BotonTexto(onClick = { Locales.ponerDibujo(p, Dibujos.clave(cual, tono)); onCerrar() }) { Text("Guardar") } }, dismissButton = { BotonTexto(onClick = onCerrar) { Text("Cancelar") } })
}

// ------------------------------------------------------------ Traer de YouTube

@Composable
private fun HojaTraer(p: Perfil, onEntrar: () -> Unit, onCerrar: () -> Unit) {
    var de by remember { mutableStateOf<List<Yt.Youtube>?>(null) }; var cual by remember { mutableIntStateOf(0) }
    var q by remember { mutableStateOf(Importar.Pedido()) }
    val m = Importar.marcha?.takeIf { it.para == p.id || !it.lista }
    val va = m?.takeIf { !it.lista }?.texto; val listo = m?.takeIf { it.lista }?.texto
    fun cerrar() { Importar.visto(); onCerrar() }
    LaunchedEffect(Unit) { de = intentar { Yt.cuentasDeYoutube() }.getOrDefault(emptyList()) }
    val l = de
    val ctx = LocalContext.current
    // Si esa cuenta de YouTube tiene clave, hay que saberla: si no, se podría mirar entera copiándola a otra.
    var clave by remember { mutableStateOf<Cuentas.Una?>(null) }; var abiertas by remember { mutableStateOf(emptySet<String>()) }
    clave?.let { u -> Flotante({ clave = null }, tapa = true) { PedirClave(u, { abiertas = abiertas + u.llave; clave = null }, { clave = null }, null) }; return }
    Hoja(onDismissRequest = ::cerrar, title = { Text(if (listo != null) "¡Listo!" else "Traer a ${p.nombre}") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
                listo != null -> Text(listo, color = Pal.Muted, fontSize = Letra.Texto)
                va != null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) { CircularProgressIndicator(Modifier.size(24.dp), color = Pal.Text, strokeWidth = 3.dp); Column { Text(va, fontSize = Letra.Texto); Text("Tarda un poco. No cierres la app", color = Pal.Muted, fontSize = Letra.Detalle) } }
                l == null -> Text("Mirando tus cuentas…", color = Pal.Muted, fontSize = Letra.Texto)
                l.isEmpty() -> Text("Primero entra con tu cuenta de YouTube en ${Cuentas.aqui}. Después vuelve aquí y trae lo que quieras.", color = Pal.Muted, fontSize = Letra.Texto)
                else -> {
                    Text("Es una copia: en YouTube no cambia nada. Pueden volver canales y videos que habías quitado de aquí.", color = Pal.Muted, fontSize = Letra.Texto)
                    if (l.size > 1) l.forEachIndexed { i, y -> FocoSurface({ cual = i }, Modifier.fillMaxWidth().semantics { selected = i == cual }, shape = Forma.Chica, color = if (i == cual) Pal.Elegido else Pal.CardStrong) { Text(y.nombre, Modifier.padding(14.dp), fontSize = Letra.Texto, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
                    else Text("Desde ${l[0].nombre}", fontWeight = FontWeight.SemiBold, fontSize = Letra.Texto)
                    ToggleRow("Canales", "A los que estás suscrito", q.canales) { q = q.copy(canales = it) }
                    ToggleRow("Listas", "Con «Ver más tarde»", q.listas) { q = q.copy(listas = it) }
                    ToggleRow("Historial", "Lo último que viste", q.historial) { q = q.copy(historial = it) }
                }
            }
        }
    }, confirmButton = {
        when {
            listo != null -> BotonTexto(onClick = ::cerrar) { Text("Listo") }
            va != null -> BotonTexto(onClick = ::cerrar) { Text("Dejarlo andando") }
            l == null -> {}
            l.orEmpty().isEmpty() -> BotonTexto(onClick = onEntrar) { Text("Entrar con YouTube") }
            else -> BotonTexto(onClick = { val u = l!![cual].let { Cuentas.Una(it.nombre, Candado.llave(it), youtube = it) }
                if (Candado.tiene(u.llave) && u.llave !in abiertas && (Candado.cerrado || !u.puesta)) clave = u else if (q.algo) Importar.empezar(l[cual], p, q,
                    // Con un video andando, su avance podría anotarse en la cuenta que se está leyendo.
                    antes = { Cuentas.soltarVideo() }, despues = { toast(ctx, "Terminé de traer tus cosas a ${p.nombre}"); Cuentas.recargar() })
            }) { Text("Traer") }
        }
    }, dismissButton = if (listo == null && va == null) ({ BotonTexto(onClick = onCerrar) { Text("Cancelar") } }) else null)
}

// ------------------------------------------------------------ Sincronizar

/** En el celular. */
@Composable
private fun HojaUnir(p: Perfil, onCerrar: () -> Unit) {
    val teles = Dispositivos.teles; val u = Sincro.union
    fun salir() { Sincro.cerrarUnion(); onCerrar() }
    LaunchedEffect(Unit) { if (teles.size == 1) Sincro.unir(p, teles[0]) }
    if (u == null) { if (teles.size > 1) HojaMenu("¿Con qué tele?", teles.map { t -> Accion(t.nombre, Iconos.Tv, detalle = if (t.id in p.con) "Ya se sincroniza" else null) { Sincro.unir(p, t) } }, ::salir); return }
    Hoja(onDismissRequest = ::salir, title = { Text(when (u.fase) { Sincro.Fase.LISTO -> "¡Listo!"; Sincro.Fase.FALLO -> "No se pudo"; Sincro.Fase.LLAMANDO -> "Llamando a ${u.tele}"; else -> "¿Es el mismo número?" }) }, text = {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (u.fase) {
                Sincro.Fase.LLAMANDO -> CircularProgressIndicator(Modifier.padding(12.dp).size(30.dp), color = Pal.Text, strokeWidth = 3.dp)
                Sincro.Fase.LISTO -> Text("${p.nombre} es la misma cuenta aquí y en ${u.tele}. Lo que veas, tus canales y tus listas se ponen al día solos cuando abras Mochi Tube en casa.", color = Pal.Muted, fontSize = Letra.Texto)
                Sincro.Fase.FALLO -> Text(u.aviso, color = Pal.Muted, fontSize = Letra.Texto)
                else -> {
                    Text("Mira ${u.tele}: tiene que mostrar este número. Ahí eliges si ${p.nombre} es nueva o es la misma que una que ya tienes.", color = Pal.Muted, fontSize = Letra.Texto)
                    ElNumero(u.numero)
                    if (u.fase == Sincro.Fase.ESPERANDO) Text("Falta que lo confirmes en la tele", color = Pal.Sakura, fontSize = Letra.Detalle)
                }
            }
        }
    }, confirmButton = { when (u.fase) { Sincro.Fase.CONFIRMAR -> BotonTexto(onClick = { Sincro.responder(true) }) { Text("Sí, es el mismo") }; Sincro.Fase.LISTO, Sincro.Fase.FALLO -> BotonTexto(onClick = ::salir) { Text("Cerrar") }; else -> {} } },
        dismissButton = if (u.fase == Sincro.Fase.LISTO || u.fase == Sincro.Fase.FALLO) null else ({ BotonTexto(onClick = ::salir) { Text("Cancelar") } }))
}

/** En la tele: primero el número, después cuál es. Si la de aquí tiene clave, hay que saberla. */
@Composable
private fun HojaLlegada(l: Sincro.Llegada) {
    var mismo by remember(l) { mutableStateOf(false) }
    var clave by remember(l) { mutableStateOf<Perfil?>(null) }
    val k = clave
    if (k != null) { Flotante({ clave = null }, tapa = true) { PedirClave(Cuentas.Una(k.nombre, Candado.llave(k), local = k), { Sincro.contestar(true, k) }, { clave = null }, null) }; return }
    if (mismo) {
        HojaMenu("¿Cuál es «${l.nombre}» en esta tele?", buildList {
            Sincro.candidatas(l).forEach { p -> add(Accion("Es la misma que ${p.nombre}", AppIcons.User, detalle = "Se juntan") { if (Candado.tiene(Candado.llave(p))) clave = p else Sincro.contestar(true, p) }) }
            if (Locales.caben) add(Accion("Es nueva aquí", Iconos.Plus) { Sincro.contestar(true, null) })
            add(Accion("Ninguna, cancelar", Iconos.Back) { Sincro.contestar(false, null) })
        }) { Sincro.contestar(false, null) }
        return
    }
    // El foco parte en «No»: un OK apurado no une nada.
    Hoja(onDismissRequest = { Sincro.contestar(false, null) }, title = { Text("¿Es el mismo número?") }, text = {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ImagenCuenta(Perfil("llega", l.nombre, l.imagen), Modifier.size(64.dp))
                Text("${l.de} quiere tener la cuenta ${l.nombre} también en esta tele. Mira si muestra este número.", Modifier.weight(1f), color = Pal.Muted, fontSize = Letra.Texto)
            }
            ElNumero(l.numero)
        }
    }, confirmButton = { BotonTexto(onClick = { mismo = true }) { Text("Sí, es el mismo") } }, dismissButton = { BotonTexto(onClick = { Sincro.contestar(false, null) }) { Text("No") } })
}

@Composable
private fun ElNumero(n: String) = Text(n.chunked(3).joinToString(" "), Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics { contentDescription = n.toList().joinToString(" ") }, fontSize = Letra.Pantalla, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
