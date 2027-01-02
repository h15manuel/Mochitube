package com.mochi.tube.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Ajustes guardados en el teléfono. Cada uno es un estado de Compose: la pantalla se actualiza sola al cambiarlo. */
object Ajustes {
    private lateinit var p: SharedPreferences

    /** Categorías de SponsorBlock, con el nombre que se muestra. */
    val categorias = linkedMapOf(
        "sponsor" to "Patrocinios",
        "selfpromo" to "Autopromoción",
        "interaction" to "Recordatorios («suscríbete»)",
        "intro" to "Intros",
        "outro" to "Cierres y créditos",
        "preview" to "Avances y resúmenes",
        "music_offtopic" to "Partes sin música (en videos musicales)",
        "filler" to "Relleno",
    )
    private val porDefecto = setOf("sponsor", "selfpromo", "interaction", "music_offtopic")

    var sponsorBlock by mutableStateOf(true); private set
    var saltar by mutableStateOf(porDefecto); private set
    var segundoPlano by mutableStateOf(true); private set
    var pipAlSalir by mutableStateOf(true); private set
    /** Altura máxima preferida (0 = automática). */
    var calidadMax by mutableStateOf(0); private set
    /** Tope con datos móviles (-1 = igual que en Wi‑Fi). */
    var calidadMovil by mutableStateOf(-1); private set
    var velocidad by mutableStateOf(1f); private set
    /** Audio original del video (true) o doblado al idioma del teléfono si existe (false). */
    var audioOriginal by mutableStateOf(true); private set
    var subtitulos by mutableStateOf(false); private set
    var volumenEstable by mutableStateOf(false); private set
    /** Aspecto de los subtítulos: posiciones de las listas de EstiloSubtitulos. */
    var subTamano by mutableStateOf(1); private set
    var subFondo by mutableStateOf(0); private set
    var subAltura by mutableStateOf(0); private set
    /** En pantalla completa, deslizar por el borde izquierdo cambia el brillo y por el derecho el volumen. */
    var gestosBrilloVolumen by mutableStateOf(true); private set
    /** Deslizar de lado a lado sobre el video para adelantar o retroceder. */
    var gestosAdelantar by mutableStateOf(true); private set
    /** Estantes de Shorts (4 por estante) mezclados con los videos de Recomendados en Inicio, como en YouTube. */
    var shortsEnInicio by mutableStateOf(true); private set
    /** El actualizador ofrece también las versiones de prueba (rama desarrollo). Desde la 1.0 viene apagado. */
    var versionesPrueba by mutableStateOf(false); private set
    var modoAmbiente by mutableStateOf(true); private set
    /** Cuánto carga por adelantado: 0 ahorro, 1 normal, 2 alto, 3 máximo. */
    var buffer by mutableStateOf(1); private set
    /** Latencia en directos: 0 baja (lo más cerca del streamer), 1 normal (la que pide YouTube), 2 alta (más buffer). */
    var latenciaVivo by mutableStateOf(0); private set
    /** Recuadro con las estadísticas del directo (latencia, buffer, velocidad…), como en Twitch. */
    var estadisticasVivo by mutableStateOf(false); private set
    /** Caché de video en disco, en MB (0 = sin caché). Se aplica al volver a abrir la app. */
    var cacheMb by mutableStateOf(150); private set
    var hdr by mutableStateOf(true); private set
    /** Usar el formato nuevo de YouTube (SABR) cuando un video no viene en el de siempre. */
    var sabr by mutableStateOf(true); private set
    /** Al terminar un video, sigue con el primero de «A continuación» (con 5 s para cancelar). */
    var autoplay by mutableStateOf(true); private set
    /** Cuántos segundos salta el doble toque a los costados del video (5, 10, 15 o 30). */
    var salto by mutableStateOf(10); private set
    /** Estilo de Inicio (como los 3 de Mochy): 0 «Mochyy» (portada grande), 1 «Lista», 2 «Grilla». */
    var estiloInicio by mutableStateOf(0); private set
    /** Esquinas de las miniaturas en dp (Mochy: «Bordes de portada»). */
    var esquinas by mutableStateOf(25); private set
    /** Velocidad de las animaciones (0,5× a 2×). */
    var velAnim by mutableStateOf(1f); private set
    /** Tiempo total visto en la app, en segundos (para la tarjeta de «Tú»). */
    var segundosVistos by mutableStateOf(0L); private set
    /** «Permitir que la IA controle esta app» (por Mochi Puente). Parte apagado. */
    var ia by mutableStateOf(false); private set
    /** Cómo te saluda la tele (vacío = el nombre de tu cuenta). */
    var apodo by mutableStateOf(""); private set
    /** Día en que se empezó a usar (para «unido el …»). */
    var desde by mutableStateOf(0L); private set
    /** Últimas búsquedas, la más nueva primero (solo en este teléfono). */
    /** Los últimos Shorts que viste en este aparato, para no repetirlos al volver. */
    var shortsVistos: Set<String> = emptySet(); private set
    fun vioShort(id: String) {
        if (id in shortsVistos) return
        shortsVistos = (shortsVistos + id).toList().takeLast(400).toSet()
        p.edit().putString("shorts_vistos", shortsVistos.joinToString(" ")).apply()
    }
    /** Las búsquedas recientes de cada cuenta ([Candado.llaveActiva]), en este aparato. Sin cuenta conocida, la llave es vacía. */
    private var busquedasDe by mutableStateOf<Map<String, List<String>>>(emptyMap())
    val busquedas: List<String> get() = if (Candado.cerrado) emptyList() else busquedasDe[Candado.llaveActiva].orEmpty()

