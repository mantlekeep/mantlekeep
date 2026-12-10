package dev.mantlekeep.portal.bff.nav;

import dev.mantlekeep.portal.bff.portal.ChildOpens;
import dev.mantlekeep.portal.bff.portal.NavNode;
import dev.mantlekeep.portal.bff.portal.PersonRoles;
import dev.mantlekeep.portal.bff.portal.PortalAccess;
import dev.mantlekeep.portal.bff.portal.PortalComponent;
import dev.mantlekeep.portal.bff.portal.PortalNav;
import dev.mantlekeep.portal.bff.portal.YourApp;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;

/**
 * The nav and the home for ONE person: the portal's role-filtered tree ({@link PortalAccess}), the team tree from
 * their membership ({@link TeamAppsSource}) and the counts from the children ({@link Summaries}), all read as the
 * person, and what each child opens to them ({@link ChildOpensReader}): a page a child would refuse is never in it,
 * and a child that did not answer keeps its pages, marked unknown. Reads only and governs nothing, so it is not a
 * Manager. Built by {@link NavConfiguration}.
 */
public class PersonNav {

    private static final List<String> LOUDEST_FIRST = List.of("critical", "unknown", "warn", "ok");

    private final PortalAccess portal;
    private final TeamAppsSource teamApps;
    private final Summaries summaries;
    private final ChildOpensReader childOpens;
    private final RecentApps recentApps;
    private final Clock clock;

    public PersonNav(PortalAccess portal, TeamAppsSource teamApps, Summaries summaries, ChildOpensReader childOpens,
            RecentApps recentApps, Clock clock) {
        this.portal = portal;
        this.teamApps = teamApps;
        this.summaries = summaries;
        this.childOpens = childOpens;
        this.recentApps = recentApps;
        this.clock = clock;
    }

    public PortalNav navFor(Authentication person) {
        Set<String> roles = PersonRoles.of(person);
        ChildOpens opens = opensFor(person, roles);
        PortalNav bare = portal.nav(roles, opens);
        if (bare.nodes().isEmpty()) {
            return bare;
        }
        PortalNav nav = portal.mayOpenTeamApps(roles, opens) ? portal.nav(roles, teamApps.scopesFor(person), opens) : bare;
        List<NavNode> counted = NavCounts.fold(nav.nodes(), summaries.read(person, shownAppIds(nav)));
        List<NavNode> nodes = silentMarked(counted, opens);
        return nav.withNodes(nodes).withYourApps(yourApps(nodes, recentApps.recent(person.getName())));
    }

    /**
     * The person opened {@code href}: kept as recent only while it is one of their apps right now, so a
     * typed address, or an app they may no longer open, is never recorded.
     */
    public void opened(Authentication person, String href) {
        boolean theirs = navFor(person).yourApps().stream().anyMatch(app -> app.href().equals(href));
        if (theirs) {
            recentApps.opened(person.getName(), href);
        }
    }

    /**
     * "Your apps": the tree's own app rows (so the same rules decide), each once, the recently opened first (newest
     * first), then the registered apps (the ones with a page of their own), then the apps
     * the team directory knows, each in the tree's order. An app the team directory knows reads "team / app"; a registered one its label.
     */
    static List<YourApp> yourApps(List<NavNode> nodes, List<String> recent) {
        Map<String, YourApp> registered = new LinkedHashMap<>();
        Map<String, YourApp> known = new LinkedHashMap<>();
        collectApps(nodes, null, registered, known);
        Map<String, YourApp> apps = new LinkedHashMap<>(registered);
        known.forEach(apps::putIfAbsent);
        List<YourApp> rows = new ArrayList<>();
        recent.stream().filter(apps::containsKey).distinct().forEach(href -> {
            YourApp app = apps.remove(href);
            rows.add(new YourApp(app.label(), app.href(), app.scope(), true));
        });
        rows.addAll(apps.values());
        return rows;
    }

