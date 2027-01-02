package com.mochi.tube.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mochi.tube.data.Yt

/** La lupa de la página de un canal: el mismo estado en el celular y en la tele. No se anota en las búsquedas recientes. */
class BuscarEnCanal(private val canal: String) {
    var abierta by mutableStateOf(false); private set
    var texto by mutableStateOf("")
    /** Lo que se encontró; null = todavía no se busca nada y se sigue viendo el canal. */
    var pagina by mutableStateOf<Pagina?>(null); private set
    var buscado = ""; private set

    fun abrir() { abierta = true }
    /** El canal queda como estaba: su sección y su lugar no se tocan. */
    fun cerrar() { abierta = false; texto = ""; buscado = ""; pagina = null }
    fun buscar() {
        val t = texto.trim(); if (t.isEmpty() || t == buscado && pagina?.error != true) return
        buscado = t; pagina = Pagina { Yt.buscarEnCanal(canal, t) }
    }

    companion object {
        private val abiertas = LinkedHashMap<String, BuscarEnCanal>()
        /** La de ese canal: si abres una lista desde los resultados y vuelves, siguen ahí. Salir del canal con Atrás la cierra antes. */
        fun de(canal: String): BuscarEnCanal = abiertas.getOrPut(canal) { BuscarEnCanal(canal) }.also { if (abiertas.size > 8) abiertas.remove(abiertas.keys.first { k -> k != canal }) }
    }
}
