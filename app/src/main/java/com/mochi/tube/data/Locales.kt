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

/**
 * Una cuenta que vive en tus aparatos: no tiene usuario de YouTube, así que puede mirar y guardar, pero no opinar.
 * [imagen]: «d:dibujo:tono», o «f:número» si es una foto. [cuando]: último cambio de nombre, imagen o clave.
 * [grupo] y [con]: si se sincroniza, el nombre que comparte con sus copias y los aparatos con los que se confirmó.
 */
data class Perfil(val id: String, val nombre: String, val imagen: String = "", val clave: String = "", val cuando: Long = 0, val grupo: String = "", val con: Set<String> = emptySet())

/** Las cuentas locales de este aparato. Solo valen mientras no haya una cuenta de YouTube elegida. Todo en el hilo principal. */
object Locales {
    const val LUEGO = Biblioteca.LUEGO
    private const val TOPE = 8
    const val INVITADO = "Invitado"
    private lateinit var carpeta: File
    private lateinit var prefs: android.content.SharedPreferences
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val disco = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    /** Lo ya leído: manda sobre el archivo, que se escribe después. */
    private val memoria = HashMap<String, Biblioteca>()

    var perfiles by mutableStateOf<List<Perfil>>(emptyList()); private set
    var actual by mutableStateOf(Perfil("", "")); private set
    var biblioteca by mutableStateOf(Biblioteca()); private set
    val caben get() = perfiles.size < TOPE
    /** Algo cambió aquí y hay que contárselo a sus copias (ver enlace/Sincro). */
    var alCambiar: ((Perfil) -> Unit)? = null

    fun init(c: Context) {
        carpeta = File(c.filesDir, "perfiles"); prefs = c.getSharedPreferences("perfiles", Context.MODE_PRIVATE)
        val crudo = prefs.getString("lista", null)
        // Una por una: si alguna no se entiende, las demás siguen estando.
        perfiles = runCatching { JSONArray(crudo ?: "[]") }.getOrNull()?.let { a -> (0 until a.length()).mapNotNull { n -> runCatching {
            val j = a.getJSONObject(n)
            Perfil(j.getString("id"), j.getString("n"), j.optString("i"), j.optString("k"), j.optLong("c"), j.optString("g"), j.optJSONArray("con")?.let { x -> (0 until x.length()).map { x.getString(it) } }.orEmpty().toSet())
        }.getOrNull() } }.orEmpty()
        if (crudo != null && perfiles.isEmpty()) { android.util.Log.w("MochiTube", "Cuentas locales: no se pudieron leer"); prefs.edit().putString("lista_ilegible", crudo).commit() }
        recien += prefs.getStringSet("recien", emptySet()).orEmpty()
        if (perfiles.isEmpty()) anotar(listOf(Perfil(nuevoId(), INVITADO)))
        poner(perfiles.firstOrNull { it.id == prefs.getString("actual", null) } ?: perfiles.first())
    }

    private fun nuevoId() = UUID.randomUUID().toString()
    private fun archivo(id: String) = AtomicFile(File(carpeta, "$id.json"))
    fun foto(p: Perfil): File? = if (p.imagen.startsWith("f:")) File(carpeta, "${p.id}.jpg") else null

    private fun anotar(l: List<Perfil>) {
        perfiles = l
        l.firstOrNull { it.id == actual.id }?.let { actual = it }
        prefs.edit().putString("lista", JSONArray(l.map { JSONObject().put("id", it.id).put("n", it.nombre).put("i", it.imagen).put("k", it.clave).put("c", it.cuando).put("g", it.grupo).put("con", JSONArray(it.con.toList())) }).toString()).apply()
    }

    private fun poner(p: Perfil) { actual = p; prefs.edit().putString("actual", p.id).apply(); biblioteca = de(p) }

    /** Lo que guarda una cuenta, esté puesta o no. */
    fun de(p: Perfil): Biblioteca = memoria.getOrPut(p.id) {
        if (archivo(p.id).baseFile.exists()) runCatching { Biblioteca.leer(JSONObject(String(archivo(p.id).readFully()))) }
            .onFailure { android.util.Log.w("MochiTube", "Cuenta local: no se pudo leer (${it.javaClass.simpleName})") }.getOrDefault(Biblioteca()) else Biblioteca()
    }

