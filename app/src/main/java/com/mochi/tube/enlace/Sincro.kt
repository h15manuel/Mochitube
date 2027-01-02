package com.mochi.tube.enlace

import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mochi.tube.data.Biblioteca
import com.mochi.tube.data.Clave
import com.mochi.tube.data.Locales
import com.mochi.tube.data.Perfil
import com.mochi.tube.data.intentar
import com.mochi.tube.ui.Dibujos
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.security.SecureRandom
import java.util.UUID

/**
 * La misma cuenta local en el celular y en la tele. Viaja por la conexión cifrada de dos aparatos ya conectados, sin internet.
 * Estar conectados no basta: la primera vez, para cada cuenta, los dos muestran un número y en los dos hay que decir que es la misma.
 * Después el celular llama solo, cada vez que se abre y cuando algo cambia; la tele contesta aunque Mochi Tube no se vea.
 */
object Sincro {
    enum class Fase { LLAMANDO, CONFIRMAR, ESPERANDO, LISTO, FALLO }
    /** En el celular: la cuenta [cuenta] uniéndose con la tele [tele]. */
    data class Union(val cuenta: Perfil, val tele: String, val numero: String, val fase: Fase, val aviso: String = "")
    /** En la tele: lo que pide el celular. */
    data class Llegada(val numero: String, val de: String, val nombre: String, val imagen: String, val grupo: String)

    private const val MAXIMO = 8 * 1024 * 1024
    private const val TOPE_FOTO = 150 * 1024
    private const val PERSONA = 90_000L
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val turno = Mutex()

    var union by mutableStateOf<Union?>(null); private set
    var llegada by mutableStateOf<Llegada?>(null); private set
    /** Cuándo quedó al día cada cuenta (desde que se abrió la app). */
    val alDia = mutableStateMapOf<String, Long>()
    private var mia: CompletableDeferred<Boolean>? = null
    private var suyaEnTele: CompletableDeferred<Pair<Boolean, Perfil?>>? = null
    private var uniendo: Job? = null
    private var rueda: Job? = null
    private val pendientes = HashMap<String, Job>()

    fun init() { Locales.alCambiar = { p -> if (!com.mochi.tube.data.Aparato.esTele && p.con.isNotEmpty()) pronto(p.id) } }

    /** Varios cambios seguidos van en un solo viaje. */
    private fun pronto(id: String) { pendientes.remove(id)?.cancel(); pendientes[id] = alcance.launch { delay(4_000); pendientes.remove(id); conTodas(id) } }

    /** El celular: mientras se ve, se pone al día solo. */
    fun visible(si: Boolean) {
        rueda?.cancel(); rueda = null
        if (!si || com.mochi.tube.data.Aparato.esTele) return
        rueda = alcance.launch { delay(2_000); while (isActive) { Locales.perfiles.filter { it.con.isNotEmpty() }.forEach { conTodas(it.id) }; delay(60_000) } }
    }

    private suspend fun conTodas(id: String) {
        val p = Locales.perfiles.firstOrNull { it.id == id } ?: return
        Dispositivos.teles.filter { it.id in p.con }.forEach { t ->
            // La tele apagada o lejos no es un error: se intenta a la próxima.
            intentar { turno.withLock { sincronizar(id, t) } }.onFailure { Log.i("MochiTube", "Cuentas: no se pudo sincronizar (${it.javaClass.simpleName})") }
        }
    }

    fun ahora(p: Perfil) { alcance.launch { conTodas(p.id) } }
    fun dejar(p: Perfil) { p.con.forEach { Locales.soltar(p, it) }; alDia.remove(p.id) }

    // ---------- El celular ----------

    /** Empieza a unir [p] con [t]. Se sigue en [union]. */
    fun unir(p: Perfil, t: Vinculado) {
        if (uniendo?.isActive == true) return
        val numero = "%06d".format(java.util.Locale.ROOT, SecureRandom().nextInt(1_000_000))
        union = Union(p, t.nombre, numero, Fase.LLAMANDO)
        uniendo = alcance.launch {
            val mal = intentar { withContext(Dispatchers.IO) { proponer(p, t, numero) } }.getOrElse { e ->
                when (e) { is java.net.SocketTimeoutException -> "Se acabó el tiempo. Prueba de nuevo"; is java.io.EOFException -> "Actualiza Mochi Tube en la tele y prueba de nuevo"; else -> "No pude llamar a ${t.nombre}. Tiene que estar encendida y en el mismo Wi-Fi" }
            }
            union = union?.copy(fase = if (mal == null) Fase.LISTO else Fase.FALLO, aviso = mal.orEmpty())
            if (mal == null) conTodas(p.id)
        }
    }

