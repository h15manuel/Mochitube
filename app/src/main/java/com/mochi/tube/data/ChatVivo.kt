package com.mochi.tube.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pedidos «a mano» a la API interna de YouTube (youtubei/v1), para lo que el motor de SmartTube no trae.
 * Van con la cuenta vinculada (el cliente del motor la agrega sola); si YouTube rechaza la cuenta para ese pedido,
 * se puede repetir sin cuenta ([sinCuenta]) para al menos leer.
 */
object Crudo {
    private val json = MediaType.parse("application/json")
    private val anonimo by lazy { OkHttpClient.Builder().build() }

    class Rechazo(val codigo: Int, val cuerpo: String) : Exception("YouTube respondió $codigo")

    /** Como [post], pero si se cancela la corrutina (cerraste el chat) también se corta el pedido en curso. */
    suspend fun postCancelable(ruta: String, cuerpo: String, sinCuenta: Boolean = false): JSONObject =
        kotlinx.coroutines.suspendCancellableCoroutine { c ->
            val llamada = (if (sinCuenta) anonimo else Puente.cliente()).newCall(
                Request.Builder().url("https://www.youtube.com/youtubei/v1/$ruta?prettyPrint=false").post(RequestBody.create(json, cuerpo)).build())
            c.invokeOnCancellation { llamada.cancel() }
            llamada.enqueue(object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: java.io.IOException) { if (c.isActive) c.resumeWith(Result.failure(e)) }
                override fun onResponse(call: okhttp3.Call, r: okhttp3.Response) {
                    val res = runCatching {
                        r.use { val t = it.body()?.string().orEmpty(); if (!it.isSuccessful) throw Rechazo(it.code(), t.take(400)); JSONObject(t) }
                    }
                    if (c.isActive) c.resumeWith(res)
                }
            })
        }

    fun post(ruta: String, cuerpo: String, sinCuenta: Boolean = false): JSONObject {
        val req = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/$ruta?prettyPrint=false")
            .post(RequestBody.create(json, cuerpo))
            .build()
        val cliente = if (sinCuenta) anonimo else Puente.cliente()
        cliente.newCall(req).execute().use { r ->
            val texto = r.body()?.string().orEmpty()
            if (!r.isSuccessful) throw Rechazo(r.code(), texto.take(400))
            return JSONObject(texto)
        }
    }

    /** Texto de un objeto de YouTube: {"simpleText": …} o {"runs": [{text}|{emoji}]}. */
    fun texto(o: JSONObject?): String {
        o ?: return ""
        o.optString("simpleText").takeIf { it.isNotEmpty() }?.let { return it }
        val runs = o.optJSONArray("runs") ?: return ""
        return buildString {
            for (i in 0 until runs.length()) {
                val r = runs.optJSONObject(i) ?: continue
                val e = r.optJSONObject("emoji")
                when {
                    r.has("text") -> append(r.optString("text"))
                    e != null && !e.optBoolean("isCustomEmoji") -> append(e.optString("emojiId"))
                    e != null -> append(e.optJSONArray("shortcuts")?.optString(0) ?: "")
                }
            }
        }
    }

    /** Busca la primera clave [k] en cualquier lugar del JSON. */
    fun buscar(o: Any?, k: String): Any? {
        when (o) {
            is JSONObject -> {
                if (o.has(k)) return o.get(k)
                val it = o.keys()
                while (it.hasNext()) buscar(o.opt(it.next()), k)?.let { r -> return r }
            }
            is JSONArray -> for (i in 0 until o.length()) buscar(o.opt(i), k)?.let { r -> return r }
        }
        return null
    }
}

/** Un mensaje del chat en vivo. */
data class MensajeChat(
    val id: String,
    val autor: String,
    val foto: String?,
    val texto: String,
    /** 0 normal, 1 dueño del canal, 2 moderador, 3 miembro. */
    val rol: Int = 0,
    val verificado: Boolean = false,
    /** Super Chat / Super Sticker: el monto («CLP 5.000») y el color de fondo que pone YouTube. */
    val monto: String? = null,
    val colorMonto: Long? = null,
    /** Aviso de YouTube (modo lento, solo suscriptores…): va centrado, sin autor. */
    val aviso: Boolean = false,
)

/**
 * El chat en vivo del directo que suena (solo lectura). Lee los mensajes con el cliente WEB de YouTube, sin cuenta. Se abre con [abrir] y se corta con
 * [cerrar] (al cerrar el panel, al cambiar de video o al salir de la app).
 */
object ChatVivo {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var tarea: Job? = null

