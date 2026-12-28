package com.mochi.tube.avisos

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Un video nuevo de tus suscripciones. [desde]: no mostrarlo antes de esa hora. [pedido]: tú dijiste «Más tarde». */
data class Aviso(
    val id: String, val titulo: String, val canal: String, val foto: String?, val mini: String?, val vivo: Boolean,
    val llego: Long, val desde: Long = 0, val pedido: Boolean = false,
)

enum class Modo { AUTOMATICO, SIEMPRE, MENOS }

/** Lo que se sabe de un canal por lo que haces con sus avisos. */
data class Trato(val nombre: String, val modo: Modo = Modo.AUTOMATICO, val tocados: Int = 0, val descartados: Int = 0)

/** Un video de tu historial: de qué canal era ([Criterio.clave]) y hasta qué porcentaje llegaste. */
data class Mirado(val canal: String, val pct: Int)

/** Horas del día (0 a 23). Si [nocheDesde] y [nocheHasta] son iguales, no hay horario de silencio. */
data class Horario(val resumen: Int = 20, val nocheDesde: Int = 23, val nocheHasta: Int = 8)

data class Estado(
    /** Cuándo empezó a aprender. */
    val desde: Long = 0,
    /** Ya miró tus suscripciones una vez: lo que había antes de encender los avisos no se avisa. */
    val estrenado: Boolean = false,
    val conocidos: List<String> = emptyList(),
    val esperan: List<Aviso> = emptyList(),
    val ultimos: List<Aviso> = emptyList(),
    /** «Agregar a la cola» con la app cerrada: entran a la cola al abrirla. */
    val cola: List<Aviso> = emptyList(),
    val canales: Map<String, Trato> = emptyMap(),
    val mirados: Map<String, Mirado> = emptyMap(),
    val dia: String = "", val sueltos: Int = 0, val resumenDia: String = "",
)

/** Lo que toca mostrar ahora. */
data class Paso(val estado: Estado, val sueltos: List<Aviso>, val resumen: List<Aviso>)

/** Decide qué avisar y cuándo. No toca Android: se prueba solo (CriterioTest). */
object Criterio {
    const val POR_DIA = 5
    private const val HORA = 3_600_000L
    private const val VENCE = 48 * HORA
    private const val PRIMEROS_DIAS = 72 * HORA

    /** Para comparar nombres de canales: sin tildes, mayúsculas ni espacios de más. */
    fun clave(s: String): String = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").replace(Regex("\\s+"), " ").trim()

    /**
     * Lo que no estaba la vez anterior. [lista] va de lo más nuevo a lo más viejo: lo que queda detrás del último conocido no es nuevo,
     * entró porque se borró otro video.
     */
    fun nuevos(lista: List<String>, conocidos: Collection<String>): List<String> {
        val hasta = lista.indexOfLast { it in conocidos }
        return (if (hasta < 0) lista else lista.take(hasta)).filter { it !in conocidos }
    }

    private val ANTIGUO = Regex("(\\d+)\\s*(d[ií]as?|days?|semanas?|weeks?|mes|meses|months?|años?|years?)\\b", RegexOption.IGNORE_CASE)

    /** De hace dos días o más. Al suscribirte a un canal, sus videos de antes entran a la lista y no son noticia. */
    fun viejo(info: String): Boolean = ANTIGUO.findAll(info).any { m -> m.groupValues[2].first().lowercaseChar() != 'd' || m.groupValues[1].toInt() >= 2 }

    /** Suma lo que hay en el historial. Del mismo video queda el porcentaje más alto. */
    fun aprender(e: Estado, historial: Map<String, Mirado>): Estado {
        val m = LinkedHashMap(e.mirados)
        historial.forEach { (id, v) ->
            val ya = m[id]
            // Sin canal = se pidió olvidarlo: no vuelve a contar.
            if (ya == null) m[id] = v else if (ya.canal.isNotEmpty() && v.pct > ya.pct) m[id] = ya.copy(pct = v.pct)
        }
        return e.copy(mirados = m.entries.toList().takeLast(400).associate { it.key to it.value })
    }

