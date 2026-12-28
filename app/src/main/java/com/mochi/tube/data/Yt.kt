package com.mochi.tube.data

import android.content.Context
import com.liskovsoft.mediaserviceinterfaces.ServiceManager
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata
import com.liskovsoft.sharedutils.prefs.GlobalPreferences
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager
import io.reactivex.disposables.Disposable
import io.reactivex.schedulers.Schedulers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** Un video, canal o lista tal como lo muestra la app. [raw] es el del motor (para pedir más o reproducir). */
data class Video(
    val id: String?,
    val title: String,
    val author: String,
    val info: String,
    val thumb: String?,
    val durationMs: Long,
    val badge: String?,
    val live: Boolean,
    val upcoming: Boolean,
    val shorts: Boolean,
    val watched: Int,
    val channelId: String?,
    val playlistId: String?,
    val kind: Kind,
    val raw: MediaItem?,
) {
    enum class Kind { VIDEO, CHANNEL, PLAYLIST }
}

/** Una fila (Inicio, búsqueda, canal…). [raw] permite pedir la página siguiente. */
data class Fila(val title: String, val items: List<Video>, val raw: MediaGroup?)

/** Ficha del video: datos, canal y sugeridos. */
data class Ficha(
    val title: String,
    val author: String,
    val authorImage: String?,
    val channelId: String?,
    val views: String?,
    val likes: String?,
    val date: String?,
    val description: String?,
    val subscribers: String?,
    val subscribed: Boolean,
    val likeStatus: Int,
    val suggestions: List<Fila>,
    val raw: MediaItemMetadata?,
    /** Clave para pedir los comentarios (null si están desactivados). */
    val commentsKey: String? = null,
)

/** Un comentario. [claveRespuestas] pide sus respuestas (null si no tiene). */
data class Comentario(
    val id: String,
    val texto: String,
    val autor: String,
    val foto: String?,
    val fecha: String?,
    val likes: String?,
    val respuestas: String?,
    val claveRespuestas: String?,
)

data class PaginaComentarios(val items: List<Comentario>, val siguiente: String?)

data class Segmento(val startMs: Long, val endMs: Long, val category: String)

/**
 * Puerta al motor de SmartTube (MediaServiceCore). Todo lo que habla con YouTube pasa por acá y corre fuera del hilo
 * principal. Las llamadas devuelven null o vacío si YouTube no responde; la interfaz muestra el mensaje.
 */
object Yt {
    private lateinit var app: Context
    private val sm: ServiceManager get() = YouTubeServiceManager.instance()

    fun init(context: Context) {
        app = context.applicationContext
        // Primera línea antes de usar el motor: guarda la cuenta y el idioma (lo hace igual SmartTube al arrancar).
        GlobalPreferences.instance(app)
        // La cuenta se carga en segundo plano: mirarla unos segundos y avisar a las pantallas cuando aparece.
        Thread {
            repeat(30) {
                if (runCatching { sm.signInService.selectedAccount }.getOrNull() != null) { revisarCuenta(); return@Thread }
                Thread.sleep(500)
            }
            revisarCuenta()
        }.apply { isDaemon = true; name = "mochi-cuenta" }.start()
    }

    // ---------- Listas ----------

    suspend fun inicio(): List<Fila> = io { sm.contentService.home.orEmpty().mapNotNull { it.toFila() } }

    suspend fun suscripciones(): Fila? = io { sm.contentService.subscriptions?.toFila() }

    suspend fun canalesSuscritos(): Fila? = io { sm.contentService.subscribedChannels?.toFila() }

    suspend fun historial(): Fila? = io { sm.contentService.history?.toFila() }

    data class Novedad(val id: String, val titulo: String, val mini: String?)

    /**
     * Lo último de tus suscripciones, de lo más nuevo a lo más viejo. No sale de la campanita: YouTube no se la entrega a una cuenta
     * vinculada como tele (lo que cada canal tiene puesto ahí se mira con [campanitaApagada]). Null si no respondió.
     */
    suspend fun novedades(): List<Novedad>? = suscripciones()?.items?.filter { it.kind == Video.Kind.VIDEO && !it.shorts && !it.upcoming }
        ?.mapNotNull { v -> v.id?.let { Novedad(it, v.title, v.thumb) } }

