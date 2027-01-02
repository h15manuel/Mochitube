package com.mochi.tube.enlace

import org.json.JSONArray
import org.json.JSONObject

/** Un video de la cola que viaja a la tele: solo id y textos; las direcciones y las imágenes las arma la tele. */
data class EnCola(val id: String, val titulo: String, val autor: String)

/** Lo único que un aparato vinculado le puede pedir a la tele. Lo que no está aquí, se rechaza. */
sealed interface Orden {
    /** [pedido] identifica este envío: la tele lo repite en su estado y así el celular sabe que es ESE video el que suena. */
    data class Abrir(val pedido: String, val id: String, val ms: Long, val short: Boolean, val sonando: Boolean, val cola: List<EnCola>) : Orden
    data class Cancelar(val pedido: String) : Orden
    data class Sonar(val si: Boolean) : Orden
    data class Ir(val ms: Long) : Orden
    /** [desde]: el video que se quería saltar. Si la tele ya pasó a otro, no hace nada. */
    data class Siguiente(val desde: String) : Orden
    data class Volumen(val nivel: Int) : Orden
    data class Agregar(val video: EnCola) : Orden
    data class Buscar(val texto: String) : Orden
    /** El temporizador para dormir viaja con el video: -1 al terminar, 0 apagado, o segundos. Lo cumple la tele sola. */
    data class Dormir(val seg: Int) : Orden
    /** Una cuenta local compartida: [paso] «unir» la primera vez, «datos» para ponerse al día (ver [Sincro]). Va sola, en su propia conexión. */
    data class Cuenta(val paso: String, val grupo: String, val huella: String, val numero: String, val nombre: String, val imagen: String, val gustos: String = "") : Orden
    data object Cerrar : Orden
    /** «Sigo aquí»: mantiene viva la conexión. */
    data object Hola : Orden
    data object Chao : Orden
}

/** Cómo está la tele. Nunca lleva cuenta, historial ni búsquedas. */
data class EstadoRemoto(
    val pedido: String = "", val id: String = "", val titulo: String = "", val autor: String = "", val ms: Long = 0, val dur: Long = 0,
    val sonando: Boolean = false, val listo: Boolean = false, val vivo: Boolean = false, val error: String = "", val volumen: Int = 0, val sigue: String = "",
    /** Mochi Tube se ve en la tele. Las versiones que no lo dicen solo contestaban mientras se veían. */
    val vista: Boolean = true,
)

class MensajeRaro(que: String) : IllegalArgumentException(que)

/** Escribir y leer los mensajes. Todo lo que llega se revisa: ids con forma de id, números con tope y textos limpios. */
object Mensajes {
    const val MAX_COLA = 40
    private const val DIA = 24 * 3600_000L
    private val ID = Regex("[A-Za-z0-9_-]{11}")
    private val PEDIDO = Regex("[0-9a-f]{16}")

    fun idValido(s: String) = ID.matches(s)
    fun limpio(s: String, max: Int): String = s.filter { !it.isISOControl() && it.category != CharCategory.FORMAT }.trim().take(max)

    /** Una cola con títulos largos (japonés, emojis) puede no caber: se acorta hasta que entre en un mensaje. */
    fun escribir(o: Orden): ByteArray {
        var b = armar(o)
        var n = (o as? Orden.Abrir)?.cola?.size ?: 0
        while (b.size > Canal.MAX_CHICO && n > 0 && o is Orden.Abrir) { n--; b = armar(o.copy(cola = o.cola.take(n))) }
        return b
    }

    private fun armar(o: Orden): ByteArray = when (o) {
        is Orden.Abrir -> JSONObject().put("c", "abrir").put("pedido", o.pedido).put("id", o.id).put("ms", o.ms).put("short", o.short).put("sonando", o.sonando)
           .put("cola", JSONArray(o.cola.take(MAX_COLA).map(::video)))
        is Orden.Cancelar -> JSONObject().put("c", "cancelar").put("pedido", o.pedido)
        is Orden.Sonar -> JSONObject().put("c", "sonar").put("si", o.si)
        is Orden.Ir -> JSONObject().put("c", "ir").put("ms", o.ms)
        is Orden.Siguiente -> JSONObject().put("c", "siguiente").put("id", o.desde)
        is Orden.Volumen -> JSONObject().put("c", "volumen").put("nivel", o.nivel)
        is Orden.Agregar -> video(o.video).put("c", "agregar")
        is Orden.Buscar -> JSONObject().put("c", "buscar").put("texto", o.texto)
        is Orden.Dormir -> JSONObject().put("c", "dormir").put("seg", o.seg)
        is Orden.Cuenta -> JSONObject().put("c", "cuenta").put("p", o.paso).put("g", o.grupo).put("h", o.huella).put("num", o.numero).put("n", limpio(o.nombre, 24)).put("i", o.imagen).put("hg", o.gustos)
        Orden.Cerrar -> JSONObject().put("c", "cerrar")
        Orden.Hola -> JSONObject().put("c", "hola")
        Orden.Chao -> JSONObject().put("c", "chao")
    }.toString().toByteArray()

