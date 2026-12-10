package dev.mantlekeep.portal.bff.portal;

import dev.mantlekeep.portal.bff.apps.AppRegistry;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/**
 * Who may enter this portal, and which component views they may open. The same rules feed the nav
 * (what is shown) and the request check (what is served), so hiding and refusing never disagree.
 * A path no view names is the child's own to decide; the portal only requires that you may enter.
 * The rule is the groups AND, where a component registers {@code opens}, the child's own answer ({@link ChildOpens}):
 * a child can only narrow what the groups open, and a child that did not answer narrows nothing.
 */
@Service
public class PortalAccess {

    private final PortalManifest manifest;
    private final AppRegistry registry;

    public PortalAccess(PortalManifest manifest, AppRegistry registry) {
        this.manifest = manifest;
        this.registry = registry;
    }

    public PortalManifest manifest() {
        return manifest;
    }

    public boolean mayEnter(Collection<String> groups) {
        return Roles.allow(manifest.roles(), groups);
    }

    /** A request under {@code /apps/}: the most specific view(s) naming its path decide (any one suffices). */
    public boolean mayRequest(String path, Collection<String> groups) {
        return mayRequest(path, groups, ChildOpens.EVERYTHING);
    }

    /** The same, with what the children last answered this person: a page a child said no to is refused here. */
    public boolean mayRequest(String path, Collection<String> groups, ChildOpens opens) {
        if (!mayEnter(groups)) {
            return false;
        }
        int longest = -1;
        boolean allowed = true;
        for (PortalComponent component : manifest.components()) {
            for (PortalView view : component.views()) {
                String href = component.href(view);
                if (!isUnder(path, href) || href.length() < longest) {
                    continue;
                }
                boolean open = mayOpen(component, view, groups, opens);
                allowed = href.length() > longest ? open : allowed || open;
                longest = href.length();
            }
        }
        return allowed;
    }

    /** The nav for one person: entitled views of registered components only, flat and as the rail's tree. */
    public PortalNav nav(Collection<String> groups) {
        return nav(groups, new ScopeTree(), ChildOpens.EVERYTHING);
    }

    /** The nav with what the children answered this person: a page a child would refuse is not in it. */
    public PortalNav nav(Collection<String> groups, ChildOpens opens) {
        return nav(groups, new ScopeTree(), opens);
    }

    /** The same nav with the person's team scopes (their membership, read elsewhere) placed in the tree. */
    public PortalNav nav(Collection<String> groups, ScopeTree teamScopes) {
        return nav(groups, teamScopes, ChildOpens.EVERYTHING);
    }

    /** The nav with the person's team scopes and what the children answered them. */
    public PortalNav nav(Collection<String> groups, ScopeTree teamScopes, ChildOpens opens) {
        List<PortalNav.Component> components = new ArrayList<>();
        List<NavNode> nodes = List.of();
        if (mayEnter(groups)) {
            for (PortalComponent component : manifest.components()) {
                if (registry.find(component.appId()).isEmpty()) {
                    continue;
                }
                List<PortalNav.View> views = component.views().stream()
                        .filter(view -> mayOpen(component, view, groups, opens))
                        .map(view -> new PortalNav.View(view.label() == null ? component.label() : view.label(),
                                component.href(view)))
                        .toList();
                if (!views.isEmpty()) {
                    components.add(new PortalNav.Component(component.appId(), component.label(), views));
                }
            }
            // A copy: the manifest's scoped children are added to it, and the source's tree is kept per person.
            nodes = tree(groups, opens).nodes(teamScopes.copy());
        }
        return new PortalNav(new PortalNav.Portal(manifest.id(), manifest.label()), manifest.switchTo(), components,
                new PortalNav.Home(manifest.home().label(), manifest.home().path()), nodes, List.of());
    }

    /** Whether the person may open the component the team tree's rows lead to (so a derived tree may be shown). */
    public boolean mayOpenTeamApps(Collection<String> groups) {
        return mayOpenTeamApps(groups, ChildOpens.EVERYTHING);
    }

    public boolean mayOpenTeamApps(Collection<String> groups, ChildOpens opens) {
        PortalTeamApps teamApps = manifest.teamApps();
        return teamApps != null && mayEnter(groups) && tree(groups, opens).groupShown(teamApps);
    }

    /**
     * The app a page request opens, as the rail names it (the row's href), or empty when it opens no app: a registered
     * team app's pages (its root). A UI-only component's pages are the UI app's, which this BFF never sees: My apps'
     * row for an app ({@code ?scope=&app=}) is not recorded here.
     */
    public Optional<String> appOpenedBy(String path) {
        for (PortalComponent component : manifest.components()) {
            if (component.scope() != null && isUnder(path, component.rootHref())) {
                return Optional.of(component.rootHref());
            }
        }
        return Optional.empty();
    }

    /** The components whose child to ask about this person: registered, with {@code opens}, and opened by the groups. */
    public List<PortalComponent> componentsToAsk(Collection<String> groups) {
        if (!mayEnter(groups)) {
            return List.of();
        }
        return manifest.components().stream()
                .filter(component -> component.opens() != null && registry.find(component.appId()).isPresent())
                .filter(component -> component.views().stream().anyMatch(view -> mayOpen(component, view, groups, ChildOpens.EVERYTHING)))
                .toList();
    }

    private PortalNavTree tree(Collection<String> groups, ChildOpens opens) {
        return new PortalNavTree(manifest, registry, (component, view) -> mayOpen(component, view, groups, opens));
    }

    private boolean mayOpen(PortalComponent component, PortalView view, Collection<String> groups, ChildOpens opens) {
        return Roles.allow(component.roles(), groups) && Roles.allow(view.roles(), groups)
                && opens.opens(component.appId(), view.path());
    }

    /** {@code /apps/a/x} is under {@code /apps/a/x}, {@code /apps/a/} and {@code /apps/a}; never under {@code /apps/a/xy}. */
    private static boolean isUnder(String path, String href) {
        String base = href.endsWith("/") ? href.substring(0, href.length() - 1) : href;
        return path.equals(base) || path.startsWith(base + "/");
    }
}
