package crystallize.util;

import arc.util.Log;

public final class CrystLog {
    private static final String PREFIX = "[Crystallize] ";

    private CrystLog() {}

    public static void info(String text, Object... args) {
        Log.info(PREFIX + text, args);
    }

    public static void debug(String text, Object... args) {
        Log.debug(PREFIX + text, args);
    }

    public static void warn(String text, Object... args) {
        Log.warn(PREFIX + text, args);
    }

    public static void err(String text, Throwable error) {
        Log.err(PREFIX + text, error);
    }
}