    /** Terminar un video vale doble, dejarlo al principio resta, y tocar un aviso dice más que nada. */
    fun puntaje(e: Estado, canal: String): Int {
        val k = clave(canal)
        val visto = e.mirados.values.filter { it.canal == k }.sumOf { m -> when { m.pct >= 70 -> 2; m.pct in 1..14 -> -1; else -> 1 }.toInt() }
        val t = e.canales[k] ?: return visto
        // «Borrar todo» de Android también cuenta como descartar: por eso pesa poco.
        return visto + 2 * t.tocados - t.descartados / 2
    }

    private fun modo(e: Estado, canal: String) = e.canales[clave(canal)]?.modo ?: Modo.AUTOMATICO

    /** Merece avisar al tiro. Los primeros días pide más, porque todavía sabe poco. */
    fun importa(e: Estado, canal: String, ahora: Long): Boolean = when (modo(e, canal)) {
        Modo.SIEMPRE -> true
        Modo.MENOS -> false
        Modo.AUTOMATICO -> puntaje(e, canal) >= if (ahora - e.desde < PRIMEROS_DIAS) 7 else 4
    }

    fun porQue(e: Estado, a: Aviso): String = when {
        a.pedido -> "Me pediste avisarte más tarde"
        modo(e, a.canal) == Modo.SIEMPRE -> "Elegiste que siempre te avise"
        (e.canales[clave(a.canal)]?.tocados ?: 0) >= 2 -> "Sueles abrir sus avisos"
        else -> "Ves seguido este canal"
    }

    fun deNoche(hora: Int, h: Horario): Boolean = when {
        h.nocheDesde == h.nocheHasta -> false
        h.nocheDesde < h.nocheHasta -> hora in h.nocheDesde until h.nocheHasta
        else -> hora >= h.nocheDesde || hora < h.nocheHasta
    }

