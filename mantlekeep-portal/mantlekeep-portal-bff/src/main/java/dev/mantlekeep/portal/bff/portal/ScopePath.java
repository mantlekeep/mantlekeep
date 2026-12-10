package dev.mantlekeep.portal.bff.portal;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * A team scope path as the team directory spells it ({@code payments/cards}): one to eight lower-case segments, covered
 * segment-wise ({@code payments} covers {@code payments/cards}, never {@code payments-risk}). The same rule the
 * team directory and My apps apply, so a scope in a portal manifest and a
 * scope in a membership nest the same way.
 */
public record ScopePath(List<String> segments) {

    static final int MAX_SEGMENTS = 8;
    private static final Pattern SEGMENT = Pattern.compile("[a-z0-9][a-z0-9-]{0,62}");

    public ScopePath {
        if (segments == null || segments.isEmpty() || segments.size() > MAX_SEGMENTS) {
            throw new IllegalArgumentException("a scope path is 1 to " + MAX_SEGMENTS + " segments: " + segments);
        }
        for (String segment : segments) {
            if (!SEGMENT.matcher(segment).matches()) {
                throw new IllegalArgumentException("a scope segment is lower-case letters, digits and dashes: " + segment);
            }
        }
        segments = List.copyOf(segments);
    }

    /** Parses {@code "Payments//cards"} as {@code payments/cards}: lower-cased, empty segments dropped. */
    public static ScopePath of(String path) {
        List<String> segments = java.util.Arrays.stream(String.valueOf(path).toLowerCase(Locale.ROOT).split("/"))
                .map(String::strip).filter(segment -> !segment.isEmpty()).toList();
        return new ScopePath(segments);
    }

    /** The path as written: {@code payments/cards}. */
    public String path() {
        return String.join("/", segments);
    }

    /** The last segment: the name a rail row shows. */
    public String name() {
        return segments.getLast();
    }

    public int depth() {
        return segments.size();
    }

    /** The enclosing scope, or null for a root. */
    public ScopePath parent() {
        return depth() == 1 ? null : new ScopePath(segments.subList(0, depth() - 1));
    }

    /** Whether this scope encloses {@code other} (or is it). */
    public boolean covers(ScopePath other) {
        return other.depth() >= depth() && other.segments.subList(0, depth()).equals(segments);
    }
}