    /**
     * Segundos de video cargados por adelantado (mínimo, máximo) según [buffer]: se pide más cuando queda el mínimo. No cambia cuánto tarda en
     * partir. En la tele, 20: con 8, cualquier demora del servidor alcanzaba a pegar el video.
     */
    val bufferSeg: Pair<Int, Int> get() = if (Aparato.esTele) 20 to 40 else when (buffer) { 0 -> 8 to 20; 2 -> 8 to 120; 3 -> 8 to 300; else -> 8 to 50 }

    fun init(context: Context) {
        p = context.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
        sponsorBlock = p.getBoolean("sb", true)
        saltar = p.getStringSet("sb_cat", porDefecto)!!.toSet()
        segundoPlano = p.getBoolean("bg", true)
        pipAlSalir = p.getBoolean("pip", true)
        calidadMax = p.getInt("calidad", 0)
        calidadMovil = p.getInt("calidad_movil", -1)
        velocidad = p.getFloat("vel", 1f)
        audioOriginal = p.getBoolean("audio_orig", true)
        subtitulos = p.getBoolean("subs", false)
        volumenEstable = p.getBoolean("vol_estable", false)
        subTamano = p.getInt("sub_tamano", 1).takeIf { it in 0..2 } ?: 1
        subFondo = p.getInt("sub_fondo", 0).takeIf { it in 0..1 } ?: 0
        subAltura = p.getInt("sub_altura", 0).takeIf { it in 0..1 } ?: 0
        gestosBrilloVolumen = p.getBoolean("gestos_brillo_vol", true)
        gestosAdelantar = p.getBoolean("gestos_adelantar", true)
        shortsEnInicio = p.getBoolean("shorts_inicio", true)
        versionesPrueba = p.getBoolean("versiones_prueba", false)
        modoAmbiente = p.getBoolean("ambiente", true)
        buffer = p.getInt("buffer", 1)
        latenciaVivo = p.getInt("latencia_vivo", 0)
        estadisticasVivo = p.getBoolean("estadisticas_vivo", false)
        cacheMb = p.getInt("cache_mb", if (Aparato.esTele) 100 else 150)
        hdr = p.getBoolean("hdr", true)
        sabr = p.getBoolean("sabr", true)
        autoplay = p.getBoolean("autoplay", true)
        salto = p.getInt("salto", 10)
        estiloInicio = p.getInt("estilo_inicio", 0)
        esquinas = p.getInt("esquinas", 25)
        velAnim = p.getFloat("vel_anim", 1f)
        ia = p.getBoolean("ia", false)
        apodo = p.getString("apodo", "").orEmpty()
        segundosVistos = p.getLong("seg_vistos", 0L)
        vistosLocales = p.all.mapNotNull { (k, v) -> if (k.startsWith("seg_vistos ") && v is Long) k.removePrefix("seg_vistos ") to v else null }.toMap()
        desde = p.getLong("desde", 0L).takeIf { it > 0 } ?: System.currentTimeMillis().also { p.edit().putLong("desde", it).apply() }
        shortsVistos = p.getString("shorts_vistos", "").orEmpty().split(' ').filter { it.isNotBlank() }.toSet()
        busquedasDe = p.all.mapNotNull { (k, v) -> if (v is String && (k == "busquedas" || k.startsWith("busquedas "))) k.removePrefix("busquedas").trim() to v.split('\n').filter { it.isNotBlank() } else null }.toMap()
    }

