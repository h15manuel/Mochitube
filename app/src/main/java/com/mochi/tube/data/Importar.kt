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
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger

/** Trae a una cuenta local una copia de lo que hay en una de YouTube. A la de YouTube no se le cambia nada. */
object Importar {
    data class Pedido(val canales: Boolean = true, val listas: Boolean = true, val historial: Boolean = true) { val algo get() = canales || listas || historial }
    /** [faltaron]: lo que YouTube no dejó leer. [recortes]: lo que se trajo solo en parte, por ser mucho. */
    data class Traido(val canales: Int, val listas: Int, val vistos: Int, val faltaron: List<String>, val recortes: List<String>)

    /** Lo que se está trayendo, o cómo terminó. Sigue aunque se cierre la hoja o, en la tele, aunque llegue un video del celular. */
    data class Marcha(val para: String, val texto: String, val lista: Boolean = false)
    var marcha by mutableStateOf<Marcha?>(null); private set
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun empezar(de: Yt.Youtube, a: Perfil, q: Pedido, antes: suspend () -> Unit, despues: suspend () -> Unit) {
        if (marcha?.lista == false) return
        marcha = Marcha(a.id, "Empezando…")
        alcance.launch {
            antes()
            val fin = intentar { kotlinx.coroutines.withTimeoutOrNull(6 * 60_000L) { traer(de, a, q) { marcha = Marcha(a.id, it) } } ?: error("tardó demasiado") }.fold({ r ->
                fun n(c: Int, uno: String, varios: String) = "$c ${if (c == 1) uno else varios}"
                listOfNotNull(if (q.canales) n(r.canales, "canal", "canales") else null, if (q.listas) n(r.listas, "lista", "listas") else null, if (q.historial) n(r.vistos, "video del historial", "videos del historial") else null).joinToString(", ", "Traje ", ".") +
                    (if (r.faltaron.isEmpty()) "" else " Quedaron fuera ${r.faltaron.joinToString(" y ")}: no tienen videos, ya no existen o YouTube no contestó. Si traes de nuevo, no se repite nada.") +
                    (if (r.recortes.isEmpty()) "" else r.recortes.joinToString(" ", " "))
            }, { "No pude leer tu cuenta de YouTube. Revisa el internet y prueba de nuevo." })
            marcha = Marcha(a.id, fin, lista = true)
            despues()
        }
    }
    fun visto() { if (marcha?.lista == true) marcha = null }

    private const val POR_LISTA = 300
    private const val TOPE_LISTAS = 25
    private const val DEL_HISTORIAL = 200

    private suspend fun traer(de: Yt.Youtube, a: Perfil, q: Pedido, avance: (String) -> Unit): Traido {
        val faltaron = mutableListOf<String>(); val recortes = mutableListOf<String>()
        var canales = emptyList<CanalLocal>(); var listas = emptyList<ListaLocal>(); var vistos = emptyList<VideoLocal>()
        Yt.conPrestada(de) {
            // Los canales al final: son cientos de preguntas seguidas, y después de eso YouTube deja de contestar lo demás por un rato.
            if (q.historial) { avance("Leyendo tu historial…"); intentar { vistos = vistos { recortes += "Del historial vinieron solo los videos más nuevos." } }.onFailure { faltaron += "el historial" } }
            if (q.listas) { avance("Leyendo tus listas…"); intentar { listas = listas(avance, { recortes += it }) { sinLeer -> if (sinLeer > 0) faltaron += if (sinLeer == 1) "una lista" else "$sinLeer listas" } }.onFailure { faltaron += "las listas" } }
            if (q.canales) { avance("Leyendo tus canales…"); intentar { canales = canales(avance) { n -> if (n > 0) faltaron += if (n == 1) "un canal" else "$n canales" } }.onFailure { faltaron += "los canales" } }
        }
        val sinLugar = Locales.importar(a, vistos, canales, listas)
        if (sinLugar > 0) recortes += if (sinLugar == 1) "Una lista no cupo: borra alguna y trae de nuevo." else "$sinLugar listas no cupieron: borra algunas y trae de nuevo."
        return Traido(canales.size, listas.size - sinLugar, vistos.size, faltaron, recortes)
    }