    private fun escribir(p: Perfil, b: Biblioteca) {
        if (perfiles.none { it.id == p.id }) return
        memoria[p.id] = b
        if (p.id == actual.id) biblioteca = b
        disco.launch {
            if (perfiles.none { it.id == p.id }) return@launch
            runCatching { carpeta.mkdirs(); val f = archivo(p.id); val s = f.startWrite(); try { s.write(b.aJson().toString().toByteArray()); f.finishWrite(s) } catch (e: Exception) { f.failWrite(s); throw e } }
                .onFailure { android.util.Log.w("MochiTube", "Cuenta local: no se pudo guardar (${it.javaClass.simpleName})") }
        }
    }

    private fun cambiar(b: Biblioteca) { if (b == biblioteca) return; escribir(actual, b); alCambiar?.invoke(actual) }

    // ---------- Cuentas ----------

    fun limpio(n: String) = n.filter { !it.isISOControl() && it.category != CharCategory.FORMAT }.trim().take(24)

    /** Crea una cuenta, sin ponerla. Null si el nombre no sirve o ya no caben más. */
    fun crear(nombre: String, imagen: String = "", cuando: Long = System.currentTimeMillis()): Perfil? {
        val n = limpio(nombre)
        if (n.isEmpty() || !caben) return null
        return Perfil(nuevoId(), n, imagen, cuando = cuando).also { anotar(perfiles + it) }
    }

    fun elegir(p: Perfil) { perfiles.firstOrNull { it.id == p.id }?.let { if (it.id != actual.id) poner(it) } }

    /** Nombre, imagen o clave. */
    private fun retocar(p: Perfil, cambio: (Perfil) -> Perfil) {
        val n = perfiles.firstOrNull { it.id == p.id } ?: return
        val x = cambio(n).copy(cuando = Biblioteca.despues(n.cuando, System.currentTimeMillis()))
        anotar(perfiles.map { if (it.id == p.id) x else it }); alCambiar?.invoke(x)
    }

    fun renombrar(p: Perfil, nombre: String) { val n = limpio(nombre).ifEmpty { return }; retocar(p) { it.copy(nombre = n) } }
    fun ponerDibujo(p: Perfil, imagen: String) { retocar(p) { it.copy(imagen = imagen) }; File(carpeta, "${p.id}.jpg").delete() }
    fun ponerFoto(p: Perfil, jpeg: ByteArray) { carpeta.mkdirs(); File(carpeta, "${p.id}.jpg").writeBytes(jpeg); retocar(p) { it.copy(imagen = "f:${System.currentTimeMillis()}") } }
    /** [guardada] ya viene revuelta (ver [Clave]); vacía la quita. */
    fun ponerClave(p: Perfil, guardada: String) = retocar(p) { it.copy(clave = guardada) }

    /** Siempre queda al menos una. En los otros aparatos la cuenta sigue. */
    fun borrar(p: Perfil) {
        if (perfiles.size < 2) return
        val quedan = perfiles.filter { it.id != p.id }
        anotar(quedan); memoria.remove(p.id)
        if (actual.id == p.id) poner(quedan.first())
        disco.launch { runCatching { archivo(p.id).delete(); File(carpeta, "${p.id}.jpg").delete() } }
    }

    // ---------- Sincronizar ----------

    /** La cuenta que comparte [grupo] con ese aparato, si se confirmó con él. */
    fun compartida(grupo: String, aparato: String) = perfiles.firstOrNull { grupo.isNotEmpty() && it.grupo == grupo && aparato in it.con }
    /** Recién unidas: al juntarse por primera vez, si solo una tenía clave, la clave queda. */
    private val recien = hashSetOf<String>()
    /** [cede]: el nombre y la imagen que mandan son los del otro aparato, aunque estos se hayan tocado después. */
    fun unir(p: Perfil, grupo: String, aparato: String, cede: Boolean = false) { marcarRecien(p.id, true); anotar(perfiles.map { if (it.id == p.id) it.copy(grupo = grupo, con = it.con + aparato, cuando = if (cede) 0 else it.cuando) else it }) }
    private fun marcarRecien(id: String, si: Boolean): Boolean { val n = id in recien; if (n != si) { if (si) recien += id else recien -= id; prefs.edit().putStringSet("recien", HashSet(recien)).commit() }; return n }
    fun soltar(p: Perfil, aparato: String) = anotar(perfiles.map { if (it.id == p.id) (it.con - aparato).let { c -> it.copy(con = c, grupo = if (c.isEmpty()) "" else it.grupo) } else it })
    fun olvidarAparato(aparato: String) = perfiles.filter { aparato in it.con }.forEach { soltar(it, aparato) }

