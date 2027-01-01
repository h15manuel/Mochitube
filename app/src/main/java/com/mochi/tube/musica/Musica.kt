package com.mochi.tube.musica

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.mochi.tube.MainActivity
import com.mochi.tube.data.Ajustes
import com.mochi.tube.data.Aparato
import com.mochi.tube.data.Imagenes
import com.mochi.tube.player.Reproductor
import com.mochi.diseno.toast
import com.mochi.tube.ui.tele.EstadoTele
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * La música que Mochy Music manda a esta tele: la cola, lo que suena y las órdenes del celular. Usa el mismo reproductor que los videos
 * (en una tele de 2 GB no caben dos): al llegar música el video para, y al abrir un video se va la música. Todo en el hilo principal.
 */
object Musica {
    private lateinit var app: Context
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val cola = ColaMusica()
    /** Sube con cada cambio de la cola: la pantalla la vuelve a leer. */
    private var vuelta by mutableIntStateOf(0)

    var actual by mutableStateOf<Cancion?>(null); private set
    /** Pediste verla con video desde el celular. */
    var conVideo by mutableStateOf(false); private set
    /** El video que acompaña a la canción, si lo pediste y tiene uno oficial. */
    var video by mutableStateOf<String?>(null); private set
    /** Lo que mandaron ya era un video: se ve él mismo, con su sonido. */
    val muestraVideo get() = video != null && video == actual?.id
    private var cambio: Job? = null
    /** El celular que la maneja ahora, mientras siga preguntando. */
    var celular by mutableStateOf<String?>(null); private set
    /** Qué celular mandó cada canción: de él salen los archivos que no son de YouTube, y a él se le cuenta el «me gusta». */
    private val duenos = HashMap<String, String>()
    private val dueno get() = actual?.let { duenos[it.id] }
    private var olvidarCelular: Job? = null
    private var preparar: Job? = null
    private var gustadas by mutableStateOf<Set<String>>(emptySet())
    private var fallas = 0

