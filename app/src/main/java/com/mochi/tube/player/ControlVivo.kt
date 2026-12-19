package com.mochi.tube.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.LivePlaybackSpeedControl
import kotlin.math.abs

/**
 * Control de velocidad de los directos. El de ExoPlayer (DefaultLivePlaybackSpeedControl) sube el objetivo solo por
 * «seguridad» según cuánto buffer vio: con pedazos de 5 s lo dejaba en 13–17 s aunque pidiéramos 5. Este respeta el
 * objetivo de Ajustes; lo único que lo frena es no quedarse nunca con menos de 1 s cargado (para no cortarse), y cada
 * corte lo aleja 1 s. Acelera o frena en proporción a lo lejos que está (10 % por segundo de diferencia, con tope).
 */
@OptIn(UnstableApi::class)
class ControlVivo : LivePlaybackSpeedControl {
    private var ideal = C.TIME_UNSET
    private var override = C.TIME_UNSET
    private var objetivo = C.TIME_UNSET
    private var min = 0.97f
    private var max = 1.05f

    override fun setLiveConfiguration(c: MediaItem.LiveConfiguration) {
        ideal = if (c.targetOffsetMs != C.TIME_UNSET) Util.msToUs(c.targetOffsetMs) else C.TIME_UNSET
        min = if (c.minPlaybackSpeed != C.RATE_UNSET) c.minPlaybackSpeed else 0.97f
        max = if (c.maxPlaybackSpeed != C.RATE_UNSET) c.maxPlaybackSpeed else 1.03f
        objetivo = if (override != C.TIME_UNSET) override else ideal
    }

    /**
     * El próximo «objetivo por salto» lo causa la app (el salto cerca del vivo al abrir): ExoPlayer toma cualquier salto
     * como «quiero quedarme a esta distancia» y fijaba el objetivo ahí (9,9 s en vez de 5). Ese no cuenta; los tuyos sí.
     */
    @Volatile var ignorarProximoSalto = false

    /** Objetivo que se está siguiendo de verdad (ms), para las estadísticas. */
    val objetivoMs: Long get() = objetivo.let { if (it == C.TIME_UNSET) C.TIME_UNSET else it / 1000 }

    override fun setTargetLiveOffsetOverrideUs(us: Long) {
        if (us != C.TIME_UNSET && ignorarProximoSalto) { ignorarProximoSalto = false; override = C.TIME_UNSET; objetivo = ideal; return }
        override = us
        objetivo = if (us != C.TIME_UNSET) us else ideal
    }

    override fun notifyRebuffer() { if (objetivo != C.TIME_UNSET) objetivo += 1_000_000 }

    override fun getAdjustedPlaybackSpeed(liveOffsetUs: Long, bufferedDurationUs: Long): Float {
        if (objetivo == C.TIME_UNSET) return 1f
        val t = maxOf(objetivo, liveOffsetUs - bufferedDurationUs + 1_000_000) // nunca menos de 1 s de buffer
        val err = (liveOffsetUs - t) / 1e6f
        return if (abs(err) < 0.3f) 1f else (1f + 0.1f * err).coerceIn(min, max)
    }

    override fun getTargetLiveOffsetUs(): Long = objetivo
}
