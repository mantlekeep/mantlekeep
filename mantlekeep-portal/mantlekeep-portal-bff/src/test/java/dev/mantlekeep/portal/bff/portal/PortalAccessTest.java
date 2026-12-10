package dev.mantlekeep.portal.bff.portal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.mantlekeep.portal.bff.apps.ChildApp;
import dev.mantlekeep.portal.bff.apps.ConfiguredAppRegistry;
import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The portal's rules: what a person is shown and what they are served come from one place. */
class PortalAccessTest {

    private static final List<String> USERS = List.of("Users");
    private static final List<String> ADMINS = List.of("Users", "Admins");

    static PortalComponent component(String appId, String label, List<String> roles, List<PortalView> views) {
        return new PortalComponent(appId, label, roles, views, null, null, null, null, null);
    }

    static ChildApp child(String id, int port) {
        return new ChildApp(id, id, URI.create("http://127.0.0.1:" + port), null, null, null);
    }

    private final PortalAccess alpha = new PortalAccess(
            new PortalManifest("alpha", "Alpha", List.of("Users"), new PortalLink("Beta", "http://127.0.0.1:28110/"),
                    List.of(component("deploys", "Deploys", List.of(), List.of(
                                    new PortalView("Runs", "/", List.of()),
                                    new PortalView("Approvals", "/approvals", List.of("Admins")))),
                            component("policy", "Policy", List.of("Admins"), null)), null, null),
            new ConfiguredAppRegistry(List.of(child("deploys", 28094), child("stub", 38200))));

    @Test
    void onlyTheGroupsTheManifestNamesEnterThePortal() {
        assertThat(alpha.mayEnter(USERS)).isTrue();
        assertThat(alpha.mayEnter(List.of("Admins"))).isFalse();
        assertThat(alpha.mayEnter(List.of())).isFalse();
    }

    @Test
    void theMostSpecificViewDecidesAChildPath() {
        assertThat(alpha.mayRequest("/apps/deploys/", USERS)).isTrue();
        assertThat(alpha.mayRequest("/apps/deploys/runs/r-1", USERS)).isTrue();
        assertThat(alpha.mayRequest("/apps/deploys/approvals", USERS)).isFalse();
        assertThat(alpha.mayRequest("/apps/deploys/approvals/", USERS)).isFalse();
        assertThat(alpha.mayRequest("/apps/deploys/approvals/r-1", USERS)).isFalse();
        assertThat(alpha.mayRequest("/apps/deploys/approvals", ADMINS)).isTrue();
        assertThat(alpha.mayRequest("/apps/deploys/approvalsx", USERS)).as("not a prefix match").isTrue();
    }

    @Test
    void aComponentsOwnRolesGuardEveryPathOfIt() {
        assertThat(alpha.mayRequest("/apps/policy", USERS)).isFalse();
        assertThat(alpha.mayRequest("/apps/policy/rules", USERS)).isFalse();
        assertThat(alpha.mayRequest("/apps/policy/rules", ADMINS)).isTrue();
    }

    @Test
    void aPathNoViewNamesIsTheChildsToDecideButStillNeedsThePortal() {
        assertThat(alpha.mayRequest("/apps/stub/anything", USERS)).isTrue();
        assertThat(alpha.mayRequest("/apps/stub/anything", List.of("Admins"))).isFalse();
    }

    @Test
    void theNavShowsOnlyEntitledViewsOfRegisteredComponents() {
        PortalNav users = alpha.nav(USERS);
        assertThat(users.portal()).isEqualTo(new PortalNav.Portal("alpha", "Alpha"));
        assertThat(users.components()).containsExactly(new PortalNav.Component("deploys", "Deploys",
                List.of(new PortalNav.View("Runs", "/apps/deploys/"))));

        assertThat(alpha.nav(ADMINS).components()).as("policy is not registered, so it is not shown")
                .containsExactly(new PortalNav.Component("deploys", "Deploys", List.of(
                        new PortalNav.View("Runs", "/apps/deploys/"),
                        new PortalNav.View("Approvals", "/apps/deploys/approvals"))));
        assertThat(alpha.nav(List.of("Admins")).components()).as("outside the portal: nothing").isEmpty();
        assertThat(alpha.nav(List.of("Admins")).nodes()).as("outside the portal: no tree either").isEmpty();
    }

    @Test
    void theTreeStartsWithTheHomeAndMakesAOneViewProductOneLink() {
        List<NavNode> nodes = alpha.nav(USERS).nodes();
        assertThat(nodes).extracting(NavNode::kind).containsExactly("home", "product");
        assertThat(nodes.getFirst().href()).isEqualTo("/");
        assertThat(nodes.getFirst().label()).isEqualTo("Overview");
        NavNode deploys = nodes.get(1);
        assertThat(deploys.href()).as("one entitled view: the product IS the link").isEqualTo("/apps/deploys/");
        assertThat(deploys.children()).isEmpty();
        assertThat(deploys.glyph()).as("no glyph configured: the first letter").isEqualTo("D");

        NavNode forAdmins = alpha.nav(ADMINS).nodes().get(1);
        assertThat(forAdmins.href()).as("two views: a disclosure, not a link").isNull();
        assertThat(forAdmins.children()).extracting(NavNode::label).containsExactly("Runs", "Approvals");
        assertThat(forAdmins.children()).extracting(NavNode::kind).containsOnly("view");
    }

    @Test
    void aViewPathThatClimbsOutOfItsComponentIsRefusedAtStart() {
        assertThatThrownBy(() -> new PortalView("x", "/../stub", List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PortalView("x", "approvals", List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PortalView("x", "/a?b", List.of())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aSwitchLinkIsHttpOnlyAndBlankMeansNone() {
        assertThatThrownBy(() -> new PortalLink("x", "javascript:alert(1)")).isInstanceOf(IllegalArgumentException.class);
        assertThat(new PortalManifest("alpha", null, List.of("Users"), new PortalLink("Beta", ""), null, null, null)
                .switchTo()).isNull();
    }

    @Test
    void aPortalThatNamesNoGroupIsRefusedAtStartNeverOpenToEveryoneSignedIn() {
        for (List<String> nobody : java.util.Arrays.<List<String>>asList(null, List.of(), List.of(" ", ""))) {
            assertThatThrownBy(() -> new PortalManifest("beta", "Beta", nobody, null, null, null, null))
                    .as(String.valueOf(nobody)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("MANTLEKEEP_BFF_PORTAL_ROLES").hasMessageContaining("beta");
        }
    }

    @Test
    void anOldNavWithoutATreeStillReads() {
        PortalNav old = new PortalNav(new PortalNav.Portal("alpha", "Alpha"), null, null, null, null, null);
        assertThat(old.nodes()).isEmpty();
        assertThat(old.home()).isEqualTo(new PortalNav.Home("Overview", "/"));
        assertThat(new NavNode(null, null, null, null, null, null, null, null, null, null, null, false, null).kind()).isEqualTo("view");
    }
}
