package com.mochi.tube

import android.app.Application
import com.mochi.tube.data.Ajustes
import com.mochi.tube.data.Aparato
import com.mochi.tube.data.Imagenes
import com.mochi.tube.data.Yt
import com.mochi.tube.player.Reproductor

class TubeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Aparato.init(this)
        Ajustes.init(this)
        Imagenes.init(this)
        Yt.init(this)
        Reproductor.init(this)
    }
}
