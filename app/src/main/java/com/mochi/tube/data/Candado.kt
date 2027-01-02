package com.mochi.tube.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Las cuentas con clave de cuatro números. La de una local viaja con ella a sus copias; la de una de YouTube vale solo en este aparato.
 * Una cuenta se nombra con su [llave]: «l:id» si es local o «y:resumen» si es de YouTube.
 */
object Candado {
    @android.annotation.SuppressLint("StaticFieldLeak") private lateinit var app: Context
    private lateinit var p: android.content.SharedPreferences
    /** La cuenta puesta tiene clave y todavía nadie la escribió: la app espera detrás de la ventana de cuentas. */
    var cerrado by mutableStateOf(false); private set
    /** «Preguntar quién ve al abrir». Sin elegir: en la tele sí, en el celular no. */
    var preguntar by mutableStateOf(false); private set
    private var vuelta by mutableStateOf(0)

    fun init(c: Context) {
        app = c.applicationContext; p = c.getSharedPreferences("candado", Context.MODE_PRIVATE)
        preguntar = p.getBoolean("preguntar", Aparato.esTele)
        cerrar()
    }

    fun cambiarPreguntar(si: Boolean) { preguntar = si; p.edit().putBoolean("preguntar", si).apply() }

    fun llave(l: Perfil) = "l:" + l.id
    fun llave(y: Yt.Youtube) = "y:" + java.security.MessageDigest.getInstance("SHA-256").digest((y.email ?: y.nombre).toByteArray()).take(8).joinToString("") { "%02x".format(it) }

    /** La cuenta puesta: la misma llave que usan los gustos de las cuentas de YouTube. */
    val llaveActiva: String get() { vuelta; return activa }
    private val activa get() = p.getString("activa", "").orEmpty()
    /** Cuál quedó puesta: al abrir la app hay que saberlo antes de que el motor lea la cuenta. */
    fun anotarActiva(llave: String) { if (llave != activa) { p.edit().putString("activa", llave).apply(); vuelta++; android.os.Handler(android.os.Looper.getMainLooper()).post { Cola.alCambiarCuenta(activa); Ajustes.repartirBusquedas() } } }

    fun clave(llave: String): String { vuelta; return if (llave.startsWith("l:")) Locales.perfiles.firstOrNull { it.id == llave.drop(2) }?.clave.orEmpty() else p.getString(llave, "").orEmpty() }
    fun tiene(llave: String) = clave(llave).isNotEmpty()

    /** [numeros] null la quita. */
    suspend fun poner(llave: String, numeros: String?) {
        val g = if (numeros == null) "" else withContext(Dispatchers.Default) { Clave.guardar(numeros) }
        if (llave.startsWith("l:")) Locales.perfiles.firstOrNull { it.id == llave.drop(2) }?.let { Locales.ponerClave(it, g) }
        else p.edit().apply { if (g.isEmpty()) remove(llave) else putString(llave, g) }.apply()
        perdonar(llave); vuelta++
    }

    /** Milisegundos que faltan para poder probar de nuevo. */
    fun falta(llave: String): Long {
        // Con el reloj del encendido, para que adelantar la hora no sirva. Después de reiniciar solo queda la hora.
        val mismo = p.getInt("vez $llave", -1) == encendido()
        return (if (mismo) p.getLong("quieto $llave", 0) - android.os.SystemClock.elapsedRealtime() else p.getLong("hasta $llave", 0) - System.currentTimeMillis()).coerceIn(0, 32 * 60_000L)
    }
    private fun encendido() = runCatching { android.provider.Settings.Global.getInt(app.contentResolver, android.provider.Settings.Global.BOOT_COUNT) }.getOrDefault(0)
    fun fallos(llave: String) = p.getInt("fallos $llave", 0)
    private const val UN_DIA = 24 * 3600_000L
    /** Alguien olvidó la clave de [llave]: se podrá borrar en un día, si nadie entra antes con ella. */
    fun pedirBorrar(llave: String) { if (faltaBorrar(llave) == null) p.edit().putLong("olvido hasta $llave", System.currentTimeMillis() + UN_DIA).putLong("olvido quieto $llave", android.os.SystemClock.elapsedRealtime() + UN_DIA).putInt("olvido vez $llave", encendido()).putString("olvido clave $llave", clave(llave)).commit() }
    /** Lo que falta para poder borrarla sin la clave; null si nadie lo ha pedido, si el pedido ya es viejo o si la clave cambió desde entonces. */
    fun faltaBorrar(llave: String): Long? {
        if (!p.contains("olvido hasta $llave") || p.getString("olvido clave $llave", "") != clave(llave)) return null
        val mismo = p.getInt("olvido vez $llave", -1) == encendido()
        val f = if (mismo) p.getLong("olvido quieto $llave", 0) - android.os.SystemClock.elapsedRealtime() else p.getLong("olvido hasta $llave", 0) - System.currentTimeMillis()
        return if (f < -2 * UN_DIA) null else f.coerceIn(0, UN_DIA)
    }
    private fun perdonar(llave: String) = p.edit().remove("olvido hasta $llave").remove("olvido quieto $llave").remove("olvido vez $llave").remove("olvido clave $llave").remove("fallos $llave").remove("hasta $llave").remove("quieto $llave").remove("vez $llave").apply()

    suspend fun probar(llave: String, numeros: String): Boolean {
        if (falta(llave) > 0) return false
        val g = clave(llave)
        if (withContext(Dispatchers.Default) { Clave.es(numeros, g) }) { perdonar(llave); return true }
        val n = fallos(llave) + 1
        p.edit().putInt("fallos $llave", n).putLong("hasta $llave", System.currentTimeMillis() + Clave.espera(n))
            .putLong("quieto $llave", android.os.SystemClock.elapsedRealtime() + Clave.espera(n)).putInt("vez $llave", encendido()).commit()
        return false
    }

    /** Se abrió la app, o volviste después de un buen rato. */
    fun cerrar() { if (tiene(activa)) cerrado = true }
    fun abrir() { cerrado = false }

    /** Cuándo se dejó de ver la app (0 = se ve, o recién abre). Vive aquí porque Android puede rehacer la pantalla mientras tanto. */
    @Volatile var salio = 0L
    /** Antes de atender cualquier cosa de afuera: pasó un buen rato y nadie estaba escuchando. */
    fun mirar(sonando: Boolean) { if (salio != 0L && android.os.SystemClock.elapsedRealtime() - salio > CON_CLAVE && !sonando) cerrar() }
    /** Salir un momento y volver no pide la clave de nuevo. */
    private const val CON_CLAVE = 5 * 60_000L
    /** Después de esto, se pregunta otra vez quién ve. */
    const val RATO = 30 * 60_000L
    /** La app recién parte, o pasó un buen rato desde que se dejó de ver. */
    fun tocaPreguntar() = salio == 0L || android.os.SystemClock.elapsedRealtime() - salio > RATO
}
