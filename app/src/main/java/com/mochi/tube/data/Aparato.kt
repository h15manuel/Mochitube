package com.mochi.tube.data

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration

/** Dónde corre la app. La misma APK sirve para el teléfono y para Android TV: se decide aquí y en ningún otro lado. */
object Aparato {
    /** Tele o TV Box (no depende del ancho: un teléfono acostado también es ancho). */
    var esTele = false; private set

    fun init(context: Context) {
        val modo = (context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager)?.currentModeType
        val pm = context.packageManager
        esTele = decidir(modo == Configuration.UI_MODE_TYPE_TELEVISION,
            pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK), pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN))
    }

    /** Hay TV Box que no dicen «soy tele»: sin pantalla táctil y con Leanback también cuentan. */
    fun decidir(modoTele: Boolean, leanback: Boolean, tactil: Boolean): Boolean = modoTele || (leanback && !tactil)
}