    fun init(context: Context) {
        app = context.applicationContext; VideoMudo.init(context)
        // Apagaste la tele con otra app adelante: la música tampoco sigue.
        app.registerReceiver(object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { if (Aparato.esTele && Reproductor.musica) Reproductor.sonar(false) }
        }, android.content.IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    /** Lo que viene, con su lugar en la cola. */
    val proximas: List<Pair<Int, Cancion>> get() { vuelta; return cola.proximas(60).map { it to cola.canciones[it] } }
    val azar: Boolean get() { vuelta; return cola.azar }
    val repetir: Int get() { vuelta; return cola.repetir }
    val haySiguiente: Boolean get() { vuelta; return cola.sigue(false) != null }
    fun meGusta(c: Cancion) = c.id in gustadas

    // ---------- Sonar ----------

    fun ir(i: Int, ms: Long = 0, pausada: Boolean = false) {
        if (!cola.ir(i)) return
        val c = cola.actual ?: return
        actual = c; vuelta++
        ponerVideo(null)
        Reproductor.abrir(c.id, c.titulo, c.artista, c.caratula, inicioMs = ms, musica = true)
        if (pausada) Reproductor.sonar(false)
        if (conVideo) buscarVideo(c)
        preparar?.cancel()
        preparar = alcance.launch {
            masParecidas(c)
            // Los datos de la que sigue se piden antes, así entra al tiro. Después de un rato: si estás pasando canciones, no.
            delay(10_000)
            cola.sigue(true)?.let { cola.canciones.getOrNull(it) }?.takeIf { it.deYoutube && it.id != c.id }?.let { Reproductor.adelantar(it.id); if (conVideo) VideoOficial.de(it) }
        }
    }

    /**
     * Una canción que llegó por un enlace de YouTube Music (la manda la IA o la compartes): parte al tiro, y su nombre, su disco y las parecidas
     * se completan mientras suena. No hereda «al azar» ni «repetir» de lo que sonaba antes.
     */
    fun desdeEnlace(id: String) {
        duenos.clear(); fallas = 0
        cola.repetir = ColaMusica.NO; cola.cambiarAzar(false)
        cola.poner(listOf(Cancion(id, "", emptyList(), -1, "https://i.ytimg.com/vi/$id/hqdefault.jpg")), 0); vuelta++
        ir(0); mostrar()
    }

    /** La canción sigue sonando igual: el video llega cuando se encuentra. */
    private fun buscarVideo(c: Cancion) {
        cambio?.cancel()
        cambio = alcance.launch { val v = VideoOficial.de(c); if (actual === c && conVideo) ponerVideo(v) }
    }

    private fun ponerVideo(v: String?) {
        cambio?.cancel(); video = v
        val c = actual
        if (v != null && c != null && v != c.id) VideoMudo.abrir(c, v) else VideoMudo.cerrar()
        Reproductor.aplicarPreferencias()
    }

    fun siguiente(sola: Boolean = false): Boolean { ir(cola.sigue(sola) ?: return false); return true }

    /** Como en cualquier reproductor: pasados unos segundos, vuelve al principio de la misma. */
    fun anterior() {
        val p = Reproductor.player
        val i = cola.antes()
        if (i == null || (p?.currentPosition ?: 0) > 4_000) p?.seekTo(0) else ir(i)
    }

    fun cambiarAzar() { cola.cambiarAzar(!cola.azar); vuelta++ }
    fun cambiarRepetir() { cola.repetir = when (cola.repetir) { ColaMusica.NO -> ColaMusica.TODAS; ColaMusica.TODAS -> ColaMusica.UNA; else -> ColaMusica.NO }; vuelta++; seguirConParecidas() }
    private var parecidas: Job? = null
    private fun seguirConParecidas() { val c = actual ?: return; parecidas?.cancel(); parecidas = alcance.launch { masParecidas(c) } }

    /** Dónde se guarda el corazón apretado en la tele: en el celular que mandó la canción (o la que empezó la radio), o en el único conectado. */
    private val paraGustar: String? get() = actual?.takeIf { !it.deYoutube || it.artistas.isNotEmpty() }?.let { dueno ?: if (it.deYoutube) EnlaceMochy.celulares.singleOrNull()?.id else null }
    val puedeGustar: Boolean get() = paraGustar != null

    /**
     * La tele no sabe cuáles ya eran tus favoritas, así que con el control solo agrega: quitar una de verdad por error sería peor. Se quitan
     * desde el celular.
     */
    fun meGustaEsta() {
        val c = actual ?: return
        if (c.id in gustadas) toast(app, "Ya está en tus favoritas. Se quita desde tu celular") else cambiarMeGusta(true)
    }

    private fun cambiarMeGusta(si: Boolean, quien: String? = null) {
        val c = actual ?: return
        // Lo que pide un celular solo toca su propia biblioteca, nunca la de otro.
        val d = (if (quien == null) paraGustar else quien.takeIf { if (c.deYoutube) c.artistas.isNotEmpty() else it == dueno }) ?: return
        val antes = gustadas
        gustadas = if (si) antes + c.id else antes - c.id
        alcance.launch {
            val mal = EnlaceMochy.contarMeGusta(d, c, si) ?: return@launch
            if ((c.id in antes) != si) gustadas = if (si) gustadas - c.id else gustadas + c.id
            toast(app, mal)
        }
    }

    fun cambiarVideo(si: Boolean) {
        if (conVideo == si) return
        conVideo = si
        val c = actual ?: return
        if (si) buscarVideo(c) else ponerVideo(null)
    }

    private val seAcaba get() = cola.repetir == ColaMusica.NO && cola.sigue(false) == null

    /** Se acabó la cola: sigue con canciones parecidas, como en Mochy Music. La que llegó por un enlace recibe aquí su nombre. */
    private suspend fun masParecidas(c: Cancion, pedida: Boolean = false) {
        val sinNombre = c.titulo.isEmpty()
        if (!c.deYoutube || !sinNombre && !pedida && !(Ajustes.autoplay && seAcaba)) return
        var l = emptyList<Cancion>()
        // Sin su nombre la pantalla no sirve: se insiste un par de veces.
        for (i in 0 until if (sinNombre) 3 else 1) {
            if (i > 0) delay(3_000)
            l = withContext(Dispatchers.IO) { runCatching { VideoOficial.radio(c.id) }.getOrDefault(emptyList()) }
            if (l.isNotEmpty() || actual?.id != c.id) break
        }
        if (actual?.id != c.id) return
        if (sinNombre && actual?.titulo.isNullOrEmpty()) {
            (l.firstOrNull { it.id == c.id } ?: c.copy(titulo = "Canción de YouTube Music")).let {
                cola.cambiar(cola.indice, it); actual = it; vuelta++
                Reproductor.completarDatos(it.id, it.titulo, it.artista)
                if (conVideo) buscarVideo(it)
            }
        }
        val ya = cola.canciones.mapTo(hashSetOf()) { it.id }
        val nuevas = l.filter { it.segundos in 60..720 && ya.add(it.id) }.take(20)
        if (nuevas.isEmpty() || !pedida && !(Ajustes.autoplay && seAcaba)) return
        duenos[c.id]?.let { d -> nuevas.forEach { duenos[it.id] = d } } // la radio sigue siendo de quien mandó la primera
        cola.ponerAlFinal(nuevas); vuelta++
    }

    // ---------- Avisos del reproductor ----------

    /** Terminó la canción. */
    internal fun alTerminar() {
        fallas = 0
        if (Reproductor.dormidoAlTerminar) return
        val i = cola.sigue(true) ?: return
        if (i == cola.indice) { Reproductor.player?.run { seekTo(0); play() } } else ir(i)
    }

    /** No se pudo abrir: pasa a la que sigue, sin dar vueltas para siempre si no hay internet. */
    internal fun alFallar() {
        if (++fallas > 3) return
        val c = actual
        alcance.launch { delay(2_500); if (actual === c && Reproductor.error != null) siguiente() }
    }

    internal fun alSonar() { fallas = 0 }

    /** Se abrió un video o se cerró todo. */
    internal fun alSalir() {
        preparar?.cancel(); cambio?.cancel(); VideoMudo.cerrar(); cola.vaciar(); actual = null; conVideo = false; video = null; EstadoTele.oyendo = false; vuelta++
        EnlaceMochy.revisar()
    }

    /** Las que son archivos del celular se escuchan desde él. Null si es de YouTube. */
    @OptIn(UnstableApi::class)
    internal fun fuente(id: String): MediaSource? {
        val c = actual?.takeIf { it.id == id && !it.deYoutube } ?: return null
        val d = duenos[id] ?: return null
        val item = MediaItem.Builder().setMediaId(id).setUri(FuenteCelular.uri(id)).setMediaMetadata(MediaMetadata.Builder().setTitle(c.titulo).setArtist(c.artista).build()).build()
        return ProgressiveMediaSource.Factory(FuenteCelular.Fabrica(d)).createMediaSource(item)
    }

    suspend fun caratula(c: Cancion): Bitmap? = c.caratula?.let { u ->
        // La foto de un video: primero la grande, y sin sus franjas.
        if ("i.ytimg.com/vi/" in u) (Imagenes.cargar("https://i.ytimg.com/vi/${c.id}/hq720.jpg", 720) ?: Imagenes.cargar(u, 720))?.let { withContext(Dispatchers.Default) { Franjas.sin(it) } } else Imagenes.cargar(u, 720)
    } ?: duenos[c.id]?.takeIf { !c.deYoutube }?.let { d ->
        withContext(Dispatchers.IO) {
            runCatching { EnlaceMochy.archivo(d, "/cover/${c.id}").use { f ->
                val largo = f.cabeceras["content-length"]?.toLongOrNull() ?: return@use null
                if (f.estado !in 200..206) null else Lectura.cuerpo(f.datos, largo, 6 * 1024 * 1024, Lectura.dentroDe(10_000)).let { b ->
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(b, 0, b.size, o)
                    var s = 1; while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= 600) s *= 2
                    BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = s })
                }
            } }.getOrNull()
        }
    }

    // ---------- La pantalla ----------

    /** Muestra la pantalla de música. Con la app cerrada, Android solo deja abrirla con el permiso «Mostrar sobre otras apps». */
    fun mostrar() {
        EstadoTele.viendo = false; EstadoTele.menu = null; EstadoTele.oyendo = true
        // Dormida, la enciende la propia pantalla al abrirse (ver [MainActivity.encenderPantalla]): hay teles que no hacen caso de esto otro.
        val dormida = !Aparato.pantallaEncendida(app)
        despertar()
        if ((!EnlaceMochy.aLaVista || dormida) && puedeAbrirse()) runCatching { app.startActivity(Intent(app, MainActivity::class.java).putExtra(MainActivity.EXTRA_MUSICA, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** También con el protector de pantalla puesto: Android lo cuenta como «encendida», pero tapa la música y los videos. */
    @Suppress("DEPRECATION") internal fun despertar() {
        runCatching { app.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "MochiTube:musica").acquire(10_000L) }
    }

    fun puedeAbrirse() = Build.VERSION.SDK_INT < 29 || Settings.canDrawOverlays(app)

    // ---------- Lo que pide el celular ----------

    private fun vino(c: CelularMochy) {
        celular = c.nombre
        olvidarCelular?.cancel(); olvidarCelular = alcance.launch { delay(12_000); celular = null }
    }

    private val SIN_MUSICA = setOf("volume", "volume_up", "volume_down", "sync")
    private val hecho get() = Respuesta.json("{}")

    internal fun atender(ruta: String, metodo: String, o: JSONObject, de: CelularMochy): Respuesta {
        vino(de)
        val p = Reproductor.player
        when (ruta) {
            "/now" -> return Respuesta.json(ahora().toString())
            "/playback" -> { val (l, i) = cola.enOrden(); return Respuesta.json(ahora().put("songs", Cancion.aJson(l)).put("queueIndex", i).toString()) }
            // Los ajustes de sonido y de aspecto de Mochy Music no existen aquí: se reciben sin quejarse.
            "/settings" -> return Respuesta.json(JSONObject().put("settings", JSONArray()).toString())
            "/style" -> return hecho
        }
        if (metodo != "POST") return Respuesta.no(404)
        when (ruta) {
            "/play" -> {
                val l = Cancion.lista(o.optJSONArray("songs"))
                if (l.isEmpty()) return Respuesta.no(400)
                android.util.Log.i("MochiTube", "Música: llegaron ${l.size} canciones")
                duenos.clear(); l.forEach { duenos[it.id] = de.id }; fallas = 0
                cola.poner(l, o.optInt("index")); vuelta++
                ir(cola.indice, o.optLong("position").coerceAtLeast(0), o.optBoolean("paused"))
                mostrar()
            }
            "/next", "/queue" -> {
                val l = Cancion.lista(o.optJSONArray("songs"))
                val vacia = cola.actual == null
                l.forEach { duenos[it.id] = de.id }
                if (ruta == "/next") cola.ponerDespues(l) else cola.ponerAlFinal(l)
                vuelta++
                if (vacia && l.isNotEmpty()) { ir(0); mostrar() }
            }
            "/jump" -> ir(o.optInt("index", -1))
            "/remove" -> { cola.quitar(o.optInt("index", -1)); vuelta++ }
            "/handoff" -> return Respuesta.no(409) // solo entre celulares
            // Con un video puesto no hay música que manejar: solo pasa el volumen.
            "/control" -> if (actual != null || o.optString("action") in SIN_MUSICA) when (o.optString("action")) {
                "toggle" -> Reproductor.alternar()
                "play" -> Reproductor.sonar(true)
                "pause" -> if (o.isNull("expectedSong") || o.optString("expectedSong") == actual?.id && (o.isNull("expectedIndex") || o.optInt("expectedIndex") == cola.indice)) Reproductor.sonar(false)
                "next" -> siguiente()
                "previous" -> anterior()
                "seek" -> if (!Reproductor.cargando && p != null && p.duration > 0) p.seekTo(o.optLong("position").coerceIn(0, p.duration))
                "volume" -> o.optDouble("value", -1.0).takeIf { it in 0.0..1.0 }?.let { v -> audio().let { a -> a.setStreamVolume(AudioManager.STREAM_MUSIC, (v * a.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).roundToInt(), AudioManager.FLAG_SHOW_UI) } }
                "volume_up" -> audio().adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                "volume_down" -> audio().adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                "shuffle" -> { cola.cambiarAzar(o.optBoolean("value", !cola.azar)); vuelta++ }
                "repeat" -> { o.optInt("value", -1).takeIf { it in 0..2 }?.takeIf { it != cola.repetir }?.let { cola.repetir = it; vuelta++; seguirConParecidas() } }
                "like" -> cambiarMeGusta(o.optBoolean("value", actual?.id !in gustadas), de.id)
                "video" -> cambiarVideo(o.optBoolean("value", !conVideo))
                "radio" -> actual?.let { c -> cola.proximas().sortedDescending().forEach { cola.quitar(it) }; vuelta++; alcance.launch { masParecidas(c, pedida = true) } }
                "sleep_timer" -> o.optJSONObject("value")?.let { t -> when { t.optBoolean("clear") -> Reproductor.dormirEn(null); t.optBoolean("endOfSong") -> Reproductor.dormirEn(-1); t.optLong("seconds") > 0 -> Reproductor.dormirEn(t.optLong("seconds").coerceAtMost(86_400) * 1000) } }
                "open" -> mostrar()
                "sync" -> EnlaceMochy.saludarYa()
            }
            else -> return Respuesta.no(404)
        }
        return hecho
    }

    private fun audio() = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    /** Lo que ve el celular mientras maneja la tele. Con un video puesto dice que no hay música: no se le cuenta qué estás viendo. */
    private fun ahora(): JSONObject {
        val c = actual; val p = Reproductor.player; val a = audio()
        val listo = c != null && !Reproductor.cargando && p?.currentMediaItem?.mediaId == c.id
        return JSONObject()
            .put("playing", listo && Reproductor.reproduciendo).put("playWhenReady", c != null && p?.playWhenReady == true && !Reproductor.terminado)
            .put("shuffle", cola.azar).put("repeat", cola.repetir)
            .put("position", when { c == null -> 0L; listo -> p!!.currentPosition.coerceAtLeast(0); else -> Reproductor.inicioPedido })
            .put("duration", if (listo && p!!.duration > 0) p.duration else (c?.segundos ?: 0).coerceAtLeast(0) * 1000L)
            .put("index", cola.indice.coerceAtLeast(0))
            .put("volume", a.getStreamVolume(AudioManager.STREAM_MUSIC).toDouble() / a.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1))
            .put("upNext", JSONArray(cola.proximas(25).map { JSONObject().put("index", it).put("song", cola.canciones[it].aJson()) }))
            .put("liked", c != null && c.id in gustadas).put("style", "FLAGSHIP").put("styles", JSONArray())
            .apply { if (c != null) put("song", c.aJson()) }
    }
}
