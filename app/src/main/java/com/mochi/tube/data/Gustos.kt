package com.mochi.tube.data

import android.content.Context
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** Algo que no quieres que te recomienden: un video, o un canal entero. [fuera]: lo perdonaste. */
data class Oculto(val id: String, val nombre: String, val cuando: Long = 0, val fuera: Boolean = false) { val canal get() = Gustos.CANAL.matches(id) }

/** [id] vacío: YouTube no siempre dice el id de los canales que sigues; entonces se reconoce por su nombre. */
data class CanalDeGrupo(val id: String, val nombre: String) { val clave get() = id.ifEmpty { nombre.lowercase() } }
/** Canales juntos con un nombre («Noticias»): sirven de filtro en Suscripciones. Un canal puede estar en varios. */
data class GrupoCanales(val id: String, val nombre: String, val canales: List<CanalDeGrupo> = emptyList(), val cuando: Long = 0, val fuera: Boolean = false) {
    fun tiene(v: Video) = canales.any { if (it.id.isNotEmpty() && v.channelId != null) it.id == v.channelId else v.author.isNotBlank() && it.nombre.equals(v.author.trim(), true) }
}

/** Lo que una cuenta eligió no ver y cómo ordenó sus canales. Como en [Biblioteca], en cada cosa manda el último cambio. */
data class Gustos(val todosOcultos: List<Oculto> = emptyList(), val todosGrupos: List<GrupoCanales> = emptyList()) {
    val ocultos get() = todosOcultos.filter { !it.fuera }.sortedByDescending { it.cuando }
    val grupos get() = todosGrupos.filter { !it.fuera }.sortedBy { it.nombre.lowercase() }

    fun ocultar(id: String, nombre: String, si: Boolean, ahora: Long = System.currentTimeMillis()): Gustos {
        val antes = todosOcultos.firstOrNull { it.id == id }
        if (!si && antes == null || !CANAL.matches(id) && !VIDEO.matches(id)) return this
        return copy(todosOcultos = (todosOcultos.filter { it.id != id } + Oculto(id, limpio(nombre, 80).ifEmpty { antes?.nombre.orEmpty() }, Biblioteca.despues(antes?.cuando, ahora), !si)).sortedByDescending { it.cuando }.take(TOPE))
    }

    fun ponerGrupo(g: GrupoCanales, ahora: Long = System.currentTimeMillis()): Gustos {
        val antes = todosGrupos.firstOrNull { it.id == g.id }
        if (antes == null && grupos.size >= TOPE_GRUPOS || g.nombre.isBlank()) return this
        return copy(todosGrupos = todosGrupos.filter { it.id != g.id } + g.copy(nombre = limpio(g.nombre, 30), canales = g.canales.distinctBy { it.clave }.take(TOPE_CANALES), cuando = Biblioteca.despues(antes?.cuando, ahora)))
    }
    fun borrarGrupo(id: String) = todosGrupos.firstOrNull { it.id == id }?.let { ponerGrupo(it.copy(fuera = true, canales = emptyList())) } ?: this

    fun mezclar(o: Gustos, ahora: Long = System.currentTimeMillis()) = Gustos(
        (todosOcultos + o.todosOcultos).groupBy { it.id }.map { (_, l) -> l.maxWith(compareBy({ it.cuando }, { it.toString() })) }.filter { !it.fuera || it.cuando > ahora - Biblioteca.MEMORIA }.sortedByDescending { it.cuando }.take(TOPE),
        (todosGrupos + o.todosGrupos).groupBy { it.id }.map { (_, l) -> l.maxWith(compareBy({ it.cuando }, { it.toString() })) }.filter { !it.fuera || it.cuando > ahora - Biblioteca.MEMORIA }.sortedByDescending { it.cuando }.take(TOPE_GRUPOS * 2),
    )

    fun huella(): String {
        val t = (todosOcultos.map { "o ${it.id} ${it.cuando} ${it.fuera}" } + todosGrupos.map { g -> "g ${g.id} ${g.cuando} ${g.fuera} ${g.nombre} ${g.canales.joinToString(",") { it.clave }}" }).sorted().joinToString("\n")
        return java.security.MessageDigest.getInstance("SHA-256").digest(t.toByteArray()).take(8).joinToString("") { "%02x".format(it) }
    }

    fun aJson(): JSONObject = JSONObject().put("o", JSONArray(todosOcultos.map { JSONObject().put("id", it.id).put("n", it.nombre).put("c", it.cuando).put("x", it.fuera) }))
        .put("g", JSONArray(todosGrupos.map { g -> JSONObject().put("id", g.id).put("n", g.nombre).put("c", g.cuando).put("x", g.fuera).put("k", JSONArray(g.canales.map { JSONObject().put("id", it.id).put("n", it.nombre) })) }))

