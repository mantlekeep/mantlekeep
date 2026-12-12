package dev.mantlekeep.portal.bff.portal;

import java.util.Locale;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

/**
 * The one "Team apps" declaration of a portal ({@code mantlekeep.portal.manifest.team-apps}): its nodes are derived per
 * person from their membership (the team directory's answer as the person), never written in YAML. {@code appsComponent}
 * is the component a scope or app node opens ({@code ?scope=…&app=…}); it must be one of the manifest's.
 * {@code openRoots}: which team rows start open — {@code attention} (those carrying a count with a tone), {@code all}
 * or {@code none}.
 */
public record PortalTeamApps(String label, String glyph, String source, String appsComponent, String openRoots,
        @Nullable String appsPath) {

    private static final Set<String> OPEN_ROOTS = Set.of("attention", "all", "none");

    /** A team-apps block as a portal file writes it: where the apps component's pages are is resolved by the manifest. */
    public PortalTeamApps(String label, String glyph, String source, String appsComponent, String openRoots) {
        this(label, glyph, source, appsComponent, openRoots, null);
    }

    @ConstructorBinding
    public PortalTeamApps {
        label = label == null || label.isBlank() ? "Team apps" : label.strip();
        glyph = glyph == null || glyph.isBlank() ? "▤" : glyph.strip();
        source = source == null || source.isBlank() ? "membership" : source.strip().toLowerCase(Locale.ROOT);
        if (!source.equals("membership")) {
            throw new IllegalArgumentException("team-apps.source is membership (the only source today), not " + source);
        }
        if (appsComponent == null || appsComponent.isBlank()) {
            throw new IllegalArgumentException("team-apps names the component a scope or app opens (apps-component)");
        }
        appsComponent = appsComponent.strip();
        openRoots = openRoots == null || openRoots.isBlank() ? "attention" : openRoots.strip().toLowerCase(Locale.ROOT);
        if (!OPEN_ROOTS.contains(openRoots)) {
            throw new IllegalArgumentException("team-apps.open-roots is attention, all or none, not " + openRoots);
        }
    }

    /** The browser path that opens one scope, or one app under it, in the apps component. */
    public String href(String scope, @Nullable String app) {
        String query = "?scope=" + scope + (app == null ? "" : "&app=" + app);
        return (appsPath == null ? "/apps/" + appsComponent + "/" : appsPath) + query;
    }

    /** This declaration with the apps component's page path (its root, with a trailing slash) resolved by the manifest. */
    PortalTeamApps pagesAt(String rootHref) {
        return new PortalTeamApps(label, glyph, source, appsComponent, openRoots, rootHref);
    }
}
