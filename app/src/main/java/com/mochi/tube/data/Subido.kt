package com.mochi.tube.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Cuándo se subió un video, con su hora. Las pantallas de YouTube solo dicen «hace 3 días»: la hora exacta viene en los datos públicos del
 * video, que se piden sin la cuenta y solo con su id.
 */
object Subido {
    /** [vivo]: empezó a transmitir, en vez de subirse. */
    data class Momento(val cuando: Instant, val vivo: Boolean)

    private val sabidos = object : LinkedHashMap<String, Momento>() { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Momento>?) = size > 60 }

    suspend fun de(id: String): Momento? {
        synchronized(sabidos) { sabidos[id] }?.let { return it }
        return withContext(Dispatchers.IO) { runCatching { leer(JSONObject(preguntar(id))) }.getOrNull() }?.also { synchronized(sabidos) { sabidos[id] = it } }
    }

    internal fun leer(o: JSONObject): Momento? {
        val m = o.optJSONObject("microformat")?.optJSONObject("playerMicroformatRenderer") ?: return null
        fun hora(t: String?) = t?.takeIf { it.isNotBlank() }?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() }?.takeIf { it.epochSecond > 1_100_000_000 } // YouTube nació en 2005
        val v = m.optJSONObject("liveBroadcastDetails")
        if (v != null && v.optBoolean("isLiveNow")) hora(v.optString("startTimestamp"))?.let { return Momento(it, true) }
        return (hora(m.optString("publishDate")) ?: hora(m.optString("uploadDate")))?.let { Momento(it, false) }
    }

    /** Hace menos de 24 horas, solo la hora; si no, la fecha y la hora. En la hora de este aparato. */
    fun texto(m: Momento, ahora: Instant = Instant.now(), zona: ZoneId = ZoneId.systemDefault()): String {
        val t = m.cuando.atZone(zona)
        val es = Locale("es", "CL")
        val hora = t.format(DateTimeFormatter.ofPattern("HH:mm", es))
        val reciente = m.cuando.isAfter(ahora.minusSeconds(24 * 3600))
        val dia = t.format(DateTimeFormatter.ofPattern(if (t.year == ahora.atZone(zona).year) "d 'de' MMMM" else "d 'de' MMMM 'de' yyyy", es))
        return if (m.vivo) (if (reciente) "En vivo desde las $hora" else "En vivo desde el $dia, $hora") else if (reciente) "Subido a las $hora" else "$dia, $hora"
    }

    /** Lo que se muestra en el reproductor. null mientras se pregunta; vacío si no se supo. [ficha]: la fecha que trae YouTube, sin hora y en el idioma del aparato. */
    suspend fun paraMostrar(id: String, ficha: () -> String?): String {
        for (i in 0 until 2) { de(id)?.let { return texto(it) }; if (i == 0) kotlinx.coroutines.delay(2_000) }
        return ficha()?.takeIf { it.isNotBlank() && Locale.getDefault().language == "es" }.orEmpty()
    }

    private fun preguntar(id: String): String {
        val cliente = JSONObject().put("clientName", "MWEB").put("clientVersion", "2.20261215.01.00").put("hl", "es").put("gl", Locale.getDefault().country.ifEmpty { "US" })
        val c = URL("https://www.youtube.com/youtubei/v1/player?prettyPrint=false&fields=microformat").openConnection() as HttpURLConnection
        c.connectTimeout = 6_000; c.readTimeout = 8_000; c.requestMethod = "POST"; c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json"); c.setRequestProperty("User-Agent", "Mozilla/5.0")
        return try {
            c.outputStream.use { it.write(JSONObject().put("videoId", id).put("context", JSONObject().put("client", cliente)).toString().toByteArray()) }
            if (c.responseCode != 200) throw java.io.IOException("${c.responseCode}")
            com.mochi.tube.musica.Letras.leerTodo(c, 1024 * 1024)
        } finally { c.disconnect() }
    }
}
