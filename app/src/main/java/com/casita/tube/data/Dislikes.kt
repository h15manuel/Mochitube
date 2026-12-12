package com.casita.tube.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Cuántos «No me gusta» tiene un video. YouTube los esconde desde 2021; el servicio público Return YouTube Dislike
 * (returnyoutubedislikeapi.com) los estima. Solo se le manda el ID del video.
 */
object Dislikes {
    /** «Me gusta» y «No me gusta» de un video. */
    data class Votos(val likes: Long, val dislikes: Long)

    private val votos = java.util.concurrent.ConcurrentHashMap<String, Votos>()

    suspend fun de(videoId: String): Long? = votosDe(videoId)?.dislikes

    suspend fun votosDe(videoId: String): Votos? {
        votos[videoId]?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val c = URL("https://returnyoutubedislikeapi.com/votes?videoId=$videoId").openConnection() as HttpURLConnection
                c.connectTimeout = 6000; c.readTimeout = 6000
                c.setRequestProperty("User-Agent", "MochiTube")
                try {
                    if (c.responseCode != 200) return@runCatching null
                    val txt = c.inputStream.bufferedReader().readText()
                    fun num(k: String) = Regex("\"$k\"\\s*:\\s*(\\d+)").find(txt)?.groupValues?.get(1)?.toLongOrNull()
                    val d = num("dislikes") ?: return@runCatching null
                    Votos(num("likes") ?: 0L, d)
                } finally { c.disconnect() }
            }.getOrNull()?.also { votos[videoId] = it }
        }
    }

    /** 950 → «950», 1234 → «1.2 K», 2500000 → «2.5 M» (igual que YouTube muestra los «Me gusta»). */
    fun corto(n: Long): String = when {
        n < 1_000 -> n.toString()
        n < 1_000_000 -> String.format(java.util.Locale.US, if (n < 10_000) "%.1f K" else "%.0f K", n / 1000.0).replace(".0 K", " K")
        else -> String.format(java.util.Locale.US, "%.1f M", n / 1_000_000.0).replace(".0 M", " M")
    }
}
