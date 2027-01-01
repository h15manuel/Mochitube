package com.mochi.tube.data

import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Una cuenta que vive solo en este aparato: no tiene usuario de YouTube, así que puede mirar y guardar, pero no opinar. */
data class Perfil(val id: String, val nombre: String)

/** Un video visto o guardado en una cuenta local. */
data class VideoLocal(val id: String, val titulo: String, val autor: String, val durMs: Long = 0, val ms: Long = 0) {
    fun aVideo() = Video(id, titulo, autor, "", "https://i.ytimg.com/vi/$id/hqdefault.jpg", durMs, null, live = false, upcoming = false, shorts = false,
        watched = if (durMs > 0) (ms * 100 / durMs).toInt().coerceIn(0, 100) else 0, channelId = null, playlistId = null, kind = Video.Kind.VIDEO, raw = null)
}

data class CanalLocal(val id: String, val nombre: String, val foto: String?)

/** Lo que guarda una cuenta local. */
data class Biblioteca(val vistos: List<VideoLocal> = emptyList(), val canales: List<CanalLocal> = emptyList(), val luego: List<VideoLocal> = emptyList()) {
    fun ver(v: VideoLocal): Biblioteca {
        val antes = vistos.firstOrNull { it.id == v.id }
        // Sin nombre todavía (la ficha no llegó): se queda con el que ya tenía.
        val n = if (v.titulo.isBlank() && antes != null) v.copy(titulo = antes.titulo, autor = antes.autor) else v
        return copy(vistos = (listOf(n) + vistos.filter { it.id != v.id }).take(TOPE_VISTOS))
    }
    fun seguir(c: CanalLocal, si: Boolean) = canales.filter { it.id != c.id }.let { l -> copy(canales = if (si) (l + c).sortedBy { it.nombre.lowercase() } else l) }
    fun guardar(v: VideoLocal, si: Boolean) = luego.filter { it.id != v.id }.let { l -> copy(luego = if (si) (listOf(v) + l).take(TOPE_VISTOS) else l) }

    fun aJson(): JSONObject = JSONObject().put("vistos", JSONArray(vistos.map(::deVideo))).put("luego", JSONArray(luego.map(::deVideo)))
        .put("canales", JSONArray(canales.map { JSONObject().put("id", it.id).put("n", it.nombre).put("f", it.foto ?: "") }))

    companion object {
        const val TOPE_VISTOS = 300
        private fun deVideo(v: VideoLocal) = JSONObject().put("id", v.id).put("t", v.titulo).put("a", v.autor).put("d", v.durMs).put("m", v.ms)
        fun leer(o: JSONObject): Biblioteca {
            fun lista(k: String) = o.optJSONArray(k) ?: JSONArray()
            fun videos(k: String) = lista(k).let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.filter { it.optString("id").isNotEmpty() }
                .map { VideoLocal(it.optString("id"), it.optString("t"), it.optString("a"), it.optLong("d"), it.optLong("m")) }
            return Biblioteca(videos("vistos"), lista("canales").let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.filter { it.optString("id").isNotEmpty() }
                .map { CanalLocal(it.optString("id"), it.optString("n"), it.optString("f").ifEmpty { null }) }, videos("luego"))
        }
    }
}

/** Las cuentas locales de este aparato. Solo valen mientras no haya una cuenta de YouTube elegida; nada de esto sale de aquí. */
object Locales {
    const val LUEGO = "local:luego"
    private const val TOPE = 8
    private lateinit var carpeta: File
    private lateinit var prefs: android.content.SharedPreferences
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val disco = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    var perfiles by mutableStateOf<List<Perfil>>(emptyList()); private set
    var actual by mutableStateOf(Perfil("", "")); private set
    var biblioteca by mutableStateOf(Biblioteca()); private set
    val caben get() = perfiles.size < TOPE

    fun init(c: Context) {
        carpeta = File(c.filesDir, "perfiles"); prefs = c.getSharedPreferences("perfiles", Context.MODE_PRIVATE)
        perfiles = runCatching { JSONArray(prefs.getString("lista", "[]")).let { a -> (0 until a.length()).map { a.getJSONObject(it) }.map { Perfil(it.getString("id"), it.getString("n")) } } }.getOrDefault(emptyList())
        if (perfiles.isEmpty()) anotar(listOf(Perfil(nuevoId(), "Invitado")))
        cargar(perfiles.firstOrNull { it.id == prefs.getString("actual", null) } ?: perfiles.first())
    }

    private fun nuevoId() = UUID.randomUUID().toString()
    private fun archivo(p: Perfil) = AtomicFile(File(carpeta, p.id + ".json"))

    private fun anotar(l: List<Perfil>) { perfiles = l; prefs.edit().putString("lista", JSONArray(l.map { JSONObject().put("id", it.id).put("n", it.nombre) }).toString()).apply() }

    private fun cargar(p: Perfil) {
        actual = p; prefs.edit().putString("actual", p.id).apply()
        biblioteca = if (archivo(p).baseFile.exists()) runCatching { Biblioteca.leer(JSONObject(String(archivo(p).readFully()))) }.getOrDefault(Biblioteca()) else Biblioteca()
    }

    private fun cambiar(b: Biblioteca) {
        biblioteca = b
        val p = actual
        disco.launch {
            if (perfiles.none { it.id == p.id }) return@launch
            runCatching { carpeta.mkdirs(); val f = archivo(p); val s = f.startWrite(); try { s.write(b.aJson().toString().toByteArray()); f.finishWrite(s) } catch (e: Exception) { f.failWrite(s); throw e } }
                .onFailure { android.util.Log.w("MochiTube", "Cuenta local: no se pudo guardar (${it.javaClass.simpleName})") }
        }
    }

