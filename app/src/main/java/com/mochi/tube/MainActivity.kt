package com.mochi.tube

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mochi.tube.ui.paginaDeAtras
import com.mochi.tube.ui.paginaQueCrece
import com.mochi.tube.ui.pestanaQueCorre
import com.mochi.tube.ui.sinToques
import com.mochi.diseno.borrosoDetras
import com.mochi.diseno.detrasDeHojas
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.mochi.tube.data.Ajustes
import com.mochi.tube.data.Aparato
import com.mochi.tube.data.Enlaces
import com.mochi.tube.data.Video
import com.mochi.tube.data.Yt
import com.mochi.tube.player.Reproductor
import com.mochi.tube.ui.AppIcons
import com.mochi.tube.ui.AppTheme
import com.mochi.tube.ui.AjustesScreen
import com.mochi.tube.ui.BibliotecaScreen
import com.mochi.tube.ui.EstadoShorts
import com.mochi.tube.ui.ShortsScreen
import com.mochi.tube.ui.SeccionAjustes
import com.mochi.tube.ui.SeccionAjustesScreen
import com.mochi.tube.ui.BuscarScreen
import com.mochi.tube.ui.CanalScreen
import com.mochi.tube.ui.EstadoBiblio
import com.mochi.tube.ui.EstadoBuscar
import com.mochi.tube.ui.EstadoInicio
import com.mochi.tube.ui.EstadoSubs
import com.mochi.tube.ui.Fondo
import com.mochi.tube.ui.InicioScreen
import com.mochi.tube.ui.ListaScreen
import com.mochi.tube.ui.LocalMotion
import com.mochi.tube.ui.Motion
import com.mochi.tube.ui.Pal
import com.mochi.tube.ui.SuscripcionesScreen
import com.mochi.tube.ui.VincularDialog
import com.mochi.tube.ui.VistaVideo
import com.mochi.tube.ui.toast
import com.mochi.tube.ui.tele.EstadoTele
import com.mochi.tube.ui.tele.TeleApp
import kotlinx.coroutines.launch
import com.mochi.tube.ui.*
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.runtime.derivedStateOf

enum class Tab(val label: String, val icon: ImageVector, val lleno: ImageVector) {
    INICIO("Inicio", AppIcons.Home, AppIcons.HomeLleno),
    SHORTS("Shorts", AppIcons.Shorts, AppIcons.ShortsLleno),
    SUBS("Suscripciones", AppIcons.Subs, AppIcons.SubsLleno),
    BUSCAR("Buscar", AppIcons.Search, AppIcons.SearchLleno),
    BIBLIO("Tú", AppIcons.Logo, AppIcons.LogoLleno),
}

