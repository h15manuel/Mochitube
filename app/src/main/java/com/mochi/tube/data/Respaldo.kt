package com.mochi.tube.data

import org.json.JSONObject

/**
 * Una cuenta sin usuario, en un archivo que guardas tú. Lleva lo que vio, sus canales, listas, grupos y lo que no quiere ver. Nunca la
 * clave, la imagen, los aparatos con que se sincroniza ni nada de una cuenta de YouTube. No va cifrado: la pantalla lo avisa.
 */
object Respaldo {
    const val TOPE = 8 * 1024 * 1024
    private const val APP = "mochi-tube-cuenta"

    class Leido(val nombre: String, val cuando: Long, val b: Biblioteca) {
        val resumen: String get() {
            val videos = b.listas.sumOf { it.videos.size }
            return listOf(cuantos(b.canales.size, "canal", "canales"), cuantos(b.listas.size, "lista", "listas") + " con " + cuantos(videos, "video", "videos"), cuantos(b.historial.size, "video visto", "videos vistos")).joinToString(", ")
        }
        private fun cuantos(n: Int, uno: String, mas: String) = "$n " + if (n == 1) uno else mas
    }

    fun escribir(p: Perfil, b: Biblioteca, ahora: Long = System.currentTimeMillis()): ByteArray =
        JSONObject().put("app", APP).put("v", 1).put("nombre", p.nombre).put("cuando", ahora).put("b", b.aJson()).toString().toByteArray()

    /** null = no es un respaldo de Mochi Tube, o está dañado. */
    fun leer(x: ByteArray, ahora: Long = System.currentTimeMillis()): Leido? {
        if (x.size > TOPE) return null
        val o = try { JSONObject(String(x)) } catch (e: org.json.JSONException) { return null }
        if (o.optString("app") != APP || o.optInt("v") != 1) return null
        val b = Biblioteca.leer(o.optJSONObject("b") ?: return null, ahora)
        return Leido(Locales.limpio(o.optString("nombre")).ifEmpty { "Sin nombre" }, o.optLong("cuando").coerceIn(0, ahora), b)
    }

    fun archivo(p: Perfil, ahora: Long = System.currentTimeMillis()): String {
        val n = java.text.Normalizer.normalize(p.nombre, java.text.Normalizer.Form.NFD).replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').ifEmpty { "cuenta" }
        return "mochi-tube-${n.lowercase()}-${java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date(ahora))}.json"
    }

    /** Suma el respaldo a [p]: vuelve lo que falta y no se pierde nada de lo que hay. Devuelve cuántas listas no cupieron. */
    fun sumar(p: Perfil, l: Leido): Int = Locales.importar(p, l.b.vistos, l.b.canales, l.b.listas.map { it.copy(todos = it.videos) }, l.b.gustos)
}
