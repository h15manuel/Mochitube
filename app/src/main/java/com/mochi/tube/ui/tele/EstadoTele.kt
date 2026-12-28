package com.mochi.tube.ui.tele

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import com.mochi.diseno.AppIcons
import com.mochi.tube.data.Cola
import com.mochi.tube.data.Fila
import com.mochi.tube.data.Video
import com.mochi.tube.data.Yt
import com.mochi.tube.player.Reproductor
import com.mochi.tube.player.Sesion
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
    val secciones by lazy { Yt.Seccion.entries.map { s -> FilaTele(s.nombre, Pagina { Yt.seccion(s) }) } }
    fun seccion(s: Yt.Seccion) = secciones[s.ordinal]

    /** Las filas que YouTube arma para tu cuenta. */
    fun filasDeInicio(f: List<Fila>): List<FilaTele> {
        if (filasDe !== f) { filasDe = f; filas = aFilas(f, "Recomendados") }
        return filas
    }

    fun aFilas(f: List<Fila>, sinNombre: String): List<FilaTele> =
        f.filter { it.items.isNotEmpty() }.map { x -> FilaTele(x.title.ifBlank { sinNombre }, Pagina { x }) }

    private val paginas = HashMap<String, Pagina>()
    fun pagina(clave: String, pedir: suspend () -> Fila?): Pagina = paginas.getOrPut(clave) { Pagina(pedir = pedir) }
    fun olvidar(clave: String) { paginas.remove(clave) }

    /** Sube cada vez que el foco llega a la barra: la pantalla vuelve arriba. */
    var alaBarra by mutableStateOf(0)
    /** Hay contenido pasando por debajo de la barra: se oscurece. */
    var bajada by mutableStateOf(false)

    fun abrir(v: Video) {
        when (v.kind) {
            Video.Kind.VIDEO -> {
                val id = v.id ?: return
                if (v.shorts) { Cola.alAbrir(id); Reproductor.abrir(id, v.title, v.author, v.thumb, short = true) } else Sesion.abrir(v)
                viendo = true
            }
            Video.Kind.CHANNEL -> { val c = v.channelId; entrar(if (c != null) PaginaTele.Canal(c, v.title) else PaginaTele.Lista(v)); viendo = false }
            Video.Kind.PLAYLIST -> { entrar(PaginaTele.Lista(v)); viendo = false }
        }
    }

    /** Desde un enlace o desde otro aparato. */
    fun abrirEnlace(id: String, inicioMs: Long, short: Boolean) {
        Cola.alAbrir(id)
        Reproductor.abrir(id, "", "", "https://i.ytimg.com/vi/$id/hqdefault.jpg", short = short, inicioMs = inicioMs)
        viendo = true
    }

    fun buscar(texto: String) { cerrarVideo(); irA(TabTele.BUSCAR); BusquedaTele.buscar(texto) }

    fun cerrarVideo() { viendo = false; Reproductor.cerrar() }
}
