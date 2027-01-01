package com.mochi.tube.musica

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mochi.tube.data.Aparato
import com.mochi.tube.data.intentar
import com.mochi.tube.enlace.Caja
import com.mochi.tube.enlace.Cercanos
import com.mochi.tube.enlace.Dispositivos
import com.mochi.tube.player.Fallas
import com.mochi.tube.player.Reproductor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/** Un celular con Mochy Music que puede mandar música a esta tele. */
data class CelularMochy(val id: String, val nombre: String, val host: String, val puerto: Int)

/**
 * La tele hace de aparato de Mochy Music: el celular la ve en su lista, se vincula con un código y le manda canciones. Habla su mismo
 * idioma (protocolo 2), pero nada de lo suyo se copia aquí: ni su biblioteca ni su cuenta. Solo en la tele y solo en la red de la casa.
 */
object EnlaceMochy {
    private const val PUERTO_VINCULO = 47_802
    private const val PUERTO_CONTROL = 47_803
    private const val PUERTO_CELULAR = 47_801
    private const val PROTOCOLO = 2
    private const val TOPE = 4

    private lateinit var app: Context
    private val prefs by lazy { app.getSharedPreferences("mochy", Context.MODE_PRIVATE) }
    private val caja by lazy { Caja(app) }
    private val claves = ConcurrentHashMap<String, String>()
    /** Cuánto va adelantado el reloj de cada celular. */
    private val desfases = ConcurrentHashMap<String, Long>()
    /** Cuántas veces seguidas alguien contestó, en nombre del celular, que no nos conoce. */
    private val desconocidos = ConcurrentHashMap<String, Int>()
    /** Los que parecen habernos quitado. Solo se avisa: esa respuesta no viene firmada y cualquiera en el Wi-Fi podría darla. */
    var porReconectar by mutableStateOf<Set<String>>(emptySet()); private set
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var celulares by mutableStateOf<List<CelularMochy>>(emptyList()); private set
    /** El código que se escribe en Mochy Music, mientras está abierta esa pantalla. */
    var codigo by mutableStateOf<String?>(null); private set
    /** Se acaba de vincular con este nombre. */
    var recien by mutableStateOf<String?>(null); private set
    /** «Que Mochy Music maneje esta tele». */
    var permitido by mutableStateOf(true); private set
    /** «Escuchar con la app cerrada». */
    var cerrada by mutableStateOf(true); private set
    /** El protocolo del celular ya no es el que conoce esta versión. */
    var desactualizada by mutableStateOf(false); private set
    var aLaVista = false; private set

    private lateinit var yo: String

    fun init(context: Context) {
        app = context.applicationContext
        if (!Aparato.esTele) return
        yo = prefs.getString("yo", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("yo", it).apply() }
        permitido = prefs.getBoolean("permitido", true); cerrada = prefs.getBoolean("cerrada", true)
        celulares = runCatching {
            JSONArray(prefs.getString("celulares", "[]")).let { a -> (0 until a.length()).map { a.getJSONObject(it) }.map { CelularMochy(it.getString("id"), it.getString("nombre"), it.getString("host"), it.getInt("puerto")) } }
        }.getOrDefault(emptyList())
    }

    private fun guardar(l: List<CelularMochy>) {
        celulares = l
        prefs.edit().putString("celulares", JSONArray(l.map { JSONObject().put("id", it.id).put("nombre", it.nombre).put("host", it.host).put("puerto", it.puerto) }).toString()).apply()
    }

    private fun claveDe(id: String): String? = if (celulares.none { it.id == id }) null else claves[id] ?: caja.leer("mochy-$id")?.let(Firma::hex)?.also { claves[id] = it }

    fun cambiarPermitido(si: Boolean) { permitido = si; prefs.edit().putBoolean("permitido", si).apply(); revisar() }
    fun cambiarCerrada(si: Boolean) { cerrada = si; prefs.edit().putBoolean("cerrada", si).apply(); revisar() }

