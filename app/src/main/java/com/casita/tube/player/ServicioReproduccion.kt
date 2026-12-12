package com.casita.tube.player

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import android.os.Bundle
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.casita.tube.MainActivity

/**
 * Sesión de medios del reproductor: aviso con controles, pantalla de bloqueo, auriculares y seguir sonando con la
 * pantalla apagada. Media3 lo pasa a primer plano solo mientras suena.
 */
@OptIn(UnstableApi::class)
class ServicioReproduccion : MediaSessionService() {
    private companion object {
        val ATRAS = SessionCommand("com.casita.tube.ATRAS", Bundle.EMPTY)
        val ADELANTE = SessionCommand("com.casita.tube.ADELANTE", Bundle.EMPTY)
    }
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val abrir = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_VER, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // Aviso y pantalla de bloqueo: −10 s · play/pausa · +10 s (antes salía «anterior», que solo volvía al principio).
        // Los controles de Android 13+ solo muestran acciones propias de la sesión, no comandos del reproductor.
        val botones = listOf(
            CommandButton.Builder(CommandButton.ICON_SKIP_BACK_10).setSessionCommand(ATRAS)
                .setDisplayName("Atrasar 10 segundos").setSlots(CommandButton.SLOT_BACK).build(),
            CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_10).setSessionCommand(ADELANTE)
                .setDisplayName("Adelantar 10 segundos").setSlots(CommandButton.SLOT_FORWARD).build(),
        )
        session = MediaSession.Builder(this, Reproductor.asegurarPlayer()).setSessionActivity(abrir)
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult =
                    MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailableSessionCommands(MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon().add(ATRAS).add(ADELANTE).build())
                        .build()
                override fun onCustomCommand(session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle): ListenableFuture<SessionResult> {
                    when (customCommand.customAction) {
                        ATRAS.customAction -> session.player.seekBack()
                        ADELANTE.customAction -> session.player.seekForward()
                        else -> return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            })
            .setMediaButtonPreferences(botones).build()
        // Si se rearma el reproductor (otro buffer en Ajustes), la sesión pasa al nuevo.
        Reproductor.alCambiarPlayer = { p -> session?.player = p }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** Si cerrás la app desde Recientes con el video en pausa, se va todo; si está sonando, sigue (segundo plano). */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        Reproductor.alCambiarPlayer = null
        session?.run { release() }
        session = null
        super.onDestroy()
    }
}
