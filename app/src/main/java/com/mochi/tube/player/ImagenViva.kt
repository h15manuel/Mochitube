package com.mochi.tube.player

/**
 * Vigila que la imagen avance. En algunas teles el decodificador se cuelga (sobre todo con 4K): el sonido sigue, el reproductor cree que todo va
 * bien y la imagen queda congelada para siempre. Sin nada de Android, para poder probarla sola.
 */
internal class ImagenViva {
    private var cuadros = -1
    private var desde = 0L
    private var posicion = 0L

    fun olvidar() { cuadros = -1 }

    /** Con el video sonando a la vista: [n] cuadros que han pasado, [pos] dónde va el sonido, [t] el reloj. True si lleva [LIMITE] sin moverse. */
    fun congelada(t: Long, n: Int, pos: Long): Boolean {
        if (n <= 0) { olvidar(); return false } // todavía no llega el primer cuadro: eso lo cuida la carga
        if (n != cuadros || pos < posicion) { cuadros = n; desde = t; posicion = pos; return false }
        // Que el sonido de verdad haya avanzado: si también está detenido, no es la imagen.
        return t - desde >= LIMITE && pos - posicion >= LIMITE / 2
    }

    companion object { const val LIMITE = 5_000L }
}
