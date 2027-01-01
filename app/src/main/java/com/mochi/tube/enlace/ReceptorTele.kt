package com.mochi.tube.enlace

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import com.mochi.tube.MainActivity
import com.mochi.tube.data.Aparato
import com.mochi.tube.data.Cola
import com.mochi.tube.data.Video
import com.mochi.tube.musica.Musica
import com.mochi.tube.player.Reproductor
import com.mochi.tube.player.Sesion
import com.mochi.tube.ui.tele.EstadoTele
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** La tele cumple lo que pide un celular conectado. Todo pasa al hilo principal, de a una orden; gana la última. */
@SuppressLint("StaticFieldLeak")
object ReceptorTele {
    private lateinit var app: Context
    /** El último envío que se aceptó: va en el estado para que quien lo mandó sepa que es el suyo. */
    private var pedido = ""
    /** [pedido] llegó por el enlace que enciende la tele: cuando el celular se conecte falta su cola, no el video. */
    private var porEnlace = false
    private var cancelado = ""

    /** Un envío que llegó por enlace. false = ya lo cancelaron. */
    fun llegoPorEnlace(p: String): Boolean { if (p == cancelado) return false; pedido = p; porEnlace = true; return true }

    /** Cancelar vale aunque la tele duerma: lo que estaba esperando ya no parte. */
    fun cancelar(p: String) {
        cancelado = p
        if (p != pedido) return
        EstadoTele.esperaPantalla = 0L; Reproductor.sonar(false); Sesion.cancelarCuenta()
    }

    fun init(context: Context) { app = context.applicationContext }

    private val seVe get() = Dispositivos.aLaVista && Aparato.pantallaEncendida(app)

    /** Atiende a un celular hasta que se va; [cortar] cierra la conexión. Devuelve true si pidió desconectarse para siempre. */
    internal suspend fun conversar(canal: Canal, primero: Orden, cortar: () -> Unit): Boolean = coroutineScope {
        var aparece: kotlinx.coroutines.Job? = null
        val avisos = launch(Dispatchers.IO) {
            var ultimo: EstadoRemoto? = null; var hace = 0
            while (isActive) {
                val e = withContext(Dispatchers.Main) { estado() }
                // Al tiro si cambió algo; si solo avanzó el video, cada segundo; y siempre algo cada dos segundos.
                val igual = ultimo?.copy(ms = e.ms) == e
                if (!igual || hace >= if (e.sonando) 2 else 4) { try { canal.mandar(Mensajes.escribir(e)) } catch (x: java.io.IOException) { return@launch }; ultimo = e; hace = 0 }
                hace++; delay(500)
            }
        }
        try {
            var orden = primero
            var desde = System.nanoTime(); var cuantas = 0
            while (true) {
                if (orden == Orden.Chao) return@coroutineScope true
                if (withContext(Dispatchers.Main) { cumplir(orden) }) {
                    // Si no logra ponerse adelante, se corta: el celular la enciende por el otro camino.
                    aparece?.cancel()
                    aparece = launch { delay(8_000); if (!seVe) { android.util.Log.i("MochiTube", "No pude poner Mochi Tube adelante"); cortar() } }
                }
                orden = Mensajes.orden(canal.recibir())
                // Un celular de verdad no manda más de 20 órdenes por segundo.
                val ya = System.nanoTime()
                if (ya - desde > 1_000_000_000L) { desde = ya; cuantas = 0 }
                if (++cuantas > 20) throw java.io.IOException("demasiadas órdenes")
            }
            @Suppress("UNREACHABLE_CODE") false
        } finally { avisos.cancel(); aparece?.cancel() }
    }