    /**
     * Si en YouTube dejaste ese canal en «Ninguna». Los estados vienen en orden: Todas, Personalizadas, Ninguna. Se mira solo el último y
     * en una ficha recién pedida: el motor, al mirar el primero, lo cambia por «Ninguna». Null si no viene el dato.
     */
    fun campanitaApagada(f: Ficha): Boolean? = f.raw?.notificationStates?.takeIf { it.size == 3 }?.let { it[2]?.isSelected }

    suspend fun listas(): Fila? = io { sm.contentService.playlistsObserve.primero()?.toFila() }

    suspend fun tendencias(): List<Fila> = io { sm.contentService.trendingObserve.primero().orEmpty().mapNotNull { it.toFila() } }

    /** Shorts recomendados (la misma fila que muestra SmartTube); se sigue con [seguir]. */
    suspend fun shorts(): Fila? = io { sm.contentService.shortsObserve.primero()?.toFila() }

    /** Secciones generales de YouTube (las mismas que muestra la app en sus chips). */
    enum class Seccion(val nombre: String) { MUSICA("Música"), VIDEOJUEGOS("Videojuegos"), PODCASTS("Podcasts"), EN_VIVO("En vivo"), NOTICIAS("Noticias"), DEPORTES("Deportes") }

    /** Una sección general como una sola fila (junta sus estantes); Podcasts sale de una búsqueda. */
    suspend fun seccion(s: Seccion): Fila? = io {
        val c = sm.contentService
        val grupos = run {
            when (s) {
                Seccion.MUSICA -> c.musicObserve.primero()
                Seccion.VIDEOJUEGOS -> c.gamingObserve.primero()
                Seccion.EN_VIVO -> c.liveObserve.primero()
                Seccion.NOTICIAS -> c.newsObserve.primero()
                Seccion.DEPORTES -> c.sportsObserve.primero()
                Seccion.PODCASTS -> c.getSearch("podcast")
            }
        }.orEmpty().mapNotNull { it.toFila() }
        val primera = grupos.firstOrNull() ?: return@io null
        primera.copy(title = s.nombre, items = grupos.flatMap { it.items }.filter { !it.shorts }.distinctBy { it.id ?: it.playlistId ?: it.title })
    }

    suspend fun buscar(q: String): List<Fila> = io { sm.contentService.getSearch(q).orEmpty().mapNotNull { it.toFila() } }

    /** Búsqueda filtrada por YouTube (tipo canal, lista, en vivo…; ver SearchOptions del motor). */
    suspend fun buscar(q: String, opciones: Int): List<Fila> =
        if (opciones == 0) buscar(q) else io {
            val g = runCatching { sm.contentService.getSearch(q, opciones) }
                .onFailure { android.util.Log.w("MochiTube", "Búsqueda filtrada ($opciones) falló: ${com.mochi.tube.player.Fallas.causa(it)}") }.getOrNull()
            val filas = g.orEmpty().mapNotNull { it.toFila() }
            // Las listas llegan con el ID de su primer video: se marcan como lista para que abran la lista.
            if (opciones == com.liskovsoft.mediaserviceinterfaces.data.SearchOptions.TYPE_PLAYLIST)
                filas.map { f -> f.copy(items = f.items.map { v -> if (v.playlistId != null) v.copy(kind = Video.Kind.PLAYLIST) else v }) }
            else filas
        }

    suspend fun sugerenciasBusqueda(q: String): List<String> = io { sm.contentService.getSearchTags(q).orEmpty() }

    suspend fun canal(channelId: String): List<Fila> =
        io { sm.contentService.getChannelObserve(channelId).primero().orEmpty().mapNotNull { it.toFila() } }

    /** Contenido de un elemento que no es video (lista o canal). */
    suspend fun abrirGrupo(item: MediaItem): Fila? = io { sm.contentService.getGroup(item)?.toFila() }

    /** Página siguiente de una fila. */
    suspend fun seguir(fila: Fila): Fila? = io { fila.raw?.let { sm.contentService.continueGroup(it) }?.toFila() }

    // ---------- Video ----------

    suspend fun ficha(videoId: String): Ficha? = io { sm.mediaItemService.getMetadata(videoId)?.toFicha() }

    suspend fun formatos(videoId: String): MediaItemFormatInfo? = io { sm.mediaItemService.getFormatInfo(videoId) }

    /** Si YouTube no dio formatos reproducibles, el motor puede probar con otro cliente (como hace SmartTube). */
    fun probarOtroCliente() = runCatching { sm.switchNextClientNow() }

