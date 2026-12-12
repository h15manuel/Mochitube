package com.mochii.tube.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * Avisa cuando vuelve internet: [vuelta] sube en uno y las pantallas que quedaron con «YouTube no responde ahora»
 * se recargan solas (antes había que tocar «Reintentar» aunque la conexión ya hubiera vuelto).
 */
object Red {
    var vuelta by mutableIntStateOf(0); private set
    private var iniciada = false
    private var sinRed = false

    fun iniciar(ctx: Context) {
        if (iniciada) return
        iniciada = true
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return
        val main = Handler(Looper.getMainLooper())
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { if (sinRed) { sinRed = false; main.post { vuelta++ } } }
                override fun onLost(network: Network) { sinRed = true }
                override fun onBlockedStatusChanged(network: Network, blocked: Boolean) {
                    if (blocked) sinRed = true else if (sinRed) { sinRed = false; main.post { vuelta++ } }
                }
            })
        }
    }
}