    /** Pone Mochi Tube adelante (encendiendo la pantalla si hace falta). Lo que se abrió parte recién cuando se ve. */
    private fun ponerAdelante(sonando: Boolean) {
        Reproductor.sonar(false)
        EstadoTele.esperaPantalla = if (sonando) android.os.SystemClock.elapsedRealtime() + 60_000L else 0L
        Musica.despertar() // también saca el protector de pantalla
        runCatching { app.startActivity(Intent(app, MainActivity::class.java).putExtra(MainActivity.EXTRA_ADELANTE, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Trae Mochi Tube a la vista para preguntarle algo a la persona. false = no se pudo. */
    internal suspend fun mostrarse(): Boolean {
        withContext(Dispatchers.Main) {
            if (seVe) return@withContext
            if (!Musica.puedeAbrirse()) return@withContext
            Musica.despertar()
            runCatching { app.startActivity(Intent(app, MainActivity::class.java).putExtra(MainActivity.EXTRA_ADELANTE, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        repeat(32) { if (seVe) return true; delay(250) }
        return seVe
    }

    /** Devuelve true si tuvo que ponerse adelante: falta ver que lo logre. */
    private fun cumplir(o: Orden): Boolean {
        val r = Reproductor
        val atras = !seVe
        // Sin permiso para ponerse adelante, el video no se bota en silencio: se corta, y el celular la enciende y lo abre de nuevo.
        if (o is Orden.Abrir && atras && !Musica.puedeAbrirse()) throw java.io.IOException("la tele no está a la vista")
        // Nada empieza a sonar detrás de otra app: «Seguir» desde el celular trae el video adelante, y lo demás no hace nada.
        if (atras && o == Orden.Sonar(true) && r.actual != null && !r.musica && Musica.puedeAbrirse()) { ponerAdelante(true); return true }
        if (atras && (o is Orden.Buscar || o == Orden.Sonar(true) || o is Orden.Siguiente)) return false
        when (o) {
            is Orden.Abrir -> {
                if (o.pedido == cancelado) return false
                // El mismo envío repetido: nada, salvo que la vez anterior no haya logrado ponerse adelante.
                if (o.pedido == pedido && !porEnlace) { if (!atras) return false; ponerAdelante(o.sonando); return true }
                val yaPartio = o.pedido == pedido
                pedido = o.pedido; porEnlace = false; EstadoTele.esperaPantalla = 0L
                val mismo = r.actual?.videoId == o.id && r.error == null
                if (o.cola.isNotEmpty()) Cola.poner("Desde tu celular", listOf(video(EnCola(o.id, "", ""))) + o.cola.filter { it.id != o.id }.map(::video))
                EstadoTele.abrirEnlace(o.id, o.ms, o.short)
                if (mismo && !yaPartio) r.player?.takeIf { !it.isCurrentMediaItemLive }?.seekTo(o.ms)
                if (atras) { ponerAdelante(o.sonando); return true }
                r.sonar(o.sonando)
            }
            is Orden.Cancelar -> cancelar(o.pedido)
            is Orden.Sonar -> { if (!o.si) EstadoTele.esperaPantalla = 0L; r.sonar(o.si) } // pausar también frena lo que iba a partir solo
            is Orden.Ir -> r.player?.takeIf { it.duration > 0 && !it.isCurrentMediaItemLive }?.let { it.seekTo(o.ms.coerceAtMost(it.duration)) }
            is Orden.Siguiente -> Sesion.pasarAlSiguiente(o.desde)
            is Orden.Volumen -> audio().let { a -> a.setStreamVolume(AudioManager.STREAM_MUSIC, o.nivel * a.getStreamMaxVolume(AudioManager.STREAM_MUSIC) / 100, AudioManager.FLAG_SHOW_UI) }
            is Orden.Agregar -> if (Cola.agregados.size < 100) Cola.agregarAlFinal(video(o.video))
            is Orden.Buscar -> EstadoTele.buscar(o.texto)
            is Orden.Dormir -> r.dormirEn(if (o.seg < 0) -1L else if (o.seg == 0) null else o.seg * 1000L)
            Orden.Cerrar -> EstadoTele.cerrarVideo()
            is Orden.Cuenta -> throw java.io.IOException("va en su propia conexión")
            Orden.Hola, Orden.Chao -> {}
        }
        return false
    }

    private fun audio() = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private fun video(v: EnCola) = Video(v.id, v.titulo, v.autor, "", "https://i.ytimg.com/vi/${v.id}/hqdefault.jpg", 0L, null,
        live = false, upcoming = false, shorts = false, watched = 0, channelId = null, playlistId = null, kind = Video.Kind.VIDEO, raw = null)

    private fun estado(): EstadoRemoto {
        val r = Reproductor; val p = r.player; val a = r.actual
        val m = audio()
        val vol = m.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / m.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        if (a == null) return EstadoRemoto(volumen = vol, vista = seVe)
        // Mientras carga, el reproductor todavía tiene el video anterior: su minuto no es de este.
        val mio = p?.currentMediaItem?.mediaId == a.videoId
        return EstadoRemoto(
            pedido, a.videoId, Sesion.ficha?.title ?: a.title, Sesion.ficha?.author ?: a.author, if (mio) p?.currentPosition?.coerceAtLeast(0) ?: 0 else r.inicioPedido, if (mio) p?.duration?.coerceAtLeast(0) ?: 0 else 0,
            r.reproduciendo, !r.cargando && p?.playbackState == androidx.media3.common.Player.STATE_READY, p?.isCurrentMediaItemLive == true, r.error.orEmpty(), vol, Sesion.siguiente?.title.orEmpty(), seVe,
        )
    }
}