    /** SABR: YouTube pidió volver a pedir los datos del video con esta llave (nunca se registra). */
    fun renovarSesion(videoId: String, llave: String?) = runCatching { sm.reloadPlayerResponse(videoId, llave) }

    suspend fun segmentos(videoId: String, categorias: Set<String>): List<Segmento> = io {
        sm.mediaItemService.getSponsorSegments(videoId, categorias).orEmpty()
            .map { Segmento(it.startMs, it.endMs, it.category ?: "") }
    }

    suspend fun guardarPosicion(videoId: String, segundos: Float) {
        if (!conCuenta()) return
        io { sm.mediaItemService.updateHistoryPosition(videoId, segundos) }
    }

    suspend fun meGusta(videoId: String, si: Boolean) = io {
        val item = itemCon(videoId)
        if (si) sm.mediaItemService.setLike(item) else sm.mediaItemService.removeLike(item)
    }

    /** Comentarios (o respuestas) de una clave; [PaginaComentarios.siguiente] pide la página siguiente. */
    suspend fun comentarios(clave: String): PaginaComentarios? {
        // YouTube a veces da primero una página vacía que solo trae la clave de la siguiente: se sigue solo (hasta 3).
        var k = clave
        repeat(3) {
            val p = comentariosUna(k) ?: return null
            if (p.items.isNotEmpty() || p.siguiente == null) return p
            k = p.siguiente
        }
        return comentariosUna(k)
    }

    private suspend fun comentariosUna(clave: String): PaginaComentarios? = io {
        val g = runCatching { sm.commentsService.getCommentsObserve(clave).blockingFirst() }.getOrNull() ?: return@io null
        val todos = g.comments.orEmpty()
        android.util.Log.i("MochiTube", "Comentarios: ${todos.size} (sin texto ${todos.count { it.message.isNullOrBlank() }}), siguiente=${!g.nextCommentsKey.isNullOrBlank()}")
        PaginaComentarios(
            // Ojo: `isEmpty` del motor significa «sin respuestas», no «sin texto» (filtrarlo borraba todas las respuestas).
            g.comments.orEmpty().filter { !it.message.isNullOrBlank() }.map {
                Comentario(
                    id = it.id ?: it.hashCode().toString(), texto = it.message.orEmpty(), autor = it.authorName.orEmpty(),
                    foto = it.authorPhoto, fecha = it.publishedDate, likes = it.likeCount?.takeIf { l -> l.isNotBlank() && l != "0" },
                    respuestas = it.replyCount?.takeIf { r -> r.isNotBlank() && r != "0" }, claveRespuestas = it.nestedCommentsKey,
                )
            },
            g.nextCommentsKey?.takeIf { it.isNotBlank() },
        )
    }

    /**
     * Publica un comentario en un video o Short (o una respuesta a [padre], el id de un comentario). Usa la cuenta
     * vinculada con el cliente de la tele (el único que YouTube le acepta). Devuelve null si se publicó, o el motivo.
     * Los «params» que pide YouTube se arman acá: son un protobuf chiquito con el ID del video (como YouTube.js).
     * Responder puede fallar: YouTube a veces exige una verificación extra que la app de la tele no tiene.
     */
    suspend fun comentar(videoId: String, texto: String, padre: String? = null): String? = io {
        if (!conCuenta()) return@io "Vincula tu cuenta para comentar"
        val p = java.io.ByteArrayOutputStream()
        fun varint(v: Int) { var x = v; while (x >= 0x80) { p.write((x and 0x7F) or 0x80); x = x ushr 7 }; p.write(x) }
        fun cadena(campo: Int, t: String) { val b = t.toByteArray(); varint(campo shl 3 or 2); varint(b.size); p.write(b) }
        cadena(2, videoId)
        if (padre != null) cadena(4, padre)
        varint(5 shl 3 or 2); varint(2); varint(1 shl 3); varint(0) // 5: {1: 0}
        varint(10 shl 3); varint(7)
        val params = java.net.URLEncoder.encode(android.util.Base64.encodeToString(p.toByteArray(), android.util.Base64.NO_WRAP), "UTF-8")
        val ruta = if (padre == null) "comment/create_comment" else "comment/create_comment_reply"
        val campo = if (padre == null) "createCommentParams" else "createReplyParams"
        val r = runCatching {
            Crudo.post(ruta, Puente.consultaTV("\"$campo\":${org.json.JSONObject.quote(params)},\"commentText\":${org.json.JSONObject.quote(texto)}"))
        }.getOrElse { e ->
            android.util.Log.w("MochiTube", "Comentar: ${com.mochi.tube.player.Fallas.causa(e)} ${(e as? Crudo.Rechazo)?.codigo ?: ""}")
            return@io if (padre != null) "YouTube no dejó responder desde esta cuenta. Prueba con un comentario normal."
            else "No se pudo publicar. Prueba de nuevo."
        }
        // YouTube contesta 200 también cuando no publica: hay que mirar qué dice.
        val texto200 = r.toString()
        val error = Crudo.buscar(r, "showErrorAction") ?: Crudo.buscar(r, "errorMessage")
        val ok = texto200.contains("STATUS_SUCCEEDED") || texto200.contains("createCommentAction") || texto200.contains("createCommentReplyAction")
        android.util.Log.i("MochiTube", "Comentar: ${if (error == null && ok) "publicado" else "no publicado"}")
        if (error != null || !ok) (error as? org.json.JSONObject)?.let { Crudo.texto(Crudo.buscar(it, "text") as? org.json.JSONObject).ifEmpty { null } }
            ?: "YouTube no publicó el comentario."
        else null
    }