    fun cambiarSponsorBlock(v: Boolean) { sponsorBlock = v; p.edit().putBoolean("sb", v).apply() }
    fun cambiarCategoria(c: String, v: Boolean) {
        saltar = if (v) saltar + c else saltar - c
        p.edit().putStringSet("sb_cat", saltar).apply()
    }
    fun cambiarSegundoPlano(v: Boolean) { segundoPlano = v; p.edit().putBoolean("bg", v).apply() }
    fun cambiarPip(v: Boolean) { pipAlSalir = v; p.edit().putBoolean("pip", v).apply() }
    fun cambiarCalidadMovil(v: Int) { calidadMovil = v; p.edit().putInt("calidad_movil", v).apply() }
    fun cambiarCalidad(v: Int) { calidadMax = v; p.edit().putInt("calidad", v).apply() }
    fun cambiarVelocidad(v: Float) { velocidad = v; p.edit().putFloat("vel", v).apply() }
    fun cambiarAudioOriginal(v: Boolean) { audioOriginal = v; p.edit().putBoolean("audio_orig", v).apply() }
    fun cambiarSubtitulos(v: Boolean) { subtitulos = v; p.edit().putBoolean("subs", v).apply() }
    fun cambiarSubTamano(v: Int) { if (v in 0..2) { subTamano = v; p.edit().putInt("sub_tamano", v).apply() } }
    fun cambiarSubFondo(v: Int) { if (v in 0..1) { subFondo = v; p.edit().putInt("sub_fondo", v).apply() } }
    fun cambiarSubAltura(v: Int) { if (v in 0..1) { subAltura = v; p.edit().putInt("sub_altura", v).apply() } }
    fun cambiarVersionesPrueba(v: Boolean) { versionesPrueba = v; p.edit().putBoolean("versiones_prueba", v).apply() }
    fun cambiarVolumenEstable(v: Boolean) { volumenEstable = v; p.edit().putBoolean("vol_estable", v).apply() }
    fun cambiarGestosBrilloVolumen(v: Boolean) { gestosBrilloVolumen = v; p.edit().putBoolean("gestos_brillo_vol", v).apply() }
    fun cambiarGestosAdelantar(v: Boolean) { gestosAdelantar = v; p.edit().putBoolean("gestos_adelantar", v).apply() }
    fun cambiarShortsEnInicio(v: Boolean) { shortsEnInicio = v; p.edit().putBoolean("shorts_inicio", v).apply() }
    fun cambiarModoAmbiente(v: Boolean) { modoAmbiente = v; p.edit().putBoolean("ambiente", v).apply() }
    fun cambiarBuffer(v: Int) { buffer = v; p.edit().putInt("buffer", v).apply() }
    fun cambiarLatenciaVivo(v: Int) { latenciaVivo = v; p.edit().putInt("latencia_vivo", v).apply() }
    fun cambiarEstadisticasVivo(v: Boolean) { estadisticasVivo = v; p.edit().putBoolean("estadisticas_vivo", v).apply() }
    /** Desde cuántos ms atrás del vivo se ofrece «Ir al directo» (según la latencia elegida). */
    val umbralAtrasVivo: Long get() = when (latenciaVivo) { 0 -> 10_000L; 2 -> 45_000L; else -> 25_000L }
    /** Nombre corto de la latencia elegida. */
    val nombreLatencia: String get() = when (latenciaVivo) { 0 -> "Baja"; 2 -> "Alta"; else -> "Normal" }
    fun cambiarIa(v: Boolean) { ia = v; p.edit().putBoolean("ia", v).apply() }
    fun cambiarApodo(v: String) { apodo = v.trim().take(24); p.edit().putString("apodo", apodo).apply() }
    fun cambiarAutoplay(v: Boolean) { autoplay = v; p.edit().putBoolean("autoplay", v).apply() }
    fun cambiarSabr(v: Boolean) { sabr = v; p.edit().putBoolean("sabr", v).apply() }
    fun cambiarHdr(v: Boolean) { hdr = v; p.edit().putBoolean("hdr", v).apply() }
    fun recordarBusqueda(q: String) {
        val t = q.trim().replace('\n', ' ')
        if (t.isEmpty()) return
        val c = Candado.llaveActiva; ponerBusquedas(c, Busquedas.agregar(busquedasDe[c].orEmpty(), t))
    }
    fun olvidarBusqueda(q: String) { val c = Candado.llaveActiva; ponerBusquedas(c, busquedasDe[c].orEmpty() - q) }
    fun borrarBusquedas() = ponerBusquedas(Candado.llaveActiva, emptyList())
    /** Se borró la cuenta [llave]: sus búsquedas también. */
    fun olvidarBusquedas(llave: String) = ponerBusquedas(llave, emptyList())
    /** Antes había una sola lista para todas las cuentas: pasa a la que está puesta. Lo mismo con lo buscado antes de saber cuál era. */
    fun repartirBusquedas() {
        val c = Candado.llaveActiva; val sueltas = busquedasDe[""].orEmpty()
        if (c.isEmpty() || sueltas.isEmpty()) return
        ponerBusquedas(c, Busquedas.juntar(busquedasDe[c].orEmpty(), sueltas)); ponerBusquedas("", emptyList())
    }
    private fun ponerBusquedas(c: String, l: List<String>) {
        busquedasDe = if (l.isEmpty()) busquedasDe - c else busquedasDe + (c to l)
        val k = "busquedas $c".trim()
        p.edit().apply { if (l.isEmpty()) remove(k) else putString(k, l.joinToString("\n")) }.apply()
    }
    fun cambiarSalto(v: Int) { salto = v; p.edit().putInt("salto", v).apply() }
    fun cambiarEstiloInicio(v: Int) { estiloInicio = v; p.edit().putInt("estilo_inicio", v).apply() }
    fun cambiarEsquinas(v: Int) { esquinas = v; p.edit().putInt("esquinas", v).apply() }
    fun cambiarVelAnim(v: Float) { velAnim = v; p.edit().putFloat("vel_anim", v).apply() }
    /** Lo que ha visto cada cuenta sin usuario, en segundos. Lo de [segundosVistos] es de la cuenta de YouTube. */
    private var vistosLocales by mutableStateOf<Map<String, Long>>(emptyMap())
    val segundosDeLaCuenta get() = if (Yt.local) vistosLocales[Locales.actual.id] ?: 0L else segundosVistos
    fun olvidarVisto(cuenta: String) { vistosLocales = vistosLocales - cuenta; p.edit().remove("seg_vistos $cuenta").apply() }

    fun sumarVisto(ms: Long) {
        if (ms <= 0 || ms > 6 * 3600_000L || !::p.isInitialized) return
        if (Yt.local) {
            val id = Locales.actual.id; val n = (vistosLocales[id] ?: 0L) + ms / 1000
            vistosLocales = vistosLocales + (id to n); p.edit().putLong("seg_vistos $id", n).apply(); return
        }
        segundosVistos += ms / 1000; p.edit().putLong("seg_vistos", segundosVistos).apply()
    }
    fun cambiarCache(v: Int) { cacheMb = v; p.edit().putInt("cache_mb", v).apply() }
}

/** Lista de búsquedas recientes: sin repetidas (sin importar mayúsculas), la nueva arriba, máximo [MAX]. */
object Busquedas {
    const val MAX = 12
    fun agregar(lista: List<String>, q: String): List<String> =
        (listOf(q) + lista.filterNot { it.equals(q, ignoreCase = true) }).take(MAX)
    fun juntar(mias: List<String>, otras: List<String>): List<String> = (mias + otras).distinctBy { it.lowercase() }.take(MAX)
}
