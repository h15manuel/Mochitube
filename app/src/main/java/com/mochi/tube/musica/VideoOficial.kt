package com.mochi.tube.musica

import com.mochi.tube.player.Fallas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

/**
 * El video oficial de una canción. Lo que manda Mochy Music es la canción sola (su «video» es la carátula quieta), así que se busca en
 * YouTube Music, sin la cuenta, el que está marcado como video musical oficial.
 */
object VideoOficial {
    data class Hallado(val id: String, val titulo: String, val artista: String, val segundos: Int)
    private val guardados = object : LinkedHashMap<String, Hallado?>(16, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Hallado?>) = size > 100 }

    /** Ya es un video: su miniatura es de YouTube y no la carátula de un disco. */
    fun esVideo(c: Cancion) = c.deYoutube && c.mini?.contains("ytimg.com/vi") == true

    /** El id del video, o null si no tiene uno oficial (o no se pudo preguntar). */
    suspend fun de(c: Cancion): String? {
        if (esVideo(c)) return c.id
        if (!c.deYoutube || c.artistas.isEmpty()) return null
        synchronized(guardados) { if (c.id in guardados) return guardados[c.id]?.id }
        return withContext(Dispatchers.IO) {
            runCatching {
                val h = elegir(leer(JSONObject(preguntar("search", JSONObject().put("query", "${Letras.titulo(c.titulo)} ${c.artistas.first().nombre}").put("params", "EgWKAQIQAWoKEAkQChAFEAMQBA%3D%3D")))), c)
                synchronized(guardados) { guardados[c.id] = h }
                h?.id
            }.onFailure { android.util.Log.i("MochiTube", "Video oficial: ${Fallas.causa(it)}") }.getOrNull()
        }
    }

    internal fun leer(o: JSONObject): List<Hallado> = todos(o, "musicResponsiveListItemRenderer").mapNotNull { x ->
        if (primero(x, "musicVideoType") != "MUSIC_VIDEO_TYPE_OMV") return@mapNotNull null
        val id = (primero(x, "videoId") as? String)?.takeIf { Regex("[A-Za-z0-9_-]{11}").matches(it) } ?: return@mapNotNull null
        val textos = todos(x, "musicResponsiveListItemFlexColumnRenderer").map { f -> f.optJSONObject("text")?.optJSONArray("runs").let { r -> (0 until (r?.length() ?: 0)).joinToString("") { i -> r!!.optJSONObject(i)?.optString("text").orEmpty() } } }
        val datos = textos.getOrNull(1).orEmpty().split(" • ")
        Hallado(id, textos.firstOrNull().orEmpty(), datos.first(), datos.lastOrNull()?.split(':')?.mapNotNull { it.trim().toIntOrNull() }?.takeIf { it.size in 2..3 }?.fold(0) { a, n -> a * 60 + n } ?: 0)
    }.toList()

    /** El primero que se llama igual y es del mismo artista. Si el artista va con otro nombre («Panda» y «PXNDX»), tiene que durar parecido. */
    internal fun elegir(l: List<Hallado>, c: Cancion): Hallado? {
        val t = llano(Letras.titulo(c.titulo)); val quienes = c.artistas.map { llano(it.nombre) }.filter { it.isNotEmpty() }
        if (t.isEmpty()) return null
        val mismos = l.filter { val s = llano(Letras.titulo(it.titulo)); s == t || (s.length > 3 && t.length > 3 && (" $s ".contains(" $t ") || " $t ".contains(" $s "))) }
        // Primero los que se llaman exactamente igual: «Numb» no es «Numb Encore».
        val enOrden = mismos.sortedByDescending { llano(Letras.titulo(it.titulo)) == t }
        return enOrden.firstOrNull { h -> val a = llano(h.artista); quienes.any { q -> a.contains(q) || q.contains(a) && a.isNotEmpty() } }
            ?: mismos.firstOrNull { llano(Letras.titulo(it.titulo)) == t && it.segundos > 0 && c.segundos > 0 && abs(it.segundos - c.segundos) <= 12 }
    }

    internal fun llano(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    internal fun primero(o: Any?, k: String): Any? {
        when (o) {
            is JSONObject -> { if (o.has(k)) return o.get(k); o.keys().forEach { x -> primero(o.opt(x), k)?.let { return it } } }
            is JSONArray -> for (i in 0 until o.length()) primero(o.opt(i), k)?.let { return it }
        }
        return null
    }

    internal fun todos(o: Any?, k: String): List<JSONObject> = when (o) {
        is JSONObject -> o.keys().asSequence().toList().flatMap { x -> if (x == k) listOfNotNull(o.optJSONObject(x)) else todos(o.opt(x), k) }
        is JSONArray -> (0 until o.length()).flatMap { todos(o.opt(it), k) }
        else -> emptyList()
    }

    /** La canción y las parecidas que la siguen, como las elige YouTube Music. */
    internal fun radio(id: String) = Cancion.radio(JSONObject(preguntar("next", JSONObject().put("videoId", id).put("playlistId", "RDAMVM$id").put("isAudioOnly", true))))

    /** Le pregunta a YouTube Music, o a la página de YouTube con [web]. No lleva la cuenta. */
    internal fun preguntar(que: String, datos: JSONObject, web: Boolean = false): String {
        val sitio = if (web) "https://www.youtube.com" else "https://music.youtube.com"
        val c = URL("$sitio/youtubei/v1/$que?prettyPrint=false").openConnection() as HttpURLConnection
        c.connectTimeout = 6_000; c.readTimeout = 8_000; c.requestMethod = "POST"; c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json"); c.setRequestProperty("User-Agent", "Mozilla/5.0"); c.setRequestProperty("Origin", sitio)
        val cliente = JSONObject().put("clientName", if (web) "WEB" else "WEB_REMIX").put("clientVersion", if (web) "2.20261215.01.00" else "1.20261215.01.00").put("hl", Locale.getDefault().language).put("gl", Locale.getDefault().country.ifEmpty { "US" })
        return try {
            c.outputStream.use { it.write(datos.put("context", JSONObject().put("client", cliente)).toString().toByteArray()) }
            if (c.responseCode != 200) throw java.io.IOException("${c.responseCode}")
            Letras.leerTodo(c, 4 * 1024 * 1024)
        } finally { c.disconnect() }
    }
}

