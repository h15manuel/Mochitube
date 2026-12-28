package com.mochi.tube.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Los Shorts que recomienda YouTube, sin final: se piden igual que al abrir la pestaña Shorts en la app de YouTube para
 * teles, con tu cuenta. El motor daba primero los de tus suscripciones, una lista corta que se acababa y se repetía.
 */
object ShortsYt {
    /** Una tanda; [sigue] es la llave de la próxima (null = se empieza de nuevo). */
    class Tanda(val items: List<Video>, val sigue: String?)

    suspend fun primera(): Tanda? {
        val r = pedir("reel/reel_item_watch", "\"disablePlayerResponse\":true,\"inputType\":\"REEL_WATCH_INPUT_TYPE_SEEDLESS\",\"params\":\"CA8%3D\"")
        return seguir(r.optString("sequenceContinuation").takeIf { it.isNotBlank() } ?: return null)
    }

    suspend fun seguir(llave: String): Tanda = completar(leer(pedir("reel/reel_watch_sequence", "\"sequenceParams\":${JSONObject.quote(llave)}")))

    private suspend fun pedir(ruta: String, datos: String): JSONObject = withContext(Dispatchers.IO) {
        if (!Yt.conCuenta()) return@withContext Crudo.post(ruta, Puente.consultaTV(datos), sinCuenta = true)
        Puente.prepararCuenta()
        val r = try { Crudo.post(ruta, Puente.consultaTV(datos)) } catch (e: Crudo.Rechazo) {
            android.util.Log.w("MochiTube", "Shorts con cuenta: rechazado (${e.codigo})")
            Crudo.post(ruta, Puente.consultaTV(datos), sinCuenta = true)
        }
        android.util.Log.i("MochiTube", "Shorts: ${r.optJSONArray("entries")?.length() ?: 0}, con tu cuenta: ${conCuenta(r)}")
        r
    }

    /** YouTube avisa en cada respuesta si reconoció la cuenta. */
    internal fun conCuenta(r: JSONObject): Boolean =
        Regex("\"key\":\"logged_in\",\"value\":\"1\"|\"value\":\"1\",\"key\":\"logged_in\"").containsMatchIn(r.optJSONObject("responseContext")?.toString().orEmpty())

    /** Los videos de una respuesta, sin la publicidad que YouTube mezcla. */
    internal fun leer(r: JSONObject): Tanda {
        val l = r.optJSONArray("entries")
        val items = (0 until (l?.length() ?: 0)).mapNotNull { i ->
            val w = l?.optJSONObject(i)?.optJSONObject("command")?.optJSONObject("reelWatchEndpoint") ?: return@mapNotNull null
            if (w.has("adClientParams") || w.optString("videoType").endsWith("_AD")) return@mapNotNull null
            val id = w.optString("videoId").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Video(id = id, title = "", author = "", info = "",
                thumb = w.optJSONObject("thumbnail")?.optJSONArray("thumbnails")?.optJSONObject(0)?.optString("url")?.takeIf { it.isNotBlank() } ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                durationMs = 0, badge = null, live = false, upcoming = false, shorts = true, watched = 0,
                channelId = canalDe(w.optString("params")), playlistId = null, kind = Video.Kind.VIDEO, raw = null)
        }.distinctBy { it.id }
        val sigue = r.optString("continuation").takeIf { it.isNotBlank() }
            ?: r.optJSONObject("continuationEndpoint")?.optJSONObject("continuationCommand")?.optString("token")?.takeIf { it.isNotBlank() }
        return Tanda(items, sigue)
    }

    /** El canal viene escondido en los parámetros del Short (en base64). */
    private fun canalDe(params: String): String? = runCatching {
        val b = java.util.Base64.getUrlDecoder().decode(java.net.URLDecoder.decode(params, "UTF-8").trimEnd('='))
        Regex("UC[\\w-]{22}").find(String(b, Charsets.ISO_8859_1))?.value
    }.getOrNull()

    private suspend fun completar(t: Tanda): Tanda = coroutineScope {
        Tanda(t.items.map { v -> async(Dispatchers.IO) { v.conDatos() } }.awaitAll(), t.sigue)
    }

    /** Título y canal: la lista de Shorts no los trae. Si no llegan pronto, el Short se muestra igual. */
    private suspend fun Video.conDatos(): Video {
        val o = withTimeoutOrNull(5_000) { intentar {
            val c = URL("https://www.youtube.com/oembed?format=json&url=https://www.youtube.com/shorts/$id").openConnection() as HttpURLConnection
            c.connectTimeout = 4_000; c.readTimeout = 4_000
            try { if (c.responseCode == 200) JSONObject(c.inputStream.bufferedReader().readText()) else null } finally { c.disconnect() }
        }.getOrNull() } ?: return this
        val arroba = o.optString("author_url").substringAfterLast('/').takeIf { it.startsWith("@") }?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrNull() }
        return copy(title = o.optString("title"), author = arroba ?: o.optString("author_name"))
    }
}
