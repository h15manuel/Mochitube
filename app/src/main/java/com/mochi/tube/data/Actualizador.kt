package com.mochi.tube.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Actualizador: mira las versiones publicadas en GitHub (h15manuel/Mochitube, repositorio público) y, si hay una más
 * nueva que la instalada, la baja y la instala encima con el instalador de Android (como el botón de SmartTube).
 *
 * - Oficiales: las releases normales (rama main). Con «Versiones de prueba» también las prereleases (rama desarrollo).
 * - El número que manda es la compilación (`versionCode - 100`), que va en el nombre: `v1.0.0-b123` / `prueba-…-b123`.
 * - Antes de instalar se revisa que la APK venga con la MISMA firma que la app instalada; si no, no se instala.
 */
object Actualizador {
    private const val API = "https://api.github.com/repos/h15manuel/Mochitube/releases?per_page=20"
    private const val REVISAR_CADA_MS = 6 * 60 * 60 * 1000L
    /** Con «Versiones de prueba» prendido se revisa casi cada vez que se abre la app (para probar al tiro). */
    private const val REVISAR_CADA_MS_PRUEBAS = 15 * 60 * 1000L

    data class Version(val nombre: String, val build: Int, val prueba: Boolean, val apk: String, val notas: String)

    enum class Estado { NADA, REVISANDO, AL_DIA, HAY, BAJANDO, INSTALANDO, ERROR }

    var estado by mutableStateOf(Estado.NADA); private set
    var nueva by mutableStateOf<Version?>(null); private set
    var progreso by mutableStateOf(0f); private set
    var mensaje by mutableStateOf(""); private set
    private var ultimaRevision = 0L

    fun buildInstalado(ctx: Context): Int = runCatching {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        (if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt() else @Suppress("DEPRECATION") pi.versionCode) - 100
    }.getOrDefault(0)

    /**
     * Revisar y bajar corren en un alcance propio de la app, no en el de la pantalla: antes, si salías de Ajustes a
     * medio camino, se cancelaba y el estado quedaba pegado en «Revisando…» o «Bajando…» hasta cerrar la app.
     * Ahora sigue solo y la pantalla, al volver, muestra cómo va.
     */
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Revisa en GitHub. [forzar]: aunque haya revisado hace poco (botón «Buscar actualizaciones»). */
    suspend fun revisar(ctx: Context, forzar: Boolean = false) {
        val app = ctx.applicationContext
        alcance.launch { revisarAhora(app, forzar) }.join()
    }

    /** Baja la APK nueva, revisa la firma y abre el instalador de Android. */
    suspend fun instalar(ctx: Context) {
        val app = ctx.applicationContext
        alcance.launch { instalarAhora(app) }.join()
    }

    private suspend fun revisarAhora(ctx: Context, forzar: Boolean) {
        if (estado == Estado.BAJANDO || estado == Estado.INSTALANDO || estado == Estado.REVISANDO) return
        val cada = if (Ajustes.versionesPrueba) REVISAR_CADA_MS_PRUEBAS else REVISAR_CADA_MS
        if (!forzar && System.currentTimeMillis() - ultimaRevision < cada) return
        estado = Estado.REVISANDO
        ultimaRevision = System.currentTimeMillis()
        val conPruebas = Ajustes.versionesPrueba
        val mia = buildInstalado(ctx)
        val v = withContext(Dispatchers.IO) {
            runCatching {
                val c = URL(API).openConnection() as HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 8000
                c.setRequestProperty("Accept", "application/vnd.github+json")
                c.setRequestProperty("User-Agent", "MochiTube")
                try {
                    if (c.responseCode != 200) { android.util.Log.w("MochiTube", "GitHub respondió ${c.responseCode}"); error("GitHub") }
                    leer(c.inputStream.bufferedReader().readText(), conPruebas)
                } finally { c.disconnect() }
            }
        }
        v.onSuccess { mejor ->
            nueva = mejor?.takeIf { it.build > mia }
            estado = if (nueva != null) Estado.HAY else Estado.AL_DIA
        }.onFailure {
            android.util.Log.w("MochiTube", "No pude revisar actualizaciones: ${com.mochi.tube.player.Fallas.causa(it)}")
            mensaje = "No pude revisar. Prueba de nuevo en un ratito."
            estado = Estado.ERROR
        }
    }

    /** La versión más nueva (mayor compilación) que tenga una APK. Público para las pruebas. */
    fun leer(json: String, conPruebas: Boolean): Version? {
        val arr = JSONArray(json)
        val lista = (0 until arr.length()).mapNotNull { i ->
            val r = arr.getJSONObject(i)
            if (r.optBoolean("draft")) return@mapNotNull null
            val prueba = r.optBoolean("prerelease")
            if (prueba && !conPruebas) return@mapNotNull null
            val tag = r.optString("tag_name")
            val build = Regex("-b(\\d+)$").find(tag)?.groupValues?.get(1)?.toIntOrNull() ?: return@mapNotNull null
            val assets = r.optJSONArray("assets") ?: return@mapNotNull null
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                .firstOrNull { it.optString("name").endsWith(".apk") }?.optString("browser_download_url") ?: return@mapNotNull null
            Version(r.optString("name").ifBlank { tag }, build, prueba, apk, r.optString("body"))
        }
        return lista.maxByOrNull { it.build }
    }

