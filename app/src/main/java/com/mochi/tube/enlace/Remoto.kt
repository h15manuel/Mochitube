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
    private var pedidoEnCurso = ""
    /** Lo que se está mandando: si la tele no contesta, se enciende y se abre con esto. */
    @Volatile private var porAbrir: Orden.Abrir? = null
    private var despertado = ""
    /** El envío que la tele tiene guardado para cuando la prendan (no encendió sola). */
    private var esperaAlla = ""
    var encendiendo by mutableStateOf(false); private set
    private var rechazos = 0

    // ---------- Ver en la tele ----------

    /** Manda a [t] lo que suena aquí, desde el minuto en que va. Tocarlo dos veces seguidas no manda dos. */
    fun verEnTele(t: Vinculado) {
        if (fase == Fase.ENVIANDO && tele?.id == t.id) return
        val a = Reproductor.actual ?: return
        val r = Reproductor
        // Mientras un video carga, el reproductor todavía tiene el anterior: su minuto no sirve.
        val mio = r.player?.takeIf { it.currentMediaItem?.mediaId == a.videoId }
        val sonaba = r.reproduciendo || r.cargando || r.terminado
        val desdeCero = r.terminado || r.esShort || mio?.isCurrentMediaItemLive == true
        // Si ya había terminado, sigue el próximo (o el mismo desde el principio).
        val sigue = if (r.terminado) Sesion.siguiente else null
        val ms = if (desdeCero) 0 else mio?.currentPosition?.takeIf { it > 0 } ?: r.inicioPedido
        Sesion.cancelarCuenta()
        mandar(t, sigue?.id ?: a.videoId, ms, r.esShort && sigue == null, sonaba)
    }

    /** Un video cualquiera, directo a [t]. Si aquí suena otro, se calla cuando la tele confirma. */
    fun enviar(t: Vinculado, id: String, ms: Long) = mandar(t, id, ms, false, true)

    /** Estando con la tele, un video que tocas en el celular va a la tele. */
    fun abrir(id: String, ms: Long, short: Boolean) { tele?.let { mandar(it, id, ms, short, true) } }

    private fun mandar(t: Vinculado, id: String, ms: Long, short: Boolean, sonando: Boolean) {
        val nuevo = Orden.Abrir(Saludo.idNuevo(), id, ms, short, sonando, cola(id))
        if (fase == Fase.LOCAL || tele?.id != t.id) {
            // Cambiar de tele: la anterior se pausa, para que no queden sonando las dos.
            if (fase == Fase.ENVIANDO) cancelarAlla()
            if (fase != Fase.LOCAL) soltarEnPausa() else soltar()
            tele = t; fase = Fase.ENVIANDO; conectar(t)
        }
        envio?.cancel()
        ultimoAviso = android.os.SystemClock.uptimeMillis() // un pedido nuevo vuelve a dar plazo
        pedidoEnCurso = nuevo.pedido; porAbrir = nuevo
        val plazo = if (Dispositivos.control.permitido(t.id)) 100_000L else 30_000L // encenderla toma su tiempo
        envio = scope.launch {
            ordenes.trySend(nuevo)
            val ok = withTimeoutOrNull(plazo) {
                var r: String? = null
                while (r == null) {
                    val e = estado
                    if (e.pedido == nuevo.pedido && e.error.isNotEmpty()) r = e.error
                    else if (e.pedido == nuevo.pedido && e.id == id && e.listo && (e.sonando || !sonando)) r = ""
                    else delay(150)
                }
                r
            }
            encendiendo = false; porAbrir = null
            if (ok == "") {
                if (fase == Fase.ENVIANDO) {
                    // El celular siguió sonando mientras la tele cargaba: se empareja el minuto y recién ahora se calla.
                    val p = Reproductor.player
                    if (!short && sonando && !estado.vivo && Reproductor.actual?.videoId == id && p?.currentMediaItem?.mediaId == id && kotlin.math.abs(p.currentPosition - estado.ms) > 3_000)
                        ordenes.trySend(Orden.Ir(p.currentPosition))
                    // El temporizador se va con el video: con el celular dormido, aquí podría no cumplirse.
                    Reproductor.dormirA?.let { h -> ordenes.trySend(Orden.Dormir(if (h < 0) -1 else ((h - System.currentTimeMillis()) / 1000).toInt().coerceAtLeast(1))); Reproductor.dormir(null) }
                    Reproductor.cerrar()
                }
                fase = Fase.REMOTO
            } else {
                val espera = ok == null && esperaAlla == nuevo.pedido
                if (!espera) { ordenes.trySend(Orden.Cancelar(nuevo.pedido)); cancelarAlla() }
                aviso = if (espera) "El video quedó listo en la tele: parte cuando la prendas" else if (ok.isNullOrEmpty()) if (plazo > 30_000L) "La tele no respondió. Enciéndela y abre Mochi Tube" else "La tele no respondió. Abre Mochi Tube en la tele" else "En la tele: $ok"
                if (fase == Fase.ENVIANDO) { Sesion.volverAContar(); despuesDe { } }
            }
        }
    }

    /** El video ya se mandó por el control remoto y la tele puede estar dormida: la cancelación va por el mismo camino. */
    private fun cancelarAlla() {
        val t = tele ?: return; val p = pedidoEnCurso
        if (despertado != p) return
        esperaAlla = ""
        val host = Dispositivos.teles.firstOrNull { it.id == t.id }?.host ?: t.host ?: return
        scope.launch(Dispatchers.IO) { delay(1_500); runCatching { Dispositivos.control.cancelar(t.id, host, p) }.onFailure { android.util.Log.i("MochiTube", "No pude avisar la cancelación: ${it.javaClass.simpleName}") } }
    }

    /** Da un momento para que salga lo último que se pidió y suelta la tele. */
    private fun despuesDe(antes: () -> Unit) { antes(); val este = hilo; scope.launch { delay(400); if (hilo === este) soltar() } }

    /** Algo va a sonar en el celular (un Short): se cancela el envío o se pausa la tele, para que no suenen los dos. */
    fun sonaraAqui() {
        when (fase) {
            Fase.LOCAL -> {}
            Fase.ENVIANDO -> desconectar()
            Fase.REMOTO -> if (estado.sonando) pedir(Orden.Sonar(false))
        }
    }

    /** «Ver en este celular»: la tele queda en pausa y el celular vuelve a lo suyo. */
    fun soltarEnPausa() { pedir(Orden.Sonar(false)); envio?.cancel(); val cola = ordenes; val h = hilo; hilo = null; soltar(cerrarCola = false); scope.launch { delay(400); h?.cancel(); cola.close() } }

    private fun cola(id: String): List<EnCola> {
        val lista = Cola.videos.dropWhile { it.id != id }.drop(1)
        return (Cola.agregados + lista).filter { v -> v.id?.let(Mensajes::idValido) == true && v.id != id && !v.shorts && !v.live && !v.upcoming }
            .distinctBy { it.id }.take(Mensajes.MAX_COLA).map { EnCola(it.id!!, it.title, it.author) }
    }

    // ---------- Control ----------

    private fun pedir(o: Orden) { if (fase != Fase.LOCAL && !sinConexion) ordenes.trySend(o) }
    fun sonar(si: Boolean) = pedir(Orden.Sonar(si))
    fun alternar() = pedir(Orden.Sonar(!estado.sonando))
    fun ir(ms: Long) = pedir(Orden.Ir(ms.coerceAtLeast(0)))
    fun saltar(seg: Int) = ir(estado.ms + seg * 1000L)
    fun siguiente() { if (Mensajes.idValido(estado.id)) pedir(Orden.Siguiente(estado.id)) }
    fun volumen(n: Int) = pedir(Orden.Volumen(n.coerceIn(0, 100)))
    fun agregar(id: String, titulo: String, autor: String) = pedir(Orden.Agregar(EnCola(id, titulo, autor)))
    /** Escribir en el celular y que la tele lo busque. Con ella ya en la mano va por la misma conexión; si no, se la llama un momento. */
    fun buscar(t: Vinculado, texto: String) {
        val q = Mensajes.limpio(texto, 100).ifEmpty { return }
        if (fase == Fase.REMOTO && !sinConexion && estado.vista && tele?.id == t.id) { pedir(Orden.Buscar(q)); aviso = "Buscando «$q» en ${t.nombre}"; return }
        scope.launch { aviso = withContext(Dispatchers.IO) { Dispositivos.buscarEn(t, q) } ?: "Buscando «$q» en ${t.nombre}" }
    }

    /** Trae el video al celular: la tele se pausa y se cierra recién cuando aquí ya suena. */
    fun traer() {
        if (fase == Fase.ENVIANDO) { desconectar(); return } // todavía suena aquí: basta con cancelar el envío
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
            despuesDe { }
        }
    }

    /** Deja la tele como está y el celular vuelve a lo suyo. Si todavía se estaba enviando, se cancela en la tele. */
    fun desconectar() {
        envio?.cancel(); porAbrir = null; encendiendo = false
        if (fase == Fase.ENVIANDO) cancelarAlla()
        if (fase == Fase.ENVIANDO) despuesDe { ordenes.trySend(Orden.Cancelar(pedidoEnCurso)); fase = Fase.LOCAL } else soltar()
    }

    private fun soltar(cerrarCola: Boolean = true) {
        hilo?.cancel(); hilo = null; rechazos = 0
        if (cerrarCola) ordenes.close(); ordenes = Channel(Channel.UNLIMITED)
        fase = Fase.LOCAL; tele = null; estado = EstadoRemoto(); sinConexion = false; encendiendo = false; porAbrir = null
    }

    // ---------- Conexión ----------

    private fun conectar(t: Vinculado) {
        hilo?.cancel()
        val cola = ordenes
        ultimoAviso = android.os.SystemClock.uptimeMillis(); sinConexion = false
        hilo = scope.launch {
            var sinVerse = 0
            launch { while (true) { delay(1000); if (android.os.SystemClock.uptimeMillis() - ultimoAviso > 10_000) sinConexion = true
                // Cinco minutos sin saber de ella: se deja de insistir (gasta batería).
                if (fase == Fase.REMOTO && android.os.SystemClock.uptimeMillis() - ultimoAviso > 300_000) { aviso = "Se perdió la conexión con la tele"; soltar(); return@launch }
                // Apagada o en otra cosa por un minuto: el celular vuelve a lo suyo. Si no, lo próximo que abras aquí la encendería.
                if (fase == Fase.REMOTO && !sinConexion && !estado.vista) { if (++sinVerse >= 60) { aviso = "Ya no se ve Mochi Tube en la tele. Lo que abras ahora suena aquí"; soltar(); return@launch } } else sinVerse = 0 } }
            while (true) {
                val r = intentar { withContext(Dispatchers.IO) { conversar(t, cola) } }
                val e = r.exceptionOrNull()
                // Puede ser otro aparato en la dirección vieja de la tele: se insiste mientras el Wi-Fi avisa la nueva.
                if ((e is NoEsQuienDice || e is Rechazo) && ++rechazos >= 6) { aviso = "Esa tele ya no reconoce este celular. Conéctala de nuevo en Dispositivos"; envio?.cancel(); soltar(); return@launch }
                // Apagada o en otra app: si le diste permiso, se enciende y se abre Mochi Tube con el video. Una vez por envío.
                val v = porAbrir
                if (e is java.io.IOException && v != null && despertado != v.pedido && Dispositivos.control.permitido(t.id)) {
                    despertado = v.pedido; encendiendo = true
                    val host = Dispositivos.teles.firstOrNull { it.id == t.id }?.host ?: t.host
                    val sigue = { porAbrir?.pedido == v.pedido }
                    val quedo = if (host == null) null else intentar { withContext(Dispatchers.IO) { Dispositivos.control.encenderYAbrir(t.id, host, com.mochi.tube.data.Enlaces.paraVer(v.id, v.ms / 1000, v.pedido, v.short),
                        { Dispositivos.seVe(t) }, sigue) } }.getOrNull()
                    // El video queda esperando allá: al prenderla a mano, parte solo.
                    if (quedo == false && sigue()) esperaAlla = v.pedido
                    if (quedo != true && sigue()) aviso = if (quedo == false) "La tele no encendió. Préndela con su control y el video parte solo" else "No pude encender la tele. Préndela y abre Mochi Tube"
                }
                // Lo que se pidió sin conexión no se manda después: llegaría tarde y a destiempo. El video sí: es lo que se está esperando.
                if (fase == Fase.REMOTO || porAbrir != null) { while (cola.tryReceive().isSuccess) { /* se bota */ }; porAbrir?.let { cola.trySend(it) } }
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
                        withContext(Dispatchers.Main) { estado = e; ultimoAviso = android.os.SystemClock.uptimeMillis(); sinConexion = false; rechazos = 0 }
                    }
                } finally { manda.cancel(); cierra.cancel() }
            }
        }
    }
}
