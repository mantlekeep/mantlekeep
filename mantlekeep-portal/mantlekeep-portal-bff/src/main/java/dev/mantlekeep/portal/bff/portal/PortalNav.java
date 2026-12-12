package dev.mantlekeep.portal.bff.portal;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What the browser may see of this portal for one person: names and paths only, never a role rule.
 * {@code nodes} is the rail's tree; {@code components} is the flat list a client
 * written before it still reads (additive: both describe the same entitlements). {@code yourApps} is the tree's own
 * app rows, one tap each, the person's recent ones first: never an app the tree does not hold.
 */
public record PortalNav(Portal portal, @Nullable PortalLink switchTo, List<Component> components, Home home,
        List<NavNode> nodes, List<YourApp> yourApps) {

    public PortalNav {
        components = components == null ? List.of() : List.copyOf(components);
        home = home == null ? new Home(PortalHome.OVERVIEW.label(), PortalHome.OVERVIEW.path()) : home;
        nodes = nodes == null ? List.of() : List.copyOf(nodes);
        yourApps = yourApps == null ? List.of() : List.copyOf(yourApps);
    }

    /** The same nav for a portal reached under {@code contextPath} (an edge's subpath, "" when direct). */
    public PortalNav under(String contextPath) {
        if (contextPath.isEmpty()) {
            return this;
        }
        List<Component> moved = components.stream()
                .map(component -> new Component(component.appId(), component.label(), component.views().stream()
                        .map(view -> new View(view.label(), contextPath + view.href())).toList()))
                .toList();
        return new PortalNav(portal, switchTo, moved, new Home(home.label(), contextPath + home.href()),
                nodes.stream().map(node -> node.under(contextPath)).toList(),
                yourApps.stream().map(app -> app.under(contextPath)).toList());
    }

    /** This nav with its tree replaced (counts folded in, team nodes added): the entitlements are unchanged. */
    public PortalNav withNodes(List<NavNode> replaced) {
        return new PortalNav(portal, switchTo, components, home, replaced, yourApps);
    }

    /** This nav with its "Your apps" rows (taken from its own tree). */
    public PortalNav withYourApps(List<YourApp> apps) {
        return new PortalNav(portal, switchTo, components, home, nodes, apps);
    }

    public record Portal(String id, String label) {}

    public record Home(String label, String href) {}

    public record Component(String appId, String label, List<View> views) {
        public Component {
            views = views == null ? List.of() : List.copyOf(views);
        }
    }

    public record View(String label, String href) {}
}
