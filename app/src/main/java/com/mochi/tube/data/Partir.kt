package com.mochi.tube.data

/** Desde dónde se parte una lista («Seguir») y cómo se mezcla. Solo reglas: la lista guardada no cambia nunca. */
object Partir {
    /** Hasta aquí se miran y se mezclan las listas largas: llegan por páginas. */
    const val TOPE = 200

    /** Lo que puede sonar uno tras otro, lo mismo que acepta la cola. */
    fun sirve(v: Video) = v.kind == Video.Kind.VIDEO && !v.shorts && !v.live && !v.upcoming && v.id != null

    /** Las listas de una cuenta sin usuario no saben por dónde ibas: eso está en su historial. */
    fun conAvance(l: List<Video>, vistos: List<VideoLocal>): List<Video> {
        val m = vistos.filter { !it.fuera }.associateBy { it.id }
        return l.map { v -> m[v.id]?.aVideo()?.let { v.copy(watched = it.watched, durationMs = if (v.durationMs > 0) v.durationMs else it.durationMs) } ?: v }
    }

    private val sesion = androidx.compose.runtime.mutableStateMapOf<Pair<String, String>, VideoLocal>()
    /** Lo visto en esta sesión con una cuenta de YouTube: una lista ya cargada trae el avance de antes. */
    fun anotar(cuenta: String, v: VideoLocal) { sesion[cuenta to v.id] = v }
    fun vistosDe(cuenta: String): List<VideoLocal> = sesion.filterKeys { it.first == cuenta }.values.toList()

    /**
     * El primero a medias (con la regla de [Enlaces.inicioPorVisto]: casi terminado es terminado). Si no hay, el que viene después del último
     * que terminaste. Null = desde el principio.
     */
    fun desde(l: List<Video>): Int? {
        val medias = l.indexOfFirst { Enlaces.inicioPorVisto(it.watched, it.durationMs, it.live) > 0 }
        if (medias >= 0) return medias
        val sigue = l.indexOfLast { it.watched >= 95 } + 1
        return sigue.takeIf { it in 1 until l.size }
    }

    /** [l] en otro orden; parte por uno distinto del primero, para que se note. */
    fun mezclar(l: List<Video>, azar: kotlin.random.Random = kotlin.random.Random.Default): List<Video> {
        val x = l.filter(::sirve).distinctBy { it.id }.take(TOPE)
        if (x.size < 2) return x
        val m = x.shuffled(azar)
        return if (m.first().id == x.first().id) m.drop(1) + m.first() else m
    }
}
