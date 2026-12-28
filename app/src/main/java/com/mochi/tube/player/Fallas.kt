package com.mochi.tube.player

import androidx.annotation.OptIn
import androidx.media3.common.util.Log
import androidx.media3.common.util.UnstableApi

/** Los registros dicen qué falló, nunca direcciones, ids ni mensajes de la red (nombran el servidor y las dos puntas). */
internal object Fallas {
    fun causa(e: Throwable?): String = com.mochi.sabr.parser.misc.Log.why(e)

    /** El reproductor de Android también escribe sus errores: los mismos, pero contados sin sus mensajes. */
    @OptIn(UnstableApi::class)
    fun callarReproductor() = Log.setLogger(object : Log.Logger {
        override fun d(tag: String, message: String, throwable: Throwable?) = Unit
        override fun i(tag: String, message: String, throwable: Throwable?) { android.util.Log.i(tag, texto(message, throwable)) }
        override fun w(tag: String, message: String, throwable: Throwable?) { android.util.Log.w(tag, texto(message, throwable)) }
        override fun e(tag: String, message: String, throwable: Throwable?) { android.util.Log.e(tag, texto(message, throwable)) }
        private fun texto(m: String, e: Throwable?) = if (e == null) m else "$m: ${causa(e)}"
    })
}
