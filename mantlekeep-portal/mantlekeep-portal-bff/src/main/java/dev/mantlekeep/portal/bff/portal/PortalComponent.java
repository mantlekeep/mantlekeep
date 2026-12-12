package dev.mantlekeep.portal.bff.portal;

import java.util.List;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

/**
 * A component this portal shows: a child app ({@code appId}, registered under {@code mantlekeep.portal.apps})
 * and the views of it this portal opens. With no views listed, the portal opens the component's root.
 *
 * <p>Three optional placements in the rail's tree: {@code glyph}, one character
 * drawn beside the label (the first letter when none); {@code instanceOf}, naming the product this component is
 * another deployment of (nested under it, "instance" said in words; its views inherited when none are listed);
 * {@code scope}, the team scope a registered team app belongs to (an app leaf under that team, never a product).
 * {@code summary} is the child's path for the counts the badges and the home fold ({@code GET …/summary}).
 * {@code opens} is the child's path that answers, as the person, which of its pages they may open
 * ({@code {"open": true|false, "views": {"/approvals": false}, "why": "…"}}):
 * the portal then shows and serves only those, never a page the child would refuse. Without it, the group rule alone.
 * {@code bundle} marks a UI-only component: its pages are a screen of the portal's UI app at {@code /screens/<id>/}
 * (never this BFF's), and only its API is at {@code /apps/<id>/api/**}.
 */
public record PortalComponent(String appId, String label, List<String> roles, List<PortalView> views,
        @Nullable String glyph, @Nullable String summary, @Nullable String instanceOf, @Nullable String scope,
        @Nullable String opens, boolean bundle) {

    private static final Pattern SAFE_PATH = Pattern.compile("/(?:[A-Za-z0-9._~-]+/)*[A-Za-z0-9._~-]*");
    /** How every refusal of a component's config starts: "component <app id> ...". */
    static final String REFUSAL_PREFIX = "component ";

    /** A child app's component: its pages are the child's own, behind this BFF at {@code /apps/<id>/}. */
    public PortalComponent(String appId, String label, List<String> roles, List<PortalView> views,
            @Nullable String glyph, @Nullable String summary, @Nullable String instanceOf, @Nullable String scope,
            @Nullable String opens) {
        this(appId, label, roles, views, glyph, summary, instanceOf, scope, opens, false);
    }

    @ConstructorBinding
    public PortalComponent {
        if (appId == null || appId.isBlank()) {
            throw new IllegalArgumentException("a portal component names the child app it opens (appId)");
        }
        appId = appId.strip();
        label = label == null || label.isBlank() ? appId : label.strip();
        roles = Roles.normalise(roles);
        instanceOf = instanceOf == null || instanceOf.isBlank() ? null : instanceOf.strip();
        // An instance with no views of its own inherits its product's (PortalManifest fills them in).
        boolean inherits = instanceOf != null && (views == null || views.isEmpty());
        views = inherits ? List.of()
                : views == null || views.isEmpty() ? List.of(new PortalView(label, "/", List.of())) : List.copyOf(views);
        glyph = glyph == null || glyph.isBlank() ? null : glyph.strip();
        if (glyph != null && glyph.codePointCount(0, glyph.length()) != 1) {
            throw new IllegalArgumentException(REFUSAL_PREFIX + appId + ": a glyph is one character, not " + glyph);
        }
        summary = childPath(appId, "summary", summary);
        opens = childPath(appId, "opens", opens);
        scope = scope == null || scope.isBlank() ? null : ScopePath.of(scope).path();
        if (instanceOf != null && scope != null) {
            throw new IllegalArgumentException(REFUSAL_PREFIX + appId + " is either an instance of a product or a team's app, not both");
        }
        if (instanceOf != null && instanceOf.equals(appId)) {
            throw new IllegalArgumentException(REFUSAL_PREFIX + appId + " cannot be an instance of itself");
        }
    }

    /** A path the BFF reads on the child as the person: absent, or a plain path under the child, never anywhere else. */
    private static @Nullable String childPath(String appId, String what, @Nullable String path) {
        String stripped = path == null || path.isBlank() ? null : path.strip();
        if (stripped != null && (!SAFE_PATH.matcher(stripped).matches() || stripped.contains("/../"))) {
            throw new IllegalArgumentException(REFUSAL_PREFIX + appId + ": " + what + " is a plain path under the child: " + stripped);
        }
        return stripped;
    }

    /** The browser path of one of this component's views. */
    String href(PortalView view) {
        return pagesRoot() + view.path();
    }

    /** The browser path of the component's root: where a one-view product, an app leaf or a crumb opens. */
    String rootHref() {
        return pagesRoot() + "/";
    }

    /** Where this component's pages are, without a trailing slash: the UI app's screen, or the child behind the BFF. */
    public String pagesRoot() {
        return (bundle ? "/screens/" : "/apps/") + appId;
    }

    /** True while an instance lists no views of its own (before the manifest fills in its product's). */
    boolean inheritsViews() {
        return instanceOf != null && views.isEmpty();
    }

    /** This component with {@code inherited} as its views: an instance given its product's pages. */
    PortalComponent withViews(List<PortalView> inherited) {
        return new PortalComponent(appId, label, roles, inherited, glyph, summary, instanceOf, scope, opens, bundle);
    }

    /** The team scope this component belongs to, parsed; null for a product or an instance. */
    @Nullable ScopePath scopePath() {
        return scope == null ? null : ScopePath.of(scope);
    }

    /** The one character the rail draws beside the label: the glyph, or the label's first letter. */
    String glyphOrInitial() {
        return glyph != null ? glyph : label.substring(0, label.offsetByCodePoints(0, 1)).toUpperCase(java.util.Locale.ROOT);
    }
}