/** Pantallas que se apilan sobre una pestaña (Atrás las va sacando). */
sealed class Destino {
    data class Canal(val id: String, val titulo: String) : Destino()
    data class Lista(val video: Video) : Destino()
    data object Historial : Destino()
    data object Avisos : Destino()
    data object Ajustes : Destino()
    data class Seccion(val s: SeccionAjustes) : Destino()
}

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_VER = "ver_video"
        const val EXTRA_MUSICA = "ver_musica"
        /** La tele se pone adelante con el video que mandó el celular. */
        const val EXTRA_ADELANTE = "adelante"
    }

    private var tab by mutableStateOf(Tab.INICIO)
    private val pila = mutableStateListOf<Destino>()
    private val niveles = HashMap<Destino, Int>()
    private fun apilar(d: Destino) {
        // Si esa página ya estaba más atrás, se vuelve a ella en vez de abrirla dos veces.
        if (d in pila) { while (pila.last() != d) pila.removeAt(pila.lastIndex); return }
        com.mochi.tube.ui.Expandir.alAbrir(d.toString()); niveles[d] = pila.size + 1; pila.add(d)
    }
    /** Solo la página que está a la vista se puede cerrar: un segundo toque mientras se va no hace nada. */
    private fun volverDe(d: Any) { if (pila.isNotEmpty() && pila.last() == d) pila.removeAt(pila.lastIndex) }
    private var _videoAbierto by mutableStateOf(false)
    /** La hoja del reproductor (mini ↔ abierta), con los resortes de Mochy. */
    private val hoja = com.mochi.tube.ui.EstadoHoja()
    // Con el despachador de Compose (trae el reloj de cuadros que necesitan las animaciones).
    private val scopeUi = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + androidx.compose.ui.platform.AndroidUiDispatcher.Main)
    /** Abrir o cerrar el video: mueve la hoja con su resorte (si un gesto ya la está llevando, no la pisa). */
    private var videoAbierto: Boolean
        get() = _videoAbierto
        set(v) { _videoAbierto = v; hoja.ir(scopeUi, v) }
    private var pantallaCompleta by mutableStateOf(false)
    private var enPip by mutableStateOf(false)
    private var vincular by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.mochi.tube.data.Red.iniciar(applicationContext)
        enableEdgeToEdge()
        // Solo la primera vez: si Android recrea la pantalla, el enlace ya se abrió (si no, se reabría el video).
        com.mochi.tube.data.Candado.mirar(Reproductor.reproduciendo)
        if (savedInstanceState == null) { manejar(intent); if (com.mochi.tube.data.Candado.tocaPreguntar()) scopeUi.launch { com.mochi.tube.ui.Cuentas.alVolver() } }
        setContent {
            AppTheme {
                // Con las animaciones apagadas en el sistema (accesibilidad), la app tampoco anima.
                val sinAnimaciones = remember {
                    android.provider.Settings.Global.getFloat(contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
                }
                CompositionLocalProvider(LocalMotion provides Motion(speed = Ajustes.velAnim, reduce = sinAnimaciones)) {
                    if (Aparato.esTele) CompositionLocalProvider(com.mochi.diseno.LocalEsTele provides true, com.mochi.diseno.LocalMotion provides com.mochi.diseno.Motion(reduce = sinAnimaciones)) {
                        com.mochi.diseno.MochiTema { TeleApp() }
                        LaunchedEffect(Reproductor.reproduciendo) { pantallaPrendida(Reproductor.reproduciendo); if (Reproductor.reproduciendo) partirLoQueEspera() }
                    } else Contenido()
                }
            }
        }
    }

    // Cada vez que la app vuelve al frente: revisa en silencio si hay versión nueva en GitHub y avisa.
    // (El Actualizador decide cada cuánto: seguido con «Versiones de prueba», cada 6 h si no.)
    override fun onResume() {
        super.onResume()
        if (Aparato.esTele) partirLoQueEspera()
        scopeUi.launch {
            val act = com.mochi.tube.data.Actualizador
            val antes = act.nueva?.build
            act.revisar(applicationContext)
            act.nueva?.takeIf { it.build != antes }?.let {
                val que = if (it.prueba) "Hay una versión de prueba nueva" else "Hay una versión nueva de Mochi Tube"
                android.widget.Toast.makeText(this@MainActivity, "$que: actualízala en «Tú»", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scopeUi.coroutineContext[kotlinx.coroutines.Job]?.cancel()
    }

    // La tele necesita saber con qué flecha llegó el foco a cada fila (ver TeclaTele).
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_DOWN) com.mochi.diseno.TeclaTele.registrar(event.keyCode)
        return super.dispatchKeyEvent(event)
    }

    private fun pantallaPrendida(si: Boolean) {
        if (si) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        com.mochi.tube.data.Candado.mirar(Reproductor.reproduciendo)
        manejar(intent)
    }

    // ---------- Enlaces de YouTube, compartir y pedidos de las capturas ----------

    private var pendiente: Intent? = null

    private fun manejar(i: Intent?) {
        i ?: return
        if (!Aparato.esTele && com.mochi.tube.data.Candado.cerrado) { pendiente = i; return }
        if (Aparato.esTele && Reproductor.musica && (i.getBooleanExtra(EXTRA_MUSICA, false) || i.getBooleanExtra(EXTRA_VER, false))) { EstadoTele.oyendo = true; if (!Aparato.pantallaEncendida(this)) encenderPantalla(); return }
        if (i.getBooleanExtra(EXTRA_ADELANTE, false)) { if (Aparato.esTele && !Aparato.pantallaEncendida(this)) encenderPantalla(); return }
        if (i.getBooleanExtra(EXTRA_VER, false) && Reproductor.actual != null) { videoAbierto = true; return }
        com.mochi.tube.avisos.Avisos.deAviso(i)?.let { (que, id) -> return tocarAviso(que, id) }
        val texto = when (i.action) {
            Intent.ACTION_VIEW -> i.dataString
            Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)
            else -> null
        } ?: return
        if (texto.startsWith("mochitube:")) {
            Enlaces.cancelado(texto)?.let { p -> if (Aparato.esTele) com.mochi.tube.enlace.ReceptorTele.cancelar(p); return }
            val e = Enlaces.propio(texto) ?: return
            if (Aparato.esTele) {
                if (e.pedido != null && !com.mochi.tube.enlace.ReceptorTele.llegoPorEnlace(e.pedido)) return
                EstadoTele.abrirEnlace(e.id, e.seg * 1000L, e.short)
                // Dormida no suena a oscuras: se prepara y parte cuando la pantalla se vea.
                if (Aparato.pantallaEncendida(this)) Reproductor.sonar(true) else { Reproductor.sonar(false); despertarPantalla() }
            } else abrirVideo(e.id, "", "", null, e.seg * 1000L)
            return
        }
        val id = Enlaces.idDeVideo(texto)
        if (Aparato.esTele) {
            Enlaces.cancion(texto)?.let { com.mochi.tube.musica.Musica.desdeEnlace(it); return }
            if (id != null) EstadoTele.abrirEnlace(id, Enlaces.segundoInicial(texto) * 1000L, Enlaces.esShort(texto))
            else if (i.action == Intent.ACTION_SEND) EstadoTele.buscar(texto)
            return
        }
        // Un enlace de Short (…/shorts/ID) se abre en la pestaña Shorts, como en YouTube.
        if (id != null && Enlaces.esShort(texto)) abrir(Video(id, "", "", "", "https://i.ytimg.com/vi/$id/hqdefault.jpg", 0L, null,
            live = false, upcoming = false, shorts = true, watched = 0, channelId = null, playlistId = null, kind = Video.Kind.VIDEO, raw = null))
        else if (id != null) abrirVideo(id, "", "", "https://i.ytimg.com/vi/$id/hqdefault.jpg", Enlaces.segundoInicial(texto) * 1000L)
        else if (i.action == Intent.ACTION_SEND) irABuscar(texto.trim(), recordar = true)
    }

    /** Tocaste una notificación: abre el video, lo manda a la tele o muestra la lista del resumen. */
    private fun tocarAviso(que: String, id: String) {
        val avisos = com.mochi.tube.avisos.Avisos
        if (que == avisos.LISTA) { if (pantallaCompleta) ponerPantallaCompleta(false); videoAbierto = false; pila.removeAll { it == Destino.Avisos }; apilar(Destino.Avisos); return }
        val a = avisos.buscar(id) ?: return
        avisos.quitar(id); avisos.tocado(a)
        if (que == avisos.EN_TELE) com.mochi.tube.ui.aparatos.VerEnTele.mandar(id)
        else { com.mochi.tube.data.Cola.alAbrir(id); abrirVideo(id, a.titulo, a.canal, a.mini) }
    }

    /**
     * Un video mandado desde el celular con la tele apagada: la enciende esta app, porque algunas teles no hacen caso de la tecla
     * «despertar». Si ni así, el video espera y parte cuando alguien la prenda (ver [onResume]).
     */
    private fun despertarPantalla() {
        EstadoTele.esperaPantalla = android.os.SystemClock.elapsedRealtime() + 10 * 60_000L
        encenderPantalla()
    }

    /** También la usa la música que manda Mochy Music con la tele dormida. */
    private fun encenderPantalla() {
        android.util.Log.i("MochiTube", "Llegó algo con la pantalla apagada: se enciende")
        if (Build.VERSION.SDK_INT >= 27) runCatching { setTurnScreenOn(true) }
        @Suppress("DEPRECATION")
        runCatching {
            val pw = getSystemService(android.os.PowerManager::class.java)
            pw.newWakeLock(android.os.PowerManager.SCREEN_BRIGHT_WAKE_LOCK or android.os.PowerManager.ACQUIRE_CAUSES_WAKEUP, "MochiTube:video").acquire(15_000L)
        }.onFailure { android.util.Log.i("MochiTube", "No dejó encender la pantalla: ${it.javaClass.simpleName}") }
        // Si la pantalla prende sin que la app haya alcanzado a detenerse, no hay otro onResume que lo haga partir.
        scopeUi.launch { repeat(50) { kotlinx.coroutines.delay(300); if (lifecycle.currentState == androidx.lifecycle.Lifecycle.State.RESUMED) partirLoQueEspera() } }
    }

    /** La tele ya se ve: parte lo que estaba esperando. */
    private fun partirLoQueEspera() {
        val hasta = EstadoTele.esperaPantalla
        if (!Aparato.pantallaEncendida(this)) return
        if (Build.VERSION.SDK_INT >= 27) runCatching { setTurnScreenOn(false) }
        if (hasta == 0L) return
        EstadoTele.esperaPantalla = 0L
        if (android.os.SystemClock.elapsedRealtime() < hasta) { android.util.Log.i("MochiTube", "Pantalla encendida: parte el video"); Reproductor.sonar(true) }
    }

    /** Buscar algo que llegó de afuera: cierra el video abierto (queda en el mini reproductor) para que se vean los resultados. */
    private fun irABuscar(q: String, recordar: Boolean) {
        // Lo compartido desde otra app queda en «Recientes»; los pedidos de las pruebas (qa) no ensucian la lista.
        if (recordar) Ajustes.recordarBusqueda(q)
        videoAbierto = false; pila.clear(); tab = Tab.BUSCAR
        EstadoBuscar.texto = q; EstadoBuscar.buscado = ""; buscarPendiente = q
    }

    private var buscarPendiente by mutableStateOf<String?>(null)

    private fun abrirVideo(id: String, titulo: String, autor: String, thumb: String?, inicioMs: Long = 0L, abrirHoja: Boolean = true) {
        // Con la tele tomada, lo que tocas en el celular se abre allá.
        if (com.mochi.tube.enlace.Remoto.fase != com.mochi.tube.enlace.Remoto.Fase.LOCAL) { com.mochi.tube.enlace.Remoto.abrir(id, inicioMs, false); return }
        Reproductor.abrir(id, titulo, autor, thumb ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg", inicioMs = inicioMs)
        // Lo que agregaste desde un aviso con la app ya abierta (bajar la cortina no pasa por onStart).
        if (!Aparato.esTele) com.mochi.tube.avisos.Avisos.entregarCola(salvo = id)
        if (tab == Tab.SHORTS) tab = Tab.INICIO
        if (abrirHoja) videoAbierto = true
    }

    /** El siguiente desde el mini (⏭ o deslizar a la izquierda): suena el próximo y el mini se queda mini, como en Mochy. */
    private fun siguienteEnMini(v: Video) {
        if (v.kind != Video.Kind.VIDEO || v.shorts || v.id == null) { abrir(v); return }
        com.mochi.tube.data.Cola.alAbrir(v.id!!)
        abrirVideo(v.id!!, v.title, v.author, v.thumb, Enlaces.inicioDe(v), abrirHoja = videoAbierto)
    }

    private fun abrir(v: Video) {
        if (v.kind == Video.Kind.VIDEO && !v.shorts) com.mochi.tube.data.Cola.alAbrir(v.id)
        when (v.kind) {
            Video.Kind.VIDEO -> if (v.shorts) {
                // Un Short tocado en Inicio, Buscar o un canal se abre en la pestaña Shorts, primero en la lista.
                EstadoShorts.empezarCon(v); pila.clear(); videoAbierto = false; tab = Tab.SHORTS
            } else abrirVideo(v.id!!, v.title, v.author, v.thumb, Enlaces.inicioDe(v))
            // Con channelId abre el canal; si no lo trae (subidas de un canal suscrito), abre sus videos como lista.
            Video.Kind.CHANNEL -> {
                val id = v.channelId
                if (id != null) apilar(Destino.Canal(id, v.title)) else if (v.raw != null) apilar(Destino.Lista(v))
                videoAbierto = false
            }
            Video.Kind.PLAYLIST -> { apilar(Destino.Lista(v)); videoAbierto = false }
        }
    }

    // ---------- Pantalla completa y ventana flotante ----------

    /** La app giró la pantalla para la pantalla completa (botón): al salir vuelve a vertical con el reproductor abierto. */
    private var giroPorApp = false

    private fun ponerPantallaCompleta(on: Boolean) {
        // El teléfono ya estaba en horizontal (no lo giró la app): no hay lugar para el reproductor abierto, queda en el mini.
        if (!on && !giroPorApp && resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) videoAbierto = false
        giroPorApp = on && !Reproductor.vertical && resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        pantallaCompleta = on
        // Un video vertical se ve a pantalla completa sin girar el teléfono.
        requestedOrientation = if (on && !Reproductor.vertical) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        barrasDelSistema(on)
    }

    /** Esconde las barras en pantalla completa; al salir las vuelve a mostrar y devuelve el brillo al del sistema. */
    private fun barrasDelSistema(completa: Boolean) {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        if (completa) {
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            c.show(WindowInsetsCompat.Type.systemBars())
            // El gesto de brillo vale solo para la pantalla completa (como en YouTube).
            window.attributes = window.attributes.apply { screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
        }
    }

    // Los Shorts no van a ventana flotante (como en YouTube).
    private fun puedePip() = !Aparato.esTele && Ajustes.pipAlSalir && Reproductor.actual != null && Reproductor.reproduciendo && !Reproductor.esShort

    private fun paramsPip(auto: Boolean): PictureInPictureParams = PictureInPictureParams.Builder()
        .setAspectRatio(if (Reproductor.vertical) Rational(9, 16) else Rational(16, 9))
        .apply { if (Build.VERSION.SDK_INT >= 31) setAutoEnterEnabled(auto); if (Build.VERSION.SDK_INT >= 31) setSeamlessResizeEnabled(true) }
        .build()

    fun entrarPip() {
        if (Reproductor.actual == null) return
        runCatching { enterPictureInPictureMode(paramsPip(false)) }
    }

    /** Android 12+: entra solo al ir a Inicio (con el gesto queda más fluido). */
    private fun actualizarPipAutomatico() {
        if (Build.VERSION.SDK_INT >= 31) runCatching { setPictureInPictureParams(paramsPip(puedePip())) }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < 31 && puedePip()) entrarPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        enPip = isInPictureInPictureMode
        // Si cerraron la ventanita (la X), el video se pausa.
        if (!isInPictureInPictureMode && lifecycle.currentState == androidx.lifecycle.Lifecycle.State.CREATED) Reproductor.player?.pause()
    }

    private var salio by com.mochi.tube.data.Candado::salio

    override fun onStart() {
        super.onStart()
        com.mochi.tube.enlace.Dispositivos.visible(true)
        com.mochi.tube.musica.EnlaceMochy.visible(true)
        // Volver después de un rato trae cosas nuevas, como en YouTube.
        com.mochi.tube.data.Candado.mirar(Reproductor.reproduciendo)
        val fuera = if (salio == 0L) 0L else android.os.SystemClock.elapsedRealtime() - salio
        salio = 0L
        if (fuera > com.mochi.tube.data.Candado.RATO && !Reproductor.reproduciendo) scopeUi.launch { com.mochi.tube.ui.Cuentas.alVolver() }
        if (com.mochi.tube.data.Aparato.esTele) { if (fuera > 30 * 60_000L && Reproductor.actual == null && EstadoInicio.cargado) scopeUi.launch { EstadoInicio.cargar(true, conservar = true) }; return }
        com.mochi.tube.avisos.Avisos.entregarCola()
        if (fuera > 10 * 60_000L) EstadoShorts.renovar()
        if (fuera > 30 * 60_000L && EstadoInicio.cargado) scopeUi.launch { EstadoInicio.cargar(true, conservar = true) }
    }

    override fun onStop() {
        super.onStop()
        salio = android.os.SystemClock.elapsedRealtime()
        com.mochi.tube.enlace.Dispositivos.visible(false)
        com.mochi.tube.musica.EnlaceMochy.visible(false)
        // El chat en vivo no se sigue leyendo con la app de fondo (gasta datos); al volver se reconecta solo.
        if (!isInPictureInPictureMode) com.mochi.tube.data.ChatVivo.cerrar()
        // Sin «Segundo plano», al salir de la app (y sin ventana flotante) se pausa.
        // Los Shorts tampoco siguen sonando en segundo plano: son para mirar.
        // La música que manda el celular sí sigue con otra app adelante (se maneja desde él), pero no con la tele apagada.
        if (Reproductor.musica && Aparato.pantallaEncendida(this)) return
        // En la tele, salir de la app siempre pausa: nada queda sonando detrás de otra app.
        if ((Aparato.esTele || !Ajustes.segundoPlano || Reproductor.esShort) && !isInPictureInPictureMode) { Reproductor.sonar(false); com.mochi.tube.player.Sesion.cancelarCuenta() }
    }

    // ---------- Interfaz ----------

    @Composable
    private fun Contenido() {
        val scope = rememberCoroutineScope()
        val horizontal = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        LaunchedEffect(Reproductor.reproduciendo, Reproductor.actual, Ajustes.pipAlSalir, Reproductor.vertical, Reproductor.esShort) { actualizarPipAutomatico() }
        // Mientras suena un video la pantalla no se apaga (vertical, horizontal y ventana flotante).
        LaunchedEffect(Reproductor.reproduciendo) {
            if (Reproductor.reproduciendo) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        // Al salir de Shorts, el Short se cierra (como en YouTube); al entrar, se cierra el video abierto.
        LaunchedEffect(tab) {
            if (tab != Tab.SHORTS && Reproductor.esShort) Reproductor.cerrar()
            if (tab == Tab.SHORTS) videoAbierto = false
        }
        // Girar el teléfono con un video abierto lo pone en pantalla completa (y volver a vertical, lo saca).
        // También al abrir un video con el teléfono ya girado.
        LaunchedEffect(horizontal, _videoAbierto) {
            if (videoAbierto && Reproductor.actual != null && horizontal != pantallaCompleta) {
                pantallaCompleta = horizontal
                barrasDelSistema(horizontal)
            }
        }
        // Otro video (o ninguno): el chat del directo anterior se corta.
        LaunchedEffect(Reproductor.actual?.videoId) { if (com.mochi.tube.data.ChatVivo.videoId != Reproductor.actual?.videoId) com.mochi.tube.data.ChatVivo.cerrar() }
        // Se cerró el video (fin de la cola, error, «X»): la hoja vuelve a mini.
        LaunchedEffect(Reproductor.actual == null) { if (Reproductor.actual == null && videoAbierto) videoAbierto = false }
        // Antes del «return» de la ventana flotante: ahí vive la cuenta regresiva de «A continuación», así el
        // siguiente video arranca solo también en PiP.
        val datos = com.mochi.tube.ui.rememberDatosVideo(::abrir)
        if (enPip) {
            VistaVideo(Modifier.fillMaxSize(), controles = false)
            return
        }
        LaunchedEffect(buscarPendiente) {
            val q = buscarPendiente ?: return@LaunchedEffect
            buscarPendiente = null
            EstadoBuscar.texto = q; EstadoBuscar.buscado = q; EstadoBuscar.sugerencias = emptyList()
            EstadoBuscar.resultados = com.mochi.tube.ui.Pagina { Yt.buscar(q).let { f -> f.firstOrNull()?.copy(items = f.flatMap { it.items }) } }
        }
        BackHandler(videoAbierto || pila.isNotEmpty() || tab != Tab.INICIO || pantallaCompleta) {
            when {
                pantallaCompleta -> ponerPantallaCompleta(false)
                videoAbierto -> videoAbierto = false
                pila.isNotEmpty() -> pila.removeAt(pila.lastIndex)
                else -> tab = Tab.INICIO
            }
        }
        val guardados = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
        val densidad = LocalDensity.current
        val hayHoja = Reproductor.actual != null && !Reproductor.esShort && tab != Tab.SHORTS
        // En horizontal las pestañas van en un riel a la izquierda: el contenido empieza después del riel.
        val seguro = WindowInsets.displayCutout.union(WindowInsets.navigationBars).asPaddingValues()
        val izqSeguro = seguro.calculateStartPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)
        val derSeguro = seguro.calculateEndPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)
        Box(Modifier.fillMaxSize().borrosoDetras(LocalMotion.current.reduce).background(Pal.Bg)) {
            val destino = pila.lastOrNull()
            // Las páginas (canal, lista, ajustes) crecen desde la tarjeta que tocaste, con la de atrás achicada y oscura; volver con el dedo las
            // devuelve a su tarjeta. Entre pestañas se deslizan 1/8 de pantalla.
            val quieta = LocalMotion.current.reduce
            val resorte = com.mochi.tube.ui.resortePagina(LocalMotion.current)
            val clave: Any = destino ?: tab
            val paginas = remember { androidx.compose.animation.core.SeekableTransitionState(clave) }
            LaunchedEffect(clave) { if (quieta) paginas.snapTo(clave) else paginas.animateTo(clave) }
            androidx.activity.compose.PredictiveBackHandler(destino != null && !videoAbierto && !pantallaCompleta) { gesto ->
                val antes: Any = pila.getOrNull(pila.lastIndex - 1) ?: tab
                try {
                    // Con el dedo se ve una parte del camino; lo demás lo hace al soltar. (El resorte avanza casi todo al principio: por eso es poco.)
                    gesto.collect { if (!quieta) paginas.seekTo((it.progress * 0.13f).coerceIn(0f, 1f), antes) }
                    pila.removeLastOrNull()
                } catch (e: kotlinx.coroutines.CancellationException) { scope.launch { paginas.animateTo(pila.lastOrNull() ?: tab) }; throw e }
            }
            val cambio = androidx.compose.animation.core.rememberTransition(paginas, label = "pantalla")
            fun nivel(x: Any) = if (x is Destino) niveles[x] ?: 1 else 0
            cambio.AnimatedContent(transitionSpec = {
                (androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.KeepUntilTransitionsFinished)
                    .apply { targetContentZIndex = nivel(targetState).toFloat() }
            }, modifier = Modifier.fillMaxSize().detrasDeHojas(quieta).padding(start = if (horizontal) izqSeguro + EspacioRiel else 0.dp)) { d ->
                val p = transition.animateFloat({ resorte }, label = "pagina") { if (it == androidx.compose.animation.EnterExitState.Visible) 1f else 0f }
                val otra = if (d == cambio.targetState) cambio.currentState else cambio.targetState
                Box(when {
                    nivel(d) > nivel(otra) -> Modifier.fillMaxSize().paginaQueCrece(com.mochi.tube.ui.Expandir.origen(d.toString())) { p.value }.background(Pal.Bg)
                    nivel(d) < nivel(otra) -> Modifier.fillMaxSize().paginaDeAtras { p.value }
                    d is Tab && otra is Tab && d != otra -> Modifier.fillMaxSize().pestanaQueCorre(if (d.ordinal > otra.ordinal) 1 else -1, d == cambio.targetState) { p.value }
                    else -> Modifier.fillMaxSize()
                }.then(if (d == cambio.targetState) Modifier else Modifier.sinToques())) {
                // Cada pantalla guarda dónde estabas (al volver de una subpágina no salta arriba).
                guardados.SaveableStateProvider(d.toString()) {
                when (d) {
                    is Destino.Canal -> CanalScreen(d.id, d.titulo, ::abrir) { volverDe(d) }
                    is Destino.Lista -> ListaScreen(d.video.title, { Yt.abrirLista(d.video) }, ::abrir, partir = d.video.kind == Video.Kind.PLAYLIST, local = d.video.playlistId?.takeIf { com.mochi.tube.data.Locales.esLista(it) }) { volverDe(d) }
                    Destino.Historial -> ListaScreen("Historial", { Yt.historial() }, ::abrir) { volverDe(d) }
                    Destino.Avisos -> ListaScreen("Tus avisos", { com.mochi.tube.avisos.Avisos.fila() }, ::abrir, vacio = "Aquí quedan los últimos videos que te avisé.") { volverDe(d) }
                    Destino.Ajustes -> AjustesScreen({ apilar(Destino.Seccion(it)) }) { volverDe(d) }
                    is Destino.Seccion -> SeccionAjustesScreen(d.s, onVincular = { vincular = true }, onBack = { volverDe(d) }, onSeccion = { apilar(Destino.Seccion(it)) }, onAvisos = { apilar(Destino.Avisos) })
                    Tab.INICIO -> InicioScreen(::abrir, onBuscar = { tab = Tab.BUSCAR }, onCuenta = { tab = Tab.BIBLIO })
                    Tab.SHORTS -> ShortsScreen(onCanal = { id, n -> tab = Tab.INICIO; apilar(Destino.Canal(id, n)) })
                    Tab.SUBS -> SuscripcionesScreen(::abrir, onCuenta = { vincular = true })
                    Tab.BUSCAR -> BuscarScreen(::abrir, onCuenta = { tab = Tab.BIBLIO })
                    Tab.BIBLIO -> BibliotecaScreen(::abrir, onVincular = { vincular = true }, onHistorial = { apilar(Destino.Historial) }, onAjustes = { apilar(Destino.Ajustes) }, onAcerca = { apilar(Destino.Seccion(SeccionAjustes.ACERCA)) })
                }
                }
                }
            }
            // Degradado negro bajo la barra de estado: lo que pasa por debajo se oscurece (como en Mochy).
            Box(Modifier.fillMaxWidth().height(with(densidad) { WindowInsets.statusBars.getTop(densidad).toDp() } + 10.dp)
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.85f), 1f to Color.Transparent)))
            // En horizontal: riel vertical a la izquierda (se va hacia el costado al abrir la hoja).
            if (horizontal) RielNav(
                Tab.entries.map { com.mochi.tube.ui.PestanaNav(it.label, it.icon, it.lleno) },
                tab.ordinal,
                onElegir = { i -> pila.clear(); tab = Tab.entries[i] },
                onRepetir = { pila.clear() },
                modifier = Modifier.align(Alignment.CenterStart).padding(start = izqSeguro + 12.dp).graphicsLayer {
                    val p = if (hayHoja) hoja.p.value else 0f
                    translationX = -p * 140.dp.toPx()
                    alpha = 1f - (p * 1.6f).coerceIn(0f, 1f)
                },
            ) else
            // Barra de pestañas de Mochy: baja y se desvanece a medida que se abre la hoja.
            BarraNav(
                Tab.entries.map { com.mochi.tube.ui.PestanaNav(it.label, it.icon, it.lleno) },
                tab.ordinal,
                onElegir = { i -> pila.clear(); tab = Tab.entries[i] },
                onRepetir = { pila.clear() },
                onDobleToque = { i -> if (Tab.entries[i] == Tab.BUSCAR) EstadoBuscar.pedirFoco++ },
                translucida = tab == Tab.SHORTS && EstadoShorts.barraTranslucida,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().graphicsLayer {
                    val p = if (hayHoja) hoja.p.value else 0f
                    translationY = p * 140.dp.toPx()
                    alpha = 1f - (p * 1.6f).coerceIn(0f, 1f)
                },
            )
            // La hoja del reproductor: mini sobre la barra y, al abrir, toda la pantalla.
            androidx.compose.animation.AnimatedVisibility(hayHoja && datos != null,
                enter = slideInVertically(LocalMotion.current.intOffset()) { it / 4 } + fadeIn(), exit = slideOutVertically(LocalMotion.current.intOffset()) { it / 4 } + fadeOut()) {
                if (datos == null) return@AnimatedVisibility
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val inferior = WindowInsets.navigationBars.getBottom(densidad).toFloat()
                    val superior = WindowInsets.statusBars.getTop(densidad).toFloat()
                    val alto = constraints.maxHeight.toFloat()
                    val ancho = constraints.maxWidth.toFloat()
                    // Vertical: el mini va sobre la barra. Horizontal: flota abajo a la derecha (380 dp de ancho).
                    val miniArriba = if (horizontal) alto - inferior - with(densidad) { (16.dp + AltoBarra).toPx() }
                        else alto - inferior - with(densidad) { (AltoBarra + 16.dp + AltoBarra).toPx() }
                    val miniDer = if (horizontal) ancho - with(densidad) { (derSeguro + 24.dp).toPx() } else null
                    val miniIzq = miniDer?.let { it - with(densidad) { 380.dp.toPx() } }
                    var vista by remember { mutableStateOf<androidx.media3.ui.PlayerView?>(null) }
                    // Alto del video con la hoja abierta: 16:9, o más alto si el video es vertical (como en YouTube),
                    // hasta el 60 % de la pantalla. En horizontal queda en 16:9.
                    val alto169 = ancho * 9f / 16f
                    val altoVideo by androidx.compose.animation.core.animateFloatAsState(
                        maxOf(alto169, minOf(ancho / Reproductor.proporcion.coerceAtLeast(0.1f), alto * 0.6f)),
                        androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 400f), label = "altoVideo")
                    val siguiente = datos.siguiente
                    fun arrastrar(dy: Float) { val d = hoja.deltaDedo(dy); scopeUi.launch { hoja.arrastrar(d) } }
                    fun soltar(velLocal: Float) {
                        val vel = hoja.velocidadDedo(velLocal)
                        val cierra = hoja.cierraAlSoltar(vel)
                        hoja.marcar(!cierra); _videoAbierto = !cierra
                        scopeUi.launch { hoja.soltar(vel, !cierra) }
                    }
                    HojaReproductor(
                        hoja = hoja,
                        miniArriba = miniArriba,
                        arriba = superior,
                        miniIzq = miniIzq, miniDer = miniDer,
                        altoVideo = altoVideo,
                        onTocarMini = { videoAbierto = true },
                        onAbierta = { _videoAbierto = it },
                        onCerrarVideo = { Reproductor.cerrar() },
                        onSiguiente = siguiente?.let { v -> { siguienteEnMini(v) } },
                        fondo = { FondoReproductor(datos, vista) },
                        cuerpo = {
                            CuerpoVideo(
                                datos, altoArriba = with(densidad) { (superior + altoVideo).toDp() },
                                onOpen = ::abrir, onCanal = { id, n -> apilar(Destino.Canal(id, n)); videoAbierto = false },
                                onMinimizar = { videoAbierto = false },
                                onArrastreAbajo = ::arrastrar, onSoltarAbajo = ::soltar,
                                bajada = { (1f - hoja.p.value) * hoja.recorrido },
                            )
                        },
                        mini = { MiniContenido(siguiente?.let { v -> { siguienteEnMini(v) } }) },
                        video = if (pantallaCompleta) null else { {
                            val controles by remember { derivedStateOf { hoja.p.value > 0.97f } }
                            ZonaVideo(controles, ::ponerPantallaCompleta, { videoAbierto = false }, ::arrastrar, ::soltar, { vista = it },
                                onSiguiente = siguiente?.let { v -> { siguienteEnMini(v) } })
                        } },
                    )
                }
            }
        }
        if (pantallaCompleta && datos != null && Reproductor.actual != null) {
            VideoPantallaCompleta(datos, ::ponerPantallaCompleta, { ponerPantallaCompleta(false); videoAbierto = false },
                onSiguiente = datos.siguiente?.let { v -> { siguienteEnMini(v) } })
        }
        // La tele tomada desde el celular: su barrita va donde va el mini.
        val remoto = com.mochi.tube.enlace.Remoto
        LaunchedEffect(remoto.aviso) { remoto.aviso?.let { toast(this@MainActivity, it); remoto.aviso = null } }
        LaunchedEffect(com.mochi.tube.ui.aparatos.VerEnTele.conectar) {
            if (com.mochi.tube.ui.aparatos.VerEnTele.conectar) {
                com.mochi.tube.ui.aparatos.VerEnTele.conectar = false
                if (pantallaCompleta) ponerPantallaCompleta(false)
                videoAbierto = false; apilar(Destino.Seccion(SeccionAjustes.DISPOSITIVOS)); toast(this@MainActivity, "Primero conecta tu tele")
            }
        }
        com.mochi.tube.ui.MochiTemaCelular {
            Box(Modifier.fillMaxSize().borrosoDetras(LocalMotion.current.reduce)) {
                val abajo = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                    .padding(start = 24.dp, end = 24.dp, bottom = if (Reproductor.actual != null && !Reproductor.esShort) AltoBarra + AltoBarra + 32.dp else AltoBarra + 20.dp)
                com.mochi.tube.ui.aparatos.BarraRemota(abajo)
                com.mochi.tube.ui.AvisoDeshacer(abajo)
                com.mochi.tube.ui.OfrecerCola(::abrir)
            }
        }
        // Menú de toque largo en un video (Reproducir a continuación, Ver más tarde, Compartir, canal).
        MenuVideo(onOpen = ::abrir, onCanal = { id, n -> apilar(Destino.Canal(id, n)); videoAbierto = false })
        com.mochi.tube.ui.MochiTemaCelular { 
            com.mochi.tube.ui.HojasDeListas { (pila.lastOrNull() as? Destino.Lista)?.takeIf { com.mochi.tube.data.Locales.esLista(it.video.playlistId) }?.let { volverDe(it) } }
            com.mochi.tube.ui.VentanaCuentas({ vincular = true }) { moveTaskToBack(true) }
        }
        // Lo que se tocó afuera (un enlace, un aviso) espera a que se escriba la clave.
        LaunchedEffect(com.mochi.tube.data.Candado.cerrado) { if (!com.mochi.tube.data.Candado.cerrado) pendiente?.let { pendiente = null; manejar(it) } }
        if (vincular) VincularDialog(
            onListo = {
                vincular = false
                scope.launch {
                    toast(this@MainActivity, "¡Listo! Ya estás con tu cuenta"); com.mochi.tube.ui.Cuentas.recargar()
                }
            },
            onCerrar = { vincular = false },
        )
    }

}