    /** Junta lo que mandó el otro aparato con lo de aquí. */
    fun juntar(id: String, otra: Biblioteca, ficha: Perfil?, foto: ByteArray?) {
        val p = perfiles.firstOrNull { it.id == id } ?: return
        val nuevas = marcarRecien(id, false)
        val suya = if (nuevas) ficha?.clave.orEmpty() else ""
        if (ficha != null && ficha.cuando > p.cuando) {
            val clave = if (nuevas) ficha.clave.ifEmpty { p.clave } else ficha.clave
            if (ficha.imagen.startsWith("f:")) { if (foto != null) { carpeta.mkdirs(); File(carpeta, "$id.jpg").writeBytes(foto) } } else File(carpeta, "$id.jpg").delete()
            anotar(perfiles.map { if (it.id == id) it.copy(nombre = ficha.nombre, imagen = if (ficha.imagen.startsWith("f:") && foto == null) it.imagen else ficha.imagen, clave = clave, cuando = if (clave == ficha.clave) ficha.cuando else ficha.cuando + 1) else it })
        } else if (suya.isNotEmpty() && p.clave.isEmpty()) anotar(perfiles.map { if (it.id == id) it.copy(clave = suya, cuando = p.cuando + 1) else it })
        val b = de(p); val m = b.mezclar(otra)
        if (m.huella() != b.huella() || m.gustos.huella() != b.gustos.huella()) escribir(p, m)
        // Lo quitaron en el otro aparato mientras suena aquí: el próximo guardado no lo devuelve.
        if (p.id == actual.id && Yt.local) com.mochi.tube.player.Reproductor.actual?.videoId?.let { v -> if (m.vistos.any { it.id == v && it.fuera } && b.vistos.any { it.id == v && !it.fuera }) com.mochi.tube.player.Reproductor.noAnotar(v, true) }
    }

    // ---------- Lo que guarda la cuenta puesta ----------

    fun sigue(canal: String?) = canal != null && biblioteca.todosCanales.any { it.id == canal && !it.fuera }
    fun guardado(id: String?) = id != null && biblioteca.listas.any { it.tiene(id) }
    fun seguir(c: CanalLocal, si: Boolean) = cambiar(biblioteca.seguir(c, si))
    fun ponerGustos(g: Gustos) = cambiar(biblioteca.copy(gustos = g))
    fun guardar(v: VideoLocal, si: Boolean) = cambiar(biblioteca.guardar(v, si))
    fun vio(v: VideoLocal) = cambiar(biblioteca.ver(v))
    fun enHistorial(id: String?) = id != null && biblioteca.vistos.any { it.id == id && !it.fuera }
    fun sacarVisto(id: String) = cambiar(biblioteca.sacarVisto(id))
    fun ponerEn(lista: String, v: VideoLocal, si: Boolean) = cambiar(biblioteca.poner(lista, v, si))
    /** Crea una lista y devuelve su id, o null si el nombre no sirve o ya hay demasiadas. */
    fun crearLista(nombre: String): String? {
        val n = Biblioteca.nombreDeLista(nombre).ifEmpty { return null }
        val id = "local:" + nuevoId()
        cambiar(biblioteca.crearLista(id, n)); return id.takeIf { biblioteca.lista(it) != null }
    }
    fun renombrarLista(id: String, nombre: String) { val n = Biblioteca.nombreDeLista(nombre).ifEmpty { return }; cambiar(biblioteca.renombrarLista(id, n)) }
    fun borrarLista(id: String) = cambiar(biblioteca.borrarLista(id))