    // ---------- Cuentas ----------

    fun limpio(n: String) = n.filter { !it.isISOControl() }.trim().take(24)

    /** Crea una cuenta y la deja puesta. Null si el nombre no sirve o ya no caben más. */
    fun crear(nombre: String): Perfil? {
        val n = limpio(nombre)
        if (n.isEmpty() || !caben) return null
        return Perfil(nuevoId(), n).also { anotar(perfiles + it); cargar(it) }
    }

    fun elegir(p: Perfil) { if (p.id != actual.id) cargar(p) }

    fun renombrar(p: Perfil, nombre: String) {
        val n = limpio(nombre).ifEmpty { return }
        anotar(perfiles.map { if (it.id == p.id) it.copy(nombre = n) else it })
        if (actual.id == p.id) actual = actual.copy(nombre = n)
    }

    /** Siempre queda al menos una. */
    fun borrar(p: Perfil) {
        if (perfiles.size < 2) return
        val quedan = perfiles.filter { it.id != p.id }
        anotar(quedan)
        if (actual.id == p.id) cargar(quedan.first())
        disco.launch { runCatching { archivo(p).delete() } }
    }

    // ---------- Lo que guarda ----------

    fun sigue(canal: String?) = canal != null && biblioteca.canales.any { it.id == canal }
    fun guardado(id: String?) = id != null && biblioteca.luego.any { it.id == id }
    fun seguir(c: CanalLocal, si: Boolean) = cambiar(biblioteca.seguir(c, si))
    fun guardar(v: VideoLocal, si: Boolean) = cambiar(biblioteca.guardar(v, si))
    fun vio(v: VideoLocal) = cambiar(biblioteca.ver(v))

    fun historial() = Fila("", biblioteca.vistos.map { it.aVideo() }, null)
    fun luego() = Fila("", biblioteca.luego.map { it.aVideo() }, null)
    fun listas(): Fila? = biblioteca.luego.firstOrNull()?.let { v ->
        Fila("", listOf(v.aVideo().copy(id = null, title = "Ver más tarde", author = "", durationMs = 0, watched = 0, badge = biblioteca.luego.size.toString(), playlistId = LUEGO, kind = Video.Kind.PLAYLIST)), null)
    }
    fun canales() = Fila("", biblioteca.canales.map { c -> Video(null, c.nombre, "", "", c.foto, 0, null, live = false, upcoming = false, shorts = false, watched = 0, channelId = c.id, playlistId = null, kind = Video.Kind.CHANNEL, raw = null) }, null)

    /** Lo nuevo de los canales que sigue esta cuenta, de lo más nuevo a lo más viejo. */
    suspend fun novedades(): Fila = coroutineScope {
        val turno = Semaphore(4)
        val porCanal = biblioteca.canales.map { c -> async { turno.withPermit { intentar { Yt.canal(c.id) }.map { f ->
            f.flatMap { it.items }.filter { it.kind == Video.Kind.VIDEO && !it.shorts && !it.upcoming }.distinctBy { it.id }.take(10).map { if (it.author.isBlank()) it.copy(author = c.nombre) else it }
        } } } }.awaitAll()
        // Sin internet ninguno contesta: es un error, no una lista vacía.
        if (porCanal.isNotEmpty() && porCanal.all { it.isFailure }) throw porCanal.first().exceptionOrNull()!!
        Fila("", porCanal.flatMap { it.getOrDefault(emptyList()) }.distinctBy { it.id }.sortedBy { if (it.live) -1L else haceCuanto(it.info) }, null)
    }

    /** «Para ti» sin cuenta: lo que YouTube sugiere junto a lo último que viste aquí. Cada vez mezcla otros. */
    suspend fun paraTi(): Fila? = coroutineScope {
        val vistos = biblioteca.vistos
        if (vistos.isEmpty()) return@coroutineScope null
        val semillas = (vistos.take(2) + vistos.drop(2).take(15).shuffled().take(2)).distinctBy { it.id }
        val ya = vistos.mapTo(hashSetOf()) { it.id }
        val l = semillas.map { s -> async { intentar { Yt.ficha(s.id) }.getOrNull()?.suggestions.orEmpty().flatMap { it.items }.filter { it.kind == Video.Kind.VIDEO && !it.shorts && it.id !in ya }.take(14) } }.awaitAll()
        // De a uno por cada video visto, para que no salga todo del mismo tema.
        val mezcla = (0 until 14).flatMap { i -> l.mapNotNull { it.getOrNull(i) } }.distinctBy { it.id }
        if (mezcla.size < 6) null else Fila("", mezcla, null)
    }

    /** «hace 3 días» → minutos. Lo que no se entiende va al final. */
    internal fun haceCuanto(info: String): Long {
        val m = Regex("(\\d+)\\s*(segundo|minuto|hora|día|dia|semana|mes|año|second|minute|hour|day|week|month|year)", RegexOption.IGNORE_CASE).findAll(info).lastOrNull() ?: return Long.MAX_VALUE
        val n = m.groupValues[1].toLongOrNull() ?: return Long.MAX_VALUE
        return n * when (m.groupValues[2].lowercase()) {
            "segundo", "second" -> 0L; "minuto", "minute" -> 1L; "hora", "hour" -> 60L; "día", "dia", "day" -> 1_440L
            "semana", "week" -> 10_080L; "mes", "month" -> 43_200L; else -> 525_600L
        }
    }
}
