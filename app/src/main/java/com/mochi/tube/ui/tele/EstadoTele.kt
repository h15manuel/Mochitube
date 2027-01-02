package com.mochi.tube.ui.tele

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import com.mochi.diseno.AppIcons
import com.mochi.tube.data.Ajustes
import com.mochi.tube.data.Cola
import com.mochi.tube.data.Fila
import com.mochi.tube.data.Video
import com.mochi.tube.data.Yt
import com.mochi.tube.player.Reproductor
import com.mochi.tube.player.Sesion
import com.mochi.tube.ui.EstadoInicio
import com.mochi.tube.ui.EstadoShorts
import com.mochi.tube.ui.Pagina

/** Las secciones del menú de arriba. */
enum class TabTele(val nombre: String, val icono: ImageVector) {
    INICIO("Inicio", AppIcons.Home), SUBS("Suscripciones", AppIcons.Library), BUSCAR("Buscar", AppIcons.Search),
    TU("Tú", AppIcons.Video),
}

/** Páginas que se abren encima de una sección; Atrás las va sacando. */
sealed class PaginaTele {
    data class Canal(val id: String, val nombre: String) : PaginaTele()
    data class Lista(val video: Video) : PaginaTele()
    data class Seccion(val s: Yt.Seccion) : PaginaTele()
    data object Cuenta : PaginaTele()
    data object Ajustes : PaginaTele()
    data class Grupo(val g: GrupoAjustes) : PaginaTele()
}

/** Una fila de Inicio o de una búsqueda, que sigue cargando hacia la derecha. */
class FilaTele(val titulo: String, val pagina: Pagina)

/** Dónde está la persona dentro de la app en la tele. Vive fuera de las pantallas para volver siempre al mismo lugar. */
object EstadoTele {
    var tab by mutableStateOf(TabTele.INICIO)
    val pila = mutableStateListOf<PaginaTele>()
    /** El video ocupa la pantalla. En la tele no hay mini: salir del video lo cierra. */
    var viendo by mutableStateOf(false)
    /** La pantalla de la música que mandó el celular. Al salir de ella la música sigue. */
    var oyendo by mutableStateOf(false)
    /** El video o la música tapan la app. */
    val encima get() = viendo || oyendo
    /** Video del que se pidió el menú (OK mantenido). */
    var menu by mutableStateOf<Video?>(null)
    /** La tarjeta que se tocó: al volver del video, el foco cae ahí. */
    var volver: FocusRequester? = null
    /** Clave de esa tarjeta, y las de cada página abierta: con Atrás, la pantalla se rearma y el foco la busca por aquí. */
    var ultimaClave: String? = null
    private val origenes = ArrayDeque<String?>()
    var recuperar by mutableStateOf<String?>(null)

    fun entrar(p: PaginaTele) { origenes.addLast(ultimaClave); volver = null; pila.add(p) }
    fun atras(): Boolean {
        if (pila.isEmpty()) return false
        pila.removeAt(pila.lastIndex); volver = null; recuperar = origenes.removeLastOrNull()
        return true
    }
    fun irA(t: TabTele) { pila.clear(); origenes.clear(); recuperar = null; volver = null; tab = t }

    private var filasDe: List<Fila>? = null
    private var filas: List<FilaTele> = emptyList()
    /** Color de arriba: sale de la imagen principal de la pantalla. */
    var tinte by mutableStateOf(androidx.compose.ui.graphics.Color(com.mochi.diseno.deHsl(340f, 0.45f, 0.26f)))
    val secciones by lazy { Yt.Seccion.entries.map { s -> FilaTele(s.nombre, Pagina(recomienda = true) { Yt.seccion(s) }) } }
    fun seccion(s: Yt.Seccion) = secciones[s.ordinal]

    /** Las filas que YouTube arma para tu cuenta. */
    fun filasDeInicio(f: List<Fila>): List<FilaTele> {
        if (filasDe !== f) { filasDe = f; filas = aFilas(f, "Recomendados", sinFin = true, recomienda = true) }
        return filas
    }

    /** [sinFin]: la primera fila (la de Recomendados) no termina nunca; al acabarse pide un Inicio nuevo. */
    fun aFilas(f: List<Fila>, sinNombre: String, sinFin: Boolean = false, recomienda: Boolean = false): List<FilaTele> =
        f.filter { it.items.isNotEmpty() }.mapIndexed { i, x ->
            FilaTele(x.title.ifBlank { sinNombre }, Pagina(renovar = if (sinFin && i == 0) EstadoInicio::inicioNuevo else null, recomienda = recomienda) { x })
        }

    /**
     * Lo que hay al bajar mientras ves un video: lo que sigue, las demás filas de YouTube para ese video, más del canal y los
     * recomendados. Nada se repite de una fila a otra. Las dos últimas se piden recién cuando llegas a ellas.
     */
    fun filasDelVideo(id: String, sugeridas: List<Fila>, canal: String?): List<FilaTele> {
        val propias = juntar(sinRepetir(id, sugeridas))
        val ya = propias.flatMap { it.items }.mapTo(hashSetOf(id)) { clave(it) }
        fun nuevos(f: Fila?) = f?.let { x -> x.copy(items = x.items.filter { ya.add(clave(it)) }) }
        return propias.mapIndexed { i, f -> FilaTele(if (i == 0) "A continuación" else f.title, Pagina(recomienda = true) { f }) } +
            listOfNotNull(canal?.let { c -> FilaTele("Más de este canal", Pagina { nuevos(Yt.canal(c).firstOrNull { f -> f.items.any { it.kind == Video.Kind.VIDEO && !it.shorts } }) }) }) +
            FilaTele("Recomendados", Pagina(renovar = EstadoInicio::inicioNuevo, recomienda = true) { nuevos(EstadoInicio.inicioNuevo()) })
    }