    val mensajes = mutableStateListOf<MensajeChat>()
    var videoId by mutableStateOf<String?>(null); private set
    var conectando by mutableStateOf(false); private set
    /** Algo salió mal (sin internet, chat desactivado…), para mostrarlo arriba de la lista. */
    var error by mutableStateOf<String?>(null); private set
    /** El panel está abierto (lo mira el reproductor para no tapar los controles). */
    var abierto by mutableStateOf(false)

    // La cuenta vinculada es «de tele»: YouTube no la acepta con el cliente WEB (responde 400) y no deja escribir en el
    // chat con ella (solo con una sesión web), así que el chat se lee sin cuenta y es solo de lectura.
    private val sinCuenta = true
    private const val MAX = 300

    fun abrir(id: String) {
        abierto = true
        if (videoId == id && tarea?.isActive == true) return
        cerrar(soloLectura = true)
        abierto = true
        videoId = id
        mensajes.clear(); error = null
        tarea = scope.launch { escuchar(id) }
    }

    /** Esconde el panel (la tarjeta del reproductor sigue mostrando el último mensaje). */
    fun ocultar() { abierto = false }

    /** Corta la lectura. [soloLectura]: deja [abierto] como está (se usa al cambiar de video). */
    fun cerrar(soloLectura: Boolean = false) {
        tarea?.cancel(); tarea = null
        if (!soloLectura) { abierto = false; videoId = null; mensajes.clear() }
    }

    private suspend fun escuchar(id: String) {
        conectando = true
        var cont: String? = null
        var fallos = 0
        var enTodos = false
        while (true) { // se corta al cancelar la tarea (en el delay o en el pedido)
            try {
                if (cont == null) {
                    cont = primeraClave(id)
                    if (cont == null) { error = "Este directo no tiene chat (o el chat está desactivado)."; conectando = false; return }
                }
                val r = pedir(cont!!)
                val lc = r.optJSONObject("continuationContents")?.optJSONObject("liveChatContinuation")
                if (lc == null) { error = "El chat terminó."; conectando = false; return }
                val nuevos = leerAcciones(lc.optJSONArray("actions"))
                if (nuevos.isNotEmpty()) {
                    val vistos = mensajes.mapTo(HashSet()) { it.id }
                    // Los avisos de YouTube (modo lento, solo suscriptores…) se repiten con otro id: uno de cada texto basta.
                    val avisos = mensajes.filter { it.aviso }.mapTo(HashSet()) { it.texto }
                    // distinctBy: un id repetido en la misma tanda cerraba la app (la lista usa el id como clave).
                    mensajes.addAll(nuevos.distinctBy { it.id }.filter { it.id !in vistos && !(it.aviso && !avisos.add(it.texto)) })
                    if (mensajes.size > MAX) mensajes.removeRange(0, mensajes.size - MAX)
                }
                conectando = false; error = null; fallos = 0
                // Primera vuelta: se pasa a «Chat en vivo» (todos los mensajes) apenas YouTube da su clave.
                if (!enTodos) { enTodos = true; claveTodos(lc)?.let { cont = it; continue } }
                val c = lc.optJSONArray("continuations")?.optJSONObject(0)
                val datos = c?.optJSONObject("invalidationContinuationData") ?: c?.optJSONObject("timedContinuationData")
                    ?: c?.optJSONObject("reloadContinuationData")
                cont = datos?.optString("continuation")?.takeIf { it.isNotEmpty() }
                if (cont == null) { error = "El directo terminó."; return }
                // YouTube dice cuánto esperar; se respeta, pero no menos de 1 s ni más de 5 s (para que se sienta en vivo).
                delay(datos!!.optLong("timeoutMs", 2000).coerceIn(1000, 5000))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("MochiTube", "Chat: ${com.mochi.tube.player.Fallas.causa(e)} ${(e as? Crudo.Rechazo)?.codigo ?: ""}")
                fallos++
                error = "Chat desconectado. Reintentando…"
                if (fallos > 3) { cont = null; enTodos = false }
                delay((2000L * fallos).coerceAtMost(15_000))
            }
        }
    }

    /**
     * Cuerpo mínimo del cliente WEB. El que arma el motor (PostDataHelper) trae datos de más y YouTube lo rechaza (400)
     * para el chat; con solo el cliente, el idioma y el país anda.
     */
    private fun web(datos: String): String {
        val l = java.util.Locale.getDefault()
        return "{\"context\":{\"client\":{\"clientName\":\"WEB\",\"clientVersion\":\"2.20261218.01.00\"," +
            "\"hl\":\"${l.language.ifEmpty { "es" }}\",\"gl\":\"${l.country.ifEmpty { "CL" }}\"}},$datos}"
    }

