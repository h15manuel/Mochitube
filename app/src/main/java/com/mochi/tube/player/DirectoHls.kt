package com.mochi.tube.player

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale

/**
 * Los directos que no dejan retroceder le llegan al motor sin su lista de video (HLS). Aquí se pide esa lista como lo hace un iPhone, sin la
 * cuenta: solo el id del directo.
 */
internal object DirectoHls {
    const val AGENTE = "com.google.ios.youtube/20.49.5 (iPhone16,2; U; CPU iOS 18_1_0 like Mac OS X;)"

    /** La dirección de la lista, o null si no está transmitiendo. */
    suspend fun pedir(id: String): String? = withContext(Dispatchers.IO) {
        runCatching { leer(JSONObject(preguntar(id))) }.onFailure { Log.w("MochiTube", "Directo: ${Fallas.causa(it)}") }.getOrNull()
    }

    internal fun leer(o: JSONObject): String? = o.optJSONObject("streamingData")?.optString("hlsManifestUrl")?.takeIf(::deYoutube)

    private fun deYoutube(u: String) = runCatching { URI(u).let { it.scheme == "https" && it.userInfo == null && it.host.orEmpty().endsWith(".googlevideo.com") } }.getOrDefault(false)

    private fun preguntar(id: String): String {
        val cliente = JSONObject().put("clientName", "IOS").put("clientVersion", "20.49.5").put("deviceMake", "Apple").put("deviceModel", "iPhone16,2")
            .put("osName", "iPhone").put("osVersion", "18.1.0.22B83").put("hl", Locale.getDefault().language).put("gl", Locale.getDefault().country.ifEmpty { "US" })
        val c = URL("https://www.youtube.com/youtubei/v1/player?prettyPrint=false").openConnection() as HttpURLConnection
        c.connectTimeout = 6_000; c.readTimeout = 8_000; c.requestMethod = "POST"; c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json"); c.setRequestProperty("User-Agent", AGENTE)
        return try {
            c.outputStream.use { it.write(JSONObject().put("videoId", id).put("contentCheckOk", true).put("racyCheckOk", true).put("context", JSONObject().put("client", cliente)).toString().toByteArray()) }
            if (c.responseCode != 200) throw java.io.IOException("${c.responseCode}")
            com.mochi.tube.musica.Letras.leerTodo(c, 4 * 1024 * 1024)
        } finally { c.disconnect() }
    }
}
