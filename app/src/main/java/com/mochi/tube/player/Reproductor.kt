package com.mochi.tube.player

import android.content.ComponentName
import android.content.Context
import android.media.audiofx.DynamicsProcessing
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.DefaultDashChunkSource
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.mochi.tube.data.Ajustes
import com.mochi.tube.data.Segmento
import com.mochi.tube.data.Yt
import com.liskovsoft.googlecommon.common.helpers.DefaultHeaders
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo
import com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/** Qué está sonando (lo muestra la pantalla del video y el mini reproductor). */
data class EnCurso(val videoId: String, val title: String, val author: String, val thumb: String?)

/**
 * El reproductor de la app (uno solo, vive mientras la app). Pide los formatos al motor de SmartTube, arma la fuente
 * (DASH, HLS para directos o enlaces directos), elige el audio original, salta los segmentos de SponsorBlock y aplica
 * el volumen estable. El servicio [ServicioReproduccion] lo publica en una sesión de medios.
 */
@OptIn(UnstableApi::class)
object Reproductor {
    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var carga: Job? = null
    private var vigilancia: Job? = null
    private var controller: MediaController? = null

    /** Estado de Compose: si se rearma el reproductor (otro buffer), la pantalla toma el nuevo sola. */
    var player by mutableStateOf<ExoPlayer?>(null); private set
    private lateinit var selector: DefaultTrackSelector
    /** Buffer con el que se armó el reproductor actual (si cambia en Ajustes, se rearma al abrir el próximo video). */
    private var bufferArmado = -1
    /** El servicio se entera para pasarle el reproductor nuevo a la sesión. */
    var alCambiarPlayer: ((ExoPlayer) -> Unit)? = null

    var actual by mutableStateOf<EnCurso?>(null); private set
    var cargando by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var segmentos by mutableStateOf<List<Segmento>>(emptyList()); private set
    /** Capítulos sacados de la descripción (los pone la pantalla del video al llegar la ficha). */
    var capitulos by mutableStateOf<List<com.mochi.tube.data.Enlaces.Capitulo>>(emptyList())
    /** Partes de SponsorBlock de categorías que no se saltean solas (intro, cierre…): se ofrecen con un botón. */
    var opcionales by mutableStateOf<List<Segmento>>(emptyList()); private set
    /** La parte opcional en la que está el video ahora (para mostrar «Saltar intro»). */
    var opcionalAhora by mutableStateOf<Segmento?>(null); private set

    /** Botón «Saltar …»: va al final de la parte opcional actual. */
    fun saltarOpcional() {
        val s = opcionalAhora ?: return
        saltoPropio = true; player?.seekTo(s.endMs); opcionalAhora = null
    }

    /** Último salto de SponsorBlock, para avisar «Salteé un patrocinio». */
    var salto by mutableStateOf<Pair<String, Long>?>(null); private set
    /** Partes a las que volviste a mano: no se vuelven a saltear en este video. */
    private val ignorados = mutableSetOf<Segmento>()
    /** El próximo salto lo hace SponsorBlock (no cuenta como «volviste a mano»). */
    private var saltoPropio = false
    var reproduciendo by mutableStateOf(false); private set
    // ---------- Temporizador para dormir ----------

    /** Hora (ms del reloj) en que se pausa, o -1 = al terminar el video; null = apagado. */
    var dormirA by mutableStateOf<Long?>(null); private set
    private var temporizador: Job? = null

    /** Pausa en [minutos] (0 = al terminar este video, null = apagar el temporizador). */
    fun dormir(minutos: Int?) = dormirEn(when (minutos) { null -> null; 0 -> -1L; else -> minutos * 60_000L })

    /** Lo mismo en milisegundos: -1 = al terminar el video, null = apagado. */
    fun dormirEn(ms: Long?) {
        temporizador?.cancel(); temporizador = null
        dormirA = when { ms == null -> null; ms < 0 -> -1L; else -> System.currentTimeMillis() + ms }
        val hasta = dormirA ?: return
        if (hasta < 0) return // se resuelve en onPlaybackStateChanged
        temporizador = scope.launch {
            delay(hasta - System.currentTimeMillis())
            sonar(false); Sesion.cancelarCuenta(); com.mochi.tube.enlace.Remoto.sonaraAqui() // también la tele, si la estás manejando
            dormirA = null
        }
    }

    /** El video llegó al final (no pasa en Shorts, que se repiten). */
    var terminado by mutableStateOf(false); private set
    /** El temporizador «al terminar» ya actuó en este video: la reproducción automática no sigue. */
    var dormidoAlTerminar by mutableStateOf(false); private set

    /** Pide sonar o pausar, también si todavía está cargando (se respeta al terminar de cargar). */
    fun sonar(si: Boolean) {
        if (si && musica && error != null) return reintentar() // la pantalla de música no tiene botón «Reintentar»: play lo hace
        quiereSonar = si
        val p = player ?: return
        when {
            cargando -> p.playWhenReady = si
            // También si está juntando datos: ahí «no suena» todavía, pero va a sonar.
            !si -> p.pause()
            p.playbackState == Player.STATE_ENDED -> { p.seekTo(0); p.play() }
            else -> { if (p.playbackState == Player.STATE_IDLE) p.prepare(); p.play() }
        }
    }

    /** Play/pausa; si el video terminó, vuelve a empezar (con `play()` solo, ExoPlayer no hace nada al final). */
    fun alternar() {
        val p = player ?: return
        if (musica && error != null) return reintentar()
        // Mientras carga no hay nada que pausar todavía: se recuerda lo que pediste y se respeta al terminar de cargar.
        if (cargando) { sonar(!quiereSonar); return }
        when {
            p.playbackState == Player.STATE_ENDED -> { p.seekTo(0); p.play() }
            // Con una llamada o un aviso encima, Android lo tiene callado y el botón dice «play»: tocarlo es seguir, no pausar.
            p.playWhenReady && p.playbackState != Player.STATE_IDLE && p.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE -> p.pause()
            else -> { if (p.playbackState == Player.STATE_IDLE) p.prepare(); p.play() }
        }
    }

    // ---------- Caché de video en disco ----------

    private var cache: SimpleCache? = null

    fun init(context: Context) {
        app = context.applicationContext
        com.mochi.sabr.ValidatedNetwork.setSupplier { hayRed() } // sin red, un servidor que no contesta no queda marcado como malo
        if (Ajustes.cacheMb > 0) {
            cache = runCatching {
                SimpleCache(File(app.cacheDir, "video"), LeastRecentlyUsedCacheEvictor(Ajustes.cacheMb * 1024L * 1024L), StandaloneDatabaseProvider(app))
            }.getOrNull()
        }
    }

    /** Lo que ocupa la caché de video ahora, en bytes. */
    fun cacheUsada(): Long = cache?.cacheSpace ?: File(app.cacheDir, "video").walkTopDown().filter { it.isFile }.sumOf { it.length() }

    suspend fun borrarCache() = withContext(Dispatchers.IO) {
        cache?.let { c -> c.keys.toList().forEach { runCatching { c.removeResource(it) } } }
            ?: File(app.cacheDir, "video").deleteRecursively()
    }

    /** Los enlaces de YouTube cambian en cada visita: la clave es el video + formato, así la caché sirve igual. */
    private val claveCache = CacheKeyFactory { spec ->
        val u = spec.uri
        val id = u.getQueryParameter("id"); val itag = u.getQueryParameter("itag")
        if (id != null && itag != null) "$id-$itag-${u.getQueryParameter("clen") ?: ""}" else spec.key ?: u.toString()
    }

    // ---------- Reproductor ----------

