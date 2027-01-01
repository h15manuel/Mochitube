package com.mochi.tube.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.SubtituloAparte
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import com.liskovsoft.googlecommon.common.helpers.DefaultHeaders
import com.liskovsoft.mediaserviceinterfaces.data.MediaFormat
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo
import com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle
import com.mochi.sabr.DefaultSabrChunkSource
import com.mochi.sabr.GoogleVideoHosts
import com.mochi.sabr.SabrMediaSource
import com.mochi.sabr.manifest.SabrManifestParser
import java.io.IOException

/** Los videos que YouTube entrega solo en su formato nuevo (SABR): video y audio por el lector de `sabr/`, subtítulos aparte. */
@OptIn(UnstableApi::class)
internal object FuenteSabr {
    fun sirve(info: MediaItemFormatInfo): Boolean =
        info.containsSabrFormats() && GoogleVideoHosts.isTrusted(info.serverAbrStreamingUrl) && !info.videoPlaybackUstreamerConfig.isNullOrBlank()

    fun crear(info: MediaItemFormatInfo, item: MediaItem, sinHdr: Boolean): MediaSource? {
        val formatos = elegibles(info.adaptiveFormats.orEmpty(), sinHdr)
        if (formatos.none { it.mimeType?.startsWith("video") == true } || formatos.none { it.mimeType?.startsWith("audio") == true }) return null
        val manifiesto = SabrManifestParser()
            .setAudioNames { codigo, tipo -> Pistas.nombreIdioma(codigo) + Pistas.tipoAudio(tipo).first }
            .parse(Solo(info, formatos))
        // Un servidor que no contesta en 4 s se cambia por otro antes de que se acabe lo cargado (como SmartTube).
        val video = SabrMediaSource.Factory(DefaultSabrChunkSource.Factory(FuenteMedida.Fabrica(http(4_000))), null)
            .setLoadErrorHandlingPolicy(Errores).setMediaItem(item).createMediaSource(manifiesto)
        val subtitulos = info.subtitles.orEmpty().mapNotNull { subtitulo(it) }
        return if (subtitulos.isEmpty()) video else MergingMediaSource(video, *subtitulos.toTypedArray())
    }

    /** Sin HDR si la pantalla no lo da, y sin las copias de audio «retocadas» (volumen parejo, voz realzada) si está la normal. */
    internal fun elegibles(todos: List<MediaFormat>, sinHdr: Boolean): List<MediaFormat> {
        val f = if (sinHdr) todos.filter { it.iTag !in Pistas.itagsHdr } else todos
        val normales = f.filter { !it.isDrc && !it.isVb }
        return if (normales.any { it.mimeType?.startsWith("audio") == true }) normales else f
    }

    private fun deYoutube(url: String) = Uri.parse(url).let { u -> u.scheme == "https" && u.host.orEmpty().let { it == "youtube.com" || it.endsWith(".youtube.com") } }

    private fun subtitulo(s: MediaSubtitle): MediaSource? {
        val url = s.baseUrl?.takeIf { deYoutube(it) } ?: return null
        val codigo = s.languageCode?.takeIf { it.isNotBlank() } ?: return null
        val auto = s.vssId?.startsWith("a.") == true
        val formato = Format.Builder().setId(s.vssId).setSampleMimeType(s.mimeType).setLanguage(codigo)
            .setLabel(Pistas.nombreIdioma(codigo) + if (auto) " (automáticos)" else "").setRoleFlags(C.ROLE_FLAG_SUBTITLE).build()
        return if (SubtituloAparte.sirve(formato)) SubtituloAparte.crear(http(15_000), url, formato) else null
    }

    private fun http(esperaMs: Int) = DefaultHttpDataSource.Factory().setUserAgent(DefaultHeaders.APP_USER_AGENT)
        .setAllowCrossProtocolRedirects(false).setConnectTimeoutMs(8_000).setReadTimeoutMs(esperaMs)

    /** Solo «ya no existe» descarta una calidad: un rechazo de la sesión no se arregla cambiando de calidad. */
    private object Errores : DefaultLoadErrorHandlingPolicy() {
        override fun isEligibleForFallback(e: IOException) = e is HttpDataSource.InvalidResponseCodeException && (e.responseCode == 404 || e.responseCode == 410)
    }

    /** Los mismos datos del video con otra lista de formatos y sin subtítulos (van aparte). */
    private class Solo(info: MediaItemFormatInfo, private val formatos: List<MediaFormat>) : MediaItemFormatInfo by info {
        override fun getAdaptiveFormats(): List<MediaFormat> = formatos
        override fun getSubtitles(): List<MediaSubtitle>? = null
    }
}
