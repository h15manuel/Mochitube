package com.mochi.tube.musica

import kotlin.random.Random

/** Las canciones que vienen y en qué orden. Sin nada de Android ni de pantalla, para poder probarla sola. */
class ColaMusica(private val suerte: Random = Random.Default) {
    var canciones: List<Cancion> = emptyList(); private set
    var indice = -1; private set
    var azar = false; private set
    /** 0 no repite, 1 la misma, 2 toda la cola (los números que usa Mochy Music). */
    var repetir = NO
    /** Los lugares de [canciones] en el orden en que van a sonar. */
    private var orden: List<Int> = emptyList()

    val actual: Cancion? get() = canciones.getOrNull(indice)
    private val lugar get() = orden.indexOf(indice)

    fun poner(l: List<Cancion>, desde: Int) {
        val i = desde.coerceIn(0, (l.size - 1).coerceAtLeast(0))
        // Si no cabe entera, se queda con las que rodean a la elegida.
        val corte = if (l.size <= TOPE) 0 else (i - 50).coerceIn(0, l.size - TOPE)
        canciones = l.drop(corte).take(TOPE)
        indice = if (canciones.isEmpty()) -1 else i - corte
        ordenar()
    }

    /** Llegaron los datos de la canción: mismo lugar, mismo orden. */
    fun cambiar(i: Int, c: Cancion) { if (i in canciones.indices) canciones = canciones.toMutableList().also { it[i] = c } }

    fun vaciar() { canciones = emptyList(); indice = -1; orden = emptyList() }

    fun cambiarAzar(si: Boolean) { if (azar != si) { azar = si; ordenar() } }

    private fun ordenar() {
        val todas = canciones.indices.toList()
        orden = if (!azar || indice < 0) todas else listOf(indice) + (todas - indice).shuffled(suerte)
    }

    /** Cuál sigue, o null si se acabó. [sola]: terminó la canción, nadie apretó «siguiente». */
    fun sigue(sola: Boolean): Int? = when {
        indice < 0 -> null
        sola && repetir == UNA -> indice
        else -> orden.getOrNull(lugar + 1) ?: if (repetir == TODAS) orden.firstOrNull() else null
    }

    fun antes(): Int? = if (indice < 0) null else orden.getOrNull(lugar - 1) ?: if (repetir == TODAS) orden.lastOrNull() else null

    fun ir(i: Int): Boolean { if (i !in canciones.indices) return false; indice = i; return true }

    fun proximas(cuantas: Int = TOPE): List<Int> = if (indice < 0) emptyList() else orden.drop(lugar + 1).take(cuantas)

    /** La cola en el orden en que suena, y dónde va: para devolvérsela al celular. */
    fun enOrden(): Pair<List<Cancion>, Int> = orden.map { canciones[it] } to lugar

    fun ponerDespues(l: List<Cancion>) = meter(l, indice + 1, lugar + 1)
    fun ponerAlFinal(l: List<Cancion>) = meter(l, canciones.size, orden.size)

    private fun meter(l: List<Cancion>, en: Int, enOrden: Int) {
        val nuevas = l.take((TOPE - canciones.size).coerceAtLeast(0))
        if (nuevas.isEmpty()) return
        if (indice < 0) { poner(nuevas, 0); return }
        canciones = canciones.take(en) + nuevas + canciones.drop(en)
        orden = orden.map { if (it >= en) it + nuevas.size else it }.let { o -> o.take(enOrden) + nuevas.indices.map { en + it } + o.drop(enOrden) }
        if (indice >= en) indice += nuevas.size
    }

    /** La que suena no se quita. */
    fun quitar(i: Int): Boolean {
        if (i !in canciones.indices || i == indice) return false
        canciones = canciones.filterIndexed { n, _ -> n != i }
        orden = orden.filter { it != i }.map { if (it > i) it - 1 else it }
        if (indice > i) indice--
        return true
    }

    companion object { const val TOPE = 500; const val NO = 0; const val UNA = 1; const val TODAS = 2 }
}
