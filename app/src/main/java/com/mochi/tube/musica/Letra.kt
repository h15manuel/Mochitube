package com.mochi.tube.musica

import com.mochi.tube.player.Fallas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

/** Un verso y en qué momento se canta. */
data class Verso(val ms: Long, val texto: String)

/** La letra que avanza con la canción. Sale de LrcLib, que es abierta: solo se le manda el título, el artista y cuánto dura. */
object Letras {
    private const val SITIO = "https://lrclib.net/api/"
    private val guardadas = object : LinkedHashMap<String, List<Verso>>(16, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, List<Verso>>) = size > 40 }
    private val marca = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val adorno = Regex("""\s*[(\[](?:official|video|audio|lyric|letra|visualizer|en vivo|live|remaster|hd|4k|mv|m/v)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)

    internal fun leer(s: String): List<Verso> = s.lineSequence().take(2_000).flatMap { l ->
        val t = marca.findAll(l).toList()
        val texto = l.replace(marca, "").trim()
        t.map { m -> val (min, seg, fr) = m.destructured; Verso(min.toLong() * 60_000 + seg.toLong() * 1_000 + if (fr.isEmpty()) 0 else fr.padEnd(3, '0').toLong(), texto) }
    }.sortedBy { it.ms }.toList().let { v -> if (v.any { it.texto.isNotEmpty() }) v else emptyList() }

    /** El verso que va en [ms], o -1 si todavía no empieza. */
    fun lugar(v: List<Verso>, ms: Long): Int { var a = 0; var b = v.size; while (a < b) { val m = (a + b) / 2; if (v[m].ms <= ms) a = m + 1 else b = m }; return a - 1 }

    internal fun titulo(s: String) = s.replace(adorno, "").trim().ifEmpty { s }

    /** Vacía si no la tiene. Null si no se pudo preguntar. */
    suspend fun de(c: Cancion, aunqueNo: Boolean = false): List<Verso>? {
        if (!c.deYoutube && !aunqueNo) return emptyList() // los nombres de tus archivos no salen de la casa
        synchronized(guardadas) { guardadas[c.id] }?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val quien = c.artistas.firstOrNull()?.nombre.orEmpty().removeSuffix(" - Topic")
                val que = "track_name=${cod(titulo(c.titulo))}&artist_name=${cod(quien)}"
                val exacta = if (c.segundos > 0) pedir("get?$que&duration=${c.segundos}")?.let { JSONObject(it).texto() } else null
                val v = leer(exacta ?: pedir("search?$que")?.let { mejor(JSONArray(it), c.segundos, if (aunqueNo) 1 else 5) } ?: "")
                synchronized(guardadas) { guardadas[c.id] = v }
                v
            }.onFailure { android.util.Log.i("MochiTube", "Letra: ${Fallas.causa(it)}") }.getOrNull()
        }
    }

    /** La de duración más parecida; con más de 5 segundos de diferencia es otra versión y se vería corrida. */
    internal fun mejor(a: JSONArray, segundos: Int, tolera: Int = 5): String? = (0 until minOf(a.length(), 20)).mapNotNull { a.optJSONObject(it) }.filter { it.texto() != null }
        .minByOrNull { abs(it.optInt("duration") - segundos) }?.takeIf { segundos <= 0 || abs(it.optInt("duration") - segundos) <= tolera }?.texto()

    private fun JSONObject.texto() = if (isNull("syncedLyrics")) null else optString("syncedLyrics").ifBlank { null }
    private fun cod(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun pedir(ruta: String): String? {
        val c = URL(SITIO + ruta).openConnection() as HttpURLConnection
        c.connectTimeout = 6_000; c.readTimeout = 10_000; c.setRequestProperty("User-Agent", "MochiTube")
        try {
            if (c.responseCode == 404) return null
            if (c.responseCode != 200) throw java.io.IOException("${c.responseCode}")
            return leerTodo(c, 1024 * 1024)
        } finally { c.disconnect() }
    }

    internal fun leerTodo(c: HttpURLConnection, tope: Int): String {
        val b = java.io.ByteArrayOutputStream(); val t = ByteArray(16 * 1024)
        c.inputStream.use { e -> while (true) { val n = e.read(t); if (n < 0) break; b.write(t, 0, n); if (b.size() > tope) throw java.io.IOException("muy grande") } }
        return b.toString("UTF-8")
    }

    /**
     * La letra para el video oficial [video] de la canción. Solo se muestra si calza: porque se comprobó con lo que se canta en el video,
     * porque hay una letra medida para esa duración o porque dura lo mismo que la canción. [subtitulos]: direcciones de los del video.
     */
    suspend fun paraVideo(c: Cancion, segundos: Int, subtitulos: List<String>): List<Verso> {
        val base = de(c).orEmpty().ifEmpty { return emptyList() }
        for (u in subtitulos.take(2)) {
            val p = withContext(Dispatchers.IO) { runCatching { Calce.palabras(bajar(u)) }.getOrDefault(emptyList()) }
            withContext(Dispatchers.Default) { Calce.calzar(base, p) }?.let { android.util.Log.i("MochiTube", "Letra: calzada con el video"); return it }
        }
        if (c.segundos > 0 && abs(segundos - c.segundos) <= 1) return base
        return de(c.copy(id = "video:${c.id}", segundos = segundos), aunqueNo = true).orEmpty()
    }

    /** Los subtítulos en el formato que dice la hora de cada palabra. */
    private fun bajar(u: String): String {
        val x = android.net.Uri.parse(u)
        if (x.scheme != "https" || x.host?.let { it == "youtube.com" || it.endsWith(".youtube.com") } != true) throw java.io.IOException("no es de YouTube")
        val nueva = x.buildUpon().clearQuery().apply { x.queryParameterNames.filter { it != "fmt" }.forEach { n -> appendQueryParameter(n, x.getQueryParameter(n)) }; appendQueryParameter("fmt", "json3") }.build().toString()
        val c = URL(nueva).openConnection() as HttpURLConnection
        c.connectTimeout = 6_000; c.readTimeout = 8_000; c.setRequestProperty("User-Agent", "Mozilla/5.0")
        return try { if (c.responseCode != 200) throw java.io.IOException("${c.responseCode}"); leerTodo(c, 4 * 1024 * 1024) } finally { c.disconnect() }
    }
}
