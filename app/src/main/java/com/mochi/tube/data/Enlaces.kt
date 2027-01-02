package com.mochi.tube.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** Enlaces de YouTube y dónde empezar un video. Sin Android: se prueba con tests de JVM (EnlacesTest). */
object Enlaces {
    private val id = Regex("""(?:youtu\.be/|[?&]v=|/shorts/|/live/|/embed/|/v/)([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])""")
    private val tiempo = Regex("""[?&#](?:t|start)=([0-9hms]+)""")
    private val partes = Regex("""(\d+)([hms])""")

    /** Una canción de YouTube Music: en la tele suena como música, con su letra. */
    fun cancion(s: String): String? = if (s.length > 2_000) null else musica.matchEntire(s.trim())?.groupValues?.get(1)
    private val musica = Regex("""https://music\.youtube\.com/watch\?(?:[^#\s]*&)?v=([A-Za-z0-9_-]{11})(?:[&#]\S*)?""")

    /** youtu.be/ID, watch?v=ID, /shorts/ID, /live/ID, /embed/ID. Null si el texto no trae un video. */
    fun idDeVideo(s: String): String? = id.find(s)?.groupValues?.get(1)

    private val propio = Regex("""mochitube://ver/([A-Za-z0-9_-]{11})(?:\?t=(\d{1,5})(?:&p=([0-9a-f]{16}))?(&s=1)?)?""")
    private val cancela = Regex("""mochitube://cancelar/([0-9a-f]{16})""")

    /** Lo que trae un enlace propio. [pedido]: el envío del celular al que pertenece, para poder cancelarlo. */
    data class Propio(val id: String, val seg: Long, val pedido: String?, val short: Boolean)

    /** Enlace propio de la app, o null. Cualquiera puede mandarlo, así que no acepta nada más. */
    fun propio(s: String): Propio? = propio.matchEntire(s)?.groupValues?.let { g ->
        Propio(g[1], (g[2].toLongOrNull() ?: 0L).coerceAtMost(86_400), g[3].ifEmpty { null }, g[4].isNotEmpty())
    }
    fun paraVer(id: String, seg: Long, pedido: String, short: Boolean) = "mochitube://ver/$id?t=${seg.coerceIn(0, 86_400)}&p=$pedido" + if (short) "&s=1" else ""

    /** El envío que se cancela con este enlace, o null. */
    fun cancelado(s: String): String? = cancela.matchEntire(s)?.groupValues?.get(1)
    fun paraCancelar(pedido: String) = "mochitube://cancelar/$pedido"

    /** El enlace es de un Short (youtube.com/shorts/ID). */
    fun esShort(s: String): Boolean = Regex("""/shorts/[A-Za-z0-9_-]{11}(?![A-Za-z0-9_-])""").containsMatchIn(s)

    /** Segundo de `t=` / `start=` del enlace (`t=90`, `t=90s`, `t=1m30s`, `t=1h2m3s`); 0 si no tiene. */
    fun segundoInicial(s: String): Long {
        val v = tiempo.find(s)?.groupValues?.get(1) ?: return 0
        v.toLongOrNull()?.let { return it }
        return partes.findAll(v).sumOf { m ->
            val n = m.groupValues[1].toLong()
            when (m.groupValues[2]) { "h" -> n * 3600; "m" -> n * 60; else -> n }
        }
    }

    /**
     * Dónde seguir un video que ya empezaste (la barrita roja de YouTube): unos segundos antes de donde quedó. Si
     * casi lo terminaste (95 % o más) o el enlace trae su propio inicio, manda eso.
     */
    fun inicioDe(v: Video): Long {
        val propio = (v.raw?.startTimeSeconds ?: 0).toLong()
        if (propio > 0) return propio * 1000
        return inicioPorVisto(v.watched, v.durationMs, v.live)
    }

    fun inicioPorVisto(porcentaje: Int, duracionMs: Long, vivo: Boolean): Long {
        if (vivo || duracionMs <= 0 || porcentaje !in 1..94) return 0
        return (duracionMs * porcentaje / 100 - 5_000).coerceAtLeast(0)
    }

    /** El motor pone el texto tal cual dentro de un JSON: unas comillas lo romperían. */
    internal fun sinRomper(q: String) = q.filter { !it.isISOControl() }.trim().take(100).replace("\\", "\\\\").replace("\"", "\\\"")

    /** Un tramo tocable de una descripción: un tiempo («1:23» → ms) o un enlace. [desde]..[hasta] en el texto. */
    data class Tramo(val desde: Int, val hasta: Int, val ms: Long? = null, val url: String? = null)

    private val reTiempo = Regex("""(?<![\w:.])(?:(\d{1,2}):)?(\d{1,2}):(\d{2})(?![\w:])""")
    private val reUrl = Regex("""https?://[^\s<>"]+""")

