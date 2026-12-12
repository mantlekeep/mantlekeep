package dev.mantlekeep.portal.bff.portal;

import static dev.mantlekeep.portal.bff.portal.PortalAccessTest.child;
import static dev.mantlekeep.portal.bff.portal.PortalAccessTest.component;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.mantlekeep.portal.bff.apps.ConfiguredAppRegistry;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The rail's tree: instances nest under their product, scoped children under their
 * team, the home holds Alpha's team tree, and every node is role-filtered on the server.
 */
class PortalNavTreeTest {

    private static final String REPO_LABEL = "MANTLE repo";
    private static final String ALL_RUNS = "All runs";
    private static final List<String> ADMINS = List.of("Admins");
    private static final List<String> GATEKEEPERS = List.of("Admins", "deploys-approver");

    private static final PortalComponent DEPLOYS = new PortalComponent("deploys", "Deploys", List.of(), List.of(
            new PortalView("Approvals", "/approvals", List.of("deploys-approver")),
            new PortalView(ALL_RUNS, "/", List.of()),
            new PortalView("Flow", "/flow", List.of())), "▶", "/summary", null, null, null);
    private static final PortalComponent SOURCE_REPO = new PortalComponent("mantle-repo", REPO_LABEL, List.of("Admins"),
            List.of(new PortalView("Runs", "/", List.of())), null, null, "deploys", null, null);
    private static final PortalComponent ESTATE = new PortalComponent("estate", "Estate", List.of("Admins"), null, "■", null, null, null, null);
    private static final PortalComponent CARDS_WEB = new PortalComponent("nextjs-starter", "cards-web", List.of("app-nextjs", "Admins"),
            null, null, null, null, "payments/cards", null);
    private static final PortalTeamApps TEAM_APPS = new PortalTeamApps("Team apps", "▤", null, "estate", null);

    private final PortalAccess beta = new PortalAccess(
            new PortalManifest("beta", "Beta", List.of("Admins"), null,
                    List.of(DEPLOYS, SOURCE_REPO, ESTATE, CARDS_WEB), new PortalHome("Overview", "/"), TEAM_APPS),
            new ConfiguredAppRegistry(List.of(child("deploys", 1), child("mantle-repo", 2), child("estate", 3), child("nextjs-starter", 4))));

    @Test
    void anInstanceNestsUnderItsProductWithTheProductsGlyphAndTheWordInstance() {
        NavNode deploys = beta.nav(GATEKEEPERS).nodes().get(1);
        assertThat(deploys.kind()).isEqualTo("product");
        assertThat(deploys.children()).extracting(NavNode::label).containsExactly("Approvals", ALL_RUNS, "Flow", REPO_LABEL);
        NavNode repo = deploys.children().getLast();
        assertThat(repo.kind()).isEqualTo("instance");
        assertThat(repo.instanceOf()).isEqualTo("Deploys");
        assertThat(repo.glyph()).isEqualTo("▶");
        assertThat(repo.href()).as("one view: the instance is the link").isEqualTo("/apps/mantle-repo/");
        assertThat(beta.nav(GATEKEEPERS).nodes()).extracting(NavNode::label)
                .as("the instance is NOT a second product").containsExactly("Overview", "Deploys", "Estate", "Team apps");
    }

    @Test
    void anAuditorGetsNoApprovalsNodeAndNoCount() {
        NavNode deploys = beta.nav(ADMINS).nodes().get(1);
        assertThat(deploys.children()).extracting(NavNode::label).containsExactly(ALL_RUNS, "Flow", REPO_LABEL);
        assertThat(deploys.count()).isNull();
        assertThat(beta.nav(ADMINS).components()).extracting(PortalNav.Component::appId)
                .as("the flat list is unchanged for an old client, instance included")
                .containsExactly("deploys", "mantle-repo", "estate", "nextjs-starter");
    }

    @Test
    void aScopedChildIsAnAppLeafUnderItsTeamNeverAProduct() {
        List<NavNode> nodes = beta.nav(ADMINS).nodes();
        NavNode group = nodes.getLast();
        assertThat(group.kind()).isEqualTo("group");
        assertThat(group.countWords()).isEqualTo("1 app in 1 team");
        NavNode payments = group.children().getFirst();
        assertThat(payments.kind()).isEqualTo("scope");
        assertThat(payments.label()).as("a root nobody is a member of is named by its whole path").isEqualTo("payments/cards");
        assertThat(payments.href()).isEqualTo("/apps/estate/?scope=payments/cards");
        assertThat(payments.countWords()).isEqualTo("1 app under payments/cards");
        NavNode app = payments.children().getFirst();
        assertThat(app.kind()).isEqualTo("app");
        assertThat(app.opens()).isEqualTo("/apps/nextjs-starter/");
        assertThat(app.href()).as("a registered app opens itself").isEqualTo("/apps/nextjs-starter/");
    }

