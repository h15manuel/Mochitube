package com.mochi.sabr.parser.adapter;

import androidx.media3.extractor.Extractor;
import androidx.media3.extractor.ExtractorInput;
import androidx.media3.extractor.ExtractorOutput;
import androidx.media3.extractor.PositionHolder;
import androidx.media3.extractor.mkv.MatroskaExtractor;
import androidx.media3.extractor.text.SubtitleParser;
import com.mochi.sabr.parser.SabrStream;
import com.mochi.sabr.parser.exceptions.SabrReloadPlayerError;
import com.mochi.sabr.parser.exceptions.PoTokenError;
import com.mochi.sabr.parser.exceptions.SabrBackoffError;
import com.mochi.sabr.parser.exceptions.SabrProtocolError;
import com.mochi.sabr.parser.misc.SabrExtractorInput;
import com.mochi.sabr.parser.misc.Log;

import java.io.IOException;

/** Reads a SABR response with Media3's MatroskaExtractor, which can't be extended (its read method is final in the WebM one). */
public class SabrMatroskaAdapter implements Extractor {
    private static final String TAG = SabrMatroskaAdapter.class.getSimpleName();
    private final Extractor extractor;
    private final SabrStream sabrStream;
    private final SabrExtractorInput extractorInput;

    public SabrMatroskaAdapter(SabrStream sabrStream) {
        this.extractor = new MatroskaExtractor(SubtitleParser.Factory.UNSUPPORTED,
                MatroskaExtractor.FLAG_DISABLE_SEEK_FOR_CUES | MatroskaExtractor.FLAG_EMIT_RAW_SUBTITLE_DATA);
        this.sabrStream = sabrStream;
        this.extractorInput = new SabrExtractorInput(sabrStream, true); // a live WebM segment is a whole WebM file
    }

    @Override
    public boolean sniff(ExtractorInput input) throws IOException {
        return extractor.sniff(input);
    }

    @Override
    public void init(ExtractorOutput output) {
        extractor.init(output);
    }

    @Override
    public void seek(long position, long timeUs) {
        extractor.seek(position, timeUs);
    }

    @Override
    public void release() {
        extractor.release();
    }

    @Override
    public int read(ExtractorInput input, PositionHolder seekPosition)
            throws IOException {
        int result = RESULT_END_OF_INPUT;

        try {
            extractorInput.init(input);
            result = extractor.read(extractorInput, seekPosition);
        } catch (SabrReloadPlayerError | SabrBackoffError | PoTokenError | SabrProtocolError e) {
            // Swallowed below, a SabrProtocolError ended the chunk as if it had loaded, empty, and the app never heard of it
            Log.e(TAG, "Propagating SABR control signal: %s", e.getMessage());
            throw e;
        } catch (Exception e) {
            Log.e(TAG, "User doing seek? %s: %s", e.getClass().getSimpleName(), e.getMessage());

            IOException connectionError = SabrStream.getConnectionError(e);

            if (connectionError != null) {
                // FIX: the connection broke in the middle of the response. A media network that stalls is left as after a
                // failed load (see DefaultSabrChunkSource.onChunkLoadCompleted).
                sabrStream.setResponseError(connectionError);
            }
        } finally {
            if (result != RESULT_CONTINUE) {
                Log.d(TAG, "MatroskaAdapter: disposing, result=%s", result);
                extractorInput.dispose();
            }
        }

        return result;
    }
}