    fun visible(si: Boolean) {
        aLaVista = si
        if (!Aparato.esTele) return
        if (!si && codigo != null) cerrarVinculo() // el código solo vale mientras se está mirando
        revisar()
    }

    // ---------- Vincular ----------

    private val puertaVinculo = Puerta("mochy-vinculo", 64 * 1024) { p ->
        when {
            p.ruta == "/pair/hello" -> Respuesta.json(JSONObject().put("id", yo).put("name", Dispositivos.nombre).put("kind", "tv").put("protocol", PROTOCOLO).toString())
            p.ruta == "/pair" && p.metodo == "POST" -> vincular(p)
            else -> Respuesta.no(404)
        }
    }
    private var anuncio: NsdManager.RegistrationListener? = null
    private var fallos = 0
    private var fallosEnTotal = 0
    @Volatile private var esperado: String? = null

    private fun codigoNuevo() { fallos = 0; val c = (SecureRandom().nextInt(900_000) + 100_000).toString(); esperado = c; alcance.launch { if (esperado != null) codigo = esperado } }

    fun abrirVinculo() {
        if (esperado != null) return
        recien = null; fallosEnTotal = 0; codigoNuevo()
        alcance.launch {
            val puerto = withContext(Dispatchers.IO) { puertaVinculo.abrir(PUERTO_VINCULO) }
            if (esperado == null) { withContext(Dispatchers.IO) { puertaVinculo.cerrar() }; return@launch }
            val info = NsdServiceInfo().apply {
                serviceName = "Mochy ${Dispositivos.nombre}".take(60); serviceType = "_mochytv._tcp."; port = puerto
                setAttribute("id", yo); setAttribute("n", Dispositivos.nombre); setAttribute("k", "tv")
            }
            val l = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(i: NsdServiceInfo) {}
                override fun onServiceUnregistered(i: NsdServiceInfo) {}
                override fun onRegistrationFailed(i: NsdServiceInfo, e: Int) {}
                override fun onUnregistrationFailed(i: NsdServiceInfo, e: Int) {}
            }
            intentar { nsd().registerService(info, NsdManager.PROTOCOL_DNS_SD, l) }.onSuccess { anuncio = l }
        }
    }

    fun cerrarVinculo() {
        esperado = null; codigo = null; recien = null
        anuncio?.let { l -> anuncio = null; intentar { nsd().unregisterService(l) } }
        alcance.launch(Dispatchers.IO) { puertaVinculo.cerrar() }
    }

    private fun nsd() = app.getSystemService(Context.NSD_SERVICE) as NsdManager

    /** Alguien escribió un código. Cada código sirve una sola vez. */
    @Synchronized private fun vincular(p: Pedido): Respuesta {
        val o = runCatching { JSONObject(String(p.cuerpo)) }.getOrNull() ?: return Respuesta.no(400)
        val bueno = esperado ?: return Respuesta.no(409, "not pairing")
        if (!Firma.iguales(o.optString("code").trim(), bueno)) {
            // Adivinar sale caro: cada error espera, a los 5 cambia el código y a los 15 se cierra.
            Thread.sleep(800)
            if (++fallosEnTotal >= 15) alcance.launch { cerrarVinculo() } else if (++fallos >= 5) codigoNuevo()
            return Respuesta.no(403, "wrong code")
        }
        val id = o.optString("phoneId").takeIf { Regex("[A-Za-z0-9-]{8,64}").matches(it) } ?: return Respuesta.no(400)
        val publica = o.optString("pub").ifBlank { return Respuesta.no(426, "update mochy on the phone") }
        if (celulares.size >= TOPE && celulares.none { it.id == id }) return Respuesta.no(409, "full")
        val par = Firma.parNuevo()
        val clave = Firma.acordar(par, publica, bueno, id, yo) ?: return Respuesta.no(400)
        if (!caja.poner("mochy-$id", Firma.deHex(clave))) return Respuesta.no(500)
        claves[id] = clave; desfases.remove(id)
        val c = CelularMochy(id, Cercanos.limpio(o.optString("phoneName")), p.de, o.optInt("port").takeIf { it in 1..65535 } ?: PUERTO_CELULAR)
        esperado = null // ya se usó
        alcance.launch {
            guardar(celulares.filter { it.id != id } + c); porReconectar = porReconectar - id; codigo = null; recien = c.nombre; desactualizada = false
            android.util.Log.i("MochiTube", "Mochy Music: celular vinculado")
            revisar()
        }
        return Respuesta.json(JSONObject().put("tvId", yo).put("tvName", Dispositivos.nombre).put("kind", "tv").put("profileId", yo).put("pub", Firma.publica(par)).toString())
    }

    fun desvincular(id: String) {
        val c = celulares.firstOrNull { it.id == id } ?: return
        alcance.launch {
            withContext(Dispatchers.IO) { runCatching { hablar(c, "POST", "/unlink", cuerpo = "{}") } }
            olvidar(id)
        }
    }

    private fun olvidar(id: String) { guardar(celulares.filter { it.id != id }); claves.remove(id); caja.borrar("mochy-$id"); revisar() }

    // ---------- Escuchar ----------

    private val portero = Portero()
    private val puertaControl = Puerta("mochy-control", 3 * 1024 * 1024, atender = ::controlar)
    private var saludos: Job? = null

    /** Hay celulares y se le permite: se escucha con la app a la vista, sonando su música o, si así lo quieres, siempre. */
    fun debeEscuchar() = Aparato.esTele && celulares.isNotEmpty() && permitido && (aLaVista || cerrada || Reproductor.musica)

    fun revisar() {
        if (!Aparato.esTele) return
        acompanar()
        escuchar()
    }

    /** El servicio que mantiene a la tele escuchando con la app cerrada: lo comparten la música y los videos que manda el celular. */
    fun acompanar() {
        if (!Aparato.esTele) return
        val fondo = celulares.isNotEmpty() && permitido && cerrada || Dispositivos.deFondo
        runCatching {
            app.packageManager.setComponentEnabledSetting(ComponentName(app, AlEncender::class.java),
                if (fondo) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
        if (fondo) ServicioMusica.prender(app) else ServicioMusica.apagar(app)
    }

    /** Abre o cierra la puerta según corresponda. También la llama el servicio cuando Android lo vuelve a prender solo. */
    internal fun escuchar() {
        if (debeEscuchar()) {
            if (saludos?.isActive != true) saludos = alcance.launch(Dispatchers.IO) {
                puertaControl.abrir(PUERTO_CONTROL)
                var vuelta = 0
                delay(1_500)
                while (isActive) { celulares.forEach { intentar { saludar(it, buscar = vuelta % 3 == 0) } }; vuelta++; delay(20_000) }
            }
        } else { saludos?.cancel(); saludos = null; alcance.launch(Dispatchers.IO) { if (!debeEscuchar()) puertaControl.cerrar() } }
    }

    /** «Sincronizar ahora» y al volver la red: un saludo sin esperar los 20 segundos. */
    fun saludarYa() { alcance.launch(Dispatchers.IO) { celulares.forEach { intentar { saludar(it, buscar = true) } } } }

    private fun firmado(c: CelularMochy, metodo: String, ruta: String, query: Map<String, String>, cuerpo: ByteArray?): Map<String, String> {
        val clave = claveDe(c.id) ?: throw java.io.IOException("sin clave")
        return mapOf(Firma.CABECERA to Firma.cabecera(yo, clave, metodo, ruta, query, cuerpo ?: ByteArray(0), desfases[c.id] ?: 0))
    }

    private fun hablar(c: CelularMochy, metodo: String, ruta: String, query: Map<String, String> = emptyMap(), cuerpo: String? = null): Respuesta {
        val b = cuerpo?.toByteArray()
        return Linea.pedir(c.host, c.puerto, metodo, ruta, query, b, firmado(c, metodo, ruta, query, b))
    }

    /** Le dice al celular que la tele está aquí y por dónde escucha. Si cambió de dirección, se le busca por el Wi-Fi. */
    private suspend fun saludar(c: CelularMochy, buscar: Boolean, host: String = c.host, puerto: Int = c.puerto) {
        val r = runCatching { hablar(c.copy(host = host, puerto = puerto), "GET", "/hello", mapOf("tvPort" to puertaControl.puerto.toString())) }.getOrNull()
        if (r == null) {
            if (!buscar) return
            val (otro, suPuerto) = encontrar(c.id) ?: return
            // La dirección nueva se guarda recién cuando contesta bien.
            if (otro != c.host || suPuerto != c.puerto) saludar(c, buscar = false, otro, suPuerto)
            return
        }
        when (r.estado) {
            200 -> {
                desconocidos.remove(c.id)
                if (host != c.host || puerto != c.puerto) withContext(Dispatchers.Main) { guardar(celulares.map { if (it.id == c.id) it.copy(host = host, puerto = puerto) else it }) }
                val nombre = runCatching { JSONObject(String(r.cuerpo)).optString("name") }.getOrDefault("")
                withContext(Dispatchers.Main) {
                    desactualizada = false; porReconectar = porReconectar - c.id
                    if (nombre.isNotBlank() && Cercanos.limpio(nombre) != c.nombre) guardar(celulares.map { if (it.id == c.id) it.copy(nombre = Cercanos.limpio(nombre)) else it })
                }
            }
            401 -> if (r.cabeceras["x-mochy-id"] == c.id) when (r.cabeceras["x-mochy-reason"]) {
                "clock" -> r.cabeceras["x-mochy-time"]?.toLongOrNull()?.let { desfases[c.id] = it - System.currentTimeMillis() }
                // Puede que lo hayan quitado desde el celular: se avisa, y decide quien está frente a la tele.
                "unknown" -> { val n = (desconocidos[c.id] ?: 0) + 1; desconocidos[c.id] = n; if (n >= 3) withContext(Dispatchers.Main) { porReconectar = porReconectar + c.id } }
            }
            426 -> withContext(Dispatchers.Main) { desactualizada = true }
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun encontrar(id: String): Pair<String, Int>? = withTimeoutOrNull(6_000) {
        kotlinx.coroutines.suspendCancellableCoroutine<Pair<String, Int>?> { k ->
            val n = nsd(); val cola = java.util.ArrayDeque<NsdServiceInfo>(); var ocupado = false
            fun mirar() {
                synchronized(cola) { if (ocupado) return; ocupado = true; cola.pollFirst() ?: run { ocupado = false; null } }?.let { s ->
                    fun listo() { synchronized(cola) { ocupado = false }; mirar() }
                    intentar {
                        n.resolveService(s, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(x: NsdServiceInfo, e: Int) = listo()
                            override fun onServiceResolved(x: NsdServiceInfo) {
                                val a = (x.host as? Inet4Address)?.takeIf(Cercanos::deLaCasa)?.hostAddress
                                if (a != null && x.attributes["id"]?.let { String(it) } == id && k.isActive) k.resume(a to x.port) else listo()
                            }
                        })
                    }.onFailure { listo() }
                }
            }
            val l = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(t: String) {}
                override fun onDiscoveryStopped(t: String) {}
                override fun onStartDiscoveryFailed(t: String, e: Int) { if (k.isActive) k.resume(null) }
                override fun onStopDiscoveryFailed(t: String, e: Int) {}
                override fun onServiceFound(i: NsdServiceInfo) { synchronized(cola) { cola.addLast(i) }; mirar() }
                override fun onServiceLost(i: NsdServiceInfo) {}
            }
            intentar { n.discoverServices("_mochylink._tcp.", NsdManager.PROTOCOL_DNS_SD, l) }.onFailure { if (k.isActive) k.resume(null) }
            alcance.launch { while (k.isActive) delay(200); intentar { n.stopServiceDiscovery(l) } }
        }
    }

    // ---------- Órdenes que llegan ----------

    private fun controlar(p: Pedido): Respuesta {
        if ("x-mochy-key" in p.cabeceras) return Respuesta.no(426, "update mochy on the phone")
        val v = portero.revisar(p, ::claveDe)
        val id = v.id ?: return Respuesta(401, "not paired".toByteArray(), cabeceras = mapOf("X-Mochy-Id" to yo, "X-Mochy-Reason" to (v.motivo ?: "unknown"), "X-Mochy-Time" to System.currentTimeMillis().toString()))
        if (!permitido) return Respuesta.no(403, "control is off on the tv")
        val cuerpo = if (p.metodo == "POST") runCatching { JSONObject(String(p.cuerpo)) }.getOrNull() ?: return Respuesta.no(400) else JSONObject()
        return runBlocking {
            withTimeoutOrNull(4_000) {
                withContext(Dispatchers.Main) {
                    val c = celulares.firstOrNull { it.id == id } ?: return@withContext Respuesta.no(401)
                    // Este pedido sí viene firmado: de aquí sale la dirección buena del celular.
                    if (c.host != p.de) guardar(celulares.map { if (it.id == id) it.copy(host = p.de) else it })
                    porReconectar = porReconectar - id
                    runCatching { Musica.atender(p.ruta, p.metodo, cuerpo, c) }.getOrElse { android.util.Log.w("MochiTube", "Música: orden que falló: ${Fallas.causa(it)}"); Respuesta.no(500) }
                }
            } ?: Respuesta.no(409)
        }
    }

    /** Un «me gusta» dado en la tele, para que quede en la biblioteca del celular. Null si quedó; si no, qué decirte. */
    internal suspend fun contarMeGusta(celular: String, cancion: Cancion, si: Boolean): String? {
        val noPude = "No pude avisarle a tu celular. Prueba de nuevo"
        val c = celulares.firstOrNull { it.id == celular } ?: return noPude
        return withContext(Dispatchers.IO) {
            runCatching {
                // Mochy Music contesta «bien» aunque no guarde nada: primero se mira si este aparato puede cambiar tu biblioteca.
                val h = hablar(c, "GET", "/hello", mapOf("tvPort" to puertaControl.puerto.toString()))
                if (h.estado != 200) return@runCatching noPude
                if (!JSONObject(String(h.cuerpo)).optBoolean("mirror", true)) return@runCatching "En Mochy Music, Dispositivos, permite que esta tele cambie tu biblioteca"
                if (hablar(c, "POST", "/changes", cuerpo = cancion.cambioDeGusto(si, System.currentTimeMillis()).toString()).estado in 200..299) null else noPude
            }.getOrDefault(noPude)
        }
    }

    /** Un archivo del celular (una canción suya o su carátula). Hay que cerrarlo. Va por un enlace firmado que vence. */
    internal fun archivo(celular: String, ruta: String, desde: Long = 0, hasta: Long? = null): Linea.Flujo {
        val c = celulares.firstOrNull { it.id == celular } ?: throw java.io.IOException("ese celular ya no está")
        val clave = claveDe(c.id) ?: throw java.io.IOException("sin clave")
        val q = Firma.enlace(yo, clave, ruta, System.currentTimeMillis() + (desfases[c.id] ?: 0) + 10 * 60_000L)
        return Linea.abrir(c.host, c.puerto, "GET", ruta, q, cabeceras = mapOf("Range" to "bytes=$desde-${hasta ?: ""}"), espera = 15_000)
    }
}