    /**
     * Every app row once, by href, in the tree's order, the registered ones (an app id: a page of their own) apart from
     * the ones only the team directory knows; {@code team} is the scope row it sits under, if any.
     */
    private static void collectApps(List<NavNode> nodes, @Nullable String team, Map<String, YourApp> registered,
            Map<String, YourApp> known) {
        for (NavNode node : nodes) {
            String scope = node.scope() != null ? node.scope() : team;
            if ("app".equals(node.kind()) && node.href() != null) {
                if (node.appId() != null) {
                    registered.putIfAbsent(node.href(), new YourApp(node.label(), node.href(), scope, false));
                } else {
                    String label = scope != null ? scope + " / " + node.label() : node.label();
                    known.putIfAbsent(node.href(), new YourApp(label, node.href(), scope, false));
                }
            }
            collectApps(node.children(), "scope".equals(node.kind()) ? node.scope() : scope, registered, known);
        }
    }

    public HomeView homeFor(Authentication person) {
        Set<String> roles = PersonRoles.of(person);
        PortalNav nav = portal.nav(roles, opensFor(person, roles));
        Map<String, Optional<ChildSummary>> read = summaries.read(person, shownAppIds(nav));
        List<HomeView.Item> items = new ArrayList<>();
        List<HomeView.Unknown> unknown = new ArrayList<>();
        for (PortalNav.Component component : nav.components()) {
            Optional<ChildSummary> answer = read.get(component.appId());
            String where = whereLabel(component.appId(), component.label());
            if (answer == null) {
                unknown.add(new HomeView.Unknown(component.appId(), component.label(), where + " has no summary yet: unknown, not quiet"));
            } else if (answer.isEmpty()) {
                unknown.add(new HomeView.Unknown(component.appId(), component.label(), where + " did not answer: unknown, not quiet"));
            } else {
                for (ChildSummary.Item item : answer.get().items()) {
                    String href = item.href() == null ? null : portal.manifest().component(component.appId())
                            .map(PortalComponent::pagesRoot).orElse("/apps/" + component.appId()) + item.href();
                    items.add(new HomeView.Item(item.state(), item.words(), new HomeView.Where(where, href), item.since()));
                }
            }
        }
        items.sort(Comparator.comparingInt(item -> loudness(item.state())));
        return new HomeView(clock.instant(), items, unknown);
    }

    /** "Reports" for a product; "Reports / payments" for an instance: the crumb path a row points into. */
    private String whereLabel(String appId, String label) {
        return portal.manifest().component(appId).map(PortalComponent::instanceOf)
                .flatMap(parent -> portal.manifest().component(parent)).map(product -> product.label() + " / " + label)
                .orElse(label);
    }

    private ChildOpens opensFor(Authentication person, Set<String> roles) {
        return childOpens.read(person, portal.componentsToAsk(roles));
    }

    /** A child that did not say what the person may open keeps its pages, said in words: unknown, not refused. */
    private static List<NavNode> silentMarked(List<NavNode> nodes, ChildOpens opens) {
        return nodes.stream().map(node -> {
            NavNode marked = node.withChildren(silentMarked(node.children(), opens));
            boolean silent = node.appId() != null && opens.silent(node.appId()) && node.tone() == null
                    && !"view".equals(node.kind());
            return silent ? marked.withCount(null, node.label() + " did not answer: unknown, not refused", "unknown") : marked;
        }).toList();
    }

    private static Set<String> shownAppIds(PortalNav nav) {
        Set<String> shown = new LinkedHashSet<>();
        nav.components().forEach(component -> shown.add(component.appId()));
        return shown;
    }

    private static int loudness(String state) {
        int at = LOUDEST_FIRST.indexOf(state);
        return at < 0 ? LOUDEST_FIRST.indexOf("unknown") : at;
    }

    /** Whether a node anywhere in the tree carries attention (for tests and the status line's count). */
    static boolean anyAttention(List<NavNode> nodes) {
        return nodes.stream().anyMatch(NavNode::carriesAttention);
    }
}
