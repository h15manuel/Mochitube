package com.mochi.tube.enlace

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mochi.tube.data.Cola
import com.mochi.tube.data.intentar
import com.mochi.tube.player.Reproductor
import com.mochi.tube.player.Sesion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * El celular como control de la tele. Mientras se envía, el celular sigue sonando; se calla solo cuando la tele confirma que
 * ese video partió. Después nunca suena solo: si se pierde la tele, ofrece seguir aquí.
 */
object Remoto {
    enum class Fase { LOCAL, ENVIANDO, REMOTO }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var fase by mutableStateOf(Fase.LOCAL); private set
    var tele by mutableStateOf<Vinculado?>(null); private set
    var estado by mutableStateOf(EstadoRemoto()); private set
    /** No llega nada de la tele hace 10 segundos. */
    var sinConexion by mutableStateOf(false); private set
    /** Lo que hay que contarle a la persona (se muestra una vez). */
    var aviso by mutableStateOf<String?>(null)

    private var hilo: Job? = null
    private var envio: Job? = null
    private var ordenes = Channel<Orden>(Channel.UNLIMITED)
    private var ultimoAviso = 0L

    // ---------- Ver en la tele ----------

    /** Manda a [t] lo que suena aquí, desde el minuto en que va. */
    fun verEnTele(t: Vinculado) {
        val a = Reproductor.actual ?: return
        val p = Reproductor.player
        val sonaba = Reproductor.reproduciendo || Reproductor.cargando
        val vivo = p?.isCurrentMediaItemLive == true
        // Si ya había terminado, sigue el próximo (o el mismo desde el principio).
        val sigue = if (Reproductor.terminado) Sesion.siguiente else null
        Sesion.cancelarCuenta()
        mandar(t, sigue?.id ?: a.videoId, if (vivo || Reproductor.terminado || Reproductor.esShort) 0 else p?.currentPosition ?: 0, Reproductor.esShort, sonaba || Reproductor.terminado, desdeAqui = true)
    }

    /** Estando con la tele, un video que tocas en el celular va a la tele. */
    fun abrir(id: String, ms: Long, short: Boolean) { tele?.let { mandar(it, id, ms, short, true, desdeAqui = false) } }

    private fun mandar(t: Vinculado, id: String, ms: Long, short: Boolean, sonando: Boolean, desdeAqui: Boolean) {
        val nuevo = Orden.Abrir(Saludo.idNuevo(), id, ms, short, sonando, cola(id))
        envio?.cancel()
        val antes = fase
        if (antes == Fase.LOCAL) { tele = t; fase = Fase.ENVIANDO; estado = EstadoRemoto(); conectar(t) }
        envio = scope.launch {
            ordenes.trySend(nuevo)
            val ok = withTimeoutOrNull(30_000) {
                while (true) {
                    val e = estado
                    if (e.pedido == nuevo.pedido && e.error.isNotEmpty()) return@withTimeoutOrNull e.error
                    if (e.pedido == nuevo.pedido && e.id == id && e.listo && (e.sonando || !sonando)) return@withTimeoutOrNull ""
                    delay(150)
                }
                @Suppress("UNREACHABLE_CODE") ""
            }
            if (ok == "") {
                if (desdeAqui) {
                    // El celular siguió sonando mientras la tele cargaba: se empareja el minuto.
                    val aqui = Reproductor.player?.currentPosition ?: 0
                    if (!short && !estado.vivo && Reproductor.actual?.videoId == id && kotlin.math.abs(aqui - estado.ms) > 3_000) ordenes.trySend(Orden.Ir(aqui))
                    Reproductor.cerrar()
                }
                fase = Fase.REMOTO
            } else {
                ordenes.trySend(Orden.Cancelar(nuevo.pedido))
                aviso = if (ok.isNullOrEmpty()) "La tele no respondió. ¿Está abierto Mochi Tube en la tele?" else "En la tele: $ok"
                if (antes == Fase.LOCAL) { delay(400); soltar() }
            }
        }
    }

    private fun cola(id: String): List<EnCola> {
        val lista = Cola.videos.dropWhile { it.id != id }.drop(1)
        return (Cola.agregados + lista).filter { v -> v.id?.let(Mensajes::idValido) == true && v.id != id && !v.shorts && !v.live && !v.upcoming }
            .distinctBy { it.id }.take(Mensajes.MAX_COLA).map { EnCola(it.id!!, it.title, it.author) }
    }