    /** Tiempos y enlaces de una descripción de YouTube, en orden y sin superponerse. */
    fun tramos(texto: String): List<Tramo> {
        val urls = reUrl.findAll(texto).map { m ->
            val u = m.value.trimEnd('.', ',', ')', ']', ';', ':', '!', '?', '»', '"')
            Tramo(m.range.first, m.range.first + u.length, url = u)
        }.toList()
        val tiempos = reTiempo.findAll(texto).mapNotNull { m ->
            if (urls.any { m.range.first < it.hasta && m.range.last >= it.desde }) return@mapNotNull null
            val h = m.groupValues[1].toLongOrNull() ?: 0; val mi = m.groupValues[2].toLong(); val se = m.groupValues[3].toLong()
            if (se >= 60 || (m.groupValues[1].isNotEmpty() && mi >= 60)) return@mapNotNull null
            Tramo(m.range.first, m.range.last + 1, ms = ((h * 60 + mi) * 60 + se) * 1000)
        }.toList()
        return (urls + tiempos).sortedBy { it.desde }
    }

    data class Capitulo(val ms: Long, val titulo: String)

    /**
     * Capítulos como en YouTube: tiempos al principio de línea, el primero en 0:00, al menos 2 y en orden creciente.
     * El título es el resto de la línea (sin guiones ni separadores al principio). Si no cumple, lista vacía.
     */
    fun capitulos(descripcion: String): List<Capitulo> {
        val lista = descripcion.lines().mapNotNull { linea ->
            val l = linea.trim()
            val t = tramos(l).firstOrNull { it.ms != null && it.desde == 0 } ?: return@mapNotNull null
            Capitulo(t.ms!!, l.substring(t.hasta).trim().trimStart('-', '–', '—', '|', ':', '·', ' ').trim())
        }
        if (lista.size < 2 || lista.first().ms != 0L) return emptyList()
        if (lista.zipWithNext().any { (a, b) -> b.ms <= a.ms }) return emptyList()
        return lista
    }

    /** En las listas de la tele, YouTube separa con espacios anchos en vez de puntos. */
    private val SEPARA = Regex("[•·\\t\u2000-\u200B\u3000]+|[ \u00A0]{2,}")

    /** YouTube a veces pone «4K» donde va el canal. */
    fun esEtiqueta(p: String) = ETIQUETA.matches(p.trim())
    private val ETIQUETA = Regex("(4K|5K|8K|HDR|360°|VR180)", RegexOption.IGNORE_CASE)

    /** «Transmitido hace 2 h», «Se transmitió en vivo hace 2 h»: no cabía y se perdía justo el cuándo. */
    private val CUANDO = Regex("^(Transmitido|Emitido|Se transmitió en vivo|Emitió en directo) hace ", RegexOption.IGNORE_CASE)

    /**
     * Línea «canal · vistas · fecha» sin repetidos: el motor a veces mete las vistas dentro del autor
     * («Lofi Girl • 12K watching») y la info vuelve a traer lo mismo.
     */
    fun lineaInfo(vararg partes: String?): String {
        val vistos = mutableListOf<String>()
        partes.filterNotNull().flatMap { it.split(SEPARA) }.map { CUANDO.replaceFirst(it.trim(), "hace ") }.filter { it.isNotEmpty() }.forEach { p ->
            if (!esEtiqueta(p) && vistos.none { it.equals(p, ignoreCase = true) } && (vistos.isEmpty() || !p.startsWith("@"))) vistos += p // el @usuario repite al nombre
        }
        return vistos.joinToString(" · ")
    }

    /** Qué suena después de [actual]: lo que agregaste a la cola, el próximo de la lista o el primer sugerido normal. */
    fun elegirSiguiente(actual: String, agregados: List<Video>, lista: List<Video>, sugeridos: List<Video>): Video? =
        agregados.firstOrNull { it.id != actual }
            ?: siguienteEnCola(lista, actual)
            ?: sugeridos.firstOrNull { it.kind == Video.Kind.VIDEO && !it.shorts && !it.live && !it.upcoming && it.id != null && it.id != actual }

    /**
     * La calidad como la nombra YouTube. Un video más ancho que 16:9 viene recortado de alto (3840×2026 es 4K, no «2026p»)
     * y uno vertical se cuenta por su lado corto.
     */
    fun calidad(ancho: Int, alto: Int): Int {
        if (ancho <= 0 || alto <= 0) return maxOf(alto, 0)
        val lado = maxOf(minOf(ancho, alto), maxOf(ancho, alto) * 9 / 16)
        return listOf(144, 240, 360, 480, 720, 1080, 1440, 2160, 4320).minBy { kotlin.math.abs(it - lado) }
    }

    /** El que sigue a [actual] en una lista (cola): el próximo video normal después de él, o null. */
    fun siguienteEnCola(cola: List<Video>, actual: String): Video? {
        val i = cola.indexOfFirst { it.id == actual }
        if (i < 0) return null
        return cola.drop(i + 1).firstOrNull { it.kind == Video.Kind.VIDEO && !it.shorts && !it.live && !it.upcoming && it.id != null }
    }
}

