package com.casita.tube

import android.app.Application
import com.casita.tube.data.Ajustes
import com.casita.tube.data.Imagenes
import com.casita.tube.data.Yt
import com.casita.tube.player.Reproductor

class TubeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Ajustes.init(this)
        Imagenes.init(this)
        Yt.init(this)
        Reproductor.init(this)
    }
}
