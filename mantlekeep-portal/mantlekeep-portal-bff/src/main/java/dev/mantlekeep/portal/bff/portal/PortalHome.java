package dev.mantlekeep.portal.bff.portal;

import java.util.regex.Pattern;

/**
 * The portal's home: the first rail item and where the wordmark and the first crumb lead. One portal: Overview at
 * {@code /} (the shell's own page); another: My apps at {@code /screens/apps/} (a screen of the UI app). A path
 * other than {@code /} makes the portal's root a redirect to it.
 */
public record PortalHome(String label, String path) {

    private static final Pattern SAFE_PATH = Pattern.compile("/(?:[A-Za-z0-9._~-]+/)*[A-Za-z0-9._~-]*");

    public static final PortalHome OVERVIEW = new PortalHome("Overview", "/");

    public PortalHome {
        label = label == null || label.isBlank() ? "Overview" : label.strip();
        path = path == null || path.isBlank() ? "/" : path.strip();
        if (!SAFE_PATH.matcher(path).matches() || path.contains("/../")) {
            throw new IllegalArgumentException("a portal home is a plain path within the portal: " + path);
        }
    }

    /** True when the home is the shell's own page rather than a component's. */
    public boolean isShellPage() {
        return path.equals("/");
    }
}