    suspend fun noMeGusta(videoId: String, si: Boolean) = io {
        val item = itemCon(videoId)
        if (si) sm.mediaItemService.setDislike(item) else sm.mediaItemService.removeDislike(item)
    }

    /** Una lista tuya (incluye «Ver más tarde») y si el video ya está guardado ahí. */
    data class ListaGuardar(val id: String, val nombre: String, val tiene: Boolean)

    suspend fun listasPara(videoId: String): List<ListaGuardar> = io {
        sm.mediaItemService.getPlaylistsInfo(videoId).orEmpty()
            .mapNotNull { p -> p.playlistId?.let { ListaGuardar(it, p.title ?: "Lista", p.isSelected) } }
    }

    suspend fun guardarEn(playlistId: String, videoId: String, si: Boolean) = io {
        if (si) sm.mediaItemService.addToPlaylistObserve(playlistId, videoId).blockingSubscribe()
        else sm.mediaItemService.removeFromPlaylist(playlistId, videoId)
    }

    suspend fun suscribir(channelId: String, si: Boolean) = io {
        if (si) sm.mediaItemService.subscribe(channelId) else sm.mediaItemService.unsubscribe(channelId)
    }

    // ---------- Cuenta ----------

    /**
     * Hay cuenta vinculada. Es un estado de Compose: al abrir la app en frío el motor tarda unos segundos en cargar la
     * cuenta y antes las pantallas quedaban en «Vincula tu cuenta» hasta cambiar de pestaña; ahora se redibujan solas.
     */
    private var firmado by androidx.compose.runtime.mutableStateOf(false)

    fun conCuenta(): Boolean {
        if (firmado) return true
        return runCatching { sm.signInService.isSigned }.getOrDefault(false)
    }

    /** Vuelve a leer si hay cuenta (al arrancar, al vincular y al salir). */
    fun revisarCuenta() {
        val v = runCatching { sm.signInService.isSigned }.getOrDefault(false)
        if (v != firmado) firmado = v
    }

    data class Cuenta(val nombre: String, val email: String?, val foto: String?)

    suspend fun cuenta(): Cuenta? = io {
        sm.signInService.selectedAccount?.let { Cuenta(it.name ?: "Tu cuenta", it.email, it.avatarImageUrl) }
    }

    /**
     * Vincular la cuenta de Google como en la tele: YouTube da un código; lo ponés en yt.be/activate desde cualquier
     * navegador y listo. Emite el código y después «listo» (null) cuando entraste.
     */
    fun vincular(): Flow<String?> = callbackFlow {
        val d: Disposable = sm.signInService.signInObserve()
            .subscribeOn(Schedulers.io())
            .subscribe({ trySend(it) }, { close(it) }, { revisarCuenta(); trySend(null); close() })
        awaitClose { d.dispose() }
    }

    suspend fun salir() = io {
        sm.signInService.selectedAccount?.let { sm.signInService.removeAccount(it) }
        sm.invalidateCache()
        com.mochi.tube.avisos.Avisos.borrarTodo()
        revisarCuenta()
    }