    /**
     * YouTube manda lo sugerido en grupitos de 2 o 3 sin nombre: se juntan en dos filas llenas (la segunda sigue cargando). Los
     * grupos con nombre y suficientes videos quedan como fila propia.
     */
    internal fun juntar(filas: List<Fila>): List<Fila> {
        val (conNombre, sueltas) = filas.partition { it.title.isNotBlank() && it.items.size >= 4 }
        val todos = sueltas.flatMap { it.items }
        val corte = if (todos.size >= 16) 12 else todos.size
        return listOf(Fila("", todos.take(corte), if (corte == todos.size) sueltas.lastOrNull()?.raw else null)).filter { it.items.isNotEmpty() } + conNombre +
            listOf(Fila("También te puede gustar", todos.drop(corte), sueltas.lastOrNull()?.raw)).filter { it.items.isNotEmpty() }
    }

    /** Cada video una sola vez, en la primera fila donde aparece, y sin el que se está viendo. Las filas que quedan vacías se van. */
    internal fun sinRepetir(id: String, filas: List<Fila>): List<Fila> {
        val vistos = hashSetOf(id)
        return filas.map { f -> f.copy(items = f.items.filter { vistos.add(clave(it)) }) }.filter { it.items.isNotEmpty() }
    }

    private val paginas = HashMap<String, Pagina>()
    fun pagina(clave: String, pedir: suspend () -> Fila?): Pagina = paginas.getOrPut(clave) { Pagina(pedir = pedir) }
    fun olvidar(clave: String) { paginas.remove(clave) }
    fun olvidarListasLocales() { paginas.keys.removeAll { it.startsWith("lista:local:") } }

    /** Sube cada vez que el foco llega a la barra: la pantalla vuelve arriba. */
    var alaBarra by mutableStateOf(0)
    /** Hay contenido pasando por debajo de la barra: se oscurece. */
    var bajada by mutableStateOf(false)

    fun abrir(v: Video) {
        when (v.kind) {
            Video.Kind.VIDEO -> {
                val id = v.id ?: return
                if (v.shorts) return abrirShort(v)
                Sesion.abrir(v)
                viendo = true
            }
            // Las listas de Buscar llegan con pinta de canal («VL…»): se abren como lista, con «Seguir» y «Mezclar».
            Video.Kind.CHANNEL -> { val c = v.channelId; entrar(if (c?.startsWith("VL") == true) PaginaTele.Lista(v.copy(kind = Video.Kind.PLAYLIST, playlistId = c)) else if (c != null) PaginaTele.Canal(c, v.title) else PaginaTele.Lista(v)); viendo = false }
            Video.Kind.PLAYLIST -> { entrar(PaginaTele.Lista(v)); viendo = false }
        }
    }

    // ---------- Shorts: ↓ el que sigue, ↑ el anterior ----------

    /** Abre un Short; detrás van [siguientes] (los otros de su fila) y después los recomendados, sin final. */
    fun abrirShort(v: Video, siguientes: List<Video> = emptyList()) {
        EstadoShorts.renovar()
        EstadoShorts.empezarCon(v, siguientes)
        ponerShort(0)
        viendo = true
    }

    /** El Short que está a [paso] lugares del que suena, o null si todavía no hay. */
    fun shortA(paso: Int): Video? {
        val i = EstadoShorts.items.indexOfFirst { it.id == Reproductor.actual?.videoId }
        return if (i < 0) null else EstadoShorts.items.getOrNull(i + paso)
    }

    fun pasarShort(paso: Int): Boolean {
        val v = shortA(paso) ?: return false
        ponerShort(EstadoShorts.items.indexOf(v))
        return true
    }

    private fun ponerShort(i: Int) {
        val v = EstadoShorts.items.getOrNull(i) ?: return
        val id = v.id ?: return
        EstadoShorts.pagina = i
        Ajustes.vioShort(id)
        Cola.alAbrir(id)
        Reproductor.abrir(id, v.title, v.author, v.thumb, short = true)
    }

    /** Desde un enlace o desde otro aparato. */
    fun abrirEnlace(id: String, inicioMs: Long, short: Boolean) {
        if (short) return abrirShort(Video(id, "", "", "", "https://i.ytimg.com/vi/$id/hqdefault.jpg", 0L, null,
            live = false, upcoming = false, shorts = true, watched = 0, channelId = null, playlistId = null, kind = Video.Kind.VIDEO, raw = null))
        Cola.alAbrir(id)
        Reproductor.abrir(id, "", "", "https://i.ytimg.com/vi/$id/hqdefault.jpg", inicioMs = inicioMs)
        viendo = true
    }

    /** Hasta cuándo parte solo un video que llegó con la pantalla apagada (tiempo desde que prendió el aparato; 0 = nada espera). */
    var esperaPantalla = 0L

    fun buscar(texto: String) { cerrarVideo(); irA(TabTele.BUSCAR); BusquedaTele.buscar(texto) }

    fun cerrarVideo() { viendo = false; esperaPantalla = 0L; Reproductor.cerrar() }
}
