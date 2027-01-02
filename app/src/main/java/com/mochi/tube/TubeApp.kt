package com.mochi.tube

import android.app.Application
import com.mochi.tube.data.Ajustes
import com.mochi.tube.data.Aparato
import com.mochi.tube.data.Imagenes
import com.mochi.tube.data.Yt
import com.mochi.tube.player.Reproductor
import com.mochi.tube.player.Sesion

class TubeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        com.mochi.tube.player.Fallas.callarReproductor()
        Aparato.init(this)
        Ajustes.init(this)
        Imagenes.init(this)
        com.mochi.tube.data.Locales.init(this)
        com.mochi.tube.data.Candado.init(this); Ajustes.repartirBusquedas()
        com.mochi.tube.data.MisGustos.init(this)
        com.mochi.tube.data.Cola.init(this)
        com.mochi.tube.enlace.Sincro.init()
        Yt.init(this)
        Reproductor.init(this)
        Sesion.init(this)
        com.mochi.tube.enlace.Dispositivos.init(this)
        com.mochi.tube.enlace.ReceptorTele.init(this)
        com.mochi.tube.avisos.Avisos.init(this)
        com.mochi.tube.musica.Musica.init(this)
        com.mochi.tube.musica.EnlaceMochy.init(this)
    }
}
