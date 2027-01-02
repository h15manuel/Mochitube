package com.mochi.tube.player

import android.annotation.SuppressLint
import android.content.Context
import android.os.PowerManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mochi.tube.data.Ajustes
import com.mochi.tube.data.Cola
import com.mochi.tube.data.Enlaces
import com.mochi.tube.data.Ficha
import com.mochi.tube.data.Video
import com.mochi.tube.data.Yt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Qué suena y qué sigue. Es la única dueña de la ficha del video, del siguiente y de la cuenta de la reproducción
 * automática, y no depende de la pantalla: vale igual con la app de fondo, en el teléfono o en la tele. Las pantallas
 * solo la miran y le piden cosas. Todo corre en el hilo principal, que es donde vive el reproductor.
 */
object Sesion {
    /** Segundos de aviso antes de pasar solo al siguiente. */
    const val ESPERA = 5

    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pedido: Job? = null
    private var cuenta: Job? = null
    private var despierto: PowerManager.WakeLock? = null

    /** Ficha del video que suena (título, canal, sugeridos), o null mientras no llega. */
    var ficha by mutableStateOf<Ficha?>(null); private set
    /** YouTube no dio la ficha: la pantalla ofrece «Reintentar». */
    var fichaFallo by mutableStateOf(false); private set
    private var fichaDe: String? = null
    /** Segundos que faltan para pasar al siguiente, o null si no hay cuenta. */
    var falta by mutableStateOf<Int?>(null); private set
    /** Tocaste «Cancelar» en este video: no vuelve a contar hasta que se abra otro. */
    private var cancelado = false

    fun init(context: Context) {
        app = context.applicationContext
        Cola.alCambiar = ::revisar
    }

    /** El que sigue: lo que agregaste a la cola, el próximo de la lista o el primero de «A continuación». */
    val siguiente: Video?
        get() = if (Reproductor.musica) null else if (shortsTele()) com.mochi.tube.ui.tele.EstadoTele.shortA(1) else Reproductor.actual?.let { Enlaces.elegirSiguiente(it.videoId, Cola.agregados, Cola.videos, ficha?.suggestions.orEmpty().flatMap { f -> f.items }.filter(com.mochi.tube.data.MisGustos::pasa)) }

    /** En la tele, con un Short puesto, «siguiente» es el próximo Short (también si lo pide el celular). */
    private fun shortsTele() = com.mochi.tube.data.Aparato.esTele && Reproductor.esShort

    /** Nombre de la lista de la que sale el siguiente, o null si no viene de una lista. */
    val listaDelSiguiente: String?
        get() = Reproductor.actual?.let { a -> Cola.nombre.takeIf { Enlaces.siguienteEnCola(Cola.videos, a.videoId) != null } }

    // ---------- Pedidos ----------

    /** Abre un video normal desde cualquier parte, sin tocar la pantalla. */
    fun abrir(v: Video) {
        val id = v.id ?: return
        Cola.alAbrir(id)
        Reproductor.abrir(id, v.title, v.author, v.thumb ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg", inicioMs = Enlaces.inicioDe(v))
    }

    /** Pasa al siguiente. [desde]: el video que se quería saltar; si ya cambió, el pedido llegó tarde y no hace nada. */
    fun pasarAlSiguiente(desde: String? = null): Boolean {
        val a = Reproductor.actual ?: return false
        if (desde != null && desde != a.videoId) return false
        if (Reproductor.musica) return com.mochi.tube.musica.Musica.siguiente()
        if (shortsTele()) return com.mochi.tube.ui.tele.EstadoTele.pasarShort(1)
        abrir(siguiente ?: return false)
        return true
    }

    /** No se pudo mandar a la tele: el video sigue aquí y la reproducción automática vuelve a valer. */
    fun volverAContar() { cancelado = false; revisar() }

    fun cancelarCuenta() { cancelado = true; pararCuenta() }

    fun reintentarFicha() { Reproductor.actual?.let { pedirFicha(it.videoId) } }

    /** Me gusta o suscripción cambiados: la ficha guardada también, para que al reabrir no vuelva lo viejo. */
    fun cambiarFicha(videoId: String, cambio: (Ficha) -> Ficha) { if (fichaDe == videoId) ficha = ficha?.let(cambio) }

    /** Se siguió o se dejó un canal desde su página: el video abierto, si es suyo, también lo muestra. */
    fun cambiarCanal(canal: String, si: Boolean) { if (ficha?.channelId == canal) ficha = ficha?.copy(subscribed = si) }

    // ---------- Avisos del reproductor ----------

    internal fun alAbrir(videoId: String) {
        cancelado = false; pararCuenta()
        pedirFicha(videoId)
    }

    internal fun alCerrar() {
        pararCuenta(); pedido?.cancel()
        ficha = null; fichaDe = null; fichaFallo = false
    }

    private fun pedirFicha(videoId: String) {
        pedido?.cancel()
        if (fichaDe != videoId) { ficha = null; fichaDe = null }
        fichaFallo = false
        pedido = scope.launch {
            val f = try { Yt.ficha(videoId) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
            if (Reproductor.actual?.videoId != videoId) return@launch
            if (f == null) { fichaFallo = ficha == null; return@launch }
            ficha = f; fichaDe = videoId
            Reproductor.completarDatos(videoId, f.title, f.author)
            Reproductor.capitulos = Enlaces.capitulos(f.description.orEmpty())
            revisar()
        }
    }

    // ---------- Reproducción automática ----------

    private fun corresponde() = Reproductor.terminado && Ajustes.autoplay && !cancelado && !Reproductor.esShort &&
        !Reproductor.dormidoAlTerminar && siguiente != null

    /** Algo cambió (terminó, llegó la ficha, cambió la cola): empieza o corta la cuenta según corresponda. */
    internal fun revisar() {
        if (!corresponde()) { pararCuenta(); return }
        if (cuenta?.isActive == true) return
        mantenerDespierto()
        cuenta = scope.launch {
            for (s in ESPERA downTo 1) {
                falta = s
                delay(1000)
                if (!corresponde()) { falta = null; cuenta = null; soltar(); return@launch }
            }
            falta = null; cuenta = null
            mantenerDespierto() // alcanza para pedir el siguiente con la pantalla apagada; vence solo
            pasarAlSiguiente()
        }
    }

    private fun pararCuenta() { falta = null; val c = cuenta ?: return; cuenta = null; c.cancel(); soltar() }

    /** Con la pantalla apagada el procesador se duerme al terminar el video y la cuenta no avanzaría. Se suelta solo. */
    @SuppressLint("WakelockTimeout")
    private fun mantenerDespierto() {
        val w = despierto ?: (app.getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mochitube:siguiente").apply { setReferenceCounted(false) }.also { despierto = it }
        runCatching { w.acquire(20_000L) }
    }

    private fun soltar() { runCatching { despierto?.takeIf { it.isHeld }?.release() } }
}
