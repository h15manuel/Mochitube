package com.mochi.tube.enlace

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mochi.tube.data.Aparato
import com.mochi.tube.data.intentar
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

/** Un aparato tuyo ya conectado. */
data class Vinculado(val id: String, val nombre: String, val tele: Boolean, val host: String?, val puerto: Int)

/** Conectando con alguien: los dos muestran [numero] y los dos tienen que decir que es el mismo. */
data class Vinculo(val numero: String, val nombre: String, val yaDijeSi: Boolean = false)

/**
 * Tus aparatos con Mochi Tube, directo por el Wi-Fi de la casa: sin cuentas, sin servidores y sin ninguna otra app. La tele
 * escucha a los aparatos conectados, también con la app cerrada si así lo quieres (ver [cerrada]); conectar uno nuevo solo se puede con
 * Mochi Tube a la vista. El celular solo llama.
 */
@SuppressLint("StaticFieldLeak") // solo guarda el contexto de la aplicación
object Dispositivos {
    const val PUERTO = 47821
    private const val MAXIMO = 10
    private const val VENTANA = 3 * 60_000L
    private const val ESPERA_PERSONA = 60_000L

    private lateinit var app: Context
    private lateinit var prefs: SharedPreferences
    private lateinit var caja: Caja
    private lateinit var cerca: Cercanos
    /** Para encender la tele (solo en el celular). */
    lateinit var control: ControlRemoto; private set
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val turno = Mutex()
    private var yo = ""

    var nombre by mutableStateOf(""); private set
    var vinculados by mutableStateOf(emptyList<Vinculado>()); private set
    var anadiendo by mutableStateOf(false); private set
    var cercanos by mutableStateOf(emptyList<Cercano>()); private set
    var vinculo by mutableStateOf<Vinculo?>(null); private set
    var aviso by mutableStateOf<String?>(null); private set
    /** Se acaba de conectar con este nombre. */
    var recien by mutableStateOf<String?>(null); private set

    /** «Recibir videos con la app cerrada» (solo en la tele). */
    var cerrada by mutableStateOf(true); private set
    /** La tele escucha aunque Mochi Tube no se vea: necesita el servicio que la mantiene despierta. */
    val deFondo get() = Aparato.esTele && cerrada && vinculados.isNotEmpty()

    @Volatile private var servidor: ServerSocket? = null
    @Volatile internal var aLaVista = false; private set
    @Volatile private var respuesta: CompletableDeferred<Boolean>? = null
    private var ventana: Job? = null
    private var apagado: Job? = null
    private var intentos = 0
    private val sinIdentificar = ConcurrentHashMap<String, Int>()
    private val abiertas = ConcurrentHashMap<Socket, String>()   // conexión → aparato («» mientras no se sabe quién es)

    val teles: List<Vinculado> get() = vinculados.filter { it.tele }

    fun init(context: Context) {
        app = context.applicationContext
        prefs = app.getSharedPreferences("dispositivos", Context.MODE_PRIVATE)
        caja = Caja(app)
        cerrada = prefs.getBoolean("cerrada", true)
        control = ControlRemoto(app)
        yo = prefs.getString("yo", null)?.takeIf(Saludo::idValido) ?: Saludo.idNuevo().also { prefs.edit().putString("yo", it).apply() }
        nombre = prefs.getString("nombre", null) ?: Cercanos.limpio(
            runCatching { Settings.Global.getString(app.contentResolver, "device_name") }.getOrNull()?.takeIf { it.isNotBlank() } ?: Build.MODEL ?: "Mi aparato")
        vinculados = prefs.all.filterKeys { it.startsWith(PAR) }.mapNotNull { (k, v) ->
            runCatching {
                val j = JSONObject(v as String)
                Vinculado(k.removePrefix(PAR), j.getString("nombre"), j.getBoolean("tele"), j.optString("host").ifEmpty { null }, j.optInt("puerto", PUERTO))
            }.getOrNull()
        }.sortedBy { it.nombre }
        cerca = Cercanos(app, { yo }, ::aparecio) { id -> cercanos = cercanos.filter { it.id != id } }
    }

    private const val PAR = "par:"

    @Synchronized private fun guardar(v: Vinculado) {
        vinculados = (vinculados.filter { it.id != v.id } + v).sortedBy { it.nombre }
        prefs.edit().putString(PAR + v.id, JSONObject().put("nombre", v.nombre).put("tele", v.tele).put("host", v.host ?: "").put("puerto", v.puerto).toString()).apply()
    }

