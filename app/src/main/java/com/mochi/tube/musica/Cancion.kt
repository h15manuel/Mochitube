package com.mochi.tube.musica

import org.json.JSONArray
import org.json.JSONObject

/** Una canción como la manda Mochy Music: lo justo para mostrarla y encontrarla en YouTube. */
data class Cancion(
    val id: String, val titulo: String, val artistas: List<Artista>, val segundos: Int, val mini: String?,
    val explicita: Boolean = false, val album: Album? = null,
) {
    data class Artista(val id: String?, val nombre: String)
    data class Album(val id: String, val titulo: String)

    val artista: String get() = artistas.joinToString(", ") { it.nombre }
    /** Si no es de YouTube, es un archivo del celular y lo manda él. */
    val deYoutube: Boolean get() = DE_YOUTUBE.matches(id)
    /** La carátula grande: Google la manda del tamaño que se le pida. */
    val caratula: String? get() = mini?.takeIf { it.startsWith("https://") }?.replace(TAMANO, "=w720-h720-l90-rj")

    fun aJson(): JSONObject = JSONObject().put("id", id).put("title", titulo).put("duration", segundos).put("thumbnailUrl", mini ?: JSONObject.NULL).put("explicit", explicita)
        .put("artists", JSONArray(artistas.map { JSONObject().put("id", it.id ?: JSONObject.NULL).put("name", it.nombre) }))
        .apply { album?.let { put("album", JSONObject().put("id", it.id).put("title", it.titulo)) } }

    companion object {
        private val DE_YOUTUBE = Regex("[A-Za-z0-9_-]{11}")
        private val TAMANO = Regex("=w\\d+-h\\d+.*$")

        private fun JSONObject.texto(k: String, tope: Int = 300): String? = if (isNull(k)) null else optString(k).filterNot { it.isISOControl() }.take(tope).takeIf { it.isNotBlank() && it != "null" }

        fun deJson(o: JSONObject): Cancion? {
            val id = o.texto("id", 1000)?.takeIf { x -> x.split('/', '\\').none { it == ".." || it == "." } } ?: return null
            val a = o.optJSONArray("artists")
            return Cancion(id, o.texto("title") ?: "Canción", (0 until minOf(a?.length() ?: 0, 12)).mapNotNull { i -> a?.optJSONObject(i)?.let { x -> x.texto("name")?.let { Artista(x.texto("id"), it) } } },
                o.optInt("duration", -1), o.texto("thumbnailUrl", 2000), o.optBoolean("explicit"),
                o.optJSONObject("album")?.let { x -> x.texto("title")?.let { Album(x.texto("id").orEmpty(), it) } })
        }

        fun lista(a: JSONArray?): List<Cancion> = (0 until minOf(a?.length() ?: 0, 5_000)).mapNotNull { a?.optJSONObject(it)?.let(::deJson) }
        fun aJson(l: List<Cancion>) = JSONArray(l.map { it.aJson() })
    }
}
