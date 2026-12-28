package androidx.media3.exoplayer.source;

import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DataSource;
import androidx.media3.extractor.Extractor;
import androidx.media3.extractor.ExtractorsFactory;
import androidx.media3.extractor.text.DefaultSubtitleParserFactory;
import androidx.media3.extractor.text.SubtitleExtractor;
import androidx.media3.extractor.text.SubtitleParser;

/**
 * Un subtítulo en su propio archivo, que se baja recién cuando lo eliges (como DefaultMediaSourceFactory de Media3). Está en este
 * paquete porque esa carga perezosa solo se puede pedir desde aquí; si una versión nueva de Media3 la cambia, deja de compilar.
 */
@UnstableApi
public final class SubtituloAparte {
    private SubtituloAparte() {
    }

    public static MediaSource crear(DataSource.Factory datos, String url, Format formato) {
        SubtitleParser.Factory lectores = new DefaultSubtitleParserFactory();
        ExtractorsFactory extractores = () -> new Extractor[] {new SubtitleExtractor(lectores.create(formato), /* format= */ null)};
        Format listo = formato.buildUpon()
                .setSampleMimeType(MimeTypes.APPLICATION_MEDIA3_CUES)
                .setCodecs(formato.sampleMimeType)
                .setCueReplacementBehavior(lectores.getCueReplacementBehavior(formato))
                .build();
        return new ProgressiveMediaSource.Factory(datos, extractores)
                .enableLazyLoadingWithSingleTrack(SubtitleExtractor.TRACK_ID, listo)
                .createMediaSource(MediaItem.fromUri(url));
    }

    public static boolean sirve(Format formato) {
        return new DefaultSubtitleParserFactory().supportsFormat(formato);
    }
}
