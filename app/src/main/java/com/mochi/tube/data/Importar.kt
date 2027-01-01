package com.mochi.tube.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger

/** Trae a una cuenta local una copia de lo que hay en una de YouTube. A la de YouTube no se le cambia nada. */
object Importar {
    data class Pedido(val canales: Boolean = true, val listas: Boolean = true, val historial: Boolean = true) { val algo get() = canales || listas || historial }
    /** [faltaron]: lo que YouTube no dejó leer. */
    data class Traido(val canales: Int, val listas: Int, val vistos: Int, val faltaron: List<String>)

    /** Lo que se está trayendo, o cómo terminó. Sigue aunque se cierre la hoja o, en la tele, aunque llegue un video del celular. */
    data class Marcha(val para: String, val texto: String, val lista: Boolean = false)
    var marcha by mutableStateOf<Marcha?>(null); private set
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun empezar(de: Yt.Youtube, a: Perfil, q: Pedido, antes: suspend () -> Unit, despues: suspend () -> Unit) {
        if (marcha?.lista == false) return
        marcha = Marcha(a.id, "Empezando…")
        alcance.launch {
            antes()
            val fin = intentar { traer(de, a, q) { marcha = Marcha(a.id, it) } }.fold({ r ->
                fun n(c: Int, uno: String, varios: String) = "$c ${if (c == 1) uno else varios}"
                listOfNotNull(if (q.canales) n(r.canales, "canal", "canales") else null, if (q.listas) n(r.listas, "lista", "listas") else null, if (q.historial) n(r.vistos, "video del historial", "videos del historial") else null).joinToString(", ", "Traje ", ".") +
                    if (r.faltaron.isEmpty()) "" else " YouTube no dejó leer ${r.faltaron.joinToString(" ni ")}: prueba de nuevo más tarde."
            }, { "No pude leer tu cuenta de YouTube. Revisa el internet y prueba de nuevo." })
            marcha = Marcha(a.id, fin, lista = true)
            despues()
        }
    }
    fun visto() { if (marcha?.lista == true) marcha = null }

    private const val POR_LISTA = 300
    private const val TOPE_LISTAS = 25

    private suspend fun traer(de: Yt.Youtube, a: Perfil, q: Pedido, avance: (String) -> Unit): Traido {
        val faltaron = mutableListOf<String>()
        var canales = emptyList<CanalLocal>(); var listas = emptyList<ListaLocal>(); var vistos = emptyList<VideoLocal>()
        Yt.conPrestada(de) {
            if (q.canales) { avance("Leyendo tus canales…"); intentar { canales = canales(avance) }.onFailure { faltaron += "los canales" } }
            if (q.listas) { avance("Leyendo tus listas…"); intentar { listas = listas(avance) }.onFailure { faltaron += "las listas" } }
            if (q.historial) { avance("Leyendo tu historial…"); intentar { vistos = vistos() }.onFailure { faltaron += "el historial" } }
        }
        Locales.importar(a, vistos, canales, listas)
        return Traido(canales.size, listas.size, vistos.size, faltaron)
    }

    /** YouTube da los canales con su nombre y su foto, pero sin su id: se saca de su primer video. */
    private suspend fun canales(avance: (String) -> Unit): List<CanalLocal> = coroutineScope {
        val l = Yt.crudoCanales()?.items.orEmpty()
        val turno = Semaphore(4); val van = AtomicInteger()
        l.map { c -> async { turno.withPermit {
            val id = c.channelId ?: c.raw?.let { r ->
                val v = intentar { Yt.abrirGrupo(r) }.getOrNull()?.items.orEmpty()
                v.firstNotNullOfOrNull { it.channelId } ?: v.firstNotNullOfOrNull { it.id }?.let { x -> intentar { Yt.ficha(x) }.getOrNull()?.channelId }
            }
            val n = van.incrementAndGet(); if (n % 5 == 0 || n == l.size) avance("Canales: $n de ${l.size}")
            id?.let { CanalLocal(it, c.title, c.thumb) }
        } } }.awaitAll().filterNotNull().distinctBy { it.id }
    }

    private suspend fun listas(avance: (String) -> Unit): List<ListaLocal> {
        val l = Yt.crudoListas()?.items.orEmpty().filter { it.kind == Video.Kind.PLAYLIST && it.raw != null }.take(TOPE_LISTAS)
        val ahora = System.currentTimeMillis()
        return l.mapIndexedNotNull { n, x ->
            avance("Listas: ${n + 1} de ${l.size}")
            val videos = intentar { hasta(Yt.abrirGrupo(x.raw!!), POR_LISTA) }.getOrNull() ?: return@mapIndexedNotNull null
            val luego = x.playlistId.orEmpty().removePrefix("VL") == "WL"
            // El id sale del de YouTube: traer dos veces no deja la lista repetida.
            val id = if (luego) Locales.LUEGO else "local:yt-" + (x.playlistId ?: return@mapIndexedNotNull null).filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(58)
            val orden = if (luego) videos.reversed() else videos
            ListaLocal(id, if (luego) Biblioteca.NOMBRE_LUEGO else Biblioteca.nombreDeLista(x.title).ifEmpty { "Lista" }, ahora, false, orden.mapIndexed { i, v -> v.copy(ms = 0, cuando = ahora - orden.size + i) })
        }.filter { it.todos.isNotEmpty() }
    }

    private suspend fun vistos(): List<VideoLocal> {
        // Van detrás de lo que ya se vio aquí: YouTube no dice a qué hora fue cada uno.
        val desde = System.currentTimeMillis() - 24 * 3600_000L
        return hasta(Yt.crudoHistorial(), 200).mapIndexed { i, v -> v.copy(cuando = desde - i * 1000L) }
    }

    /** Sigue pidiendo páginas hasta juntar [tope]. */
    private suspend fun hasta(primera: Fila?, tope: Int): List<VideoLocal> {
        val l = LinkedHashMap<String, VideoLocal>(); var f = primera
        while (f != null) {
            val antes = l.size
            f.items.forEach { v -> if (v.kind == Video.Kind.VIDEO && !v.shorts && !v.live && v.id != null) l.putIfAbsent(v.id, VideoLocal(v.id, v.title, v.author, v.durationMs, v.durationMs * v.watched.coerceIn(0, 100) / 100)) }
            if (l.size >= tope || l.size == antes || f.raw?.nextPageKey.isNullOrBlank()) break
            f = intentar { Yt.seguir(f!!) }.getOrNull()
        }
        return l.values.take(tope)
    }
}