    // ---------- Conversión ----------

    /** Corre en segundo plano; si el motor falla, lo anota en el registro (etiqueta MochiTube) y sigue el error. */
    /**
     * Primer resultado del motor. Si YouTube no mandó nada (respuesta vacía), da null; si FALLÓ (sin red, error del
     * motor), lanza el error para que la pantalla muestre «Reintentar» en vez de una lista vacía como si no hubiera nada.
     */
    private fun <T : Any> io.reactivex.Observable<T>.primero(): T? =
        try { blockingFirst() } catch (e: NoSuchElementException) { null }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) {
        try { block() } catch (e: Throwable) { android.util.Log.w("MochiTube", "Fallo del motor: ${e.javaClass.simpleName} en ${e.stackTrace.firstOrNull()}"); throw e }
    }

    /** El motor marca «me gusta» sobre un MediaItem del que solo lee el ID: armamos uno mínimo. */
    private fun itemCon(videoId: String): MediaItem =
        java.lang.reflect.Proxy.newProxyInstance(MediaItem::class.java.classLoader, arrayOf(MediaItem::class.java)) { _, m, _ ->
            when {
                m.name == "getVideoId" -> videoId
                m.name == "getType" -> MediaItem.TYPE_VIDEO
                m.returnType == Int::class.javaPrimitiveType -> 0
                m.returnType == Long::class.javaPrimitiveType -> 0L
                m.returnType == Boolean::class.javaPrimitiveType -> false
                m.returnType == Double::class.javaPrimitiveType -> 0.0
                m.returnType == Float::class.javaPrimitiveType -> 0f
                else -> null
            }
        } as MediaItem

    private fun MediaGroup.toFila(): Fila? {
        val items = mediaItems.orEmpty().mapNotNull { it.toVideo() }
        if (items.isEmpty()) return null
        return Fila(title?.takeIf { it.isNotBlank() } ?: "", items, this)
    }

    private fun MediaItem.toVideo(): Video? {
        val kind = when {
            // Los canales de «Suscripciones» llegan como «subidas del canal» (sin ID de video y, por la API de tele,
            // sin channelId): antes se descartaban y no aparecía la tira de canales.
            type == MediaItem.TYPE_CHANNEL || (videoId.isNullOrBlank() && runCatching { hasUploads() }.getOrDefault(false)) -> Video.Kind.CHANNEL
            type == MediaItem.TYPE_PLAYLIST -> Video.Kind.PLAYLIST
            // La búsqueda filtrada («Canales», «Listas») los trae sin tipo: se reconocen por lo que tienen.
            videoId.isNullOrBlank() && !playlistId.isNullOrBlank() -> Video.Kind.PLAYLIST
            videoId.isNullOrBlank() && !channelId.isNullOrBlank() -> Video.Kind.CHANNEL
            else -> Video.Kind.VIDEO
        }
        if (kind == Video.Kind.VIDEO && videoId.isNullOrBlank()) return null
        return Video(
            id = videoId,
            title = title ?: "",
            author = author ?: "",
            info = secondTitle?.toString()?.let { limpiar(it, author) } ?: "",
            thumb = cardImageUrl ?: backgroundImageUrl,
            durationMs = durationMs,
            badge = badgeText,
            live = isLive,
            upcoming = isUpcoming,
            shorts = isShorts,
            watched = percentWatched,
            channelId = channelId,
            playlistId = playlistId,
            kind = kind,
            raw = this,
        )
    }

    /** El motor junta «autor • vistas • fecha»: en la tarjeta el autor ya va aparte. */
    private fun limpiar(s: String, author: String?): String {
        val partes = s.split(" • ", "•").map { it.trim() }.filter { it.isNotEmpty() }
        return partes.filterNot { author != null && it == author }.joinToString(" · ")
    }

    private fun MediaItemMetadata.toFicha() = Ficha(
        title = title ?: "",
        author = author ?: "",
        authorImage = authorImageUrl,
        channelId = channelId,
        views = viewCount,
        likes = likeCount,
        date = publishedDate,
        description = description,
        subscribers = subscriberCount,
        subscribed = isSubscribed,
        likeStatus = likeStatus,
        suggestions = suggestions.orEmpty().mapNotNull { it.toFila() },
        raw = this,
        commentsKey = runCatching { commentsKey }.getOrNull()?.takeIf { it.isNotBlank() },
    )
}