    /**
     * YouTube da los canales con su nombre y su foto, pero sin su id. Viene escondido en la llave con que se pide cada uno (ver [canalEn]); a los
     * que no, se les busca en los videos nuevos de las suscripciones y, al final, preguntando. Nunca cientos: después de eso YouTube deja de
     * contestar bien por un rato, también en la cuenta de siempre.
     */
    private suspend fun canales(avance: (String) -> Unit, sinLeer: (Int) -> Unit): List<CanalLocal> {
        val l = insistir { Yt.crudoCanales() }.items
        val ids = java.util.concurrent.ConcurrentHashMap<Int, String>()
        l.forEachIndexed { i, c -> (c.channelId ?: c.raw?.reloadPageKey?.let(::canalEn))?.let { ids[i] = it } }
        // Un mismo id en muchos no es de ninguno: sería el de la propia cuenta.
        ids.values.groupingBy { it }.eachCount().filterValues { it > 3 }.keys.forEach { malo -> ids.entries.removeAll { it.value == malo } }
        android.util.Log.i("MochiTube", "Traer: ${l.size} canales, ${ids.size} con su id a la vista")
        fun faltan() = l.indices.filter { !ids.containsKey(it) }
        if (faltan().isNotEmpty()) {
            val deQuien = HashMap<String, String>(); var f = intentar { Yt.crudoNovedades() }.getOrNull()
            for (n in 0 until 8) { f?.items?.forEach { v -> v.channelId?.let { deQuien[v.author.lowercase()] = it } } ?: break; f = intentar { Yt.seguir(f!!) }.getOrNull() }
            faltan().forEach { i -> deQuien[l[i].title.lowercase()]?.let { ids[i] = it } }
        }
        val van = AtomicInteger(); val porPreguntar = faltan().take(PREGUNTAS)
        if (porPreguntar.isNotEmpty()) coroutineScope {
            val turno = Semaphore(2)
            porPreguntar.map { i -> async { turno.withPermit {
                l[i].raw?.let { r -> intentar { Yt.abrirGrupo(r) }.getOrNull()?.items.orEmpty().firstNotNullOfOrNull { it.channelId } }?.let { ids[i] = it }
                avance("Canales: ${van.incrementAndGet()} de ${porPreguntar.size}"); delay(250)
            } } }.awaitAll()
        }
        sinLeer(faltan().size)
        return l.indices.mapNotNull { i -> ids[i]?.let { CanalLocal(it, l[i].title, l[i].thumb) } }.distinctBy { it.id }
    }

    /** Sin respuesta, una vez más; y si tampoco, es que no se pudo leer. */
    private suspend fun insistir(que: suspend () -> Fila?): Fila = que() ?: run { delay(3_000); que() } ?: error("sin respuesta")

    private const val PREGUNTAS = 60
    private val CANAL = Regex("UC[A-Za-z0-9_-]{22}")
    private val CODIGO = Regex("[A-Za-z0-9_%=+/-]{20,}")

    /** El id de un canal dentro de una llave de YouTube: son datos en base 64, a veces uno dentro de otro. Null si no hay uno solo. */
    internal fun canalEn(llave: String, vueltas: Int = 4): String? {
        if (vueltas == 0 || llave.length > 20_000) return null
        val t = runCatching { java.net.URLDecoder.decode(llave.replace("+", "%2B"), "UTF-8") }.getOrDefault(llave).trimEnd('=').replace('+', '-').replace('/', '_')
        val dentro = runCatching { String(java.util.Base64.getUrlDecoder().decode(t), Charsets.ISO_8859_1) }.getOrNull() ?: return null
        val vistos = CANAL.findAll(dentro).map { it.value }.toSet()
        if (vistos.isNotEmpty()) return vistos.singleOrNull()
        return CODIGO.findAll(dentro).mapNotNull { m ->
            // El largo que va delante de un texto puede parecer parte de él: se prueba también sin las primeras letras.
            (0..2).firstNotNullOfOrNull { n -> canalEn(m.value.drop(n), vueltas - 1) }
        }.toSet().singleOrNull()
    }

