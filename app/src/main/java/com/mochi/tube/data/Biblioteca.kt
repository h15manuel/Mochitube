package com.mochi.tube.data

import org.json.JSONArray
import org.json.JSONObject

/** Un video visto o guardado en una cuenta local. [cuando] es el último cambio y [fuera] que se sacó: así dos aparatos se ponen de acuerdo. */
data class VideoLocal(val id: String, val titulo: String, val autor: String, val durMs: Long = 0, val ms: Long = 0, val cuando: Long = 0, val fuera: Boolean = false) {
    fun aVideo() = Video(id, titulo, autor, "", "https://i.ytimg.com/vi/$id/hqdefault.jpg", durMs, null, live = false, upcoming = false, shorts = false,
        watched = if (durMs > 0) (ms * 100 / durMs).toInt().coerceIn(0, 100) else 0, channelId = null, playlistId = null, kind = Video.Kind.VIDEO, raw = null)
}

data class CanalLocal(val id: String, val nombre: String, val foto: String?, val cuando: Long = 0, val fuera: Boolean = false)

/** Una lista hecha en la app. [todos] trae también los que se sacaron. */
data class ListaLocal(val id: String, val nombre: String, val cuando: Long = 0, val fuera: Boolean = false, val todos: List<VideoLocal> = emptyList()) {
    /** «Ver más tarde» muestra primero lo último; las demás van en el orden en que se agregó. */
    val videos: List<VideoLocal> get() = todos.filter { !it.fuera }.let { l -> if (id == Biblioteca.LUEGO) l.sortedByDescending { it.cuando } else l.sortedBy { it.cuando } }
    fun tiene(v: String) = todos.any { it.id == v && !it.fuera }
    fun poner(v: VideoLocal, si: Boolean, ahora: Long): ListaLocal {
        val antes = todos.firstOrNull { it.id == v.id }
        if (!si && antes == null) return this
        return copy(todos = todos.filter { it.id != v.id } + (if (si) v else antes!!).copy(ms = 0, fuera = !si, cuando = Biblioteca.despues(antes?.cuando, ahora)))
    }
}

