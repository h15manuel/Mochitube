package com.mochi.tube.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.LivePlaybackSpeedControl
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Control de velocidad de los directos. El de ExoPlayer (DefaultLivePlaybackSpeedControl) sube el objetivo solo por
 * «seguridad» según cuánto buffer vio: con pedazos de 5 s lo dejaba en 13–17 s aunque pidiéramos 5. Este respeta el
 * objetivo de Ajustes; lo único que lo frena es no quedarse nunca con menos de 1 s cargado (para no cortarse), y cada
 * corte lo aleja 1 s. Acelera o frena en proporción a lo lejos que está (10 % por segundo de diferencia, con tope).
 */
@OptIn(UnstableApi::class)
class ControlVivo : LivePlaybackSpeedControl {
    @Volatile private var ideal = C.TIME_UNSET
    @Volatile private var override = C.TIME_UNSET
    /** Lo que se sumó por cortes (1 s por corte, hasta 10 s); se guarda aparte para no perderlo al recalcular. */
    @Volatile private var castigo = 0L
    @Volatile private var min = 0.97f
    @Volatile private var max = 1.05f

    /**
     * El próximo «objetivo por salto» lo causa la app (el salto cerca del vivo al abrir): ExoPlayer toma cualquier salto
     * como «quiero quedarme a esta distancia» y fijaba el objetivo ahí (9,9 s en vez de 5). Ese no cuenta; los tuyos sí.
     */
    @Volatile private var ignorarHasta = 0L

    /** Lo llama la app justo antes de su salto: el objetivo que ExoPlayer saque de un salto en los próximos 2 s no cuenta. */
    fun ignorarProximoSalto() { ignorarHasta = android.os.SystemClock.elapsedRealtime() + 2_000 }

    /**
     * Cuánto buffer guardar siempre (µs). Con pedazos de 5 s, apurarse hasta 1 s de buffer cortaba cada ~80 s (el pedazo
     * siguiente llega de a 5 s): se guarda el 60 % de un pedazo, mínimo 1 s. Lo fija Reproductor al conocer el directo.
     */
    @Volatile var colchonUs = 1_000_000L

    private val objetivo: Long get() {
        val base = if (override != C.TIME_UNSET) override else ideal
        return if (base == C.TIME_UNSET) C.TIME_UNSET else base + castigo
    }

    /** Objetivo que se está siguiendo de verdad (ms), para las estadísticas. */
    val objetivoMs: Long get() = objetivo.let { if (it == C.TIME_UNSET) C.TIME_UNSET else it / 1000 }

    /** Directo nuevo (o reproductor nuevo): sin restos del anterior. */
    fun reiniciar() { override = C.TIME_UNSET; castigo = 0L; ignorarHasta = 0L; colchonUs = 1_000_000L }

    override fun setLiveConfiguration(c: MediaItem.LiveConfiguration) {
        ideal = if (c.targetOffsetMs != C.TIME_UNSET) Util.msToUs(c.targetOffsetMs) else C.TIME_UNSET
        min = if (c.minPlaybackSpeed != C.RATE_UNSET) c.minPlaybackSpeed else 0.97f
        max = if (c.maxPlaybackSpeed != C.RATE_UNSET) c.maxPlaybackSpeed else 1.05f
    }

    override fun setTargetLiveOffsetOverrideUs(us: Long) {
        // (Un aviso de «salto» de Android llega ANTES de que ExoPlayer lo procese: por eso una ventana de tiempo y no
        // «borrar la marca al saltar», que la borraba antes de usarla y el objetivo quedaba fijo en 13,4 s.)
        if (us != C.TIME_UNSET && android.os.SystemClock.elapsedRealtime() < ignorarHasta) { ignorarHasta = 0L; override = C.TIME_UNSET; return }
        override = us
    }

    override fun notifyRebuffer() { castigo = (castigo + 1_000_000).coerceAtMost(10_000_000) }

    override fun getAdjustedPlaybackSpeed(liveOffsetUs: Long, bufferedDurationUs: Long): Float {
        val obj = objetivo
        if (obj == C.TIME_UNSET) return 1f
        val t = maxOf(obj, liveOffsetUs - bufferedDurationUs + colchonUs) // nunca menos que el colchón de buffer
        val err = (liveOffsetUs - t) / 1e6f
        if (abs(err) < 0.3f) return 1f
        // En pasos de 0,01×: cambiar la velocidad en cada vuelta hacía reajustar el audio sin parar.
        return ((1f + 0.1f * err).coerceIn(min, max) * 100).roundToInt() / 100f
    }

    override fun getTargetLiveOffsetUs(): Long = objetivo
}
