package com.mochi.tube.musica

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.mochi.tube.MainActivity
import com.mochi.tube.R
import com.mochi.tube.player.Fallas

/** Mantiene a la tele escuchando a tus celulares con la app cerrada. No carga YouTube: eso pasa recién cuando llega una canción o un video. */
class ServicioMusica : Service() {
    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CANAL, "Tu celular en la tele", NotificationManager.IMPORTANCE_MIN))
        val n = NotificationCompat.Builder(this, CANAL).setSmallIcon(R.drawable.ic_aviso).setContentTitle("Lista para tu celular").setContentText("Puedes mandarle videos y música a esta tele")
            .setOngoing(true).setSilent(true).setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).build()
        val listo = runCatching { ServiceCompat.startForeground(this, 7, n, if (android.os.Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0) }
            .onFailure { android.util.Log.w("MochiTube", "Música: no se pudo quedar escuchando: ${Fallas.causa(it)}") }.isSuccess
        if (!listo) { stopSelf(); return START_NOT_STICKY }
        EnlaceMochy.escuchar(); com.mochi.tube.enlace.Dispositivos.volver()
        return START_STICKY
    }

    companion object {
        private const val CANAL = "mochy"
        fun prender(c: Context) { runCatching { androidx.core.content.ContextCompat.startForegroundService(c, Intent(c, ServicioMusica::class.java)) }.onFailure { android.util.Log.w("MochiTube", "Música: ${Fallas.causa(it)}") } }
        fun apagar(c: Context) { runCatching { c.stopService(Intent(c, ServicioMusica::class.java)) } }
    }
}

/** La tele se prendió: vuelve a escuchar. Está apagado de fábrica y se activa al vincular un celular (ver [EnlaceMochy.revisar]). */
class AlEncender : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { if (i.action == Intent.ACTION_BOOT_COMPLETED || i.action == Intent.ACTION_MY_PACKAGE_REPLACED) EnlaceMochy.revisar() }
}