/**
 * Cola de reproducción: la lista desde la que abriste el video (Ver más tarde, una lista, el historial). Al terminar,
 * la reproducción automática sigue con el próximo de la lista en vez de una sugerencia de YouTube.
 */
object Cola {
    /** Se avisa cada vez que cambia (la reproducción automática vuelve a mirar qué sigue). */
    internal var alCambiar: (() -> Unit)? = null

    var videos by androidx.compose.runtime.mutableStateOf<List<Video>>(emptyList()); private set
    var nombre: String = ""; private set
    private var recienPuesta = false

    /** La pone una lista justo antes de abrir un video de ella. */
    fun poner(nombre: String, videos: List<Video>) { this.nombre = nombre; this.videos = videos; recienPuesta = true }

    /** Lo que marcaste con «Reproducir a continuación» (va antes que la lista y las sugerencias). */
    var agregados by androidx.compose.runtime.mutableStateOf<List<Video>>(emptyList()); private set

    fun agregarSiguiente(v: Video) { agregados = listOf(v) + agregados.filter { it.id != v.id }; cambio() }
    fun agregarAlFinal(v: Video) { agregados = agregados.filter { it.id != v.id } + v; cambio() }
    fun quitar(id: String?) { agregados = agregados.filter { it.id != id }; cambio() }
    private fun cambio() { guardar(); alCambiar?.invoke() }

    // ---------- Lo agregado sobrevive a que se cierre la app, por cuenta y en este aparato ----------

    private var p: android.content.SharedPreferences? = null
    private var cuenta = ""
    /** Lo que quedó de la vez anterior: no suena solo, se ofrece ([ofrecer]). Sigue guardado hasta que la persona decida. */
    var pendientes by androidx.compose.runtime.mutableStateOf<List<Video>>(emptyList()); private set
    /** Ya se preguntó en esta sesión y se dejó para después. */
    var despues by androidx.compose.runtime.mutableStateOf(false)

    fun init(c: android.content.Context) { p = c.getSharedPreferences("cola", android.content.Context.MODE_PRIVATE); cuenta = Candado.llaveActiva; cargar() }
    private fun cargar() { pendientes = leer(p?.getString(cuenta, null)); despues = false }
    private fun guardar() {
        val l = (agregados + pendientes).distinctBy { it.id }
        p?.edit()?.apply { if (l.isEmpty()) remove(cuenta) else putString(cuenta, escribir(l)) }?.apply()
    }
    /** Ni lo agregado ni la lista de la que venía el video: lo de una cuenta no sigue sonando en otra. */
    internal fun soltarTodo() { agregados = emptyList(); videos = emptyList(); nombre = ""; recienPuesta = false }
    /** Cambió la cuenta puesta: la cola de una no pasa a la otra. */
    fun alCambiarCuenta(llave: String) { if (llave == cuenta || p == null) return; cuenta = llave; soltarTodo(); cargar(); alCambiar?.invoke() }
    fun olvidar(llave: String) { p?.edit()?.remove(llave)?.apply(); if (llave == cuenta) { soltarTodo(); pendientes = emptyList() } }
    /** La retoma: devuelve el primero para abrirlo; los demás quedan agregados. */
    fun seguir(): Video? { val l = pendientes; pendientes = emptyList(); agregados = (agregados + l.drop(1)).distinctBy { it.id }; cambio(); return l.firstOrNull() }
    fun vaciarPendientes() { pendientes = emptyList(); cambio() }

    private const val TOPE = 100
    private const val VENCE = 7L * 24 * 3600_000
    internal fun escribir(l: List<Video>, ahora: Long = System.currentTimeMillis()): String =
        org.json.JSONObject().put("c", ahora).put("v", org.json.JSONArray(l.filter { it.id != null }.take(TOPE).map { org.json.JSONObject().put("id", it.id).put("t", it.title.take(120)).put("a", it.author.take(60)).put("d", it.durationMs) })).toString()
    /** Vencida, dañada o con el reloj para atrás: no hay cola. */
    internal fun leer(s: String?, ahora: Long = System.currentTimeMillis()): List<Video> = runCatching {
        val o = org.json.JSONObject(s ?: return emptyList())
        if (ahora - o.getLong("c") !in 0..VENCE) return emptyList()
        val a = o.getJSONArray("v")
        (0 until minOf(a.length(), TOPE)).mapNotNull { a.optJSONObject(it) }.filter { Regex("[A-Za-z0-9_-]{11}").matches(it.optString("id")) }.distinctBy { it.optString("id") }
            .map { VideoLocal(it.optString("id"), it.optString("t"), it.optString("a"), it.optLong("d").coerceAtLeast(0)).aVideo() }
    }.getOrDefault(emptyList())

    /** Al abrir un video: si no vino de la lista ni es parte de ella (el próximo de la cola), la cola se vacía. */
    fun alAbrir(id: String?) {
        if (agregados.any { it.id == id }) { agregados = agregados.filter { it.id != id }; guardar() }
        if (!recienPuesta && videos.none { it.id == id }) { videos = emptyList(); nombre = "" }
        recienPuesta = false
    }
}
