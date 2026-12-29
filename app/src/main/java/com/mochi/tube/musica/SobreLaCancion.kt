package com.mochi.tube.musica

import com.mochi.tube.player.Fallas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * Quién canta y de dónde viene la canción. El artista sale de YouTube Music, los créditos de la descripción de YouTube, y el género y la fecha
 * del buscador abierto de Apple. Sin la cuenta: solo se manda el título y el artista.
 */
data class SobreLaCancion(val artista: String, val foto: String?, val oyentes: String?, val historia: String?, val datos: List<Pair<String, String>>) {
    val vacio get() = historia == null && oyentes == null && datos.isEmpty()

    companion object {
        private val guardados = object : LinkedHashMap<String, SobreLaCancion>(16, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, SobreLaCancion>) = size > 40 }
        private val CREDITOS = listOf("Lyricist" to "Letra", "Composer" to "Composición", "Writer" to "Escrita por", "Composer Lyricist" to "Escrita por", "Producer" to "Producción")

        suspend fun de(c: Cancion): SobreLaCancion? {
            if (!c.deYoutube || c.titulo.isEmpty()) return null // la que llegó por un enlace todavía no tiene su nombre
            synchronized(guardados) { guardados[c.id] }?.let { return it }
            return coroutineScope {
                val canal = c.artistas.firstOrNull()?.id?.takeIf { Regex("UC[A-Za-z0-9_-]{22}").matches(it) }
                val artista = async(Dispatchers.IO) { if (canal == null) null else runCatching { artista(JSONObject(VideoOficial.preguntar("browse", JSONObject().put("browseId", canal)))) }.onFailure { android.util.Log.i("MochiTube", "Artista: ${Fallas.causa(it)}") }.getOrNull() }
                val disco = async(Dispatchers.IO) { runCatching { disco(JSONObject(apple(c)), c) }.getOrNull() }
                val creditos = async(Dispatchers.IO) { runCatching { creditos((VideoOficial.primero(JSONObject(VideoOficial.preguntar("next", JSONObject().put("videoId", c.id), web = true)), "attributedDescription") as? JSONObject)?.optString("content").orEmpty()) }.getOrNull() }
                val a = artista.await(); val dd = disco.await(); val kk = creditos.await(); val d = dd.orEmpty(); val k = kk.orEmpty()
                val datos = listOfNotNull(
                    (c.album?.titulo ?: d["album"])?.let { "Álbum" to it }, (k["fecha"] ?: d["fecha"])?.let { f -> fecha(f)?.let { "Lanzamiento" to it } }, d["genero"]?.let { "Género" to it },
                ) + CREDITOS.mapNotNull { (en, es) -> k[en]?.let { es to it } }.groupBy({ it.first }, { it.second }).map { (es, l) -> es to l.flatMap { it.split(", ") }.distinct().joinToString(", ") }
                SobreLaCancion(a?.artista ?: c.artistas.firstOrNull()?.nombre.orEmpty(), a?.foto, a?.oyentes, a?.historia, datos)
                    // Si algo no contestó, no se guarda: la próxima vez se pregunta de nuevo.
                    .also { x -> if (!x.vacio && (canal == null || a != null) && dd != null && kk != null) synchronized(guardados) { guardados[c.id] = x } }
            }
        }

        private fun texto(o: JSONObject?): String? = o?.optJSONArray("runs")?.let { r -> (0 until r.length()).joinToString("") { r.optJSONObject(it)?.optString("text").orEmpty() } }?.trim()?.takeIf { it.isNotEmpty() }

        internal fun artista(o: JSONObject): SobreLaCancion? {
            val h = o.optJSONObject("header")?.let { it.optJSONObject("musicImmersiveHeaderRenderer") ?: it.optJSONObject("musicVisualHeaderRenderer") } ?: return null
            val f = (VideoOficial.primero(h, "thumbnails") as? JSONArray)?.let { a -> a.optJSONObject(a.length() - 1)?.optString("url") }?.takeIf { it.startsWith("https://") }?.replace(Regex("=w\\d+-h\\d+.*$"), "=w400-h400-p-l90-rj")
            // Lo que viene de Wikipedia trae su aviso de licencia al final: se deja solo la historia.
            val historia = texto(h.optJSONObject("description"))?.substringBefore("\n\nDe Wikipedia")?.substringBefore("\n\nFrom Wikipedia")
            return SobreLaCancion(texto(h.optJSONObject("title")).orEmpty(), f, texto(h.optJSONObject("monthlyListenerCount")), historia, emptyList())
        }

        /** «Provided to YouTube by…»: la descripción que ponen los sellos trae fecha y créditos. */
        internal fun creditos(d: String): Map<String, String> {
            if (!d.startsWith("Provided to YouTube")) return emptyMap()
            val m = LinkedHashMap<String, String>()
            d.lines().forEach { l ->
                val k = l.substringBefore(':', "").trim(); val v = l.substringAfter(':', "").trim()
                if (k == "Released on") m["fecha"] = v
                // «Composer Lyricist» viene también como «Composer, Lyricist».
                else if (v.isNotEmpty()) CREDITOS.firstOrNull { it.first == k.replace(",", "") }?.let { (en, _) -> m[en] = listOfNotNull(m[en], v).distinct().joinToString(", ") }
            }
            return m
        }

        private fun fecha(s: String): String? = Regex("(\\d{4})-(\\d{2})-(\\d{2})").find(s)?.destructured?.let { (a, m, d) ->
            if (m == "01" && d == "01") a else "${d.toInt()} de ${listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre").getOrNull(m.toInt() - 1) ?: return null} de $a"
        }

        internal fun disco(o: JSONObject, c: Cancion): Map<String, String> {
            val a = o.optJSONArray("results") ?: return emptyMap()
            val t = VideoOficial.llano(Letras.titulo(c.titulo)); val quien = VideoOficial.llano(c.artistas.firstOrNull()?.nombre.orEmpty().removeSuffix(" - Topic"))
            if (quien.isEmpty()) return emptyMap()
            val x = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.firstOrNull { x -> VideoOficial.llano(Letras.titulo(x.optString("trackName"))) == t && VideoOficial.llano(x.optString("artistName")).let { it.isNotEmpty() && (quien in it || it in quien) } } ?: return emptyMap()
            return buildMap {
                x.optString("primaryGenreName").takeIf { it.isNotBlank() }?.let { put("genero", it) }
                x.optString("releaseDate").takeIf { it.length >= 10 }?.let { put("fecha", it.take(10)) }
                x.optString("collectionName").removeSuffix(" - Single").removeSuffix(" - EP").takeIf { it.isNotBlank() }?.let { put("album", it) }
            }
        }

        private fun apple(c: Cancion): String {
            val q = URLEncoder.encode("${Letras.titulo(c.titulo)} ${c.artistas.firstOrNull()?.nombre.orEmpty()}", "UTF-8")
            val u = URL("https://itunes.apple.com/search?term=$q&entity=song&limit=5&country=${Locale.getDefault().country.ifEmpty { "US" }}&lang=es_mx").openConnection() as HttpURLConnection
            u.connectTimeout = 5_000; u.readTimeout = 7_000; u.setRequestProperty("User-Agent", "MochiTube")
            return try { if (u.responseCode != 200) throw java.io.IOException("${u.responseCode}"); Letras.leerTodo(u, 1024 * 1024) } finally { u.disconnect() }
        }
    }
}