    fun responder(si: Boolean) { union = union?.copy(fase = Fase.ESPERANDO); mia?.complete(si) }
    fun cerrarUnion() { mia?.complete(false); val u = uniendo; uniendo = null; union = null; alcance.launch { delay(500); u?.cancel() } }

    /** null = quedaron unidas; si no, qué pasó. */
    private suspend fun proponer(p: Perfil, t: Vinculado, numero: String): String? {
        Dispositivos.llamar(t).use { c ->
        c.socket.soTimeout = 15_000
        c.canal.mandar(Mensajes.escribir(Orden.Cuenta("unir", p.grupo, "", numero, p.nombre, p.imagen)))
        when (JSONObject(String(c.canal.recibir())).optString("r")) {
            "mira" -> {}
            "vista" -> return "Abre Mochi Tube en ${t.nombre} y prueba de nuevo"
            else -> return "${t.nombre} está ocupada. Espera un momento"
        }
        c.socket.soTimeout = (PERSONA + 10_000).toInt()
        val yo = CompletableDeferred<Boolean>()
        withContext(Dispatchers.Main) { mia = yo; union = union?.copy(fase = Fase.CONFIRMAR) }
        // Se escucha mientras la persona mira el número: si en la tele dijeron que no, aquí se cierra también.
        val suya = alcance.async(Dispatchers.IO) { intentar { JSONObject(String(c.canal.recibir())) }.getOrNull() }
        val vigia = alcance.launch { if (suya.await()?.optBoolean("si") != true) yo.complete(false) }
        val digo = withTimeoutOrNull(PERSONA) { yo.await() } == true
        intentar { c.canal.mandar(JSONObject().put("si", digo).toString().toByteArray()) }
        val r = if (digo) suya.await() else null
        vigia.cancel(); suya.cancel()
        val grupo = r?.optString("g").orEmpty()
        if (r?.optBoolean("si") != true || !GRUPO.matches(grupo)) return "No se unieron: hay que confirmarlo en los dos"
        // La última palabra es de aquí: si se canceló mientras la tele confirmaba, no se une nada en ninguna de las dos.
        if (!withContext(Dispatchers.Main) { union != null }) return "Cancelado"
        c.canal.mandar(JSONObject().put("fin", true).toString().toByteArray())
        withContext(Dispatchers.Main) { Locales.perfiles.firstOrNull { it.id == p.id }?.let { Locales.unir(it, grupo, t.id) } }
        }
        return null
    }

    private suspend fun sincronizar(id: String, t: Vinculado) {
        suspend fun mia() = withContext(Dispatchers.Main) { Locales.perfiles.firstOrNull { it.id == id }?.let { it to Locales.de(it) } }
        val (p, b) = mia() ?: return
        val quedo = withContext(Dispatchers.IO) {
            Dispositivos.llamar(t).use { c ->
                c.canal.mandar(Mensajes.escribir(Orden.Cuenta("datos", p.grupo, huella(p, b), "", "", "", b.gustos.huella())))
                val r = JSONObject(String(c.canal.recibir(MAXIMO)))
                when (r.optString("r")) {
                    "igual" -> true
                    "datos" -> {
                        juntar(id, r.getJSONObject("d"))
                        val (p2, b2) = mia() ?: return@use true
                        c.canal.mandar(paquete(p2, b2))
                        JSONObject(String(c.canal.recibir())).optString("r") == "listo"
                    }
                    "no" -> { withContext(Dispatchers.Main) { Locales.perfiles.firstOrNull { it.id == id }?.let { Locales.soltar(it, t.id) } }; false }
                    else -> false
                }
            }
        }
        if (quedo) alDia[id] = System.currentTimeMillis() else alDia.remove(id)
    }

    // ---------- La tele ----------

