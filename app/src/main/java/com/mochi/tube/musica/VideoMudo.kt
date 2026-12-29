package com.mochi.tube.musica

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import com.mochi.tube.player.Fallas
import com.mochi.tube.player.Reproductor
import com.mochi.tube.ui.tele.EstadoTele
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * El video oficial, sin sonido, encima de la canción: lo que se escucha es siempre la del disco, sin los silencios ni el público del
 * video. Manda la canción: el video la sigue, se corta cuando ella termina y vuelve a empezar si es más corto. Es un segundo reproductor,
 * pero solo de imagen (el de la música no abre ninguna), y existe nada más mientras se está mirando.
 */
@OptIn(UnstableApi::class)
object VideoMudo {
    private lateinit var app: Context
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var trabajo: Job? = null

    /** El reproductor de la imagen, cuando ya tiene algo que mostrar. */
    var listo by mutableStateOf<ExoPlayer?>(null); private set
    private var player: ExoPlayer? = null

    fun init(context: Context) { app = context.applicationContext }

    fun cerrar() { trabajo?.cancel(); trabajo = null; soltar() }

    private fun soltar() { listo = null; player?.release(); player = null }

    /** Acompaña a la canción [c] con el video [id] hasta que se llame a [cerrar]. */
    fun abrir(c: Cancion, id: String) {
        cerrar()
        trabajo = alcance.launch {
            var intentos = 0
            while (isActive && intentos < 3) {
                // Con otra app adelante, o en otra parte de Mochi Tube, no se gasta en una imagen que nadie ve.
                while (!seMira() || Reproductor.cargando) delay(300)
                intentos++
                if (acompanar(c, id, conSabr = intentos < 2)) intentos = 0
                ensureActive()
                soltar()
                delay(1_000)
            }
            android.util.Log.i("MochiTube", "Video de la canción: queda la carátula")
        }
    }

    private fun seMira() = EnlaceMochy.aLaVista && EstadoTele.oyendo && Musica.actual != null

    /** true si se dejó de mirar (se retoma después); false si falló. */
    private suspend fun acompanar(c: Cancion, id: String, conSabr: Boolean): Boolean {
        val (fuente, subtitulos) = Reproductor.soloImagen(id, conSabr) ?: return false
        currentCoroutineContext().ensureActive() // se canceló mientras se pedía
        var fallo: PlaybackException? = null
        val p = ExoPlayer.Builder(app).setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(6_000, 15_000, 500, 1_500).build()).build()
        player = p
        p.volume = 0f
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .setMaxVideoSize(1920, 1080).setMaxVideoBitrate(6_000_000).setForceHighestSupportedBitrate(true).build()
        p.addListener(object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) { fallo = e; android.util.Log.w("MochiTube", "Video de la canción: ${Fallas.causa(e)}") }
            override fun onRenderedFirstFrame() { if (player === p) listo = p }
        })
        // Hay que mostrarlo para que llegue el primer cuadro: la pantalla lo pone detrás de la carátula hasta entonces.
        porMostrar = p
        var calce: List<Verso>? = null; var letra: List<Verso> = emptyList()
        fun lugar(): Long { val s = Reproductor.player?.currentPosition ?: 0; return calce?.let { Calce.enElVideo(letra, it, s) } ?: s }
        p.setMediaSource(fuente, lugar().coerceAtLeast(0)); p.prepare()
        val midiendo = alcance.launch { letra = Letras.de(c).orEmpty(); calce = Letras.calce(letra, subtitulos) }
        var trabado = 0; var saltos = 0; var parejo = 0
        var recien = true // recién saltó: el atraso con que quede dice cuánto demora en juntar datos
        var adelanto = 0L
        fun saltar(a: Long) { saltos++; parejo = 0; recien = true; trabado = 0; p.seekTo((a + adelanto).coerceAtLeast(0)) }
        try {
            while (fallo == null) {
                if (!seMira()) return true
                val m = Reproductor.player ?: return true
                // La canción se está cargando de nuevo: su posición todavía no dice nada.
                if (Reproductor.cargando) { p.playWhenReady = false; delay(400); continue }
                val dur = p.duration
                var meta = lugar()
                if (dur > 5_000 && meta > dur - 300) meta %= dur // más corto que la canción: vuelve a empezar
                val corre = p.currentPosition - meta.coerceAtLeast(0)
                var espera = false
                when (p.playbackState) {
                    Player.STATE_BUFFERING -> if (++trabado > 60) return false
                    Player.STATE_ENDED -> saltar(meta)
                    else -> {
                        trabado = 0
                        if (saltos > 8) return false // esta tele o este internet no le siguen el paso
                        when {
                            // Mientras juntaba datos la canción siguió: la próxima vez cae más adelante, y la espera ahí.
                            corre < -1_500 -> { if (recien) adelanto = (adelanto - corre + 500).coerceAtMost(8_000); saltar(meta) }
                            corre > 9_000 || (corre > 1_500 && !recien) -> saltar(meta)
                            corre > 400 -> espera = true
                            // Una diferencia chica se corrige apurando o frenando la imagen un poquito: no se nota.
                            else -> {
                                recien = false; if (++parejo > 25) saltos = 0
                                val v = if (abs(corre) < 90) 1f else (1f - corre / 4_000f).coerceIn(0.9f, 1.1f)
                                if (abs(p.playbackParameters.speed - v) > 0.01f) p.setPlaybackSpeed(v)
                            }
                        }
                    }
                }
                p.playWhenReady = m.isPlaying && meta >= 0 && !espera
                delay(if (espera) 100 else 400)
            }
            return false
        } finally { midiendo.cancel(); if (porMostrar === p) porMostrar = null }
    }

    /** El que se está preparando: la pantalla le presta dónde dibujar. */
    var porMostrar by mutableStateOf<ExoPlayer?>(null); private set
}