    /** Lo que se trajo de YouTube entra a [p] sin pisar lo que ya tenía. Devuelve cuántas listas no cupieron. */
    fun importar(p: Perfil, vistos: List<VideoLocal>, canales: List<CanalLocal>, listas: List<ListaLocal>, gustos: Gustos = Gustos()): Int {
        val b = de(p)
        val ya = b.vistos.mapTo(hashSetOf()) { it.id }; val sigo = b.todosCanales.filter { !it.fuera }.mapTo(hashSetOf()) { it.id }
        var n = canales.filter { it.id !in sigo }.fold(b) { x, c -> x.seguir(c, true) }
        listas.forEach { l ->
            if (n.lista(l.id) == null && l.id != LUEGO) n = n.crearLista(l.id, l.nombre, Biblioteca.despues(n.todasListas.firstOrNull { it.id == l.id }?.cuando, System.currentTimeMillis()))
            l.todos.forEach { v -> if (n.lista(l.id)?.tiene(v.id) != true) n = n.poner(l.id, v, true, v.cuando) }
        }
        n = n.copy(vistos = (n.vistos + vistos.filter { it.id !in ya && !it.fuera }).sortedByDescending { it.cuando }.take(Biblioteca.TOPE_VISTOS))
        gustos.ocultos.filter { o -> n.gustos.ocultos.none { it.id == o.id } }.forEach { o -> n = n.copy(gustos = n.gustos.ocultar(o.id, o.nombre, true)) }
        gustos.grupos.filter { g -> n.gustos.grupos.none { it.id == g.id } }.forEach { g -> n = n.copy(gustos = n.gustos.ponerGrupo(g)) }
        if (n != b) { escribir(p, n); alCambiar?.invoke(p) }
        return listas.count { n.lista(it.id) == null }
    }

    fun historial() = Fila("", biblioteca.historial.map { it.aVideo() }, null)
    fun esLista(id: String?) = id != null && id.startsWith("local:")
    fun abrirLista(id: String) = Fila("", biblioteca.lista(id)?.videos.orEmpty().map { it.aVideo() }, null)
    fun listas(): Fila? = biblioteca.listas.takeIf { it.isNotEmpty() }?.let { l ->
        Fila("", l.map { x -> val v = x.videos
            Video(null, x.nombre, "", "", v.firstOrNull()?.let { "https://i.ytimg.com/vi/${it.id}/hqdefault.jpg" }, 0, if (v.size == 1) "1 video" else "${v.size} videos", live = false, upcoming = false, shorts = false, watched = 0, channelId = null, playlistId = x.id, kind = Video.Kind.PLAYLIST, raw = null) }, null)
    }
    fun canales() = Fila("", biblioteca.canales.map { c -> Video(null, c.nombre, "", "", c.foto, 0, null, live = false, upcoming = false, shorts = false, watched = 0, channelId = c.id, playlistId = null, kind = Video.Kind.CHANNEL, raw = null) }, null)

    private class Ultimos(val cuando: Long, val videos: List<Video>)
    private val ultimos = java.util.concurrent.ConcurrentHashMap<String, Ultimos>()
    private const val TANDA = 40
    private const val MEDIO_ANO = 183 * 1_440L