    internal suspend fun atender(s: java.net.Socket, canal: Canal, de: String, o: Orden.Cuenta) {
        fun di(r: String) = canal.mandar(JSONObject().put("r", r).toString().toByteArray())
        if (o.paso == "datos") {
            val (p, b) = withContext(Dispatchers.Main) { Locales.compartida(o.grupo, de)?.let { it to Locales.de(it) } } ?: return di("no")
            if (huella(p, b) == o.huella && (o.gustos.isEmpty() || o.gustos == b.gustos.huella())) { withContext(Dispatchers.Main) { alDia[p.id] = System.currentTimeMillis() }; return di("igual") }
            canal.mandar(paquete(p, b, JSONObject().put("r", "datos")))
            juntar(p.id, JSONObject(String(canal.recibir(MAXIMO))))
            withContext(Dispatchers.Main) { alDia[p.id] = System.currentTimeMillis() }
            return di("listo")
        }
        val respuesta = CompletableDeferred<Pair<Boolean, Perfil?>>()
        val libre = withContext(Dispatchers.Main) { if (suyaEnTele != null) false else { suyaEnTele = respuesta; true } }
        if (!libre) return di("ocupada")
        try {
            if (!ReceptorTele.mostrarse()) return di("vista")
            di("mira")
            s.soTimeout = (PERSONA + 10_000).toInt()
            val nombre = Dispositivos.vinculados.firstOrNull { it.id == de }?.nombre ?: "Tu celular"
            withContext(Dispatchers.Main) { llegada = Llegada(o.numero, nombre, o.nombre, o.imagen, o.grupo) }
            val suya = alcance.async(Dispatchers.IO) { intentar { JSONObject(String(canal.recibir())).optBoolean("si") }.getOrDefault(false) }
            val vigia = alcance.launch { if (!suya.await()) respuesta.complete(false to null) }
            val (si, elegida) = withTimeoutOrNull(PERSONA) { respuesta.await() } ?: (false to null)
            val grupo = elegida?.grupo?.ifEmpty { null } ?: o.grupo.ifEmpty { null } ?: UUID.randomUUID().toString()
            intentar { canal.mandar(JSONObject().put("si", si).put("g", if (si) grupo else "").toString().toByteArray()) }
            s.soTimeout = 15_000
            val quedo = si && suya.await() && intentar { JSONObject(String(canal.recibir())).optBoolean("fin") }.getOrDefault(false)
            vigia.cancel(); suya.cancel()
            if (quedo) withContext(Dispatchers.Main) {
                val p = if (elegida != null) Locales.perfiles.firstOrNull { it.id == elegida.id } else Locales.crear(o.nombre, o.imagen.takeIf { it.startsWith("d:") }.orEmpty(), cuando = 0) // nace «vieja»: el nombre, la imagen y la clave mandan desde el celular
                if (p != null) Locales.unir(p, grupo, de, cede = true)
            }
        } finally { withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Main) { llegada = null; suyaEnTele = null } }
    }

    /** En la tele: ¿es la misma? [cuenta] es la de aquí con la que se junta; null, una nueva. */
    fun contestar(si: Boolean, cuenta: Perfil?) { llegada = null; suyaEnTele?.complete(si to cuenta) }

    /** Las cuentas de aquí que pueden ser esa: las que no se sincronizan con otra distinta. Primero las que se llaman igual. */
    fun candidatas(l: Llegada) = Locales.perfiles.filter { it.grupo.isEmpty() || l.grupo.isEmpty() || it.grupo == l.grupo }.sortedBy { !it.nombre.equals(l.nombre, ignoreCase = true) }

    // ---------- Lo que viaja ----------

    private val GRUPO = Regex("[0-9a-f-]{36}")
    private fun huella(p: Perfil, b: Biblioteca) = "${b.huella()} ${p.cuando}"

    private fun paquete(p: Perfil, b: Biblioteca, sobre: JSONObject? = null): ByteArray {
        val d = JSONObject().put("n", p.nombre).put("i", p.imagen).put("k", p.clave).put("c", p.cuando).put("b", b.aJson())
        Locales.foto(p)?.takeIf { it.length() in 1..TOPE_FOTO }?.let { f -> intentar { d.put("foto", Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)) } }
        return (sobre?.put("d", d) ?: d).toString().toByteArray()
    }

    private suspend fun juntar(id: String, d: JSONObject) {
        val b = Biblioteca.leer(d.optJSONObject("b") ?: JSONObject())
        val foto = d.optString("foto").takeIf { it.isNotEmpty() && it.length < TOPE_FOTO * 3 / 2 }?.let { intentar { Base64.decode(it, Base64.DEFAULT) }.getOrNull() }?.takeIf(::esFoto)
        val imagen = d.optString("i").takeIf(Dibujos::bienFormada).orEmpty()
        val clave = d.optString("k").takeIf { it.isEmpty() || Clave.bienFormada(it) }
        val nombre = Locales.limpio(d.optString("n"))
        val ficha = if (nombre.isEmpty() || clave == null) null else Perfil("", nombre, imagen, clave, d.optLong("c").coerceIn(0, System.currentTimeMillis() + 24 * 3600_000L))
        withContext(Dispatchers.Main) { Locales.juntar(id, b, ficha, foto) }
    }

    private fun esFoto(x: ByteArray): Boolean { val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(x, 0, x.size, o); return o.outWidth in 1..1024 && o.outHeight in 1..1024 }
}
