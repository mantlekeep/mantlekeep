package dev.mantlekeep.portal.bff.security;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Where sign-in may send a person back to: a path under THIS portal, never another origin (the open-redirect guard).
 * The shell passes the page it was on as {@code to}; anything that is not a plain path of the portal is refused, in
 * the form it arrives and in the form a browser or a server would read it after one percent-decoding
 * ({@code %2F%2Felsewhere} is {@code //elsewhere}).
 */
final class ReturnPath {

    private static final int LONGEST = 2000;

    private ReturnPath() {}

    /**
     * The path to come back to, as given, when it is under {@code portalPath} ("" for a portal at the origin's root,
     * else the edge's subpath, e.g. {@code /alpha}); empty when it is not.
     */
    static Optional<String> under(@Nullable String to, String portalPath) {
        if (to == null || to.isEmpty() || to.length() > LONGEST || !plain(to) || !plain(decoded(to))) {
            return Optional.empty();
        }
        String path = to.split("[?#]", 2)[0];
        String root = portalPath.endsWith("/") ? portalPath.substring(0, portalPath.length() - 1) : portalPath;
        boolean inPortal = root.isEmpty() || path.equals(root) || path.startsWith(root + "/");
        return inPortal ? Optional.of(to) : Optional.empty();
    }

    /** A path that begins with ONE slash, names no other host, climbs nowhere and holds no control or space character. */
    private static boolean plain(String text) {
        String path = text.split("[?#]", 2)[0];
        // Only the path can change the origin: a URL in the query string is just a query.
        if (!text.startsWith("/") || text.startsWith("//") || path.contains("\\") || path.contains("://")) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            if (Character.isISOControl(text.charAt(i)) || Character.isWhitespace(text.charAt(i))) {
                return false;
            }
        }
        for (String segment : path.split("/")) {
            if (segment.equals("..") || segment.equals(".")) {
                return false;
            }
        }
        return true;
    }

    private static String decoded(String text) {
        try {
            return URLDecoder.decode(text.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException malformed) {
            return "//";
        }
    }
}