/** Lo que guarda una cuenta local. Dos copias de la misma cuenta se juntan con [mezclar]: en cada cosa manda el último cambio. */
data class Biblioteca(val vistos: List<VideoLocal> = emptyList(), val todosCanales: List<CanalLocal> = emptyList(), val todasListas: List<ListaLocal> = emptyList(),
                      /** Lo que no quiere ver y sus grupos de canales. */
                      val gustos: Gustos = Gustos()) {
    val canales: List<CanalLocal> get() = todosCanales.filter { !it.fuera }.sortedBy { it.nombre.lowercase() }
    /** «Ver más tarde» va siempre primero. */
    val listas: List<ListaLocal> get() = todasListas.filter { !it.fuera }.sortedWith(compareBy({ it.id != LUEGO }, { it.nombre.lowercase() }))
    fun lista(id: String) = todasListas.firstOrNull { it.id == id && !it.fuera }
    val luego: List<VideoLocal> get() = lista(LUEGO)?.videos.orEmpty()

    fun ver(v: VideoLocal, ahora: Long = System.currentTimeMillis()): Biblioteca {
        val antes = vistos.firstOrNull { it.id == v.id }
        // Sin nombre todavía (la ficha no llegó): se queda con el que ya tenía.
        val n = (if (v.titulo.isBlank() && antes != null) v.copy(titulo = antes.titulo, autor = antes.autor) else v).copy(cuando = despues(antes?.cuando, ahora))
        return copy(vistos = (listOf(n) + vistos.filter { it.id != v.id }).sortedByDescending { it.cuando }.take(TOPE_VISTOS))
    }

    /** Lo que se vio, sin lo que se sacó. [vistos] trae también las marcas, para que el otro aparato no lo devuelva. */
    val historial: List<VideoLocal> get() = vistos.filter { !it.fuera }

    /** Lo saca del historial: queda solo la marca, sin nombre ni minuto. Cuenta en el tope y no vence: así una versión vieja tampoco lo trae de vuelta. */
    fun sacarVisto(id: String, ahora: Long = System.currentTimeMillis()): Biblioteca {
        val antes = vistos.firstOrNull { it.id == id && !it.fuera } ?: return this
        return copy(vistos = (vistos.filter { it.id != id } + VideoLocal(id, "", "", cuando = despues(antes.cuando, ahora), fuera = true)).sortedByDescending { it.cuando }.take(TOPE_VISTOS))
    }

    /** Suma [otros] sin tocar lo que ya se ve. Uno que se había quitado vuelve con una hora posterior: si no, al sincronizar se iría otra vez. */
    fun sumarVistos(otros: List<VideoLocal>): Biblioteca {
        val aqui = vistos.associateBy { it.id }
        val vuelven = otros.filter { !it.fuera && aqui[it.id]?.fuera != false }.distinctBy { it.id }.map { v -> aqui[v.id]?.let { v.copy(cuando = despues(it.cuando, v.cuando)) } ?: v }
        val ids = vuelven.mapTo(hashSetOf()) { it.id }
        return copy(vistos = (vistos.filter { it.id !in ids } + vuelven).sortedByDescending { it.cuando }.take(TOPE_VISTOS))
    }

    fun seguir(c: CanalLocal, si: Boolean, ahora: Long = System.currentTimeMillis()): Biblioteca {
        val antes = todosCanales.firstOrNull { it.id == c.id }
        if (!si && antes == null) return this
        return copy(todosCanales = todosCanales.filter { it.id != c.id } + (if (si) c else antes!!).copy(fuera = !si, cuando = despues(antes?.cuando, ahora)))
    }

    fun guardar(v: VideoLocal, si: Boolean, ahora: Long = System.currentTimeMillis()) = poner(LUEGO, v, si, ahora)

    fun poner(lista: String, v: VideoLocal, si: Boolean, ahora: Long = System.currentTimeMillis()): Biblioteca {
        val l = lista(lista) ?: if (lista == LUEGO) ListaLocal(LUEGO, NOMBRE_LUEGO) else return this
        if (si && !l.tiene(v.id) && l.videos.size >= TOPE_EN_LISTA) return this
        return con(l.poner(v, si, ahora))
    }

    fun crearLista(id: String, nombre: String, ahora: Long = System.currentTimeMillis()) = if (listas.size >= TOPE_LISTAS) this else con(ListaLocal(id, nombre, ahora))
    fun renombrarLista(id: String, nombre: String, ahora: Long = System.currentTimeMillis()) = lista(id)?.takeIf { id != LUEGO }?.let { con(it.copy(nombre = nombre, cuando = despues(it.cuando, ahora))) } ?: this
    fun borrarLista(id: String, ahora: Long = System.currentTimeMillis()) = lista(id)?.takeIf { id != LUEGO }?.let { con(it.copy(fuera = true, cuando = despues(it.cuando, ahora), todos = emptyList())) } ?: this
    private fun con(l: ListaLocal) = copy(todasListas = todasListas.filter { it.id != l.id } + l)

    // ---------- Juntar dos copias ----------

    fun mezclar(o: Biblioteca, ahora: Long = System.currentTimeMillis()): Biblioteca = Biblioteca(
        juntar(vistos, o.vistos, { it.id }, { it.cuando }).sortedByDescending { it.cuando }.take(TOPE_VISTOS),
        juntar(todosCanales, o.todosCanales, { it.id }, { it.cuando }).filter { !it.fuera || it.cuando > ahora - MEMORIA }.sortedByDescending { it.cuando }.take(TOPE_CANALES),
        (todasListas + o.todasListas).groupBy { it.id }.map { (_, l) ->
            // El nombre y si se borró, del último cambio; los videos, uno por uno.
            val m = l.maxWith(compareBy({ it.cuando }, { it.fuera }, { it.nombre }))
            if (m.fuera) m.copy(todos = emptyList())
            else m.copy(todos = l.map { it.todos }.reduce { a, b -> juntar(a, b, { it.id }, { it.cuando }) }.filter { !it.fuera || it.cuando > ahora - MEMORIA }.sortedByDescending { it.cuando }.take(TOPE_EN_LISTA * 2))
        }.filter { !it.fuera || it.cuando > ahora - MEMORIA }.sortedByDescending { it.cuando }.take(TOPE_LISTAS * 2),
        gustos.mezclar(o.gustos, ahora),
    )

    /** Igual en dos aparatos si y solo si tienen lo mismo, sin importar el orden. Los [gustos] llevan la suya: una versión vieja no los conoce. */
    fun huella(): String {
        val t = buildList {
            vistos.forEach { add("v ${it.id} ${it.cuando} ${it.ms}") }
            todosCanales.forEach { add("c ${it.id} ${it.cuando} ${it.fuera}") }
            todasListas.forEach { l -> add("l ${l.id} ${l.cuando} ${l.fuera} ${l.nombre}"); l.todos.forEach { add("i ${l.id} ${it.id} ${it.cuando} ${it.fuera}") } }
        }.sorted().joinToString("\n")
        return java.security.MessageDigest.getInstance("SHA-256").digest(t.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    fun aJson(): JSONObject = JSONObject().put("v", 2).put("vistos", JSONArray(vistos.map(::deVideo)))
        .put("canales", JSONArray(todosCanales.map { JSONObject().put("id", it.id).put("n", it.nombre).put("f", it.foto ?: "").put("c", it.cuando).put("x", it.fuera) }))
        .put("listas", JSONArray(todasListas.map { JSONObject().put("id", it.id).put("n", it.nombre).put("c", it.cuando).put("x", it.fuera).put("i", JSONArray(it.todos.map(::deVideo))) }))
        .put("gustos", gustos.aJson())

    companion object {
        const val LUEGO = "local:luego"
        const val NOMBRE_LUEGO = "Ver más tarde"
        const val TOPE_VISTOS = 300
        const val TOPE_LISTAS = 30
        const val TOPE_EN_LISTA = 300
        private const val TOPE_CANALES = 1_000
        /** Cuánto se recuerda que algo se sacó, para que un aparato que estuvo apagado no lo traiga de vuelta. */
        internal const val MEMORIA = 180L * 24 * 3600_000
        private const val DIA = 24L * 3600_000

        /** Un cambio nuevo siempre gana al anterior, aunque el reloj del otro aparato esté adelantado. */
        internal fun despues(antes: Long?, ahora: Long) = maxOf(ahora, (antes ?: 0) + 1)

        private fun <T> juntar(a: List<T>, b: List<T>, id: (T) -> String, cuando: (T) -> Long): List<T> =
            (a + b).groupBy(id).map { (_, l) -> l.maxWith(compareBy({ cuando(it) }, { it.toString() })) }

        private fun deVideo(v: VideoLocal) = JSONObject().put("id", v.id).put("t", v.titulo).put("a", v.autor).put("d", v.durMs).put("m", v.ms).put("c", v.cuando).put("x", v.fuera)

        private val VIDEO = Regex("[A-Za-z0-9_-]{11}")
        private val CANAL = Regex("UC[A-Za-z0-9_-]{22}")
        private val LISTA = Regex("local:[A-Za-z0-9_-]{1,64}")
        private fun limpio(s: String, max: Int) = s.filter { !it.isISOControl() && it.category != CharCategory.FORMAT }.trim().take(max).trim()
        /** Igual en los dos aparatos: si uno guardara un espacio de más, se lo mandarían para siempre. */
        fun nombreDeLista(s: String) = limpio(s, 60)
        /** Las fotos de los canales vienen solo de Google: una dirección de otra parte no se pide. */
        private fun foto(u: String) = u.takeIf { runCatching { java.net.URI(it).let { x -> x.scheme == "https" && x.userInfo == null && FOTOS.any { h -> x.host.orEmpty().endsWith(h) } } }.getOrDefault(false) }
        private val FOTOS = listOf(".ggpht.com", ".googleusercontent.com", ".ytimg.com")

        /** Lee lo guardado o lo que manda el otro aparato. Todo se revisa: lo que no tiene forma de ser lo que dice, se salta. */
        fun leer(o: JSONObject, ahora: Long = System.currentTimeMillis()): Biblioteca {
            fun objetos(a: JSONArray?) = a?.let { x -> (0 until x.length()).mapNotNull { x.optJSONObject(it) } }.orEmpty()
            fun hora(j: JSONObject, i: Int) = if (j.has("c")) j.optLong("c").coerceIn(0, ahora + DIA) else ahora - 1_000L * i // lo de antes no traía hora: se conserva el orden
            fun videos(a: JSONArray?, tope: Int) = objetos(a).asSequence().filter { VIDEO.matches(it.optString("id")) }.take(tope).mapIndexed { i, j ->
                VideoLocal(j.optString("id"), limpio(j.optString("t"), 120), limpio(j.optString("a"), 60), j.optLong("d").coerceIn(0, 7 * DIA), j.optLong("m").coerceIn(0, 7 * DIA), hora(j, i), j.optBoolean("x"))
            }.toList().distinctBy { it.id }
            val viejo = videos(o.optJSONArray("luego"), TOPE_EN_LISTA)
            val listas = objetos(o.optJSONArray("listas")).filter { LISTA.matches(it.optString("id")) }.take(TOPE_LISTAS * 2).mapIndexed { i, j ->
                ListaLocal(j.optString("id"), nombreDeLista(j.optString("n")).ifEmpty { "Lista" }, hora(j, i), j.optBoolean("x") && j.optString("id") != LUEGO, videos(j.optJSONArray("i"), TOPE_EN_LISTA * 2))
            }.distinctBy { it.id }
            return Biblioteca(videos(o.optJSONArray("vistos"), TOPE_VISTOS),
                objetos(o.optJSONArray("canales")).filter { CANAL.matches(it.optString("id")) }.take(TOPE_CANALES).mapIndexed { i, j -> CanalLocal(j.optString("id"), limpio(j.optString("n"), 80), foto(j.optString("f")), hora(j, i), j.optBoolean("x")) }.distinctBy { it.id },
                if (viejo.isEmpty() || listas.any { it.id == LUEGO }) listas else listas + ListaLocal(LUEGO, NOMBRE_LUEGO, 0, false, viejo),
                Gustos.leer(o.optJSONObject("gustos"), ahora))
        }
    }
}
