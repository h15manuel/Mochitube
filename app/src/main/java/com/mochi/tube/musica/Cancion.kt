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

    /** La chica, para las listas: la de un video se pide en el tamaño que no trae franjas negras. */
    val miniatura: String? get() = mini?.takeIf { it.startsWith("https://") }?.replace(CON_FRANJAS, "/mqdefault.jpg")

    fun aJson(): JSONObject = JSONObject().put("id", id).put("title", titulo).put("duration", segundos).put("thumbnailUrl", mini ?: JSONObject.NULL).put("explicit", explicita)
        .put("artists", JSONArray(artistas.map { JSONObject().put("id", it.id ?: JSONObject.NULL).put("name", it.nombre) }))
        .apply { album?.let { put("album", JSONObject().put("id", it.id).put("title", it.titulo)) } }

    /** El cambio como lo espera Mochy Music. Van también los datos de la canción: si no la tenía (una de la radio), así la puede guardar. */
    fun cambioDeGusto(si: Boolean, ahora: Long): JSONObject {
        val quienes = artistas.filter { !it.id.isNullOrEmpty() }
        val filas = JSONObject()
            .put("song", JSONArray().put(JSONObject().put("id", id).put("title", titulo).put("duration", segundos).put("thumbnailUrl", mini ?: JSONObject.NULL).put("explicit", explicita)
                .put("albumId", album?.id?.ifEmpty { null } ?: JSONObject.NULL).put("albumName", album?.titulo ?: JSONObject.NULL).put("liked", false).put("totalPlayTime", 0).put("isLocal", false)
                .put("lyricsOffset", 0).put("romanizeLyrics", true).put("isDownloaded", false).put("isUploaded", false).put("isVideo", false)))
            .put("artist", JSONArray(quienes.map { JSONObject().put("id", it.id).put("name", it.nombre).put("lastUpdateTime", ahora).put("isLocal", false) }))
            .put("song_artist_map", JSONArray(quienes.mapIndexed { i, a -> JSONObject().put("songId", id).put("artistId", a.id).put("position", i) }))
        return JSONObject().put(if (si) "liked" else "unliked", JSONArray().put(id)).apply { if (si && deYoutube) put("rows", filas) }
    }

    companion object {
        private val DE_YOUTUBE = Regex("[A-Za-z0-9_-]{11}")
        private val CON_FRANJAS = Regex("(?<=i\\.ytimg\\.com/vi/[A-Za-z0-9_-]{11})/(?:hq|sd)?default\\.jpg.*$")
        private val TAMANO = Regex("=w\\d+-h\\d+.*$")

        private fun JSONObject.texto(k: String, tope: Int = 300): String? = if (isNull(k)) null else optString(k).filterNot { it.isISOControl() || it == '\u2028' || it == '\u2029' }.take(tope).takeIf { it.isNotBlank() && it != "null" }

        fun deJson(o: JSONObject): Cancion? {
            val id = o.texto("id", 1000)?.takeIf { x -> x.split('/', '\\').none { it == ".." || it == "." } } ?: return null
            val a = o.optJSONArray("artists")
            return Cancion(id, o.texto("title") ?: "Canción", (0 until minOf(a?.length() ?: 0, 12)).mapNotNull { i -> a?.optJSONObject(i)?.let { x -> x.texto("name")?.let { Artista(x.texto("id"), it) } } },
                o.optInt("duration", -1), o.texto("thumbnailUrl", 2000), o.optBoolean("explicit"),
                o.optJSONObject("album")?.let { x -> x.texto("title")?.let { Album(x.texto("id").orEmpty(), it) } })
        }

        /** La lista de una radio de YouTube Music: la canción pedida y otras parecidas, con su artista y su disco. */
        internal fun radio(o: JSONObject): List<Cancion> = VideoOficial.todos(o, "playlistPanelVideoRenderer").take(60).mapNotNull(::deYtMusic).distinctBy { it.id }

        private fun deYtMusic(r: JSONObject): Cancion? {
            val id = r.optString("videoId").takeIf(DE_YOUTUBE::matches) ?: return null
            fun trozos(k: String) = r.optJSONObject(k)?.optJSONArray("runs").let { a -> (0 until (a?.length() ?: 0)).mapNotNull { a?.optJSONObject(it) } }
            fun lugar(t: JSONObject) = t.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
            val de = trozos("longBylineText")
            // «Artista • Álbum • año»: los artistas llevan a su página; si no la tienen, es lo primero que viene.
            val quienes = de.filter { lugar(it).startsWith("UC") }.ifEmpty { de.take(1) }.mapNotNull { x -> x.texto("text")?.let { Artista(lugar(x).ifEmpty { null }, it) } }
            val largo = trozos("lengthText").firstOrNull()?.optString("text").orEmpty().split(':').map { it.toIntOrNull() ?: -1 }
            val f = r.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            return Cancion(id, trozos("title").joinToString("") { it.optString("text") }.take(300).ifBlank { return null }, quienes.take(12),
                if (largo.any { it < 0 }) -1 else largo.fold(0) { a, n -> a * 60 + n }, f?.optJSONObject(f.length() - 1)?.texto("url", 2000),
                album = de.firstOrNull { lugar(it).startsWith("MPRE") }?.let { x -> x.texto("text")?.let { Album(lugar(x), it) } })
        }

        fun lista(a: JSONArray?): List<Cancion> = (0 until minOf(a?.length() ?: 0, 5_000)).mapNotNull { a?.optJSONObject(it)?.let(::deJson) }
        fun aJson(l: List<Cancion>) = JSONArray(l.map { it.aJson() })
    }
}