    @Test
    void aMembershipTreeNestsSubScopesUnderTheTeamAndDropsEmptyScopes() {
        ScopeTree scopes = new ScopeTree();
        scopes.scope(ScopePath.of("payments"));
        scopes.scope(ScopePath.of("retail"));
        scopes.app(ScopePath.of("payments"), NavNode.leaf("app", null, "payments-api", null, "/apps/estate/?scope=payments&app=payments-api"));
        scopes.app(ScopePath.of("payments/ledger"), NavNode.leaf("app", null, "ledger-api", null, "/apps/estate/?scope=payments/ledger&app=ledger-api"));
        List<NavNode> nodes = beta.nav(ADMINS, scopes).nodes();
        NavNode group = nodes.getLast();
        assertThat(group.countWords()).isEqualTo("3 apps in 1 team");
        assertThat(group.children()).extracting(NavNode::label).as("retail has nothing under it").containsExactly("payments");
        NavNode payments = group.children().getFirst();
        assertThat(payments.children()).extracting(NavNode::label).containsExactly("payments-api", "cards", "ledger");
        assertThat(payments.children().get(1).children()).extracting(NavNode::label).containsExactly("cards-web");
        assertThat(payments.children().get(2).countWords()).isEqualTo("1 app under payments/ledger");
    }

    @Test
    void alphasHomeIsMyAppsAndHoldsTheTeamTree() {
        PortalComponent apps = component("apps", "My apps", List.of("Users"), null);
        PortalAccess alpha = new PortalAccess(new PortalManifest("alpha", "Alpha", List.of("Users"), null,
                List.of(DEPLOYS, apps), new PortalHome("My apps", "/apps/apps/"),
                new PortalTeamApps(null, null, null, "apps", null)),
                new ConfiguredAppRegistry(List.of(child("deploys", 1), child("apps", 2))));
        ScopeTree scopes = new ScopeTree();
        scopes.app(ScopePath.of("payments"), NavNode.leaf("app", null, "payments-api", null, "/apps/apps/?scope=payments&app=payments-api"));
        List<NavNode> nodes = alpha.nav(List.of("Users"), scopes).nodes();
        assertThat(nodes).extracting(NavNode::label).as("My apps is the home, not a product as well").containsExactly("My apps", "Deploys");
        NavNode home = nodes.getFirst();
        assertThat(home.kind()).isEqualTo("home");
        assertThat(home.href()).isEqualTo("/apps/apps/");
        assertThat(home.open()).isTrue();
        assertThat(home.countWords()).isEqualTo("1 app you may open");
        assertThat(home.children()).extracting(NavNode::label).containsExactly("payments");
        assertThat(alpha.nav(List.of("Users")).nodes().getFirst().children()).as("no membership: no empty folder").isEmpty();
    }

    @Test
    void aMembershipTreeIsNotGrownByTheNavsBuiltFromIt() {
        // The source keeps one tree per person for a while; every page asks for the nav. Seen in a real run: each
        // scoped starter listed once more per request.
        ScopeTree scopes = new ScopeTree();
        scopes.app(ScopePath.of("payments"), NavNode.leaf("app", null, "payments-api", null, "/apps/estate/?scope=payments&app=payments-api"));
        NavNode first = beta.nav(ADMINS, scopes).nodes().getLast();
        NavNode second = beta.nav(ADMINS, scopes).nodes().getLast();
        assertThat(second.countWords()).isEqualTo(first.countWords()).isEqualTo("2 apps in 1 team");
        assertThat(scopes.appCount()).as("the source's own tree is untouched").isEqualTo(1);
    }

    @Test
    void anUnknownInstanceOfOrScopeTargetRefusesTheStart() {
        PortalComponent typo = new PortalComponent("mantle-repo", REPO_LABEL, List.of(), null, null, null, "deplys", null, null);
        assertThatThrownBy(() -> new PortalManifest("beta", null, null, null, List.of(DEPLOYS, typo), null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("deplys");
        assertThatThrownBy(() -> new PortalManifest("beta", null, null, null, List.of(DEPLOYS, CARDS_WEB), null, null))
                .as("a scope needs the team-apps block").isInstanceOf(IllegalArgumentException.class).hasMessageContaining("team-apps");
        assertThatThrownBy(() -> new PortalManifest("beta", null, null, null, List.of(DEPLOYS), null,
                new PortalTeamApps(null, null, null, "estate", null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("estate");
        assertThatThrownBy(() -> new PortalComponent("x", "X", null, null, "▶▶", null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("one character");
    }

    @Test
    void anInstanceWithNoViewsInheritsItsProductsViewsAndTheirRoleRules() {
        PortalComponent plain = new PortalComponent("mantle-repo", REPO_LABEL, List.of(), null, null, null, "deploys", null, null);
        PortalAccess portal = new PortalAccess(new PortalManifest("beta", null, List.of("Admins"), null,
                List.of(DEPLOYS, plain), null, null), new ConfiguredAppRegistry(List.of(child("deploys", 1), child("mantle-repo", 2))));
        NavNode repo = portal.nav(ADMINS).nodes().get(1).children().getLast();
        assertThat(repo.children()).extracting(NavNode::label).containsExactly(ALL_RUNS, "Flow");
        assertThat(portal.mayRequest("/apps/mantle-repo/approvals", ADMINS)).as("the inherited rule guards the path").isFalse();
        assertThat(portal.mayRequest("/apps/mantle-repo/approvals", GATEKEEPERS)).isTrue();
    }

    @Test
    void underAnEdgesSubpathEveryPathInTheTreeMoves() {
        PortalNav moved = beta.nav(ADMINS).under("/beta");
        assertThat(moved.home().href()).isEqualTo("/beta/");
        assertThat(moved.nodes().getFirst().href()).isEqualTo("/beta/");
        NavNode repo = moved.nodes().get(1).children().getLast();
        assertThat(repo.href()).isEqualTo("/beta/apps/mantle-repo/");
        NavNode app = moved.nodes().getLast().children().getFirst().children().getFirst();
        assertThat(app.opens()).isEqualTo("/beta/apps/nextjs-starter/");
    }
}
