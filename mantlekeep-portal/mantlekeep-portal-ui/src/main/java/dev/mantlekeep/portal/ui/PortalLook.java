package dev.mantlekeep.portal.ui;

import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * What a portal's UI app knows about the portal ({@code mantlekeep.portal.ui}): its name, where its root leads, the
 * origin sign-out ends at, and the lowest API contract it works with. Never who may enter: that is the BFF's.
 *
 * @param label          the portal's name, said in the refusal and sign-out pages ("not open to you in Alpha")
 * @param homePath       where the root leads: {@code /} (the shell's own Overview) or a screen, {@code /screens/<id>/}
 * @param signOutOrigin  the origin the BFF sends the browser to when it signs out (the identity provider's), which
 *                       the pages' form-action must allow; blank when sign-out stays on this origin
 * @param needsContract  the lowest contract number of the BFF's API this UI works with
 */
@ConfigurationProperties("mantlekeep.portal.ui")
public record PortalLook(String label, String homePath, @Nullable String signOutOrigin, int needsContract) {

    /** The contract number every UI library release needs at least. */
    public static final int LIBRARY_NEEDS_CONTRACT = 1;

    private static final Pattern SAFE_PATH = Pattern.compile("/(?:[A-Za-z0-9._~-]+/)*[A-Za-z0-9._~-]*");
    private static final Pattern ORIGIN = Pattern.compile("https?://[A-Za-z0-9.\\-\\[\\]:]+");

    public PortalLook {
        label = label == null || label.isBlank() ? "this portal" : label.strip();
        homePath = homePath == null || homePath.isBlank() ? "/" : homePath.strip();
        if (!SAFE_PATH.matcher(homePath).matches() || homePath.contains("/../")) {
            throw new IllegalArgumentException("a portal home is a plain path within the portal: " + homePath);
        }
        signOutOrigin = signOutOrigin == null || signOutOrigin.isBlank() ? null : signOutOrigin.strip();
        if (signOutOrigin != null && !ORIGIN.matcher(signOutOrigin).matches()) {
            throw new IllegalArgumentException("mantlekeep.portal.ui.sign-out-origin is an origin (scheme, host, port), not "
                    + signOutOrigin);
        }
        needsContract = Math.max(needsContract, LIBRARY_NEEDS_CONTRACT);
    }

    /** True when the root is the shell's own page rather than a screen's. */
    public boolean homeIsShellPage() {
        return homePath.equals("/");
    }
}
