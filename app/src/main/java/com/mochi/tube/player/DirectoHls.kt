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
 * Los directos que no dejan retroceder le llegan al motor sin su lista de video (HLS). Aquí se pide esa lista como lo hace un celular, sin la
 * cuenta: solo el id del directo. Unos se la dan solo a Android y otros solo a iPhone: se prueba con los dos.
 */
internal object DirectoHls {
    /** La lista y con qué nombre hay que pedirla: YouTube se la niega a otro. */
    data class Lista(val url: String, val agente: String)

    private class Cliente(val nombre: String, val version: String, val agente: String, val mas: Map<String, Any>)

    private val CLIENTES = listOf(
        Cliente("ANDROID", "20.49.39", "com.google.android.youtube/20.49.39 (Linux; U; Android 14) gzip", mapOf("androidSdkVersion" to 34, "osName" to "Android", "osVersion" to "14")),
        Cliente("IOS", "20.49.5", "com.google.ios.youtube/20.49.5 (iPhone16,2; U; CPU iOS 18_1_0 like Mac OS X;)", mapOf("deviceMake" to "Apple", "deviceModel" to "iPhone16,2", "osName" to "iPhone", "osVersion" to "18.1.0.22B83")),
    )

    /** La lista, o null si no está transmitiendo. */
    suspend fun pedir(id: String): Lista? = withContext(Dispatchers.IO) {
        CLIENTES.firstNotNullOfOrNull { c ->
            runCatching { leer(JSONObject(preguntar(id, c))) }.onFailure { Log.w("MochiTube", "Directo (${c.nombre}): ${Fallas.causa(it)}") }.getOrNull()?.let { Lista(it, c.agente) }
        }.also { Log.i("MochiTube", "Directo sin retroceso: ${if (it == null) "sin lista" else "con lista"}") }
    }

    internal fun leer(o: JSONObject): String? = o.optJSONObject("streamingData")?.optString("hlsManifestUrl")?.takeIf(::deYoutube)

    private fun deYoutube(u: String) = runCatching { URI(u).let { it.scheme == "https" && it.userInfo == null && it.host.orEmpty().endsWith(".googlevideo.com") } }.getOrDefault(false)

    private fun preguntar(id: String, quien: Cliente): String {
        val cliente = JSONObject(quien.mas).put("clientName", quien.nombre).put("clientVersion", quien.version)
            .put("hl", Locale.getDefault().language).put("gl", Locale.getDefault().country.ifEmpty { "US" })
        val c = URL("https://www.youtube.com/youtubei/v1/player?prettyPrint=false").openConnection() as HttpURLConnection
        c.connectTimeout = 6_000; c.readTimeout = 8_000; c.requestMethod = "POST"; c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json"); c.setRequestProperty("User-Agent", quien.agente)
        return try {
            c.outputStream.use { it.write(JSONObject().put("videoId", id).put("contentCheckOk", true).put("racyCheckOk", true).put("context", JSONObject().put("client", cliente)).toString().toByteArray()) }
            if (c.responseCode != 200) throw java.io.IOException("${c.responseCode}")
            com.mochi.tube.musica.Letras.leerTodo(c, 4 * 1024 * 1024)
        } finally { c.disconnect() }
    }
}
