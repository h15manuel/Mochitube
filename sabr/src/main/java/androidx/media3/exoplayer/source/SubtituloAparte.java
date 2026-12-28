package androidx.media3.exoplayer.source;

import android.net.Uri;
import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.Consumer;
import androidx.media3.common.util.Log;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.TransferListener;
import androidx.media3.extractor.Extractor;
import androidx.media3.extractor.ExtractorsFactory;
import androidx.media3.extractor.text.CuesWithTiming;
import androidx.media3.extractor.text.DefaultSubtitleParserFactory;
import androidx.media3.extractor.text.SubtitleExtractor;
import androidx.media3.extractor.text.SubtitleParser;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.SocketTimeoutException;
import java.util.List;
import java.util.Map;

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
        ExtractorsFactory extractores = () -> new Extractor[] {new SubtitleExtractor(new SinTumbar(lectores.create(formato)), /* format= */ null)};
        Format listo = formato.buildUpon()
                .setSampleMimeType(MimeTypes.APPLICATION_MEDIA3_CUES)
                .setCodecs(formato.sampleMimeType)
                .setCueReplacementBehavior(lectores.getCueReplacementBehavior(formato))
                .build();
        return new ProgressiveMediaSource.Factory(() -> new VacioSiFalla(datos.createDataSource()), extractores)
                .enableLazyLoadingWithSingleTrack(SubtitleExtractor.TRACK_ID, listo)
                .createMediaSource(MediaItem.fromUri(url));
    }

    public static boolean sirve(Format formato) {
        return new DefaultSubtitleParserFactory().supportsFormat(formato);
    }

    /** Un subtítulo que no llega queda vacío: su error, tal cual, detendría también el video. */
    private static final class VacioSiFalla implements DataSource {
        private final DataSource datos;
        private boolean fallo;

        VacioSiFalla(DataSource datos) {
            this.datos = datos;
        }

        @Override
        public long open(DataSpec pedido) throws IOException {
            fallo = false;
            try {
                return datos.open(pedido);
            } catch (InterruptedIOException e) {
                if (!(e instanceof SocketTimeoutException)) throw e; // se canceló
                return vacio();
            } catch (IOException e) {
                return vacio();
            }
        }

        private long vacio() {
            fallo = true;
            Log.w("MochiSabr", "Subtítulo: no llegó");
            return 0;
        }

        @Override
        public int read(byte[] donde, int desde, int cuanto) throws IOException {
            if (fallo) return C.RESULT_END_OF_INPUT;
            try {
                return datos.read(donde, desde, cuanto);
            } catch (InterruptedIOException e) {
                if (!(e instanceof SocketTimeoutException)) throw e;
            } catch (IOException e) {
                // se queda con lo que alcanzó a llegar
            }
            fallo = true;
            return C.RESULT_END_OF_INPUT;
        }

        @Override
        public void addTransferListener(TransferListener oyente) {
            datos.addTransferListener(oyente);
        }

        @Nullable
        @Override
        public Uri getUri() {
            return datos.getUri();
        }

        @Override
        public Map<String, List<String>> getResponseHeaders() {
            return datos.getResponseHeaders();
        }

        @Override
        public void close() throws IOException {
            datos.close();
        }
    }

    /** Lo mismo con un archivo vacío, cortado o que no se entiende. */
    private static final class SinTumbar implements SubtitleParser {
        private final SubtitleParser lector;

        SinTumbar(SubtitleParser lector) {
            this.lector = lector;
        }

        @Override
        public void parse(byte[] datos, int desde, int largo, OutputOptions opciones, Consumer<CuesWithTiming> salida) {
            if (largo <= 0) return;
            try {
                lector.parse(datos, desde, largo, opciones, salida);
            } catch (RuntimeException e) {
                Log.w("MochiSabr", "Subtítulo: no se entendió");
            }
        }

        @Override
        public void reset() {
            lector.reset();
        }

        @Override
        public int getCueReplacementBehavior() {
            return lector.getCueReplacementBehavior();
        }
    }
}
