package dev.mantlekeep.portal.bff.logging;

import java.util.regex.Pattern;

/** A value that came from a person or a remote answer, made safe to write into one log line (no forged lines). */
public final class LogText {

    private static final Pattern LINE_BREAKS_AND_TABS = Pattern.compile("[\\r\\n\\t]");

    private LogText() {
    }

    /** The value with every line break and tab replaced by "_"; null reads as "null". */
    public static String of(Object value) {
        return LINE_BREAKS_AND_TABS.matcher(String.valueOf(value)).replaceAll("_");
    }
}