    /** Devuelve el reproductor; con [rearmar] (al abrir un video) lo vuelve a armar si cambió el buffer en Ajustes. */
    fun asegurarPlayer(rearmar: Boolean = false): ExoPlayer {
        player?.let { p -> if (!rearmar || bufferArmado == Ajustes.buffer) return p }
        val viejo = player
        val (min, max) = Ajustes.bufferSeg
        // El reproductor se arma junto con el gestor de precarga de Media3 (comparten selector de pistas, buffer y
        // decodificadores): así un Short preparado por adelantado arranca al instante al deslizar.
        val control = androidx.media3.exoplayer.source.preload.TargetPreloadStatusControl<Int, androidx.media3.exoplayer.source.preload.DefaultPreloadManager.PreloadStatus> { rango ->
            val d = rango - indiceShort
            if (d in -1..3 && d != 0) androidx.media3.exoplayer.source.preload.DefaultPreloadManager.PreloadStatus.specifiedRangeLoaded(0L, 4_000L) else null
        }
        val armador = androidx.media3.exoplayer.source.preload.DefaultPreloadManager.Builder(app, control)
            .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(min * 1000, max * 1000, 1_500, 3_000)
                .apply { if (com.mochi.tube.data.Aparato.esTele) setTargetBufferBytes(64 * 1024 * 1024) }.build()) // un 4K no se come la memoria de la tele
            .setTrackSelectorFactory { ctx -> DefaultTrackSelector(ctx) }
        val p = armador.buildExoPlayer(ExoPlayer.Builder(app)
            // Directos: control de velocidad propio (el de ExoPlayer no dejaba bajar de 13–17 s; ver ControlVivo).
            .setLivePlaybackSpeedControl(controlVivo)
            .setHandleAudioBecomingNoisy(true) // pausa si desconectás los auriculares
            .setAudioAttributes(androidx.media3.common.AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000))
        (p.trackSelector as? DefaultTrackSelector)?.let { selector = it }
        // Con la pantalla apagada, que ni el procesador ni el Wi-Fi se duerman mientras suena.
        p.setWakeMode(C.WAKE_MODE_NETWORK)
        p.addAnalyticsListener(object : androidx.media3.exoplayer.analytics.AnalyticsListener {
            override fun onDroppedVideoFrames(t: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime, n: Int, ms: Long) { cuadrosPerdidos += n }
        })
        runCatching { precargador?.release() }
        precargador = armador.build()
        fuentesPrecarga.clear()
        p.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                // Tiempo visto (tarjeta «Tiempo total» de la pestaña Tú).
                if (isPlaying) inicioPlay = android.os.SystemClock.elapsedRealtime()
                else if (inicioPlay > 0) { Ajustes.sumarVisto(android.os.SystemClock.elapsedRealtime() - inicioPlay); inicioPlay = 0 }
                reproduciendo = isPlaying
                // Al pausar (no en cada corte por buffer) se guarda dónde quedó en el historial de YouTube.
                if (!isPlaying && p.playbackState == Player.STATE_READY) guardarPosicion()
            }
            // Pausa que llega de afuera (audífonos, aviso, pantalla de bloqueo) mientras carga: también se respeta.
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) { if (cargando) quiereSonar = playWhenReady }
            override fun onPlayerError(e: PlaybackException) {
                android.util.Log.w("MochiTube", "Error del reproductor: ${Fallas.causa(e)}")
                reintentarOFallar(e)
            }
            override fun onAudioSessionIdChanged(audioSessionId: Int) = aplicarVolumenEstable()
            override fun onMediaItemTransition(item: androidx.media3.common.MediaItem?, motivo: Int) {
                if (motivo == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT && esShort) shortEntero = item?.mediaId
            }
            override fun onPlaybackStateChanged(estado: Int) {
                terminado = estado == Player.STATE_ENDED
                // «Al terminar el video»: no sigue con el próximo (la reproducción automática lo respeta).
                if (terminado && dormirA == -1L) dormirA = null.also { dormidoAlTerminar = true }
                if (musica) { if (terminado) com.mochi.tube.musica.Musica.alTerminar() else if (estado == Player.STATE_READY) com.mochi.tube.musica.Musica.alSonar() }
                else Sesion.revisar()
            }
            override fun onPositionDiscontinuity(viejo: Player.PositionInfo, nuevo: Player.PositionInfo, motivo: Int) {
                if (motivo != Player.DISCONTINUITY_REASON_SEEK) return
                if (saltoPropio) { saltoPropio = false; return }
                // Volviste a mano a una parte marcada: esa no se saltea más en este video (como en SmartTube).
                segmentos.firstOrNull { nuevo.positionMs >= it.startMs && nuevo.positionMs < it.endMs }?.let { ignorados += it }
            }
            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                // Latencia baja: al abrir el directo, saltar de una cerca del vivo (1,5 pedazos atrás, mínimo 2,5 s) en vez
                // de arrancar redondeado a un pedazo entero y acercarse acelerando de a poco.
                if (!saltoVivoPendiente || Ajustes.latenciaVivo != 0 || !p.isCurrentMediaItemLive || timeline.isEmpty) return
                val pl = (p.currentManifest as? androidx.media3.exoplayer.hls.HlsManifest)?.mediaPlaylist ?: return
                val w = timeline.getWindow(p.currentMediaItemIndex, androidx.media3.common.Timeline.Window())
                if (w.durationMs == C.TIME_UNSET || w.durationMs <= 0) return
                saltoVivoPendiente = false
                controlVivo.colchonUs = (pl.targetDurationUs * 6 / 10).coerceAtLeast(1_000_000L)
                val atras = (pl.targetDurationUs / 1000 * 3 / 2).coerceAtLeast(2_500)
                android.util.Log.i("MochiTube", "Directo: pedazos de ${pl.targetDurationUs / 1000} ms, salto a ${atras} ms del final de la ventana")
                if (w.durationMs > atras) { controlVivo.ignorarProximoSalto(); p.seekTo(w.durationMs - atras) }
            }
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    vertical = videoSize.height > videoSize.width
                    proporcion = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                }
                // La calidad cambia sola (adaptativa) sin que cambien las pistas: se vuelve a leer la que se ve.
                p.videoFormat?.let { ultimoVideo = it; calidadActual = textoCalidad(it) }
            }
            // La calidad que se está viendo («1080p60»), para la insignia del reproductor.
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                // La que se está viendo de verdad. Con calidad adaptativa todas las pistas figuran «elegidas», y la primera
                // de la lista es la más baja en HLS (directos): la insignia decía 240p mientras se veía 480p o más.
                val f = p.videoFormat
                val fa = tracks.groups.firstOrNull { it.type == androidx.media3.common.C.TRACK_TYPE_AUDIO && it.isSelected }
                    ?.let { g -> (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let { g.getTrackFormat(it) } }
                if (f != null) ultimoVideo = f
                if (fa != null) ultimoAudio = fa
                if (f != null) calidadActual = textoCalidad(f)
            }
        })
        bufferArmado = Ajustes.buffer
        player = p
        aplicarPreferencias()
        if (viejo != null) { alCambiarPlayer?.invoke(p); viejo.release() }
        return p
    }

    /** «1080p60», «480p»… para la insignia. */
    private fun textoCalidad(fo: androidx.media3.common.Format): String? {
        val lado = com.mochi.tube.data.Enlaces.calidad(fo.width, fo.height)
        return if (lado <= 0) null else "${lado}p" + if (fo.frameRate >= 49f) "60" else ""
    }

    /** Calidad máxima, audio original o del teléfono y subtítulos según Ajustes. */
    fun aplicarPreferencias(tambienSubtitulos: Boolean = true) {
        val p = player ?: return
        // Con datos móviles (red medida) vale el tope de datos, si se eligió uno.
        val pedida = if (Ajustes.calidadMovil >= 0 && redMedida()) Ajustes.calidadMovil else Ajustes.calidadMax
        val h = if (topeImagen > 0 && (pedida == 0 || pedida > topeImagen)) topeImagen else pedida
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().apply {
            val tope = topeDeVideo(h, com.mochi.tube.data.Aparato.esTele, esShort)
            if (tope != null) setMaxVideoSize(tope.first, tope.second) else clearVideoSizeConstraints()
            // En SABR se elige una calidad y se queda en ella (como SmartTube); si tu internet no la aguanta, [cuidarSabr] la baja.
            setForceHighestSupportedBitrate(conSabr)
            setMaxVideoBitrate(if (conSabr) topeSabr else Int.MAX_VALUE)
            if (Ajustes.audioOriginal) { setPreferredAudioLanguages(); setPreferredAudioRoleFlags(C.ROLE_FLAG_MAIN) }
            else { setPreferredAudioLanguage(Locale.getDefault().language); setPreferredAudioRoleFlags(0) }
            if (tambienSubtitulos) setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !Ajustes.subtitulos || musica)
            // La música sin video ni siquiera lo baja: es otra pista, y prenderla después no corta el audio.
            setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, musica && !com.mochi.tube.musica.Musica.muestraVideo)
            setPreferredTextLanguage(Locale.getDefault().language)
            setSelectUndeterminedTextLanguage(true)
        }.build()
    }


    /** La red actual cobra por uso (datos móviles o punto de acceso). */
    private fun redMedida(): Boolean = runCatching {
        (app.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager).isActiveNetworkMetered
    }.getOrDefault(false)

    fun velocidad(v: Float) {
        Ajustes.cambiarVelocidad(v)
        player?.setPlaybackSpeed(v)
    }

    // ---------- Volumen estable (compresor del sistema sobre el audio del video) ----------

    private var dinamica: DynamicsProcessing? = null
    /** ¿Este aparato lo permite? Si dice que no, la opción deja de mostrarse. */
    var admiteVolumenEstable by mutableStateOf(Build.VERSION.SDK_INT >= 28); private set

    fun aplicarVolumenEstable() {
        runCatching { dinamica?.release() }; dinamica = null
        val p = player ?: return
        if (!Ajustes.volumenEstable || Build.VERSION.SDK_INT < 28 || !admiteVolumenEstable) return
        val sesion = p.audioSessionId
        if (sesion == C.AUDIO_SESSION_ID_UNSET || sesion == 0) return
        dinamica = runCatching {
            val cfg = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2,
                false, 0, true, 1, false, 0, true,
            ).build()
            DynamicsProcessing(0, sesion, cfg).apply {
                // Sube lo bajo y baja lo fuerte (como «Volumen estable» de YouTube); el limitador evita picos.
                setMbcBandAllChannelsTo(0, DynamicsProcessing.MbcBand(true, 20_000f, 5f, 120f, 3.5f, -30f, 8f, -90f, 1f, 0f, 9f))
                setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 10f, -1.5f, 0f))
                enabled = true
            }
        }.onFailure { admiteVolumenEstable = false; android.util.Log.w("MochiTube", "Volumen estable no disponible: ${Fallas.causa(it)}") }.getOrNull()
    }

    // ---------- Abrir videos ----------

    private var reintentos = 0
    /** Lo último que pediste: sonar o quedar en pausa. Cargar y reintentar lo respetan. */
    private var quiereSonar = true
    /** Desde dónde se pidió empezar: si falla antes de sonar, «Reintentar» vuelve ahí y no al principio. */
    var inicioPedido = 0L; private set

    /** Abre un video. Si es el mismo que ya suena, no lo corta. */
    /** Lo que suena es un Short (se repite en bucle y no va al mini reproductor). */
    var esShort by mutableStateOf(false); private set
    /** Suena música que mandó Mochy Music: sin lo propio de los videos (historial, SponsorBlock, siguiente) y, si no lo pediste, sin imagen. */
    var musica by mutableStateOf(false); private set
    private var inicioPlay = 0L
    /** Gestor de precarga de Media3 (Shorts) y las fuentes que tiene preparadas (videoId → MediaItem). */
    private var precargador: androidx.media3.exoplayer.source.preload.DefaultPreloadManager? = null
    private val fuentesPrecarga = HashMap<String, MediaItem>()
    private val rangoPrecarga = HashMap<String, Int>()
    private var indiceShort = 0
    /** «Repetir video» (como YouTube): el video actual vuelve a empezar al terminar. Se apaga al abrir otro. */
    var repetir by mutableStateOf(false); private set
    fun cambiarRepetir(v: Boolean) {
        repetir = v
        player?.repeatMode = if (v || esShort) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    /** Grilla de miniaturas del video (para ver el cuadro al arrastrar la barra), o null si YouTube no la da. */
    var storyboard by mutableStateOf<com.liskovsoft.mediaserviceinterfaces.data.MediaItemStoryboard?>(null); private set
    /** Calidad del video que se está viendo («1080p60»), o null mientras no se sepa. */
    var calidadActual by mutableStateOf<String?>(null); private set
    /** El video es vertical (los Shorts se agrandan para llenar la pantalla). */
    var vertical by mutableStateOf(false); private set
    /** Ancho / alto del video que suena (16:9 hasta saberlo). Con videos verticales el reproductor se alarga. */
    var proporcion by mutableStateOf(16f / 9f); private set

    /**
     * Abre un video. Si es el mismo que ya suena, no lo corta. [inicioMs] es dónde empezar (lo que ya viste o el `t=`
     * de un enlace); 0 = desde el principio.
     */
    fun abrir(videoId: String, title: String, author: String, thumb: String?, short: Boolean = false, inicioMs: Long = 0L, musica: Boolean = false) {
        // El mismo video que ya suena: no se corta ni se toca «Repetir».
        if (actual?.videoId == videoId && error == null && !musica && !this.musica) {
            esShort = short
            player?.repeatMode = if (short || repetir) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            return
        }
        guardarPosicion()
        val eraMusica = this.musica
        this.musica = musica
        if (eraMusica && !musica) com.mochi.tube.musica.Musica.alSalir()
        esShort = short
        player?.repeatMode = if (short) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        sinAnotar = null
        actual = EnCurso(videoId, title, author, thumb)
        quiereSonar = true; inicioPedido = if (short) 0L else inicioMs.coerceAtLeast(0L)
        segmentos = emptyList(); opcionales = emptyList(); opcionalAhora = null; capitulos = emptyList(); salto = null; error = null; reintentos = 0; ignorados.clear(); calidadActual = null; storyboard = null; repetir = false
        conectarSesion()
        if (musica) Sesion.alCerrar() else Sesion.alAbrir(videoId)
        // Calidad, audio o subtítulo elegidos a mano valen para ese video; el próximo vuelve a lo de Ajustes.
        player?.let { it.trackSelectionParameters = it.trackSelectionParameters.buildUpon().clearOverrides().build() }
        olvidarSabr(); rearmes = 0; imagen.olvidar()
        cargar(videoId, inicioPedido, nuevo = true)
    }

    /** Abierto desde un enlace, el video no trae título ni canal: se completan cuando llega la ficha. */
    fun completarDatos(videoId: String, title: String, author: String) {
        val a = actual ?: return
        if (a.videoId != videoId) return
        if (a.title.isBlank() || a.author.isBlank())
            actual = a.copy(title = a.title.ifBlank { title }, author = a.author.ifBlank { author })
    }

    /** Reintenta desde donde se cortó (o desde el principio si no llegó a sonar). */
    fun reintentar() {
        val a = actual ?: return
        error = null; reintentos = 0; quiereSonar = true
        olvidarSabr()
        cargar(a.videoId, posicionDe(a.videoId))
    }

    /** Posición del video [videoId] en el reproductor, si es el que está cargado. */
    private fun posicionDe(videoId: String): Long =
        player?.takeIf { it.currentMediaItem?.mediaId == videoId && !it.isCurrentMediaItemLive }?.currentPosition?.takeIf { it > 0 } ?: inicioPedido

    // ---------- SABR (el formato nuevo de YouTube) ----------

    /** Lo que suena ahora viene por SABR. */
    private var conSabr = false
    /** El video en que SABR falló: se sigue por el camino de siempre. */
    private var sinSabr: String? = null
    /** YouTube pidió renovar la sesión de este video: se le hace caso una sola vez. */
    private var renovado: String? = null
    private var topeSabr = Int.MAX_VALUE
    /** Por video: cuántas veces se bajó la calidad y cuántas se volvió a cargar. */
    private var bajadasSabr = 0
    private var recargasSabr = 0
    /** Medios segundos seguidos esperando datos, y sonando sin cortes. */
    private var esperaSabr = 0
    /** Desde cuándo espera, por reloj: con la tele cargada, las vueltas de medio segundo duran más. */
    private var esperaDesde = 0L
    private var sonadoSabr = 0

    private fun olvidarSabr() { sinSabr = null; renovado = null; bajadasSabr = 0; recargasSabr = 0; topeSabr = Int.MAX_VALUE }

    private fun sirveSabr(videoId: String, info: MediaItemFormatInfo) =
        Ajustes.sabr && sinSabr != videoId && !info.isLive && !info.isUnplayable && !info.containsDashFormats() && FuenteSabr.sirve(info)

    /** Con otra vía que suene bien, cambia a esa desde el mismo minuto. Devuelve false si no era SABR o si lo que falta es internet. */
    private fun dejarSabr(motivo: String, e: Throwable? = null): Boolean {
        val id = actual?.videoId ?: return false
        if (!conSabr || !hayRed()) return false
        android.util.Log.w("MochiTube", "SABR falló a los ${sonadoSabr / 2} s ($motivo)")
        if (sonadoSabr >= 1_200) recargasSabr = 0 // diez minutos sin problemas: es otra falla
        // Si venía sonando bien (la sesión vence cada unas 6 horas), se carga otra vez, dos veces como mucho; si no, por el camino de siempre.
        val renovar = generateSequence(e) { it.cause }.take(8).filterIsInstance<com.mochi.sabr.parser.exceptions.SabrReloadPlayerError>().firstOrNull()
        if (renovar != null && renovado != id) { renovado = id; Yt.renovarSesion(id, renovar.reloadPlaybackToken) }
        else if (sonadoSabr < 120 || recargasSabr++ >= 2) { sinSabr = id; Yt.probarOtroCliente() }
        quiereSonar = player?.playWhenReady ?: true
        cargar(id, posicionDe(id))
        return true
    }

    private val imagen = ImagenViva()
    /** La calidad más alta que este aparato aguantó sin congelar la imagen (0 = todas). Vale hasta cerrar la app. */
    private var topeImagen = 0
    private var rearmes = 0

    /** Cada medio segundo: si suena pero la imagen no avanza, se arma de nuevo el decodificador en el mismo punto, y en 4K o 2K baja a 1080p. */
    private fun cuidarImagen(p: ExoPlayer) {
        val c = p.videoDecoderCounters; val v = p.videoFormat
        if (!p.isPlaying || cargando || musica || c == null || v == null || p.surfaceSize.width <= 0) { imagen.olvidar(); return }
        c.ensureUpdated()
        if (!imagen.congelada(android.os.SystemClock.elapsedRealtime(), c.renderedOutputBufferCount, p.currentPosition)) return
        imagen.olvidar()
        val id = actual?.videoId ?: return
        if (++rearmes > 4) return
        val lado = minOf(v.width, v.height)
        android.util.Log.w("MochiTube", "Imagen congelada en ${lado}p a ${v.frameRate.toInt()} (${v.sampleMimeType}): se arma de nuevo")
        if (lado > 1080) {
            topeImagen = 1080
            com.mochi.diseno.toast(app, "La imagen se pegó en ${if (lado >= 2160) "4K" else "2K"}. Sigo en 1080p")
        }
        val desde = if (p.isCurrentMediaItemLive) 0L else p.currentPosition
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO).build()
        aplicarPreferencias(tambienSubtitulos = false)
        quiereSonar = true
        p.stop() // suelta el decodificador colgado
        cargar(id, desde)
    }

    /** Cada medio segundo: si se queda esperando datos, baja la calidad; si ni así, cambia de camino. */
    private fun cuidarSabr(p: ExoPlayer) {
        if (!conSabr || cargando || !p.playWhenReady) { esperaDesde = 0; return }
        if (p.isPlaying) { esperaSabr = 0; esperaDesde = 0; sonadoSabr++; return }
        if (p.playbackState != Player.STATE_BUFFERING || !hayRed()) { esperaDesde = 0; return } // sin red no es culpa del formato: se espera a que vuelva
        esperaSabr++
        val t = android.os.SystemClock.elapsedRealtime()
        if (esperaDesde == 0L) esperaDesde = t
        if (t - esperaDesde >= 12_000) { esperaDesde = 0; dejarSabr("12 s sin datos"); return }
        val aMano = p.trackSelectionParameters.overrides.values.any { it.type == C.TRACK_TYPE_VIDEO }
        if ((esperaSabr == 8 || esperaSabr == 18) && bajadasSabr < 3 && !aMano) {
            val ahora = (p.videoFormat ?: elegido(p))?.bitrate?.takeIf { it > 0 } ?: return
            bajadasSabr++; topeSabr = (ahora * 0.6).toInt().coerceAtLeast(300_000)
            android.util.Log.i("MochiTube", "SABR: baja la calidad")
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setMaxVideoBitrate(topeSabr).build()
        }
    }

    /** La calidad elegida aunque todavía no llegue el primer cuadro. */
    private fun elegido(p: ExoPlayer) = p.currentTracks.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }
        ?.let { g -> (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let { g.getTrackFormat(it) } }

    /** Hay una red con salida (no se exige que Android la haya «validado»: con un bloqueador de avisos en casa nunca lo hace). */
    private fun hayRed(): Boolean = runCatching {
        val c = app.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        c.getNetworkCapabilities(c.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }.getOrDefault(true)

    /** [nuevo]: recién abierto. Al volver a cargar el mismo se respetan los subtítulos que pusiste a mano. */
    private fun cargar(videoId: String, inicioMs: Long = 0L, nuevo: Boolean = false) {
        val partio = android.os.SystemClock.elapsedRealtime()
        carga?.cancel()
        conSabr = false
        cargando = true; terminado = false; dormidoAlTerminar = false
        player?.stop()
        val p = asegurarPlayer(rearmar = true)
        p.playWhenReady = quiereSonar
        aplicarPreferencias(tambienSubtitulos = nuevo) // el tope de un Short no es el de un video normal
        // Short ya preparado por el gestor de precarga: arranca al instante (sin pedir nada). Si es un reintento, esa fuente es la que falló.
        if (!nuevo) fuentesPrecarga.remove(videoId)?.let { runCatching { precargador?.remove(it) } }
        val preparado = if (esShort) fuentesPrecarga[videoId]?.let { item -> runCatching { precargador?.getMediaSource(item) }.getOrNull() } else null
        if (preparado != null) {
            p.setMediaSource(preparado)
            p.repeatMode = Player.REPEAT_MODE_ONE
            p.setPlaybackSpeed(1f)
            p.prepare(); p.playWhenReady = true
            cargando = false
            android.util.Log.i("MochiTube", "Short desde la precarga")
            vigilar()
            return
        }
        // Un archivo del celular: no pasa por YouTube.
        if (musica) com.mochi.tube.musica.Musica.fuente(videoId)?.let { f ->
            if (inicioMs > 0) p.setMediaSource(f, inicioMs) else p.setMediaSource(f)
            p.repeatMode = Player.REPEAT_MODE_OFF; p.setPlaybackSpeed(1f)
            p.prepare(); p.playWhenReady = quiereSonar
            cargando = false
            vigilar()
            return
        }
        carga = scope.launch {
            // Ojo: runCatching también atrapa la CANCELACIÓN (abriste otro video mientras este cargaba). Sin estos
            // ensureActive(), la carga vieja creía que YouTube no respondió, reintentaba con cargar(videoViejo) y eso
            // cancelaba el video nuevo: en pantalla salía uno y sonaba el otro.
            var info = tomarPrecargado(videoId) ?: runCatching { formatosUnoAUno(videoId) }.getOrNull()
            ensureActive()
            registrar(videoId, info)
            // Algunos clientes de YouTube solo dan el enlace directo de 360p. El motor recuerda el último cliente que
            // anduvo, así que si quedó en uno así, todos los videos salían en 360p: probar otros hasta encontrar DASH
            // (todas las calidades) y, si ninguno da, quedarse con el enlace directo.
            var vueltas = 0
            while (info != null && !info.isUnplayable && !info.isLive && !info.containsDashFormats() && !sirveSabr(videoId, info) && vueltas++ < 5) {
                Yt.probarOtroCliente()
                val otra = runCatching { formatosUnoAUno(videoId) }.getOrNull()
                ensureActive()
                registrar(videoId, otra)
                if (otra == null || otra.isUnplayable) continue
                info = otra
            }
            val usaSabr = info?.let { sirveSabr(videoId, it) } == true
            // Un directo sin su lista de video: se pide aparte.
            val hls = if (info?.isLive == true && !info.isUnplayable && !info.containsHlsUrl() && !info.containsDashUrl()) DirectoHls.pedir(videoId) else null
            ensureActive()
            val fuente = info?.let { runCatching { withContext(Dispatchers.IO) { fuenteDe(it, usaSabr, hls) } }
                .onFailure { e -> android.util.Log.w("MochiTube", "No pude armar la fuente: ${Fallas.causa(e)}") }.getOrNull() }
            ensureActive()
            if (fuente == null && usaSabr) { sinSabr = videoId; Yt.probarOtroCliente(); cargar(videoId, inicioMs); return@launch }
            if (fuente == null) {
                // Como SmartTube: si este cliente de YouTube no dio nada reproducible, probar con el siguiente.
                if (reintentos++ < 3 && info?.isUnplayable != true) {
                    Yt.probarOtroCliente(); cargar(videoId, inicioMs); return@launch
                }
                cargando = false
                p.clearMediaItems() // que no quede detrás la imagen del video anterior
                if (musica) com.mochi.tube.musica.Musica.alFallar()
                error = when {
                    info == null -> "YouTube no responde ahora. Prueba de nuevo en un ratito."
                    info.isUnplayable && info.playabilityReason?.let { "LOGIN_REQUIRED" in it || "not a bot" in it || "no eres un" in it } == true ->
                        if (Yt.conCuenta()) "YouTube pide iniciar sesión para este video (edad o privado)."
                        else "YouTube pide confirmar que no eres un robot 🤖 Vincula tu cuenta y prueba de nuevo."
                    info.isUnplayable -> info.playabilityReason?.takeIf { it.isNotBlank() && !it.all { c -> c.isUpperCase() || c == '_' } }
                        ?: "Este video no se puede ver."
                    info.isLive && !info.containsHlsUrl() -> "Este directo todavía no empezó."
                    else -> "No pude abrir este video. Prueba de nuevo."
                }
                return@launch
            }
            val vivo = info?.isLive == true
            // Miniaturas para la barra (getGroupSize prepara el tamaño que necesita getGroupUrl).
            storyboard = if (vivo) null else runCatching { info?.createStoryboard()?.also { it.groupSize } }.getOrNull()
            conSabr = usaSabr; esperaSabr = 0; esperaDesde = 0; sonadoSabr = 0
            // Lo que tu internet aguanta, sin ser tímido: la primera medida suele quedarse corta. Si ya hubo que bajar, se queda abajo.
            if (bajadasSabr == 0) topeSabr = (androidx.media3.exoplayer.upstream.DefaultBandwidthMeter.getSingletonInstance(app).bitrateEstimate * 8 / 10)
                .coerceIn(8_000_000L, Int.MAX_VALUE.toLong()).toInt()
            aplicarPreferencias(tambienSubtitulos = false)
            android.util.Log.i("MochiTube", "Fuente lista en ${android.os.SystemClock.elapsedRealtime() - partio} ms (sabr=$usaSabr)")
            if (!vivo && inicioMs > 0) p.setMediaSource(fuente, inicioMs) else p.setMediaSource(fuente)
            // En directos no se toca la velocidad: la ajusta ExoPlayer para mantenerse cerca del vivo.
            if (!vivo) p.setPlaybackSpeed(if (esShort || musica) 1f else Ajustes.velocidad)
            else if (p.playbackParameters.speed != 1f) p.playbackParameters = androidx.media3.common.PlaybackParameters.DEFAULT
            cuadrosPerdidos = 0
            controlVivo.reiniciar()
            saltoVivoPendiente = vivo
            p.repeatMode = if (esShort || repetir) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            p.prepare()
            p.playWhenReady = quiereSonar
            cargando = false
            vigilar()
            if (Ajustes.sponsorBlock && !vivo && !musica) {
                // Se piden todas las categorías: las elegidas se saltean solas; las otras quedan con botón.
                val todos = runCatching { Yt.segmentos(videoId, Ajustes.categorias.keys) }.getOrDefault(emptyList())
                ensureActive()
                segmentos = todos.filter { it.category in Ajustes.saltar }
                opcionales = todos.filter { it.category !in Ajustes.saltar && it.endMs - it.startMs >= 3_000 }
            }
        }
    }

    private fun registrar(videoId: String, info: MediaItemFormatInfo?) {
        android.util.Log.i("MochiTube", "Formatos: " + (info?.let {
            "cliente=${it.clientInfo?.clientName} dash=${it.containsDashFormats()} sabr=${it.containsSabrFormats()} hls=${it.containsHlsUrl()} " +
                "url=${it.containsUrlFormats()} hlsExt=${it.hasExtendedHlsFormats()} dashUrl=${it.containsDashUrl()} live=${it.isLive} injugable=${it.isUnplayable} motivo=${it.playabilityReason}"
        } ?: "sin respuesta"))
    }

    private fun reintentarOFallar(e: PlaybackException) {
        val id = actual?.videoId ?: return
        // Un directo que se quedó atrás de lo que YouTube todavía guarda: se salta al vivo y sigue (como YouTube).
        if (e.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
            player?.let { it.seekToDefaultPosition(); it.prepare(); it.play() }
            return
        }
        if (!hayRed()) {
            cargando = false
            error = "Se cortó el internet. Con «Reintentar» sigue donde quedaste."
            return
        }
        if (dejarSabr(e.errorCodeName, e)) return
        if (reintentos++ < 2) {
            // Los enlaces de YouTube vencen o un cliente deja de andar: pedir los formatos de nuevo (y con otro cliente).
            Yt.probarOtroCliente()
            quiereSonar = player?.playWhenReady ?: true // si estaba en pausa, sigue en pausa
            cargar(id, posicionDe(id))
        } else {
            cargando = false
            error = if (musica) "No se pudo escuchar esta canción. Prueba con otra." else "Se cortó la reproducción (${e.errorCodeName.removePrefix("ERROR_CODE_").lowercase().replace('_', ' ')}). Prueba con «Reintentar»."
            if (musica) com.mochi.tube.musica.Musica.alFallar()
        }
    }

    private fun fuenteDatos(info: MediaItemFormatInfo): DataSource.Factory {
        // Los directos van SIN caché: su lista de segmentos tiene siempre la misma dirección y se actualiza cada pocos
        // segundos; si la caché devolvía la copia vieja, el directo se cortaba al terminar lo que ya tenía.
        val ua = info.clientInfo?.userAgent?.takeIf { it.isNotBlank() } ?: DefaultHeaders.APP_USER_AGENT
        val directo = DefaultHttpDataSource.Factory()
            .setUserAgent(ua)
            .setAllowCrossProtocolRedirects(true)
            // Un directo puede hacer esperar a propósito hasta que exista lo que sigue; un video, no.
            .setConnectTimeoutMs(if (info.isLive) 15_000 else 4_000)
            .setReadTimeoutMs(if (info.isLive) 20_000 else 8_000)
        if (info.isLive) return directo
        val http = FuenteConRespaldo.Fabrica(FuenteMedida.Fabrica(directo))
        val c = cache ?: return http
        return CacheDataSource.Factory().setCache(c).setUpstreamDataSourceFactory(http)
            .setCacheKeyFactory(claveCache).setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    // ---------- Precarga (Shorts): formatos y primeros segundos de los que siguen ----------

    /** Formatos ya pedidos para los próximos videos (con la hora): los enlaces de YouTube duran horas, se usan 30 min. */
    private val precargados = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, MediaItemFormatInfo>>()
    private var precarga: kotlinx.coroutines.Job? = null
    /** El motor atiende un pedido de formatos a la vez (precarga y video actual no se pisan). */
    private val motorLibre = kotlinx.coroutines.sync.Mutex()
    private var ultimoVideo: androidx.media3.common.Format? = null
    private var ultimoAudio: androidx.media3.common.Format? = null

    /** Si otro pedido del mismo video estaba en camino, al terminar se usa lo que trajo. */
    private suspend fun formatosUnoAUno(videoId: String): MediaItemFormatInfo? = motorLibre.withLock { tomarPrecargado(videoId) ?: Yt.formatos(videoId) }

    /** Para el video que acompaña a una canción (ver VideoMudo): su fuente y las direcciones de los subtítulos en el idioma que se habla. */
    internal suspend fun soloImagen(id: String, conSabr: Boolean): Pair<MediaSource, List<String>>? {
        val info = runCatching { formatosUnoAUno(id) }.getOrNull()?.takeIf { !it.isUnplayable && !it.isLive } ?: return null
        // Si el formato nuevo falló, sirve el enlace directo de siempre: con menos calidad, pero con video.
        val sabr = conSabr && Ajustes.sabr && !info.containsDashFormats() && FuenteSabr.sirve(info)
        val f = withContext(Dispatchers.IO) { runCatching { fuenteDe(info, sabr) }.getOrNull() } ?: return null
        // Sin los traducidos, y primero los que escribió una persona.
        return f to info.subtitles.orEmpty().filter { it.baseUrl?.contains("tlang=") == false }.sortedBy { it.vssId?.startsWith("a.") == true }.mapNotNull { it.baseUrl }
    }

    private var asomado: kotlinx.coroutines.Job? = null
    /** En la tele, la tarjeta en que te detienes: se piden sus datos, que es lo que más demora al abrir. */
    fun adelantar(id: String) {
        asomado?.cancel()
        asomado = scope.launch {
            if (cargando || id == actual?.videoId || precargados[id]?.let { System.currentTimeMillis() - it.first < 30 * 60_000L } == true) return@launch
            // Se guarda antes de soltar el motor: si abres el Short a medio pedir, la carga espera y lo encuentra listo.
            runCatching {
                motorLibre.withLock {
                    // Un pedido que ya salió se termina y se guarda, aunque pases a otra tarjeta.
                    if (!precargados.containsKey(id)) withContext(kotlinx.coroutines.NonCancellable) {
                        Yt.formatos(id)?.takeIf { !it.isUnplayable && !it.isLive && (it.containsDashFormats() || sirveSabr(id, it)) }?.let { precargados[id] = System.currentTimeMillis() to it }
                    }
                }
            }
            if (precargados.size > 8) precargados.minByOrNull { it.value.first }?.let { precargados.remove(it.key) }
        }
    }

    private fun tomarPrecargado(videoId: String): MediaItemFormatInfo? {
        val (t, info) = precargados.remove(videoId) ?: return null
        return info.takeIf { System.currentTimeMillis() - t < 30 * 60_000L }
    }

    /**
     * Prepara los próximos videos mientras suena el actual: pide sus formatos a YouTube (lo más lento) y guarda en la
     * caché sus primeros segundos, en la misma calidad y códec que se está usando. Así, al deslizar, arrancan al tiro.
     */
    fun precargar(ids: List<String>) {
        precarga?.cancel()
        precarga = scope.launch {
            // Primero que arranque el que se está viendo.
            while (cargando) delay(150)
            delay(400)
            for (id in ids.distinct()) {
                if (!isActive) break
                if (id == actual?.videoId) continue
                val ya = precargados[id]
                val info = if (ya != null && System.currentTimeMillis() - ya.first < 30 * 60_000L) ya.second
                else runCatching { formatosUnoAUno(id) }.getOrNull()?.takeIf { !it.isUnplayable && !it.isLive && (it.containsDashFormats() || sirveSabr(id, it)) } ?: continue
                precargados[id] = System.currentTimeMillis() to info
                withContext(Dispatchers.IO) { runCatching { calentar(info) } }
            }
            // No guardar de más: solo los últimos 8.
            if (precargados.size > 8) precargados.entries.sortedBy { it.value.first }.take(precargados.size - 8).forEach { precargados.remove(it.key) }
        }
    }

    /**
     * Shorts: [posicion] es la posición del que se ve y [siguientes] (posición, videoId) los que se preparan. Además de
     * pedir los formatos, cada uno se entrega al gestor de precarga, que lo deja listo para arrancar al instante.
     */
    fun precargarShorts(posicion: Int, siguientes: List<Pair<Int, String>>) {
        indiceShort = posicion
        val pm = precargador
        runCatching { pm?.setCurrentPlayingIndex(posicion) }
        // Fuera los que quedaron lejos atrás.
        rangoPrecarga.filter { it.value < posicion - 1 }.keys.toList().forEach { id ->
            fuentesPrecarga.remove(id)?.let { runCatching { pm?.remove(it) } }; rangoPrecarga.remove(id)
        }
        runCatching { pm?.invalidate() }
        precarga?.cancel()
        precarga = scope.launch {
            while (cargando) delay(150)
            for ((rango, id) in siguientes) {
                if (!isActive) break
                if (fuentesPrecarga.containsKey(id) || id == actual?.videoId) continue
                val ya = precargados[id]
                val info = if (ya != null && System.currentTimeMillis() - ya.first < 30 * 60_000L) ya.second
                else runCatching { formatosUnoAUno(id) }.getOrNull()?.takeIf { !it.isUnplayable && !it.isLive && (it.containsDashFormats() || sirveSabr(id, it)) } ?: continue
                precargados[id] = System.currentTimeMillis() to info
                if (!info.containsDashFormats()) continue // por SABR basta con tener listos sus datos, que es lo que más demora
                val fuente = withContext(Dispatchers.IO) { runCatching { fuenteDe(info) }.getOrNull() } ?: continue
                val gestor = precargador ?: break
                fuentesPrecarga[id] = fuente.mediaItem
                rangoPrecarga[id] = rango
                runCatching { gestor.add(fuente, rango); gestor.invalidate() }
                android.util.Log.i("MochiTube", "Short preparado (posición $rango)")
            }
        }
    }

    /** Baja a la caché el comienzo (inicio, índice y primeros segmentos) del video y el audio que se van a usar. */
    private fun calentar(info: MediaItemFormatInfo) {
        if (cache == null) return
        val ds = (fuenteDatos(info) as? CacheDataSource.Factory)?.createDataSource() ?: return
        val formatos = info.adaptiveFormats.orEmpty().filter { !it.url.isNullOrBlank() }
        val videos = formatos.filter { it.mimeType?.startsWith("video") == true && it.height > 0 }
        val audios = formatos.filter { it.mimeType?.startsWith("audio") == true }
        val tope = (if (Ajustes.calidadMovil >= 0 && redMedida()) Ajustes.calidadMovil else Ajustes.calidadMax).takeIf { it > 0 } ?: 1080
        fun familia(c: String?): String = when {
            c == null -> ""
            c.contains("vp9") || c.contains("vp09") -> "vp9"
            c.contains("av01") -> "av01"
            c.contains("avc1") -> "avc1"
            c.contains("opus") -> "opus"
            c.contains("mp4a") -> "mp4a"
            else -> ""
        }
        val uv = ultimoVideo
        val fam = familia(uv?.codecs)
        val lado = uv?.let { minOf(it.width, it.height) }?.takeIf { it > 0 } ?: 720
        val video = videos.filter { minOf(it.width, it.height) <= tope && (fam.isEmpty() || familia(it.mimeType) == fam) }
            .minByOrNull { kotlin.math.abs(minOf(it.width, it.height) - lado) } ?: videos.filter { minOf(it.width, it.height) <= 720 }.maxByOrNull { minOf(it.width, it.height) }
        val ua = ultimoAudio
        val famA = familia(ua?.codecs)
        val audio = audios.filter { famA.isEmpty() || familia(it.mimeType) == famA }
            .maxByOrNull { it.bitrate?.toIntOrNull() ?: 0 } ?: audios.maxByOrNull { it.bitrate?.toIntOrNull() ?: 0 }
        listOfNotNull(video?.let { it to 1_500_000L }, audio?.let { it to 220_000L }).forEach { (f, bytes) ->
            val largo = f.clen?.toLongOrNull()?.let { minOf(it, bytes) } ?: bytes
            val spec = androidx.media3.datasource.DataSpec.Builder().setUri(Uri.parse(f.url)).setPosition(0).setLength(largo).build()
            runCatching { androidx.media3.datasource.cache.CacheWriter(ds, spec, null, null).cache() }
                .onFailure { android.util.Log.i("MochiTube", "Precarga: no se pudo guardar ${f.iTag}: ${Fallas.causa(it)}") }
        }
        android.util.Log.i("MochiTube", "Precarga lista: video ${video?.iTag} audio ${audio?.iTag}")
    }

    /**
     * Qué tan cerca del streamer va el directo (Ajustes › Latencia en directos). ExoPlayer se mantiene a [targetOffset]
     * del vivo acelerando o frenando un poquito (casi no se nota); si se corta, se aleja solo 1 s por vez. Baja apunta a 5 s:
     * menos hacía cortarse varias veces al empezar en los directos normales (pedazos de ~2–5 s).
     * Baja: lo más cerca posible (lo limita lo que dura cada pedazo del directo). Normal: lo que pide YouTube.
     * Alta: 30 s atrás, con todo eso cargado por adelantado (aguanta cortes de red largos).
     */
    private fun configVivo(): MediaItem.LiveConfiguration = when (Ajustes.latenciaVivo) {
        0 -> MediaItem.LiveConfiguration.Builder().setTargetOffsetMs(5_000).setMinOffsetMs(2_000).setMaxOffsetMs(20_000)
            .setMinPlaybackSpeed(0.97f).setMaxPlaybackSpeed(1.08f).build()
        2 -> MediaItem.LiveConfiguration.Builder().setTargetOffsetMs(30_000).setMinOffsetMs(20_000)
            .setMinPlaybackSpeed(0.97f).setMaxPlaybackSpeed(1.03f).build()
        else -> MediaItem.LiveConfiguration.Builder().setMinPlaybackSpeed(0.97f).setMaxPlaybackSpeed(1.03f).build()
    }

    /** Cambió la latencia en Ajustes con un directo sonando: se vuelve a abrir en el vivo con la nueva. */
    fun aplicarLatencia() {
        if (player?.isCurrentMediaItemLive == true) reintentar()
    }

    /** Control de velocidad de los directos (uno solo: se reusa si se rearma el reproductor). */
    val controlVivo = ControlVivo()

    /** Al abrir un directo en latencia baja, falta el salto cerca del vivo (ver onTimelineChanged). */
    private var saltoVivoPendiente = false

    /** Cuadros que se saltó el video desde que empezó este video (para las estadísticas). */
    var cuadrosPerdidos by mutableStateOf(0); private set

    /** Arma la fuente como el reproductor de SmartTube (VideoLoaderController). */
    private fun fuenteDe(info: MediaItemFormatInfo, sabr: Boolean = false, hls: DirectoHls.Lista? = null): MediaSource? {
        val datos = fuenteDatos(info)
        val a = actual
        val item = MediaItem.Builder()
            .setMediaId(info.videoId ?: a?.videoId ?: "")
            .setMediaMetadata(MediaMetadata.Builder()
                .setTitle(info.title ?: a?.title)
                .setArtist(info.author ?: a?.author)
                .setArtworkUri(a?.thumb?.let(Uri::parse))
                .build())
        return when {
            info.isUnplayable -> null
            sabr -> FuenteSabr.crear(info, item.setUri(Uri.EMPTY).build(), sinHdr = !Ajustes.hdr || !Pantalla.hdr(app))
            !info.isLive && info.containsDashFormats() -> {
                val mpd = info.createMpdStream()?.use { it.readBytes().toString(Charsets.UTF_8) } ?: return null
                val base = Uri.parse("https://example.com/video.mpd")
                val sinHdr = !Ajustes.hdr || !Pantalla.hdr(app)
                // Si el arreglo de pistas rompiera el MPD, se usa el original (mejor sin nombres que sin video).
                val manifest = runCatching {
                    DashManifestParser().parse(base, Pistas.arreglarMpd(mpd, info.subtitles.orEmpty(), sinHdr).byteInputStream())
                }.onFailure { android.util.Log.w("MochiTube", "MPD arreglado no anduvo, uso el original: ${Fallas.causa(it)}") }
                    .getOrElse { DashManifestParser().parse(base, mpd.byteInputStream()) }
                DashMediaSource.Factory(DefaultDashChunkSource.Factory(datos), null)
                    .setSubtitleParserFactory(androidx.media3.exoplayer.source.SubtituloAparte.LECTORES)
                    .createMediaSource(manifest, item.setUri(Uri.EMPTY).build())
            }
            hls != null -> HlsMediaSource.Factory(DefaultHttpDataSource.Factory().setUserAgent(hls.agente).setConnectTimeoutMs(15_000).setReadTimeoutMs(20_000))
                .createMediaSource(item.setUri(hls.url).setLiveConfiguration(configVivo()).build())
            info.isLive && info.containsHlsUrl() ->
                HlsMediaSource.Factory(datos).createMediaSource(item.setUri(info.hlsManifestUrl).setLiveConfiguration(configVivo()).build())
            info.isLive && info.containsDashUrl() ->
                DashMediaSource.Factory(datos).createMediaSource(item.setUri(info.dashManifestUrl).setLiveConfiguration(configVivo()).build())
            info.containsUrlFormats() -> {
                val url = info.createUrlList()?.firstOrNull() ?: return null
                ProgressiveMediaSource.Factory(datos).createMediaSource(item.setUri(url).build())
            }
            else -> null
        }
    }

    /** SponsorBlock y el historial de YouTube: mira la posición dos veces por segundo mientras suena. */
    private fun vigilar() {
        vigilancia?.cancel()
        vigilancia = scope.launch {
            var desdeGuardado = 0
            while (isActive) {
                delay(500)
                val p = player ?: continue
                cuidarSabr(p); cuidarImagen(p)
                if (!p.isPlaying) continue
                val pos = p.currentPosition
                if (Ajustes.sponsorBlock) {
                    segmentos.firstOrNull { pos >= it.startMs && pos < it.endMs - 500 && it !in ignorados }?.let { s ->
                        saltoPropio = true
                        p.seekTo(s.endMs)
                        salto = (Ajustes.categorias[s.category] ?: "un segmento") to System.currentTimeMillis()
                    }
                }
                if (Ajustes.sponsorBlock) {
                    val ahora = opcionales.firstOrNull { pos >= it.startMs && pos < it.endMs - 1_000 }
                    if (ahora != opcionalAhora) opcionalAhora = ahora
                }
                if (++desdeGuardado >= 60) { desdeGuardado = 0; guardarPosicion() }
            }
        }
    }

    /** El Short que ya se vio entero al menos una vez (se repiten solos). */
    private var shortEntero: String? = null

    private var guardando: Job? = null
    /** Lo sacaste del historial mientras suena: no se vuelve a anotar hasta que lo abras de nuevo. */
    private var sinAnotar: String? = null
    fun noAnotar(id: String, si: Boolean) { if (si && actual?.videoId == id) sinAnotar = id else if (!si && sinAnotar == id) sinAnotar = null }
    /** Espera a que lo visto quede anotado: antes de cambiar de cuenta, para que no caiga en la otra. */
    suspend fun esperarGuardado() { kotlinx.coroutines.withTimeoutOrNull(4_000) { guardando?.join() } }

    private fun guardarPosicion() {
        val p = player ?: return
        if (musica) return
        // El ID sale de lo que está cargado en el reproductor (no de [actual], que al abrir otro video ya cambió).
        val id = p.currentMediaItem?.mediaId?.takeIf { it.isNotBlank() } ?: return
        if (p.duration <= 0 || p.isCurrentMediaItemLive || id == sinAnotar) return
        // Un Short que ya dio la vuelta se vio entero, aunque ahora vaya por el principio.
        val visto = if (shortEntero == id) p.duration else p.currentPosition
        // Los Shorts que pasas de largo no cuentan: YouTube los tomaría como que te interesan.
        if (p.repeatMode == Player.REPEAT_MODE_ONE && visto < 3_000) return
        val seg = visto / 1000f
        val a = actual?.takeIf { it.videoId == id && !esShort }
        val local = a?.let { com.mochi.tube.data.VideoLocal(id, it.title, it.author, p.duration, visto) }
        guardando = scope.launch { runCatching { Yt.guardarPosicion(id, seg, local) } }
    }

    /** Conecta con el servicio: así el aviso con controles aparece y sigue sonando fuera de la app. */
    private fun conectarSesion() {
        if (controller != null) return
        val token = SessionToken(app, ComponentName(app, ServicioReproduccion::class.java))
        val f = MediaController.Builder(app, token).buildAsync()
        f.addListener({ controller = runCatching { f.get() }.getOrNull() }, androidx.core.content.ContextCompat.getMainExecutor(app))
    }

    fun cerrar() {
        guardarPosicion()
        carga?.cancel(); vigilancia?.cancel(); precarga?.cancel()
        player?.stop(); player?.clearMediaItems()
        cargando = false; actual = null; error = null; segmentos = emptyList(); esShort = false
        if (musica) { musica = false; com.mochi.tube.musica.Musica.alSalir() }
        Sesion.alCerrar()
    }
}

/** Qué HDR muestra la pantalla del teléfono (HDR10, HLG, HDR10+…). */
object Pantalla {
    private var cache: List<String>? = null

    fun tiposHdr(ctx: Context): List<String> = cache ?: runCatching {
        @Suppress("DEPRECATION")
        val d = (ctx.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay
        @Suppress("DEPRECATION")
        d.hdrCapabilities?.supportedHdrTypes?.toList().orEmpty().mapNotNull {
            when (it) {
                android.view.Display.HdrCapabilities.HDR_TYPE_HDR10 -> "HDR10"
                android.view.Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS -> "HDR10+"
                android.view.Display.HdrCapabilities.HDR_TYPE_HLG -> "HLG"
                android.view.Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION -> "Dolby Vision"
                else -> null
            }
        }.distinct()
    }.getOrDefault(emptyList()).also { cache = it }

    fun hdr(ctx: Context) = tiposHdr(ctx).isNotEmpty()
}

/**
 * Nombres y roles de las pistas. El motor de SmartTube escribe en el MPD `lang="es-US (original)"` para el audio y el
 * nombre del subtítulo («Spanish (auto-generated)») como idioma: ExoPlayer no los entiende, elegía cualquier audio (un
 * doblaje automático en portugués) y mostraba subtítulos sin nombre. Acá se pasa a código de idioma + etiqueta en
 * español, y solo el audio original queda como pista principal.
 */
object Pistas {
    private val es = Locale.forLanguageTag("es")

    fun nombreIdioma(tag: String): String {
        val n = Locale.forLanguageTag(tag.replace('_', '-')).getDisplayName(es)
        return n.ifBlank { tag }.replaceFirstChar { it.uppercase() }
    }

    /** Apellido y rol de un audio según lo que dice el motor («original», «dubbed-auto»…). */
    internal fun tipoAudio(tipo: String): Pair<String, String> = when (tipo) {
        "original" -> " (original)" to "main"
        "dubbed-auto" -> " (doblaje automático)" to "dub"
        "descriptive" -> " (audiodescripción)" to "description"
        else -> " (doblado)" to "dub"
    }

    private val conjunto = Regex("""<AdaptationSet([^>]*?) lang="([^"]*)"([^>]*)>(\s*)<Role schemeIdUri="urn:mpeg:DASH:role:2011" value="(main|subtitle)"\s*/>""")

    /** Itags de YouTube con HDR (VP9.2 y AV1 HDR). */
    internal val itagsHdr = (330..337).map { it.toString() }.toSet() + (694..702).map { it.toString() }
    private val representacion = Regex("""<Representation id="(\d+)"[^>]*>.*?</Representation>""", RegexOption.DOT_MATCHES_ALL)

    fun arreglarMpd(xml: String, subs: List<MediaSubtitle>, sinHdr: Boolean = false): String {
        var n = 0
        val base = if (sinHdr) representacion.replace(xml) { m -> if (m.groupValues[1] in itagsHdr) "" else m.value } else xml
        return conjunto.replace(base) { m ->
            val (antes, lang, despues, esp, rol) = m.destructured
            if (rol == "subtitle") {
                val sub = subs.getOrNull(n++)
                val codigo = sub?.languageCode?.takeIf { it.isNotBlank() } ?: lang
                val auto = sub?.vssId?.startsWith("a.") == true || lang.contains("auto", true)
                val etiqueta = nombreIdioma(codigo) + if (auto) " (automáticos)" else ""
                """<AdaptationSet$antes lang="${esc(codigo)}" label="${esc(etiqueta)}"$despues>$esp<Role schemeIdUri="urn:mpeg:DASH:role:2011" value="subtitle"/><Label>${esc(etiqueta)}</Label>"""
            } else {
                val i = lang.indexOf(" (")
                if (i < 0) return@replace m.value
                val codigo = lang.substring(0, i).trim()
                val tipo = lang.substring(i + 2).trimEnd(')').trim()
                val (sufijo, rolNuevo) = tipoAudio(tipo)
                """<AdaptationSet$antes lang="${esc(codigo)}" label="${esc(nombreIdioma(codigo) + sufijo)}"$despues>$esp<Role schemeIdUri="urn:mpeg:DASH:role:2011" value="$rolNuevo"/><Label>${esc(nombreIdioma(codigo) + sufijo)}</Label>"""
            }
        }
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;")
}

/**
 * Ancho y alto máximos según la calidad elegida ([h], 0 = sin tope), o null si no hay. En la tele nunca se pasa de 3840×2160:
 * hay Shorts en 4K vertical (2160×3840) y los decodificadores de las teles fallan con eso. La calidad de un Short se mide
 * por su lado corto: «1080p» es 1080×1920.
 */
internal fun topeDeVideo(h: Int, tele: Boolean, short: Boolean): Pair<Int, Int>? = when {
    !tele -> if (h > 0) Int.MAX_VALUE to h else null
    short -> 3840 to (if (h > 0) h * 16 / 9 else 2160).coerceAtMost(2160)
    else -> 3840 to (if (h > 0) h else 2160).coerceAtMost(2160)
}
