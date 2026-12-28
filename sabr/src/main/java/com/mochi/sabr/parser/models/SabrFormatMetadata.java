package com.mochi.sabr.parser.models;

import androidx.annotation.Nullable;
import androidx.media3.common.Format;
import androidx.media3.common.Metadata;

import java.util.Objects;

/** Carries what identifies a YouTube format (besides its itag) through track selection: Media3's Format has no room for it. */
public final class SabrFormatMetadata implements Metadata.Entry {
    @Nullable public final String xTags;
    @Nullable public final String audioTrackId;
    public final long lastModified;
    public final boolean isDrc;

    public SabrFormatMetadata(@Nullable String xTags, @Nullable String audioTrackId, long lastModified, boolean isDrc) {
        this.xTags = xTags;
        this.audioTrackId = audioTrackId;
        this.lastModified = lastModified;
        this.isDrc = isDrc;
    }

    @Nullable
    public static SabrFormatMetadata of(@Nullable Format format) {
        if (format == null || format.metadata == null) {
            return null;
        }

        for (int i = 0; i < format.metadata.length(); i++) {
            if (format.metadata.get(i) instanceof SabrFormatMetadata) {
                return (SabrFormatMetadata) format.metadata.get(i);
            }
        }

        return null;
    }

    /** Of the format, {@link Format#NO_VALUE} when YouTube doesn't tell it. */
    public static long lastModifiedOf(@Nullable Format format) {
        SabrFormatMetadata metadata = of(format);
        return metadata != null ? metadata.lastModified : Format.NO_VALUE;
    }

    @Override
    public boolean equals(@Nullable Object obj) {
        if (!(obj instanceof SabrFormatMetadata)) {
            return false;
        }
        SabrFormatMetadata other = (SabrFormatMetadata) obj;
        return Objects.equals(xTags, other.xTags) && Objects.equals(audioTrackId, other.audioTrackId)
                && lastModified == other.lastModified && isDrc == other.isDrc;
    }

    @Override
    public int hashCode() {
        return Objects.hash(xTags, audioTrackId, lastModified, isDrc);
    }
}
