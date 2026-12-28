package com.mochi.sabr.parser.misc;

import java.util.Locale;

/**
 * The reader's own log: short, and without what identifies a person or a session. The server's messages carry signed addresses,
 * cookies and tokens, so the detailed level says nothing and never formats its arguments.
 */
public final class Log {
    private static final String PREFIX = "MochiSabr";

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

    private static String format(String tag, String msg, Object... args) {
        return tag + ": " + (args.length == 0 ? msg : String.format(Locale.US, msg, args));
    }
}
