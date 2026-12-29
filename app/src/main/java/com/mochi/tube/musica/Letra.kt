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

/** Una palabra, desde cuándo hasta cuándo se canta. */
data class Golpe(val ms: Long, val fin: Long, val texto: String)

/** Un verso y en qué momento se canta. Sin texto es una parte sin voz. [fin]: 0 si no se sabe. */
data class Verso(val ms: Long, val texto: String, val palabras: List<Golpe> = emptyList(), val fin: Long = 0)

/**
 * La letra que avanza con la canción. Primero se pregunta a Better Lyrics, que a veces sabe cuándo se canta cada palabra; si no, a LrcLib, que
 * lo sabe por verso, y dentro del verso se calcula. Las dos son abiertas: solo se les manda el título, el artista y cuánto dura.
 */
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
    suspend fun de(c: Cancion): List<Verso>? {
        if (!c.deYoutube) return emptyList() // los nombres de tus archivos no salen de la casa
        synchronized(guardadas) { guardadas[c.id] }?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val quien = c.artistas.firstOrNull()?.nombre.orEmpty().removeSuffix(" - Topic")
                val que = "track_name=${cod(titulo(c.titulo))}&artist_name=${cod(quien)}"
                val fina = runCatching { ttml(direccionFina(c, quien)) }.getOrDefault(emptyList())
                if (fina.any { it.palabras.isNotEmpty() }) return@runCatching preparar(fina).also { synchronized(guardadas) { guardadas[c.id] = it } }
                val exacta = if (c.segundos > 0) pedir("get?$que&duration=${c.segundos}")?.let { JSONObject(it).texto() } else null
                val v = preparar(leer(exacta ?: pedir("search?$que")?.let { mejor(JSONArray(it), c.segundos) } ?: "").ifEmpty { fina })
                synchronized(guardadas) { guardadas[c.id] = v }
                v
            }.onFailure { android.util.Log.i("MochiTube", "Letra: ${Fallas.causa(it)}") }.getOrNull()
        }
    }

    // ---------- Palabra por palabra ----------

    private fun direccionFina(c: Cancion, quien: String) = "https://lyrics-api.boidu.dev/getLyrics?s=${cod(titulo(c.titulo))}&a=${cod(quien)}" + if (c.segundos > 0) "&d=${c.segundos}" else ""

    private fun ttml(u: String): List<Verso> {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 4_000; c.readTimeout = 6_000; c.setRequestProperty("User-Agent", "MochiTube")
        return try { if (c.responseCode != 200) emptyList() else leerTtml(JSONObject(leerTodo(c, 2 * 1024 * 1024)).optString("ttml")) } finally { c.disconnect() }
    }

    private val parrafo = Regex("<p\\b([^>]*)>(.*?)</p>", RegexOption.DOT_MATCHES_ALL)
    private val trozo = Regex("<span\\b([^>]*)>([^<]*)</span>(\\s*)")
    private fun dato(s: String, k: String) = Regex("\\b$k=\"([^\"]*)\"").find(s)?.groupValues?.get(1)?.let(::hora)
    private fun hora(s: String): Long? = s.removeSuffix("s").split(':').map { it.toDoubleOrNull() ?: return null }.fold(0.0) { a, n -> a * 60 + n }.let { (it * 1000).toLong() }
    private fun limpio(s: String) = s.replace(Regex("<[^>]*>"), "").replace("&apos;", "'").replace("&#39;", "'").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")

    internal fun leerTtml(s: String): List<Verso> = parrafo.findAll(s).take(1_000).mapNotNull { m ->
        val (datos, dentro) = m.destructured
        val ini = dato(datos, "begin") ?: return@mapNotNull null
        val palabras = mutableListOf<Golpe>(); var pegada = false
        trozo.findAll(dentro).forEach { t ->
            val (d, x, aire) = t.destructured
            val a = dato(d, "begin"); val b = dato(d, "end"); val texto = limpio(x)
            if (a != null && b != null && texto.isNotBlank()) {
                // Las sílabas vienen por separado y sin espacio entre ellas: son una sola palabra.
                if (pegada && palabras.isNotEmpty()) palabras += palabras.removeAt(palabras.lastIndex).let { Golpe(it.ms, b, it.texto + texto.trim()) } else palabras += Golpe(a, b, texto.trim())
                pegada = aire.isEmpty() && !x.endsWith(" ")
            }
        }
        Verso(ini, if (palabras.isEmpty()) limpio(dentro).trim() else palabras.joinToString(" ") { it.texto }, palabras, dato(datos, "end") ?: 0)
    }.sortedBy { it.ms }.toList()

    /** Le pone tiempo a cada palabra y deja las partes sin voz (de más de 5 segundos) como versos vacíos. */
    internal fun preparar(l: List<Verso>): List<Verso> {
        val v = l.filter { it.texto.isNotBlank() }
        if (v.isEmpty()) return emptyList()
        val r = mutableListOf<Verso>()
        if (v[0].ms >= 5_000) r += Verso(0, "", fin = v[0].ms)
        v.forEachIndexed { i, x ->
            val sigue = v.getOrNull(i + 1)?.ms
            val con = if (x.palabras.isNotEmpty()) x else repartir(x, sigue)
            val fin = con.palabras.last().fin
            r += con.copy(fin = fin)
            if (sigue != null && sigue - fin >= 5_000) r += Verso(fin + 400, "", fin = sigue)
        }
        return r
    }

    /** Sin el dato de cada palabra, se reparte el verso según lo largas que son: se ve avanzar con la voz, aunque es un cálculo. */
    private fun repartir(x: Verso, sigue: Long?): Verso {
        val p = x.texto.split(Regex("\\s+")).filter { it.isNotEmpty() }; val pesos = p.map { it.length + 2 }
        val calmado = p.size * 260L + x.texto.length * 55L
        val hay = (if (x.fin > x.ms) x.fin - x.ms else if (sigue != null) ((sigue - x.ms) * 92 / 100).coerceAtMost(calmado) else calmado).coerceAtLeast(200)
        var van = 0
        return x.copy(palabras = p.mapIndexed { i, w -> val a = x.ms + hay * van / pesos.sum(); van += pesos[i]; Golpe(a, x.ms + hay * van / pesos.sum(), w) })
    }

    /** La de duración más parecida; con más de 5 segundos de diferencia es otra versión y se vería corrida. */
    internal fun mejor(a: JSONArray, segundos: Int): String? = (0 until minOf(a.length(), 20)).mapNotNull { a.optJSONObject(it) }.filter { it.texto() != null }
        .minByOrNull { abs(it.optInt("duration") - segundos) }?.takeIf { segundos <= 0 || abs(it.optInt("duration") - segundos) <= 5 }?.texto()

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
     * Los tiempos de [letra] en el video, comparando con lo que se canta en él ([subtitulos]: direcciones de los suyos). Null si no hay cómo
     * saberlo: ahí el video parte junto con la canción.
     */
    internal suspend fun calce(letra: List<Verso>, subtitulos: List<String>): List<Verso>? {
        if (letra.size < 4) return null
        for (u in subtitulos.take(2)) {
            val p = withContext(Dispatchers.IO) { runCatching { Calce.palabras(bajar(u)) }.getOrDefault(emptyList()) }
            withContext(Dispatchers.Default) { Calce.calzar(letra, p) }?.let { android.util.Log.i("MochiTube", "Video de la canción: calzado con la letra (${(it.first().ms - letra.first().ms) / 100 / 10.0} s)"); return it }
        }
        return null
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
