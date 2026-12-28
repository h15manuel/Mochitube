package com.mochi.sabr.parser.misc;

import androidx.annotation.Nullable;
import androidx.media3.common.PlaybackException;
import androidx.media3.datasource.HttpDataSource;

import java.util.Locale;

/**
 * The reader's own log: short, and without what identifies a person or a session. The server's messages carry signed addresses,
 * cookies and tokens, so the detailed level says nothing and never formats its arguments.
 */
public final class Log {
    private static final String PREFIX = "MochiSabr";
    private static final int MAX_CAUSES = 6;

    private Log() {
    }

    public static void d(String tag, String msg, Object... args) {
        // Off on purpose
    }

    public static void w(String tag, String msg, Object... args) {
        android.util.Log.w(PREFIX, format(tag, msg, args));
    }

    public static void e(String tag, String msg, Object... args) {
        android.util.Log.e(PREFIX, format(tag, msg, args));
    }

    /**
     * What failed, without the messages: a connection's error names the server and the addresses of both ends, and a malformed one
     * the whole signed address.
     */
    public static String why(@Nullable Throwable e) {
        StringBuilder result = new StringBuilder();

        for (int depth = 0; e != null && depth < MAX_CAUSES; e = e.getCause(), depth++) {
            result.append(depth > 0 ? " < " : "").append(e.getClass().getSimpleName());

            if (e instanceof PlaybackException) {
                result.append(' ').append(((PlaybackException) e).getErrorCodeName());
            } else if (e instanceof HttpDataSource.InvalidResponseCodeException) {
                result.append(" HTTP ").append(((HttpDataSource.InvalidResponseCodeException) e).responseCode);
            }
        }

        return result.length() > 0 ? result.toString() : "?";
    }

    private static String format(String tag, String msg, Object... args) {
        return tag + ": " + (args.length == 0 ? msg : String.format(Locale.US, msg, args));
    }
}