/**
 * Calza el video con la canción del disco, que es la que suena: un video puede traer una introducción o una escena en el medio. Se compara la
 * letra, que está medida para la canción, con los subtítulos del video, que dicen cuándo se canta cada palabra.
 */
object Calce {
    class Palabra(val ms: Long, val texto: String)
    private const val CERCA = 1_300L

    /** Los subtítulos de YouTube (json3), palabra por palabra. */
    internal fun palabras(json: String): List<Palabra> = runCatching {
        val e = JSONObject(json).optJSONArray("events") ?: return emptyList()
        (0 until minOf(e.length(), 5_000)).flatMap { i ->
            val o = e.optJSONObject(i); val s = o?.optJSONArray("segs"); val ini = o?.optLong("tStartMs") ?: 0
            (0 until (s?.length() ?: 0)).flatMap { j -> val x = s!!.optJSONObject(j); VideoOficial.llano(x?.optString("utf8").orEmpty()).split(' ').filter { it.isNotEmpty() }.map { Palabra(ini + (x?.optLong("tOffsetMs") ?: 0), it) } }
        }.sortedBy { it.ms }
    }.getOrDefault(emptyList())

    /** La letra con los tiempos del video (negativos si el video partió después), o null si no hay cómo estar seguros. */
    internal fun calzar(letra: List<Verso>, p: List<Palabra>): List<Verso>? {
        if (p.size < 12) return null
        // Para cada verso, todos los momentos del video en que se canta algo casi igual, como «cuánto más tarde que en la canción».
        val lineas = letra.map { v -> VideoOficial.llano(v.texto).split(' ').filter { it.isNotEmpty() } }
        val posibles = letra.indices.map { i -> if (lineas[i].size < 3) emptyList() else momentos(lineas[i], p, letra[i].ms) }
        val conAlgo = posibles.indices.filter { posibles[it].isNotEmpty() }
        fun aFavor(d: Long, en: Collection<Int> = conAlgo) = en.count { i -> posibles[i].any { abs(it - d) <= CERCA } }
        val d0 = conAlgo.flatMap { posibles[it] }.distinct().maxByOrNull { aFavor(it) * 1000 - abs(it) / 1000 } ?: return null
        if (aFavor(d0) < maxOf(4, conAlgo.size / 4)) return null
        fun fino(d: Long, en: Collection<Int>) = en.mapNotNull { i -> posibles[i].filter { abs(it - d) <= CERCA }.minByOrNull { abs(it - d) } }.sorted().let { if (it.isEmpty()) d else it[it.size / 2] }
        // Si a mitad de camino los versos se ponen de acuerdo en otra diferencia, es que el video metió o sacó una parte.
        var ahora = d0
        return letra.mapIndexed { i, v ->
            val vienen = conAlgo.filter { it >= i }.take(5)
            // Se cambia recién en el verso que ya no calza, no en el anterior.
            if (vienen.size >= 4 && vienen[0] == i && aFavor(ahora, listOf(i)) == 0 && aFavor(ahora, vienen) <= 1) {
                val otra = vienen.flatMap { posibles[it] }.maxByOrNull { aFavor(it, vienen) }
                if (otra != null && aFavor(otra, vienen) >= 4) ahora = otra
            }
            val cerca = conAlgo.filter { abs(it - i) <= 6 }
            Verso(v.ms + fino(ahora, cerca), v.texto)
        }
    }

    /** En qué momento del video va el segundo [ms] de la canción. Negativo: el video todavía no empieza. */
    fun enElVideo(letra: List<Verso>, calzada: List<Verso>, ms: Long): Long {
        if (letra.isEmpty() || calzada.size != letra.size) return ms
        val i = Letras.lugar(letra, ms).coerceAtLeast(0)
        return ms + calzada[i].ms - letra[i].ms
    }

    private fun momentos(l: List<String>, p: List<Palabra>, ms: Long): List<Long> {
        val busco = l.take(8); val r = mutableListOf<Long>()
        var i = p.binarySearchBy(ms - 60_000) { it.ms }.let { if (it < 0) -it - 1 else it }
        while (i < p.size && p[i].ms <= ms + 150_000) {
            if (p[i].texto == busco[0] || p[i].texto == busco[1]) {
                var k = i; var van = 0
                for (w in busco) { val j = (k until minOf(k + 3, p.size)).firstOrNull { p[it].texto == w }; if (j != null) { van++; k = j + 1 } }
                if (van >= 3 && van * 10 >= busco.size * 6) { r += p[i].ms - ms; i += 2 }
            }
            i++
        }
        return r
    }
}
