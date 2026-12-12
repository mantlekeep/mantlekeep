package dev.mantlekeep.portal.bff.portal;

import dev.mantlekeep.portal.bff.apps.AppRegistry;
import java.util.ArrayList;
import java.util.Optional;
import java.util.List;
import java.util.function.BiPredicate;

/**
 * The rail's tree for one person: the home first; each product with its entitled views
 * and, nested under it, its instances; then the team-apps group. Built from the same role rules as the flat
 * {@code components[]}, so the two never disagree. Pure: the counts and the membership tree are folded in later
 * ({@code nav} package), as the person, by what the children answer.
 */
final class PortalNavTree {

    private final PortalManifest manifest;
    private final AppRegistry registry;
    private final BiPredicate<PortalComponent, PortalView> mayOpen;

    PortalNavTree(PortalManifest manifest, AppRegistry registry, BiPredicate<PortalComponent, PortalView> mayOpen) {
        this.manifest = manifest;
        this.registry = registry;
        this.mayOpen = mayOpen;
    }

    /** The tree without team nodes; scoped children already sit in {@code scopes} for the group to show. */
    List<NavNode> nodes(ScopeTree scopes) {
        List<NavNode> nodes = new ArrayList<>();
        nodes.add(NavNode.leaf("home", null, manifest.home().label(), homeGlyph(), manifest.home().path()));
        for (PortalComponent component : manifest.components()) {
            if (component.instanceOf() != null || component.scope() != null || isTheHome(component)) {
                continue;
            }
            product(component).ifPresent(nodes::add);
        }
        for (PortalComponent component : manifest.components()) {
            if (component.scope() != null && shown(component) && !entitledViews(component).isEmpty()) {
                scopes.app(component.scopePath(), NavNode.leaf("app", component.appId(), component.label(), null,
                        component.rootHref()).withScope(component.scope(), component.rootHref()));
            }
        }
        return withTeamTree(nodes, scopes);
    }

    /**
     * Places the team tree: under the home when the home IS the apps component (Alpha's My apps), else as the
     * group after the products (Beta). An empty tree adds nothing: never an empty folder.
     */
    List<NavNode> withTeamTree(List<NavNode> nodes, ScopeTree scopes) {
        PortalTeamApps teamApps = manifest.teamApps();
        if (teamApps == null || !groupShown(teamApps) || scopes.isEmpty() && !scopes.isUnknown()) {
            return nodes;
        }
        List<NavNode> teams = scopes.nodes(teamApps);
        int apps = scopes.appCount();
        int roots = scopes.rootCount();
        String appsWord = apps == 1 ? " app" : " apps";
        boolean underHome = manifest.component(teamApps.appsComponent()).map(this::isTheHome).orElse(false);
        List<NavNode> placed = new ArrayList<>(nodes);
        NavNode group = underHome ? placed.getFirst().withChildren(teams).withOpen(true)
                : NavNode.branch("group", null, teamApps.label(), teamApps.glyph(), teams);
        if (scopes.isUnknown()) {
            // The source did not answer: said so, as loudly as an alarm, never shown as "no teams".
            group = group.withCount(null, "your teams are unknown: the team directory did not answer", "unknown");
        } else if (underHome) {
            group = group.withCount(apps, apps + appsWord + " you may open", null);
        } else {
            group = group.withCount(apps, apps + appsWord + " in " + roots + (roots == 1 ? " team" : " teams"), null);
        }
        if (underHome) {
            placed.set(0, group);
        } else {
            placed.add(group);
        }
        return placed;
    }

    /** Whether the person may open the component a scope or app node leads to. */
    boolean groupShown(PortalTeamApps teamApps) {
        return manifest.component(teamApps.appsComponent())
                .map(component -> shown(component) && !entitledViews(component).isEmpty()).orElse(false);
    }

    private Optional<NavNode> product(PortalComponent component) {
        if (!shown(component)) {
            return Optional.empty();
        }
        List<NavNode> views = entitledViews(component);
        List<NavNode> instances = manifest.components().stream()
                .filter(other -> component.appId().equals(other.instanceOf()) && shown(other))
                .flatMap(other -> instance(other, component).stream()).toList();
        if (views.isEmpty() && instances.isEmpty()) {
            return Optional.empty();
        }
        String glyph = component.glyphOrInitial();
        if (views.size() == 1 && instances.isEmpty()) {
            return Optional.of(NavNode.leaf("product", component.appId(), component.label(), glyph, views.getFirst().href()));
        }
        List<NavNode> children = new ArrayList<>(views);
        children.addAll(instances);
        return Optional.of(NavNode.branch("product", component.appId(), component.label(), glyph, children));
    }

    private Optional<NavNode> instance(PortalComponent component, PortalComponent product) {
        List<NavNode> views = entitledViews(component);
        if (views.isEmpty()) {
            return Optional.empty();
        }
        String glyph = component.glyph() != null ? component.glyph() : product.glyphOrInitial();
        NavNode node = views.size() == 1
                ? NavNode.leaf("instance", component.appId(), component.label(), glyph, views.getFirst().href())
                : NavNode.branch("instance", component.appId(), component.label(), glyph, views);
        return Optional.of(node.withInstanceOf(product.label()));
    }

    private List<NavNode> entitledViews(PortalComponent component) {
        return component.views().stream().filter(view -> mayOpen.test(component, view))
                .map(view -> NavNode.leaf("view", null, view.label() == null ? component.label() : view.label(), null,
                        component.href(view)))
                .toList();
    }

    private boolean shown(PortalComponent component) {
        return registry.find(component.appId()).isPresent();
    }

    /** The component whose root is the portal's home is the home row, not a product row as well. */
    private boolean isTheHome(PortalComponent component) {
        return component.rootHref().equals(manifest.home().path());
    }

    private String homeGlyph() {
        return manifest.home().isShellPage() ? "◎" : manifest.teamApps() != null ? manifest.teamApps().glyph() : "◎";
    }
}