    private fun local(ms: Long, z: ZoneId) = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), z)

    /** «Más tarde»: en 3 horas, o cuando termina la noche si caería en ella. */
    fun masTarde(ahora: Long, h: Horario, z: ZoneId = ZoneId.systemDefault()): Long {
        val t = local(ahora + 3 * HORA, z)
        if (!deNoche(t.hour, h)) return ahora + 3 * HORA
        val fin = t.toLocalDate().atTime(h.nocheHasta, 0).let { if (it.isAfter(t)) it else it.plusDays(1) }
        return fin.atZone(z).toInstant().toEpochMilli()
    }

    /** El día del último resumen que tocaba: hoy, o ayer si todavía no es la hora. */
    private fun tocaba(t: LocalDateTime, h: Horario) = (if (t.hour >= h.resumen) t.toLocalDate() else t.toLocalDate().minusDays(1)).toString()

    /** Al encender: si la hora del resumen ya pasó, el primero es mañana. Lo aprendido y tus canales se conservan. */
    fun encender(e: Estado, ahora: Long, h: Horario, z: ZoneId = ZoneId.systemDefault()): Estado {
        return e.copy(desde = if (e.desde == 0L) ahora else e.desde, estrenado = false, esperan = emptyList(), resumenDia = tocaba(local(ahora, z), h))
    }

    /** Borra lo aprendido. Los videos del historial quedan anotados sin canal, para no volver a aprender lo mismo. */
    fun olvidar(e: Estado, ahora: Long): Estado =
        e.copy(desde = ahora, canales = emptyMap(), mirados = e.mirados.mapValues { Mirado("", 0) })

    /**
     * Una revisión. [nuevos]: videos recién llegados. [revisados]: todo lo que ya se miró, sirva o no. [vistos]: lo que ya
     * abriste en cualquier aparato. [ocupado]: estás viendo un video, así que espera.
     */
    fun paso(e0: Estado, nuevos: List<Aviso>, revisados: Collection<String>, vistos: Set<String>, ahora: Long, ocupado: Boolean, h: Horario, z: ZoneId = ZoneId.systemDefault()): Paso {
        val t = local(ahora, z); val hoy = t.toLocalDate().toString()
        val sabidos = e0.conocidos.toHashSet()
        var e = if (e0.dia == hoy) e0 else e0.copy(dia = hoy, sueltos = 0)
        e = e.copy(
            conocidos = (e.conocidos + nuevos.map { it.id } + revisados).distinct().takeLast(500),
            esperan = (e.esperan + nuevos.filter { it.id !in sabidos }).distinctBy { it.id }
                .filter { it.id !in vistos && (it.pedido || ahora - it.llego < VENCE) },
        )
        if (ocupado || deNoche(t.hour, h)) return Paso(e, emptyList(), emptyList())
        val listos = e.esperan.filter { it.desde <= ahora }.sortedByDescending { puntaje(e, it.canal) }
        // Lo que tú pediste («Más tarde», «Siempre») no tiene tope.
        val (pedidos, otros) = listos.partition { it.pedido || modo(e, it.canal) == Modo.SIEMPRE }
        val elegidos = otros.filter { importa(e, it.canal, ahora) }.take((POR_DIA - e.sueltos).coerceAtLeast(0))
        val sueltos = pedidos + elegidos
        e = e.copy(esperan = e.esperan - sueltos.toSet(), sueltos = e.sueltos + elegidos.size)
        var resumen = emptyList<Aviso>()
        // Si a su hora era de noche, estabas viendo algo o el celular estaba apagado, llega apenas se puede.
        val toca = tocaba(t, h)
        if (e.resumenDia < toca) { // fechas ISO: se comparan como texto
            resumen = listos.filter { it !in sueltos }.sortedBy { modo(e, it.canal) == Modo.MENOS } // los de «Menos», al final
            e = e.copy(resumenDia = toca, esperan = e.esperan.filter { it.pedido })
        }
        return Paso(e.copy(ultimos = (sueltos + resumen + e.ultimos).distinctBy { it.id }.take(60)), sueltos, resumen)
    }

    // ---------- Guardar ----------

    fun aTexto(e: Estado): String = JSONObject().apply {
        put("desde", e.desde); put("estrenado", e.estrenado); put("conocidos", JSONArray(e.conocidos))
        put("esperan", lista(e.esperan)); put("ultimos", lista(e.ultimos)); put("cola", lista(e.cola))
        put("canales", JSONObject().apply { e.canales.forEach { (k, t) -> put(k, JSONArray(listOf(t.nombre, t.modo.name, t.tocados, t.descartados))) } })
        // Como lista y no como objeto: hay que conservar el orden para botar lo más viejo.
        put("mirados", JSONArray().apply { e.mirados.forEach { (id, m) -> put(JSONArray(listOf(id, m.canal, m.pct))) } })
        put("dia", e.dia); put("sueltos", e.sueltos); put("resumenDia", e.resumenDia)
    }.toString()

    fun deTexto(s: String): Estado = runCatching {
        val o = JSONObject(s)
        Estado(
            desde = o.optLong("desde"), estrenado = o.optBoolean("estrenado"),
            conocidos = o.optJSONArray("conocidos").cada { a, i -> a.getString(i) },
            esperan = avisos(o.optJSONArray("esperan")), ultimos = avisos(o.optJSONArray("ultimos")), cola = avisos(o.optJSONArray("cola")),
            canales = o.optJSONObject("canales")?.let { c -> c.keys().asSequence().associateWith { k ->
                c.getJSONArray(k).let { Trato(it.getString(0), Modo.valueOf(it.getString(1)), it.getInt(2), it.getInt(3)) }
            } }.orEmpty(),
            mirados = o.optJSONArray("mirados").cada { a, i -> a.getJSONArray(i).let { it.getString(0) to Mirado(it.getString(1), it.getInt(2)) } }.toMap(),
            dia = o.optString("dia"), sueltos = o.optInt("sueltos"), resumenDia = o.optString("resumenDia"),
        )
    }.getOrDefault(Estado())

    private fun <T> JSONArray?.cada(f: (JSONArray, Int) -> T): List<T> = if (this == null) emptyList() else (0 until length()).map { f(this, it) }

    private fun lista(l: List<Aviso>) = JSONArray().apply {
        l.forEach { a -> put(JSONObject().put("id", a.id).put("titulo", a.titulo).put("canal", a.canal).putOpt("foto", a.foto).putOpt("mini", a.mini)
            .put("vivo", a.vivo).put("llego", a.llego).put("desde", a.desde).put("pedido", a.pedido)) }
    }

    private fun avisos(a: JSONArray?): List<Aviso> = a.cada { l, i ->
        l.getJSONObject(i).let { o -> Aviso(o.getString("id"), o.getString("titulo"), o.getString("canal"),
            o.optString("foto").ifEmpty { null }, o.optString("mini").ifEmpty { null }, o.optBoolean("vivo"), o.optLong("llego"), o.optLong("desde"), o.optBoolean("pedido")) }
    }
}