    /**
     * Lo nuevo de los canales que sigue la cuenta, de lo más nuevo a lo más viejo. Hay que preguntar canal por canal, así que con muchos va de a
     * [TANDA]: primero los que más se ven aquí, y al bajar los demás. Cada pantalla lleva su propia cuenta de por dónde va.
     */
    class Novedades(
        /** Solo estos canales (un grupo), con la cuenta que sea; null = los que sigue la cuenta local. */
        private val solo: List<CanalLocal>? = null,
        /** Lo de un canal del que YouTube no dijo el id, por su nombre. */
        private val sinId: suspend (String) -> Fila? = { null },
    ) {
        private var porVer: List<CanalLocal> = emptyList()

        suspend fun primera(): Fila {
            val vistos = biblioteca.historial.withIndex().groupBy({ it.value.autor.lowercase() }, { 1f / (it.index + 8) }).mapValues { it.value.sum() }
            porVer = (solo ?: biblioteca.canales).sortedByDescending { vistos[it.nombre.lowercase()] ?: 0f }
            return mas() ?: Fila("", emptyList(), null)
        }

        /** Los canales que siguen; null si ya no quedan. */
        suspend fun mas(): Fila? {
            val van = porVer.take(TANDA).ifEmpty { return null }
            val ahora = System.currentTimeMillis()
            val porCanal = coroutineScope {
                val turno = Semaphore(8)
                van.map { c -> async { turno.withPermit {
                    val llave = c.id.ifEmpty { "n:" + c.nombre.lowercase() }
                    val ya = ultimos[llave]?.takeIf { ahora - it.cuando < 20 * 60_000L }
                    if (ya != null) Result.success(ya.videos) else intentar { if (c.id.isNotEmpty()) Yt.canal(c.id) else listOfNotNull(sinId(c.nombre)) }.map { f ->
                        f.flatMap { it.items }.filter { it.kind == Video.Kind.VIDEO && !it.shorts && !it.upcoming }.distinctBy { it.id }.take(10).map { if (it.author.isBlank()) it.copy(author = c.nombre) else it }
                            .also { ultimos[llave] = Ultimos(ahora, it) }
                    }
                } } }.awaitAll()
            }
            // Sin internet ninguno contesta: es un error, no una lista vacía. Los canales se descuentan recién ahora: un corte a medias no los pierde.
            if (porCanal.all { it.isFailure }) throw porCanal.first().exceptionOrNull()!!
            porVer = porVer.drop(van.size)
            val todos = porCanal.flatMap { it.getOrDefault(emptyList()) }.distinctBy { it.id }.map { (if (it.live) -1L else haceCuanto(it.info)) to it }.sortedBy { it.first }
            // Lo de hace más de medio año no es novedad: los canales abandonados no tapan a los que siguen.
            return Fila("", todos.filter { it.first < MEDIO_ANO }.ifEmpty { todos.take(5) }.map { it.second }, null)
        }
    }

    /** «Para ti» sin cuenta: lo que YouTube sugiere junto a lo último que viste aquí. Cada vez mezcla otros. */
    suspend fun paraTi(): Fila? = coroutineScope {
        val vistos = biblioteca.historial
        if (vistos.isEmpty()) return@coroutineScope null
        val semillas = (vistos.take(2) + vistos.drop(2).take(15).shuffled().take(2)).distinctBy { it.id }
        val ya = vistos.mapTo(hashSetOf()) { it.id }
        val l = semillas.map { s -> async { intentar { Yt.ficha(s.id) }.getOrNull()?.suggestions.orEmpty().flatMap { it.items }.filter { it.kind == Video.Kind.VIDEO && !it.shorts && it.id !in ya }.take(14) } }.awaitAll()
        // De a uno por cada video visto, para que no salga todo del mismo tema.
        val mezcla = (0 until 14).flatMap { i -> l.mapNotNull { it.getOrNull(i) } }.distinctBy { it.id }
        if (mezcla.size < 6) null else Fila("", mezcla, null)
    }

    private val HACE = Regex("""(\d+)\s*(segundos?|seconds?|seg|s|minutos?|minutes?|min|horas?|hours?|h|días?|dias?|days?|d|semanas?|weeks?|sem|w|mes(?:es)?|months?|mo|años?|years?|a|y)(?![\p{L}])""", RegexOption.IGNORE_CASE)

    /** «hace 3 días», «hace 5 h», «16y ago» → minutos. Lo que no se entiende va al final. */
    internal fun haceCuanto(info: String): Long {
        // Solo lo que va junto a «hace»: las vistas también traen números y letras.
        val t = info.split("·", "•", "\u2003", "\u2002").lastOrNull { it.contains("hace", true) || it.contains("ago", true) } ?: info
        val m = HACE.findAll(if (t.contains("hace", true)) t.substring(t.lowercase().lastIndexOf("hace")) else t).lastOrNull() ?: return Long.MAX_VALUE
        val n = m.groupValues[1].toLongOrNull() ?: return Long.MAX_VALUE
        val u = m.groupValues[2].lowercase()
        return n * when {
            u == "s" || u.startsWith("se") && !u.startsWith("sem") -> 0L
            u.startsWith("min") -> 1L; u.startsWith("h") -> 60L; u.startsWith("d") -> 1_440L
            u.startsWith("sem") || u.startsWith("w") -> 10_080L; u.startsWith("m") -> 43_200L; else -> 525_600L
        }
    }
}