    private fun buscar(id: String) = vinculados.firstOrNull { it.id == id }
    private fun claveDe(id: String) = if (buscar(id) == null) null else caja.leer(id)

    // ---------- Encender y apagar ----------

    /** La app se ve o dejó de verse. Se apaga unos segundos después, para no cortar al girar o cambiar de pantalla. */
    fun visible(si: Boolean) {
        aLaVista = si
        Sincro.visible(si)
        alcance.launch {
            turno.withLock {
                apagado?.cancel(); apagado = null
                if (si) revisar() else apagado = alcance.launch { delay(5_000); turno.withLock { if (!aLaVista) revisar() } }
            }
        }
    }

    fun cambiarCerrada(si: Boolean) { cerrada = si; prefs.edit().putBoolean("cerrada", si).apply(); alcance.launch { turno.withLock { revisar() } } }

    /** El servicio volvió a prender la app: se escucha de nuevo (sin volver a pedir el servicio, que ya está). */
    fun volver() { if (Aparato.esTele) alcance.launch { turno.withLock { escuchar() } } }

    private fun revisar() { escuchar(); com.mochi.tube.musica.EnlaceMochy.acompanar() }

    private fun escuchar() {
        // La tele escucha; el celular solo busca, y solo mientras hace falta.
        val abierta = Aparato.esTele && (deFondo || aLaVista && (anadiendo || vinculados.isNotEmpty()))
        if (abierta) {
            if (servidor == null) servidor = (runCatching { ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(PUERTO)) } }.getOrNull()
                ?: runCatching { ServerSocket(0) }.getOrNull())?.also { s -> alcance.launch { atender(s) } }
            servidor?.let { cerca.anunciar(it.localPort, if (anadiendo && aLaVista) nombre else null, true) }
        } else {
            servidor?.let { servidor = null; runCatching { it.close() } }
            abiertas.keys.forEach { runCatching { it.close() } }
            cerca.parar()
        }
        if (!Aparato.esTele && aLaVista && (anadiendo || teles.isNotEmpty())) cerca.buscar()
    }

    private fun aparecio(c: Cercano) {
        cercanos = cercanos.filter { it.id != c.id } + c
        // La tele cambió de dirección (pasa seguido): se anota la nueva.
        val p = buscar(c.id) ?: return
        if (p.host != c.host || p.puerto != c.puerto) guardar(p.copy(host = c.host, puerto = c.puerto))
    }

    // ---------- Lo que se maneja en Dispositivos ----------

    /** Abre la ventana para conectar un aparato. Se cierra sola a los 3 minutos. */
    fun abrirVentana() {
        aviso = null; recien = null; intentos = 0; anadiendo = true
        ventana?.cancel(); ventana = alcance.launch { delay(VENTANA); cerrarVentana() }
        alcance.launch { turno.withLock { revisar(); if (!Aparato.esTele) cerca.buscarDeNuevo() } }
    }

    fun cerrarVentana() {
        ventana?.cancel(); ventana = null
        respuesta?.complete(false); aviso = null; anadiendo = false
        alcance.launch { turno.withLock { revisar() } }
    }

    fun buscarDeNuevo() { cercanos = emptyList(); cerca.buscarDeNuevo() }
    fun renombrar(id: String, n: String) { buscar(id)?.let { guardar(it.copy(nombre = Cercanos.limpio(n))) } }

    /** Lo borra aquí aunque el otro no esté (celular perdido) y corta al tiro lo que tuviera abierto. */
    fun desvincular(id: String) {
        alcance.launch {
            val p = buscar(id) ?: return@launch
            if (p.tele) intentar { llamar(p).use { it.canal.mandar(Mensajes.escribir(Orden.Chao)) } }
            olvidar(id)
        }
    }

    private suspend fun olvidar(id: String) = turno.withLock {
        withContext(Dispatchers.Main) { com.mochi.tube.data.Locales.olvidarAparato(id) } // lo que ya se sincronizó queda en los dos
        caja.borrar(id); control.olvidar(id); prefs.edit().remove(PAR + id).commit()
        synchronized(this) { vinculados = vinculados.filter { it.id != id } }
        abiertas.filterValues { it == id }.keys.forEach { runCatching { it.close() } }
        revisar()
    }

    /** ¿Es el mismo número? Lo contesta la persona; nunca la app ni la IA. */
    fun responder(si: Boolean) { if (si) vinculo = vinculo?.copy(yaDijeSi = true); respuesta?.complete(si) }

    // ---------- Conectar por primera vez ----------

    /** Desde el celular, a una tele que tiene su ventana abierta. */
    fun vincular(c: Cercano) = vincular(c.host, c.puerto)

    /** Lo escrito a mano: «192.168.1.5». false = no es una dirección de tu casa. */
    fun vincularPorDireccion(texto: String): Boolean {
        val (h, p) = Cercanos.direccion(texto, PUERTO) ?: return false
        vincular(h, p); return true
    }

    private fun vincular(host: String, puerto: Int) {
        if (vinculo != null) return
        aviso = "Conectando…"
        alcance.launch {
            intentar {
                conectar(host, puerto).use { s ->
                    val (id, a) = Saludo.vincular(s.getInputStream(), s.getOutputStream(), yo)
                    aviso = null
                    acordar(s, id, a, host, puerto)
                }
            }.onFailure {
                aviso = when {
                    it is Rechazo && it.motivo == Saludo.NO_LISTO -> "En la tele, abre Ajustes › Conectar un celular"
                    it is Rechazo -> "La tele está ocupada: espera un momento"
                    else -> "No pude conectarme. Los dos tienen que estar en el mismo Wi-Fi y con Mochi Tube abierto"
                }
            }
        }
    }

    private suspend fun acordar(s: Socket, id: String, a: Saludo.Acuerdo, host: String, puerto: Int, portero: Job? = null) {
        val mia = CompletableDeferred<Boolean>()
        synchronized(this) { if (respuesta?.isActive == true) throw Rechazo(Saludo.OCUPADO); respuesta = mia }
        try {
            a.canal.mandar(JSONObject().put("nombre", nombre).put("tele", Aparato.esTele).toString().toByteArray())
            val el = JSONObject(String(a.canal.recibir()))
            portero?.cancel() // hasta aquí tenía 15 segundos: quien se queda callado no bloquea a los demás
            val suNombre = Cercanos.limpio(el.getString("nombre")); val esTele = el.getBoolean("tele")
            if (esTele == Aparato.esTele) { aviso = "Conecta un celular con una tele"; return }
            vinculo = Vinculo(a.numero, suNombre)
            s.soTimeout = ESPERA_PERSONA.toInt()
            // Se escucha mientras la persona mira el número: si en el otro dijeron que no, se cierra aquí también.
            val suya = alcance.async { intentar { a.canal.recibir()[0].toInt() == 1 }.getOrDefault(false) }
            val vigia = alcance.launch { if (!suya.await()) mia.complete(false) }
            val digoSi = withTimeoutOrNull(ESPERA_PERSONA) { mia.await() } == true
            intentar { a.canal.mandar(byteArrayOf(if (digoSi) 1 else 0)) }
            val listo = digoSi && suya.await()
            vigia.cancel()
            if (!listo) { if (anadiendo) aviso = "No se conectó: hay que confirmar el número en los dos"; return }
            if (buscar(id) == null && vinculados.size >= MAXIMO) { aviso = "Ya tienes $MAXIMO aparatos: quita uno para agregar otro"; return }
            if (!caja.poner(id, a.clave)) { aviso = "Este aparato no pudo guardar la clave. Prueba de nuevo"; return }
            guardar(Vinculado(id, suNombre, esTele, host, if (puerto > 0) puerto else PUERTO))
            recien = suNombre
            turno.withLock { revisar() }
        } finally {
            vinculo = null
            synchronized(this) { if (respuesta === mia) respuesta = null }
        }
    }

    // ---------- Conversar ----------

    private fun conectar(host: String, puerto: Int): Socket {
        val a = InetAddress.getByName(host)
        require(Cercanos.deLaCasa(a)) { "fuera de la casa" }
        return Socket().apply { try { connect(InetSocketAddress(a, puerto), 4_000); soTimeout = 15_000; tcpNoDelay = true } catch (e: Exception) { close(); throw e } }
    }

    class Conexion(val socket: Socket, val canal: Canal) : java.io.Closeable { override fun close() { runCatching { socket.close() } } }

    /** Llama a una tele ya conectada. Lanza si no está o si no es ella. */
    internal fun llamar(p: Vinculado): Conexion {
        val v = buscar(p.id) ?: throw NoEsQuienDice()
        val clave = claveDe(v.id) ?: throw NoEsQuienDice()
        val s = conectar(v.host ?: throw java.net.ConnectException("sin dirección"), v.puerto)
        return try { Conexion(s, Saludo.llamar(s.getInputStream(), s.getOutputStream(), yo, v.id, clave)) } catch (e: Exception) { s.close(); throw e }
    }

    /** ¿Mochi Tube se ve en esa tele? Que conteste no basta: también contesta dormida o con otra app adelante. */
    internal fun seVe(p: Vinculado): Boolean = runCatching {
        llamar(p).use { it.socket.soTimeout = 4_000; it.canal.mandar(Mensajes.escribir(Orden.Hola)); Mensajes.estado(it.canal.recibir()).vista }
    }.getOrDefault(false)

    /** Pone una búsqueda en esa tele. null = ya está allá; si no, qué decirle a la persona. Usa la red. */
    internal fun buscarEn(p: Vinculado, texto: String): String? = runCatching {
        llamar(p).use { it.socket.soTimeout = 5_000; it.canal.mandar(Mensajes.escribir(Orden.Buscar(texto))); Mensajes.estado(it.canal.recibir()).vista }
    }.fold({ if (it) null else "Abre Mochi Tube en ${p.nombre} para buscar ahí" }, { "${p.nombre} no responde. Abre Mochi Tube en la tele" })

    private fun atender(s: ServerSocket) {
        while (true) {
            val c = try { s.accept() } catch (e: java.io.IOException) { return }
            val de = c.inetAddress.hostAddress.orEmpty()
            // Topes: solo la red de la casa, 8 conexiones, 4 sin identificar en total y 2 por dirección (así siempre
            // queda lugar para un celular ya conectado).
            if (!Cercanos.deLaCasa(c.inetAddress) || abiertas.size >= 8 || (sinIdentificar.values.sum() >= 4 && vinculados.none { it.host == de }) || (sinIdentificar[de] ?: 0) >= 2) { runCatching { c.close() }; continue }
            abiertas[c] = ""; sinIdentificar.merge(de, 1, Int::plus)
            alcance.launch {
                var identificado = false
                val soltar = { if (!identificado) { identificado = true; sinIdentificar.computeIfPresent(de) { _, n -> if (n <= 1) null else n - 1 } } }
                try { intentar { c.use { contestar(it, soltar) } } } finally { soltar(); abiertas.remove(c) }
            }
        }
    }

    private suspend fun contestar(c: Socket, identificado: () -> Unit) {
        c.soTimeout = 15_000; c.tcpNoDelay = true
        // Quien se conecta tiene 15 segundos para demostrar quién es.
        val portero = alcance.launch { delay(15_000); runCatching { c.close() } }
        try {
            val e = Saludo.contestar(c.getInputStream(), c.getOutputStream(), yo, ::claveDe) {
                if (!anadiendo || !aLaVista) Saludo.NO_LISTO
                else if (vinculo != null || respuesta != null) Saludo.OCUPADO
                // Cada intento a medias da una oportunidad de adivinar: con cinco se cierra la ventana.
                else if (++intentos > 5) { cerrarVentana(); Saludo.OCUPADO }
                else Saludo.BIEN
            }
            when (e) {
                is Saludo.Entrada.Nuevo -> acordar(c, e.id, e.acuerdo, c.inetAddress.hostAddress ?: return, 0, portero)
                is Saludo.Entrada.Conocido -> {
                    val primero = Mensajes.orden(e.canal.recibir())   // si no tiene la clave, falla aquí
                    portero.cancel(); identificado()
                    abiertas[c] = e.id
                    if (buscar(e.id) == null) return
                    if (primero == Orden.Chao) { olvidar(e.id); return }
                    if (primero is Orden.Cuenta) { Sincro.atender(c, e.canal, e.id, primero); return }
                    c.soTimeout = 45_000 // el celular dice «hola» cada 15 s
                    if (ReceptorTele.conversar(e.canal, primero) { runCatching { c.close() } }) olvidar(e.id)
                }
            }
        } finally { portero.cancel() }
    }
}
