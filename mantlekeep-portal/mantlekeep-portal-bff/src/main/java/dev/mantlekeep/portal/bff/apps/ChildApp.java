package dev.mantlekeep.portal.bff.apps;

import java.net.URI;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * One child app the portal hosts at {@code /apps/<id>/} within it (the browser's
 * {@code /<portal>/apps/<id>/}), proxied to {@code upstream}. With {@code token}
 * set, the child receives a token for itself alone, issued as {@link ChildTokenSettings} says; without it
 * (the default, and every config written before child tokens), the child receives no token at all. {@code pathPrefix}
 * defaults to STRIP, so every config written before it routes as it did.
 *
 * <p>With {@code bundle} set, the child is a UI-ONLY COMPONENT over an existing API: its pages are a screen of the
 * portal's UI app ({@code /screens/<id>/}, from the bundle {@code portal-components/<bundle>/} packaged there), and
 * only {@code /apps/<id>/api/**} reaches the upstream through this BFF (as {@code /api/**}). The upstream's own pages
 * are never reachable through it.
 */
public record ChildApp(String id, String label, URI upstream, @Nullable ChildTokenSettings token,
        @Nullable PathPrefix pathPrefix, @Nullable String bundle) {

    private static final Pattern APP_ID = Pattern.compile("[a-z0-9][a-z0-9-]{0,62}");

    public ChildApp {
        Objects.requireNonNull(upstream, "child app upstream");
        if (id == null || !APP_ID.matcher(id).matches()) {
            throw new IllegalArgumentException("child app id must be lower-case letters, digits and dashes: " + id);
        }
        if (label == null || label.isBlank()) {
            label = id;
        }
        if (pathPrefix == null) {
            pathPrefix = PathPrefix.STRIP;
        }
        if (token != null) {
            token = token.forChild(id);
        }
        if (bundle != null && !APP_ID.matcher(bundle).matches()) {
            throw new IllegalArgumentException("child app " + id + ": a bundle names a leaf of portal-components/ "
                    + "(lower-case letters, digits and dashes): " + bundle);
        }
        if (bundle != null && pathPrefix == PathPrefix.KEEP) {
            throw new IllegalArgumentException("child app " + id + ": a UI-only component's API is always reached "
                    + "without /apps/" + id + " (path-prefix keep is for a child that serves its own pages)");
        }
    }

    /** The path within the portal (under {@code /<portal>} in the browser); the only way to reach the child. */
    public String route() {
        return "/apps/" + id + "/";
    }

    /** The token this child receives, if it receives one. */
    public Optional<ChildTokenSettings> tokenSettings() {
        return Optional.ofNullable(token);
    }

    /** The packaged UI bundle the BFF serves for this child, when it is a UI-only component. */
    public Optional<String> componentBundle() {
        return Optional.ofNullable(bundle);
    }
}
