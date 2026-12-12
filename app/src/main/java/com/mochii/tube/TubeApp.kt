package com.mochii.tube

import android.app.Application
import com.mochii.tube.data.Ajustes
import com.mochii.tube.data.Imagenes
import com.mochii.tube.data.Yt
import com.mochii.tube.player.Reproductor

class TubeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Ajustes.init(this)
        Imagenes.init(this)
        Yt.init(this)
        Reproductor.init(this)
    }
}
