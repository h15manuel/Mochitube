package com.mochi.tube.enlace

/**
 * En qué orden se enciende una tele. Algunas (TCL) no hacen caso de «despertar» cuando duermen: ahí la enciende la propia app al
 * recibir el video, y si tampoco, el botón de encendido, que en una tele prendida la apagaría. Por eso va al final, una sola vez, y
 * nunca si Mochi Tube ya contesta allá. Sin Android ni red: se prueba con tests.
 */
internal object Encendido {
    enum class Paso { DESPERTAR, ABRIR, BOTON }

    /**
     * [espera] atiende a la tele hasta que se cumplan esos milisegundos, se encienda o te arrepientas. Devuelve si quedó encendida.
     */
    fun encender(prendida: () -> Boolean, contesta: () -> Boolean, sigue: () -> Boolean, manda: (Paso) -> Unit, espera: (Int) -> Unit): Boolean {
        if (!sigue()) return prendida()
        if (prendida()) { manda(Paso.ABRIR); return true }
        manda(Paso.DESPERTAR); espera(2_500)
        if (!sigue()) return prendida()
        manda(Paso.ABRIR); espera(8_000)
        if (prendida() || !sigue()) return prendida()
        if (contesta()) return true // la app se ve allá: está encendida aunque diga que no
        espera(500) // preguntar tomó su rato: se lee lo último que haya dicho la tele, para no apagarla si recién encendió
        if (prendida() || !sigue()) return prendida()
        manda(Paso.BOTON); espera(6_000)
        if (!prendida() || !sigue()) return prendida()
        manda(Paso.ABRIR)
        return true
    }
}