    /** Los «Mix» los arma YouTube solo y cambian cada vez: no son listas de nadie. */
    private fun esMix(v: Video) = v.playlistId.orEmpty().removePrefix("VL").startsWith("RD") || v.badge.equals("Mix", true)

    private suspend fun listas(avance: (String) -> Unit, recorte: (String) -> Unit, sinLeer: (Int) -> Unit): List<ListaLocal> {
        var malas = 0; val largas = mutableListOf<String>()
        // Con muchas, YouTube las da en varias páginas.
        var pagina: Fila? = insistir { Yt.crudoListas() }; val crudas = pagina!!.items.toMutableList()
        for (n in 0 until 4) { if (pagina?.raw?.nextPageKey.isNullOrBlank() || crudas.size > TOPE_LISTAS * 2) break; pagina = intentar { Yt.seguir(pagina!!) }.getOrNull(); pagina?.let { crudas += it.items } }
        val todas = crudas.distinctBy { it.playlistId ?: it.title }.filter { it.kind == Video.Kind.PLAYLIST && it.raw != null && !esMix(it) }
        val l = todas.take(TOPE_LISTAS)
        if (todas.size > l.size) recorte("De tus ${todas.size} listas, las primeras ${l.size}.")
        val ahora = System.currentTimeMillis()
        return l.mapIndexedNotNull { n, x ->
            avance("Listas: ${n + 1} de ${l.size}")
            suspend fun leer() = intentar { Yt.abrirGrupo(x.raw!!)?.let { f -> var larga = false; hasta(f, POR_LISTA) { larga = true }.also { if (larga) largas += x.title } } }.getOrNull()
            val videos = leer() ?: run { delay(2_000); leer() } ?: run { malas++; return@mapIndexedNotNull null }
            val luego = x.playlistId.orEmpty().removePrefix("VL") == "WL"
            // El id sale del de YouTube: traer dos veces no deja la lista repetida.
            val id = if (luego) Locales.LUEGO else "local:yt-" + (x.playlistId ?: return@mapIndexedNotNull null).filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(58)
            val orden = if (luego) videos.reversed() else videos
            ListaLocal(id, if (luego) Biblioteca.NOMBRE_LUEGO else Biblioteca.nombreDeLista(x.title).ifEmpty { "Lista" }, ahora, false, orden.mapIndexed { i, v -> v.copy(ms = 0, cuando = ahora - orden.size + i) })
        }.filter { it.todos.isNotEmpty() }.also { sinLeer(malas); if (largas.size == 1) recorte("«${largas[0]}» no vino completa.") else if (largas.isNotEmpty()) recorte("${largas.size} listas no vinieron completas (caben $POR_LISTA videos en cada una).") }
    }

    private suspend fun vistos(recorte: () -> Unit): List<VideoLocal> {
        // Van detrás de lo que ya se vio aquí: YouTube no dice a qué hora fue cada uno.
        val desde = System.currentTimeMillis() - 24 * 3600_000L
        return hasta(insistir { Yt.crudoHistorial() }, DEL_HISTORIAL, recorte).mapIndexed { i, v -> v.copy(cuando = desde - i * 1000L) }
    }

    /** Sigue pidiendo páginas hasta juntar [tope]. Si quedó algo sin traer, avisa con [recorte]. */
    private suspend fun hasta(primera: Fila?, tope: Int, recorte: () -> Unit): List<VideoLocal> {
        val l = LinkedHashMap<String, VideoLocal>(); var f = primera; var cortada = false
        while (f != null) {
            val antes = l.size
            f.items.forEach { v -> if (v.kind == Video.Kind.VIDEO && !v.shorts && !v.live && v.id != null) l.putIfAbsent(v.id, VideoLocal(v.id, v.title, v.author, v.durationMs, v.durationMs * v.watched.coerceIn(0, 100) / 100)) }
            if (l.size >= tope || l.size == antes || f.raw?.nextPageKey.isNullOrBlank()) break
            f = intentar { Yt.seguir(f!!) }.onFailure { cortada = true }.getOrNull()
        }
        if (cortada || l.size > tope || (l.size == tope && !f?.raw?.nextPageKey.isNullOrBlank())) recorte()
        return l.values.take(tope)
    }
}