    private suspend fun pedir(cont: String): JSONObject =
        Crudo.postCancelable("live_chat/get_live_chat", web("\"continuation\":${JSONObject.quote(cont)}"), sinCuenta)

    /**
     * La clave para empezar a leer («Chat destacado»). Las del menú de la página del video vienen incompletas (YouTube
     * responde 400); la de «Chat en vivo» completa llega en la primera respuesta del chat ([claveTodos]).
     */
    private suspend fun primeraClave(id: String): String? {
        val r = Crudo.postCancelable("next", web("\"videoId\":${JSONObject.quote(id)}"), sinCuenta)
        val chat = Crudo.buscar(r, "liveChatRenderer") as? JSONObject ?: return null
        val c = chat.optJSONArray("continuations")?.optJSONObject(0)?.optJSONObject("reloadContinuationData")
        return c?.optString("continuation")?.takeIf { it.isNotEmpty() }
    }

    /** La clave de «Chat en vivo» (todos los mensajes, como YouTube con esa opción), del menú del encabezado del chat. */
    private fun claveTodos(lc: JSONObject): String? {
        val menu = (Crudo.buscar(lc.optJSONObject("header"), "sortFilterSubMenuRenderer") as? JSONObject)?.optJSONArray("subMenuItems") ?: return null
        val item = menu.optJSONObject(1) ?: return null
        if (item.optBoolean("selected")) return null
        return (Crudo.buscar(item, "reloadContinuationData") as? JSONObject)?.optString("continuation")?.takeIf { it.length > 100 }
    }

    private fun foto(o: JSONObject?): String? =
        o?.optJSONObject("authorPhoto")?.optJSONArray("thumbnails")?.let { it.optJSONObject(it.length() - 1)?.optString("url") }

    private fun leerAcciones(acciones: JSONArray?): List<MensajeChat> {
        acciones ?: return emptyList()
        val out = ArrayList<MensajeChat>()
        for (i in 0 until acciones.length()) {
            val item = acciones.optJSONObject(i)?.optJSONObject("addChatItemAction")?.optJSONObject("item") ?: continue
            item.optJSONObject("liveChatTextMessageRenderer")?.let { out += mensaje(it) }
            item.optJSONObject("liveChatPaidMessageRenderer")?.let {
                out += mensaje(it).copy(monto = Crudo.texto(it.optJSONObject("purchaseAmountText")), colorMonto = it.optLong("bodyBackgroundColor").takeIf { c -> c != 0L })
            }
            item.optJSONObject("liveChatPaidStickerRenderer")?.let {
                out += mensaje(it).copy(texto = "Super Sticker", monto = Crudo.texto(it.optJSONObject("purchaseAmountText")), colorMonto = it.optLong("backgroundColor").takeIf { c -> c != 0L })
            }
            item.optJSONObject("liveChatMembershipItemRenderer")?.let {
                val m = mensaje(it)
                out += m.copy(texto = listOf(Crudo.texto(it.optJSONObject("headerPrimaryText")), Crudo.texto(it.optJSONObject("headerSubtext")), m.texto)
                    .filter { t -> t.isNotBlank() }.joinToString(" · "), rol = 3)
            }
            item.optJSONObject("liveChatViewerEngagementMessageRenderer")?.let {
                out += MensajeChat(it.optString("id").ifEmpty { "aviso" + System.nanoTime() }, "", null, Crudo.texto(it.optJSONObject("message")), aviso = true)
            }
        }
        return out
    }

    private fun mensaje(r: JSONObject): MensajeChat {
        var rol = 0; var verificado = false
        val insignias = r.optJSONArray("authorBadges")
        if (insignias != null) for (i in 0 until insignias.length()) {
            val b = insignias.optJSONObject(i)?.optJSONObject("liveChatAuthorBadgeRenderer") ?: continue
            when (b.optJSONObject("icon")?.optString("iconType")) {
                "OWNER" -> rol = 1
                "MODERATOR" -> if (rol != 1) rol = 2
                "VERIFIED" -> verificado = true
                else -> if (b.has("customThumbnail") && rol == 0) rol = 3
            }
        }
        return MensajeChat(
            id = r.optString("id").ifEmpty { "m" + System.nanoTime() },
            autor = Crudo.texto(r.optJSONObject("authorName")),
            foto = foto(r),
            texto = Crudo.texto(r.optJSONObject("message")),
            rol = rol, verificado = verificado,
        )
    }
}