    private fun video(v: EnCola) = JSONObject().put("id", v.id).put("t", limpio(v.titulo, 90)).put("a", limpio(v.autor, 40))

    fun orden(b: ByteArray): Orden {
        val j = json(b)
        return when (val c = j.optString("c")) {
            "abrir" -> {
                val l = j.optJSONArray("cola") ?: JSONArray()
                if (l.length() > MAX_COLA) throw MensajeRaro("cola")
                Orden.Abrir(pedido(j), id(j), ms(j), j.optBoolean("short"), j.optBoolean("sonando", true), (0 until l.length()).map { leerVideo(l.getJSONObject(it)) })
            }
            "cancelar" -> Orden.Cancelar(pedido(j))
            "sonar" -> Orden.Sonar(j.getBoolean("si"))
            "ir" -> Orden.Ir(ms(j))
            "siguiente" -> Orden.Siguiente(id(j))
            "volumen" -> Orden.Volumen(j.getInt("nivel").coerceIn(0, 100))
            "agregar" -> Orden.Agregar(leerVideo(j))
            "buscar" -> Orden.Buscar(limpio(j.optString("texto"), 100).ifEmpty { throw MensajeRaro("texto") })
            "dormir" -> Orden.Dormir(j.getInt("seg").coerceIn(-1, 6 * 3600))
            "cuenta" -> {
                val p = j.optString("p").takeIf { it == "unir" || it == "datos" } ?: throw MensajeRaro("paso")
                val g = j.optString("g").takeIf { it.isEmpty() && p == "unir" || Regex("[0-9a-f-]{36}").matches(it) } ?: throw MensajeRaro("grupo")
                val num = j.optString("num").takeIf { p == "datos" || Regex("[0-9]{6}").matches(it) } ?: throw MensajeRaro("número")
                Orden.Cuenta(p, g, j.optString("h").take(120), num.take(6), limpio(j.optString("n"), 24).ifEmpty { if (p == "unir") throw MensajeRaro("nombre") else "" }, j.optString("i").takeIf(com.mochi.tube.ui.Dibujos::bienFormada).orEmpty(), j.optString("hg").takeIf { Regex("[0-9a-f]{16}").matches(it) }.orEmpty())
            }
            "cerrar" -> Orden.Cerrar
            "hola" -> Orden.Hola
            "chao" -> Orden.Chao
            else -> throw MensajeRaro("orden ${limpio(c, 12)}")
        }
    }

    private fun leerVideo(j: JSONObject) = EnCola(id(j), limpio(j.optString("t"), 90), limpio(j.optString("a"), 40))

    fun escribir(e: EstadoRemoto): ByteArray = JSONObject().put("pedido", e.pedido).put("id", e.id).put("t", limpio(e.titulo, 120)).put("a", limpio(e.autor, 60))
        .put("ms", e.ms).put("dur", e.dur).put("sonando", e.sonando).put("listo", e.listo).put("vivo", e.vivo).put("error", limpio(e.error, 160))
        .put("vol", e.volumen).put("sigue", limpio(e.sigue, 120)).put("vista", e.vista).toString().toByteArray()

    fun estado(b: ByteArray): EstadoRemoto {
        val j = json(b)
        return EstadoRemoto(j.optString("pedido").takeIf(PEDIDO::matches).orEmpty(), j.optString("id").takeIf(::idValido).orEmpty(), limpio(j.optString("t"), 120), limpio(j.optString("a"), 60),
            j.optLong("ms").coerceIn(0, DIA), j.optLong("dur").coerceIn(0, DIA), j.optBoolean("sonando"), j.optBoolean("listo"), j.optBoolean("vivo"),
            limpio(j.optString("error"), 160), j.optInt("vol").coerceIn(0, 100), limpio(j.optString("sigue"), 120), j.optBoolean("vista", true))
    }

    private fun json(b: ByteArray) = try { JSONObject(String(b)) } catch (e: org.json.JSONException) { throw MensajeRaro("json") }
    private fun id(j: JSONObject) = j.optString("id").takeIf(::idValido) ?: throw MensajeRaro("id")
    private fun pedido(j: JSONObject) = j.optString("pedido").takeIf(PEDIDO::matches) ?: throw MensajeRaro("pedido")
    private fun ms(j: JSONObject) = j.optLong("ms").coerceIn(0, DIA)
}