    private suspend fun instalarAhora(ctx: Context) {
        val v = nueva ?: return
        if (estado == Estado.BAJANDO) return
        estado = Estado.BAJANDO; progreso = 0f
        val archivo = File(ctx.cacheDir, "actualizacion.apk")
        val bajada = withContext(Dispatchers.IO) {
            runCatching {
                archivo.delete()
                var url = URL(v.apk)
                var c: HttpURLConnection
                var saltos = 0
                while (true) { // GitHub redirige al almacenamiento de las releases
                    c = url.openConnection() as HttpURLConnection
                    c.instanceFollowRedirects = false
                    c.connectTimeout = 15000; c.readTimeout = 30000
                    c.setRequestProperty("User-Agent", "MochiTube")
                    val cod = c.responseCode
                    if (cod in 300..399 && saltos++ < 5) { url = URL(url, c.getHeaderField("Location")); c.disconnect(); continue }
                    if (cod != 200) error("La descarga respondió $cod")
                    break
                }
                val total = c.contentLengthLong.takeIf { it > 0 } ?: -1L
                c.inputStream.use { inp ->
                    archivo.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024); var leidos = 0L
                        while (true) {
                            val n = inp.read(buf); if (n < 0) break
                            out.write(buf, 0, n); leidos += n
                            if (total > 0) progreso = (leidos.toFloat() / total).coerceIn(0f, 1f)
                        }
                    }
                }
                c.disconnect()
            }
        }
        if (bajada.isFailure) {
            android.util.Log.w("MochiTube", "Falló la descarga: ${com.mochi.tube.player.Fallas.causa(bajada.exceptionOrNull())}")
            mensaje = "Se cortó la descarga. Revisa la conexión y prueba de nuevo."; estado = Estado.ERROR; return
        }
        if (!mismaFirma(ctx, archivo)) {
            archivo.delete()
            mensaje = "La versión bajada no tiene la firma de Mochi Tube: no la instalé."; estado = Estado.ERROR; return
        }
        estado = Estado.INSTALANDO
        val ok = withContext(Dispatchers.IO) { runCatching { abrirInstalador(ctx, archivo) } }
        if (ok.isFailure) {
            android.util.Log.w("MochiTube", "No pude abrir el instalador: ${com.mochi.tube.player.Fallas.causa(ok.exceptionOrNull())}")
            mensaje = "No pude abrir el instalador de Android."; estado = Estado.ERROR
        }
    }

    private fun mismaFirma(ctx: Context, apk: File): Boolean = runCatching {
        val pm = ctx.packageManager
        if (Build.VERSION.SDK_INT >= 28) {
            val nueva = pm.getPackageArchiveInfo(apk.path, PackageManager.GET_SIGNING_CERTIFICATES)?.signingInfo ?: return false
            if (pm.getPackageArchiveInfo(apk.path, 0)?.packageName != ctx.packageName) return false
            val mia = pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo ?: return false
            val a = nueva.apkContentsSigners.map { it.toByteArray().contentHashCode() }.toSet()
            val b = mia.apkContentsSigners.map { it.toByteArray().contentHashCode() }.toSet()
            a.isNotEmpty() && a == b
        } else true // Android viejo: el propio instalador rechaza otra firma al actualizar
    }.getOrDefault(false)

    private fun abrirInstalador(ctx: Context, apk: File) {
        val pi = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            s.openWrite("mochitube.apk", 0, apk.length()).use { out -> apk.inputStream().use { it.copyTo(out) }; s.fsync(out) }
            val intent = Intent(ctx, ResultadoInstalacion::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            s.commit(PendingIntent.getBroadcast(ctx, id, intent, flags).intentSender)
        }
    }

    internal fun resultado(ctx: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                // Android pide confirmar (o permitir «instalar apps desconocidas» la primera vez).
                @Suppress("DEPRECATION") val confirmar = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                val abierto = confirmar?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { runCatching { ctx.startActivity(it) }.isSuccess } == true
                if (!abierto) { mensaje = "No pude abrir la confirmación de Android. Prueba de nuevo."; estado = Estado.ERROR }
            }
            PackageInstaller.STATUS_SUCCESS -> { estado = Estado.AL_DIA; nueva = null }
            PackageInstaller.STATUS_FAILURE_ABORTED -> { mensaje = "Cancelaste la instalación."; estado = Estado.HAY }
            else -> {
                mensaje = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)?.let { "No se instaló ($it)." } ?: "No se instaló."
                estado = Estado.ERROR
            }
        }
    }
}

/** Respuesta del instalador de Android (confirmación pedida, éxito o error). */
class ResultadoInstalacion : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Actualizador.resultado(context, intent)
}