    companion object {
        internal val CANAL = Regex("UC[A-Za-z0-9_-]{22}")
        private val VIDEO = Regex("[A-Za-z0-9_-]{11}")
        private val GRUPO = Regex("grupo:[0-9a-f-]{36}")
        private const val TOPE = 600
        const val TOPE_GRUPOS = 20
        private const val TOPE_CANALES = 200
        private const val DIA = 24L * 3600_000
        fun limpio(s: String, max: Int) = s.filter { !it.isISOControl() && it.category != CharCategory.FORMAT }.trim().take(max).trim()

        /** Lo guardado, lo que manda otro aparato o lo que trae un respaldo: lo que no tiene forma de ser lo que dice, se salta. */
        fun leer(o: JSONObject?, ahora: Long = System.currentTimeMillis()): Gustos {
            fun objetos(a: JSONArray?, tope: Int) = a?.let { x -> (0 until minOf(x.length(), tope)).mapNotNull { x.optJSONObject(it) } }.orEmpty()
            fun hora(j: JSONObject) = j.optLong("c").coerceIn(0, ahora + DIA)
            return Gustos(
                objetos(o?.optJSONArray("o"), TOPE).filter { j -> j.optString("id").let { CANAL.matches(it) || VIDEO.matches(it) } }.map { Oculto(it.optString("id"), limpio(it.optString("n"), 80), hora(it), it.optBoolean("x")) }.distinctBy { it.id },
                objetos(o?.optJSONArray("g"), TOPE_GRUPOS * 2).filter { GRUPO.matches(it.optString("id")) }.map { j ->
                    GrupoCanales(j.optString("id"), limpio(j.optString("n"), 30).ifEmpty { "Grupo" }, objetos(j.optJSONArray("k"), TOPE_CANALES).map { CanalDeGrupo(it.optString("id").takeIf(CANAL::matches).orEmpty(), limpio(it.optString("n"), 80)) }.filter { it.clave.isNotEmpty() }.distinctBy { it.clave }, hora(j), j.optBoolean("x"))
                }.distinctBy { it.id },
            )
        }
    }
}

/**
 * Los gustos de la cuenta puesta. En una cuenta sin usuario viven en su [Biblioteca] y viajan con ella a la tele; con YouTube quedan en
 * este aparato, aparte para cada cuenta, y a YouTube no se le avisa. Todo en el hilo principal.
 */
object MisGustos {
    private lateinit var p: android.content.SharedPreferences
    private var deYoutube by mutableStateOf<Map<String, Gustos>>(emptyMap())

    fun init(c: Context) {
        p = c.getSharedPreferences("gustos", Context.MODE_PRIVATE)
        deYoutube = p.all.mapNotNull { (k, v) -> runCatching { k to Gustos.leer(JSONObject(v as String)) }.getOrNull() }.toMap()
    }

    val actuales: Gustos get() = if (Yt.local) Locales.biblioteca.gustos else deYoutube[Candado.llaveActiva].let { it ?: Gustos() }

    private fun cambiar(n: Gustos) {
        if (n == actuales) return
        if (Yt.local) return Locales.ponerGustos(n)
        val k = Candado.llaveActiva
        if (!k.startsWith("y:")) return
        deYoutube = deYoutube + (k to n); p.edit().putString(k, n.aJson().toString()).apply()
    }

    private val videos by derivedStateOf { actuales.ocultos.filter { !it.canal }.mapTo(hashSetOf()) { it.id } }
    private val canales by derivedStateOf { actuales.ocultos.filter { it.canal }.mapTo(hashSetOf()) { it.id } }
    private val nombres by derivedStateOf { actuales.ocultos.filter { it.canal }.mapTo(hashSetOf()) { it.nombre.lowercase() } }

    /** ¿Se puede recomendar? Solo lo preguntan Inicio y lo que sigue a un video: buscar, un canal abierto y tus suscripciones muestran todo. */
    fun pasa(v: Video): Boolean = (v.id == null || v.id !in videos) && (if (v.channelId != null) v.channelId !in canales else v.author.isBlank() || v.author.trim().lowercase() !in nombres)

    fun ocultar(id: String, nombre: String) = cambiar(actuales.ocultar(id, nombre, true))
    fun perdonar(id: String) = cambiar(actuales.ocultar(id, "", false))

    fun crearGrupo(nombre: String): String? { val id = "grupo:" + java.util.UUID.randomUUID(); cambiar(actuales.ponerGrupo(GrupoCanales(id, Gustos.limpio(nombre, 30)))); return id.takeIf { x -> actuales.grupos.any { it.id == x } } }
    fun ponerGrupo(g: GrupoCanales) = cambiar(actuales.ponerGrupo(g))
    fun borrarGrupo(id: String) = cambiar(actuales.borrarGrupo(id))
}