    // ---------- Control ----------

    private fun pedir(o: Orden) { if (fase != Fase.LOCAL && !sinConexion) ordenes.trySend(o) }
    fun alternar() = pedir(Orden.Sonar(!estado.sonando))
    fun ir(ms: Long) = pedir(Orden.Ir(ms.coerceAtLeast(0)))
    fun saltar(seg: Int) = ir(estado.ms + seg * 1000L)
    fun siguiente() { if (Mensajes.idValido(estado.id)) pedir(Orden.Siguiente(estado.id)) }
    fun volumen(n: Int) = pedir(Orden.Volumen(n.coerceIn(0, 100)))
    fun agregar(id: String, titulo: String, autor: String) = pedir(Orden.Agregar(EnCola(id, titulo, autor)))
    fun buscar(texto: String) = pedir(Orden.Buscar(texto))

    /** Trae el video al celular: la tele se pausa y se cierra recién cuando aquí ya suena. */
    fun traer() {
        val e = estado
        if (!Mensajes.idValido(e.id)) { desconectar(); return }
        envio?.cancel()
        val habia = !sinConexion
        pedir(Orden.Sonar(false))
        val thumb = "https://i.ytimg.com/vi/${e.id}/hqdefault.jpg"
        fase = Fase.LOCAL // lo que se abra desde ahora es aquí
        Reproductor.abrir(e.id, e.titulo, e.autor, thumb, inicioMs = if (e.vivo) 0 else e.ms)
        envio = scope.launch {
            val ok = withTimeoutOrNull(25_000) { while (!Reproductor.reproduciendo) { if (Reproductor.error != null) return@withTimeoutOrNull false; delay(200) }; true } == true
            if (ok) ordenes.trySend(Orden.Cerrar) else aviso = "No pude abrirlo aquí. En la tele quedó en pausa"
            if (ok && !habia) aviso = "No pude avisarle a la tele: puede que siga sonando"
            delay(400); soltar()
        }
    }

    /** Deja la tele como está y el celular vuelve a lo suyo. */
    fun desconectar() { envio?.cancel(); soltar() }

    private fun soltar() {
        hilo?.cancel(); hilo = null
        ordenes.close(); ordenes = Channel(Channel.UNLIMITED)
        fase = Fase.LOCAL; tele = null; estado = EstadoRemoto(); sinConexion = false
    }

    // ---------- Conexión ----------

    private fun conectar(t: Vinculado) {
        hilo?.cancel()
        val cola = ordenes
        ultimoAviso = System.currentTimeMillis(); sinConexion = false
        hilo = scope.launch {
            launch { while (true) { delay(1000); if (System.currentTimeMillis() - ultimoAviso > 10_000) sinConexion = true } }
            while (true) {
                val r = intentar { withContext(Dispatchers.IO) { conversar(t, cola) } }
                val e = r.exceptionOrNull()
                if (e is NoEsQuienDice || e is Rechazo) { aviso = "Esa tele ya no reconoce este celular. Conéctala de nuevo en Dispositivos"; envio?.cancel(); soltar(); return@launch }
                // Lo que se pidió sin conexión no se manda después: llegaría tarde y a destiempo.
                if (fase == Fase.REMOTO) while (cola.tryReceive().isSuccess) { /* se bota */ }
                delay(1500)
            }
        }
    }

    private suspend fun conversar(t: Vinculado, cola: Channel<Orden>) {
        Dispositivos.llamar(t).use { c ->
            c.canal.mandar(Mensajes.escribir(Orden.Hola))
            c.socket.soTimeout = 8_000 // la tele cuenta algo al menos cada 2 s
            kotlinx.coroutines.coroutineScope {
                // Leer del Wi-Fi no se entera de la cancelación: al soltar, se cierra la conexión.
                coroutineContext[Job]?.invokeOnCompletion { c.close() }
                val manda = launch {
                    while (true) { val o = withTimeoutOrNull(15_000) { cola.receive() } ?: Orden.Hola; c.canal.mandar(Mensajes.escribir(o)) }
                }
                val cierra = launch { try { kotlinx.coroutines.awaitCancellation() } finally { c.close() } }
                try {
                    while (true) {
                        val e = Mensajes.estado(c.canal.recibir())
                        withContext(Dispatchers.Main) { estado = e; ultimoAviso = System.currentTimeMillis(); sinConexion = false }
                    }
                } finally { manda.cancel(); cierra.cancel() }
            }
        }
    }
}
