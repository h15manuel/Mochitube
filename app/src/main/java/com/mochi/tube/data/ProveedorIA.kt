package com.mochi.tube.data

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import com.mochi.tube.enlace.Dispositivos
import com.mochi.tube.enlace.EnCola
import com.mochi.tube.enlace.Mensajes
import com.mochi.tube.enlace.Remoto
import com.mochi.tube.player.Reproductor
import com.mochi.tube.player.Sesion
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

/**
 * La puerta de Mochi Puente para que tus IA manejen Mochi Tube en el celular. Es opcional y parte apagada. Solo entra Mochi Puente
 * (permiso de firma y paquete), solo con el interruptor encendido y solo a esta lista: qué suena, controles, cola y tele. Nada de tu
 * cuenta (historial, listas, me gusta), ni conectar aparatos, instalar o cambiar ajustes.
 */
class ProveedorIA : ContentProvider() {
    companion object {
        private const val PERMISO = "com.mochi.tube.permission.PUENTE"
        private const val PUENTE = "com.mochi.puente"
        private val METODOS = setOf("estado", "control", "cola", "tele")
        private val envios = ArrayDeque<Long>()

        /** Sin Mochi Puente en el celular, el ajuste ni aparece. */
        fun hayPuente(c: Context) = !Aparato.esTele && runCatching { c.packageManager.getPackageInfo(PUENTE, 0) }.isSuccess

        /** Mandar a la tele puede encenderla: una cada 5 segundos y 12 por hora. */
        @Synchronized private fun cupo(): Boolean {
            val ya = android.os.SystemClock.elapsedRealtime()
            while (envios.isNotEmpty() && ya - envios.first() > 3_600_000) envios.removeFirst()
            if (envios.size >= 12 || envios.lastOrNull()?.let { ya - it < 5_000 } == true) return false
            envios.addLast(ya); return true
        }
    }

    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val out = Bundle()
        try {
            val c = context!!
            // Android no aplica android:permission a call(): se revisa aquí, junto con el paquete.
            c.enforceCallingPermission(PERMISO, "Solo apps con la llave mochi")
            if (callingPackage != PUENTE) throw SecurityException("Solo Mochi Puente")
            if (method !in METODOS) throw SecurityException("Acción no permitida")
            val raw = extras?.getString("args") ?: "{}"
            if (raw.length > 2000) throw IllegalArgumentException("Pedido demasiado largo")
            val a = JSONObject(raw)
            // El reproductor vive en el hilo principal: se le pide ahí, con plazo.
            // El interruptor se mira también ahí: con la app recién despertada, los ajustes todavía se están leyendo.
            val t = FutureTask {
                if (Aparato.esTele || !Ajustes.ia) throw SecurityException("En Mochi Tube › Configuración › Dispositivos, activa «Permitir que la IA controle esta app»")
                if (a.optBoolean("sinTele") && method != "estado" && (method == "tele" || Remoto.fase != Remoto.Fase.LOCAL)) throw SecurityException("Las teles están apagadas para esta IA en Mochi Puente")
                when (method) { "control" -> control(a); "cola" -> cola(a); "tele" -> tele(a); else -> estado() }
            }
            Handler(Looper.getMainLooper()).post(t)
            // Si no alcanza, se cancela: que no se cumpla tarde y repetido.
            val r = try { t.get(5, TimeUnit.SECONDS) } catch (e: java.util.concurrent.TimeoutException) { t.cancel(false); throw e }
            out.putString("json", r.toString())
        } catch (e: Exception) {
            val x = (e as? java.util.concurrent.ExecutionException)?.cause ?: e
            out.putString("error", if (x is java.util.concurrent.TimeoutException) "Mochi Tube está ocupado" else x.message ?: "No se pudo")
        }
        return out
    }

    private val remoto get() = Remoto.fase == Remoto.Fase.REMOTO

    private fun estado(): JSONObject {
        val j = JSONObject().put("teles", JSONArray(Dispositivos.teles.map { Mensajes.limpio(it.nombre, 40) }))
        val e = Remoto.estado; val a = Reproductor.actual; val p = Reproductor.player
        return when {
            Remoto.fase == Remoto.Fase.ENVIANDO -> j.put("donde", "enviando").put("tele", Mensajes.limpio(Remoto.tele?.nombre.orEmpty(), 40))
            remoto -> j.put("donde", "tele").put("tele", Mensajes.limpio(Remoto.tele?.nombre.orEmpty(), 40)).put("conexion", !Remoto.sinConexion).put("id", e.id).put("titulo", e.titulo).put("canal", e.autor)
                .put("sonando", e.sonando).put("seg", e.ms / 1000).put("dura", e.dur / 1000).put("vivo", e.vivo).put("sigue", e.sigue)
            a != null -> j.put("donde", "celular").put("id", a.videoId).put("titulo", Mensajes.limpio(Sesion.ficha?.title ?: a.title, 120)).put("canal", Mensajes.limpio(Sesion.ficha?.author ?: a.author, 60))
                .put("sonando", Reproductor.reproduciendo).put("seg", (p?.currentPosition ?: 0).coerceAtLeast(0) / 1000).put("dura", (p?.duration ?: 0).coerceAtLeast(0) / 1000)
                .put("vivo", p?.isCurrentMediaItemLive == true).put("sigue", Mensajes.limpio(Sesion.siguiente?.title.orEmpty(), 120))
            else -> j.put("donde", "nada")
        }
    }

    private fun control(a: JSONObject): JSONObject {
        if (!remoto && Reproductor.actual == null) throw IllegalStateException("No hay ningún video abierto en Mochi Tube")
        if (remoto && Remoto.sinConexion) throw IllegalStateException("Se perdió la conexión con la tele")
        val seg = a.optInt("segundos").coerceIn(-3600, 86_400)
        val p = Reproductor.player
        when (a.optString("accion")) {
            "pausa" -> if (Remoto.fase == Remoto.Fase.ENVIANDO) { Remoto.desconectar(); Reproductor.sonar(false) } else if (remoto) Remoto.sonar(false) else Reproductor.sonar(false)
            "seguir" -> if (remoto) Remoto.sonar(true) else Reproductor.sonar(true)
            "siguiente" -> if (remoto) Remoto.siguiente() else if (!Sesion.pasarAlSiguiente()) throw IllegalStateException("No hay un video siguiente")
            "adelantar" -> if (remoto) Remoto.saltar(seg) else p?.takeIf { it.duration > 0 }?.let { it.seekTo((it.currentPosition + seg * 1000L).coerceIn(0, it.duration)) }
            "ir" -> if (remoto) Remoto.ir(seg.coerceAtLeast(0) * 1000L) else p?.takeIf { it.duration > 0 }?.let { it.seekTo((seg.coerceAtLeast(0) * 1000L).coerceAtMost(it.duration)) }
            else -> throw IllegalArgumentException("No conozco esa acción")
        }
        return JSONObject().put("ok", true).put("donde", if (remoto) "tele" else "celular")
    }

    private fun video(a: JSONObject): EnCola = EnCola(a.optString("id").takeIf(Mensajes::idValido) ?: throw IllegalArgumentException("Falta el id del video"), Mensajes.limpio(a.optString("titulo"), 90), Mensajes.limpio(a.optString("canal"), 40))

    private fun cola(a: JSONObject): JSONObject {
        if (remoto && Remoto.sinConexion) throw IllegalStateException("Se perdió la conexión con la tele")
        if (a.optString("accion") == "agregar") {
            val v = video(a)
            if (remoto) Remoto.agregar(v.id, v.titulo, v.autor)
            else if (Reproductor.actual == null) throw IllegalStateException("Primero abre un video: la cola va después de él")
            else { if (Cola.agregados.size >= 100) throw IllegalStateException("La cola está llena"); Cola.agregarAlFinal(Video(v.id, v.titulo, v.autor, "", "https://i.ytimg.com/vi/${v.id}/hqdefault.jpg", 0L, null, false, false, false, 0, null, null, Video.Kind.VIDEO, null)) }
            return JSONObject().put("ok", true).put("donde", if (remoto) "tele" else "celular")
        }
        return JSONObject().put("cola", JSONArray(Cola.agregados.take(20).map { JSONObject().put("id", it.id).put("titulo", Mensajes.limpio(it.title, 90)) }))
    }

    /** Contesta al tiro: si llegó o no a la tele se mira después con «estado». */
    private fun tele(a: JSONObject): JSONObject {
        when (a.optString("accion")) {
            "enviar" -> {
                val nombre = a.optString("tele")
                val t = (if (nombre.isBlank()) Dispositivos.teles.singleOrNull() else Dispositivos.teles.firstOrNull { it.nombre.equals(nombre, true) })
                    ?: throw IllegalStateException(if (Dispositivos.teles.isEmpty()) "No hay ninguna tele conectada: se conecta en Mochi Tube › Configuración › Dispositivos" else "¿En qué tele? " + Dispositivos.teles.joinToString { it.nombre })
                if (a.optString("id").isBlank() && Reproductor.actual == null) throw IllegalStateException("No hay ningún video abierto: dime cuál")
                if (!cupo()) throw IllegalStateException("Espera un poco: son muchos envíos seguidos")
                if (a.optString("id").isBlank()) Remoto.verEnTele(t) else Remoto.enviar(t, video(a).id, a.optInt("segundos").coerceIn(0, 86_400) * 1000L)
                return JSONObject().put("ok", true).put("tele", Mensajes.limpio(t.nombre, 40))
            }
            "traer" -> { if (!remoto) throw IllegalStateException("La tele no está tomada desde el celular"); Remoto.traer() }
            "soltar" -> Remoto.desconectar()
            else -> throw IllegalArgumentException("No conozco esa acción")
        }
        return JSONObject().put("ok", true)
    }

    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor? = null
    override fun getType(u: Uri): String? = null
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<String>?): Int = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<String>?): Int = 0
}
