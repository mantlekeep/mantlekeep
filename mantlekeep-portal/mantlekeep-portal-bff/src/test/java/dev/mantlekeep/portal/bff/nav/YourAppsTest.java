package dev.mantlekeep.portal.bff.nav;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import dev.mantlekeep.portal.bff.MovableClock;
import dev.mantlekeep.portal.bff.apps.ChildApp;
import dev.mantlekeep.portal.bff.apps.ConfiguredAppRegistry;
import dev.mantlekeep.portal.bff.portal.NavNode;
import dev.mantlekeep.portal.bff.portal.PortalAccess;
import dev.mantlekeep.portal.bff.portal.PortalComponent;
import dev.mantlekeep.portal.bff.portal.PortalManifest;
import dev.mantlekeep.portal.bff.portal.PortalTeamApps;
import dev.mantlekeep.portal.bff.portal.ScopePath;
import dev.mantlekeep.portal.bff.portal.ScopeTree;
import dev.mantlekeep.portal.bff.portal.YourApp;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;

/**
 * "Your apps": the apps this person may open, one tap each, recent first, built from the rail's own app
 * rows; an open is remembered per person only while the app is theirs; nobody else's app ever appears.
 */
class YourAppsTest {

    private static final String DASH_STARTER = "Dash starter";
    private static final String NEXTJS_STARTER = "Next.js starter";
    private static final String TEAM_API = "payments / api";
    private static final PortalTeamApps TEAM_APPS = new PortalTeamApps("My apps", "▤", null, "apps", null);
    private static final String DASH = "/apps/dash-starter/";
    private static final String NEXTJS = "/apps/nextjs-starter/";
    private static final String API = "/apps/apps/?scope=payments&app=api";

    /** An in-memory RecentApps, newest first, five kept: what JdbcRecentApps does in Postgres. */
    static final class KeptInMemory implements RecentApps {
        final List<String[]> opens = new ArrayList<>();

        @Override
        public void opened(String person, String href) {
            opens.removeIf(open -> open[0].equals(person) && open[1].equals(href));
            opens.addFirst(new String[] {person, href});
        }

        @Override
        public List<String> recent(String person) {
            return opens.stream().filter(open -> open[0].equals(person)).map(open -> open[1]).limit(KEEP).toList();
        }
    }

    private final ConfiguredAppRegistry registry = new ConfiguredAppRegistry(List.of(
            new ChildApp("apps", "My apps", URI.create("http://127.0.0.1:1"), null, null, "apps"),
            new ChildApp("nextjs-starter", NEXTJS_STARTER, URI.create("http://127.0.0.1:2"), null, null, null),
            new ChildApp("dash-starter", DASH_STARTER, URI.create("http://127.0.0.1:3"), null, null, null)));
    private final PortalManifest manifest = new PortalManifest("alpha", "Alpha", List.of("Users"), null, List.of(
            new PortalComponent("apps", "My apps", List.of("Users"), null, "▤", null, null, null, null),
            new PortalComponent("nextjs-starter", NEXTJS_STARTER, List.of("app-nextjs", "Admins"), null, null, null, null,
                    "payments/cards", null),
            new PortalComponent("dash-starter", DASH_STARTER, List.of("app-dash", "Admins"), null, null, null, null,
                    "payments/ledger", null)), null, TEAM_APPS);
    private final PortalAccess portal = new PortalAccess(manifest, registry);
    private final MovableClock clock = new MovableClock(Instant.parse("2026-10-26T10:00:00Z"));
    private final ChildReader reader = mock(ChildReader.class);
    private final KeptInMemory recent = new KeptInMemory();
    private final PersonNav personNav = new PersonNav(portal, YourAppsTest::paymentsWithItsApi,
            new Summaries(manifest, registry, reader, clock), new ChildOpensReader(registry, reader, clock), recent, clock);

    /** The team directory's answer: the person is on payments, which runs one app it knows, api. */
    private static ScopeTree paymentsWithItsApi(Authentication person) {
        ScopeTree tree = new ScopeTree();
        tree.app(ScopePath.of("payments"), NavNode.leaf("app", null, "api", null, API));
        return tree;
    }

    private static Authentication person(String name, String... groups) {
        OidcIdToken token = OidcIdToken.withTokenValue("t").claim("sub", name).claim("preferred_username", name)
                .claim("groups", List.of(groups)).build();
        return new OAuth2AuthenticationToken(new DefaultOidcUser(List.of(new SimpleGrantedAuthority("OIDC_USER")), token,
                "preferred_username"), List.of(), "keycloak");
    }

    private List<String> labels(Authentication person) {
        return personNav.navFor(person).yourApps().stream().map(YourApp::label).toList();
    }

    @Test
    void theAppsThePersonMayOpenOneTapEachAnEstateAppNamedByItsTeam() {
        List<YourApp> apps = personNav.navFor(person("kate", "Users", "Admins")).yourApps();
        assertThat(apps).extracting(YourApp::label).containsExactly(NEXTJS_STARTER, DASH_STARTER, TEAM_API);
        assertThat(apps).extracting(YourApp::href).containsExactly(NEXTJS, DASH, API);
        assertThat(apps).noneMatch(YourApp::recent);
    }

    @Test
    void anAppThePersonMayNotOpenIsNeverThere() {
        assertThat(labels(person("team.cara", "Users"))).containsExactly(TEAM_API);
        assertThat(labels(person("quant.anna", "Users", "app-dash"))).containsExactly(DASH_STARTER, TEAM_API);
    }

    @Test
    void theAppOpenedLastComesFirstMarkedRecent() {
        Authentication kate = person("kate", "Users", "Admins");
        personNav.opened(kate, NEXTJS);
        personNav.opened(kate, DASH);
        List<YourApp> apps = personNav.navFor(kate).yourApps();
        assertThat(apps).extracting(YourApp::label).containsExactly(DASH_STARTER, NEXTJS_STARTER, TEAM_API);
        assertThat(apps).extracting(YourApp::recent).containsExactly(true, true, false);
        assertThat(personNav.navFor(kate).under("/alpha").yourApps().getFirst().href()).isEqualTo("/alpha" + DASH);
    }

    @Test
    void anOpenIsNotRecordedForAnAppThatIsNotThePersonsAndOnePersonsRecentIsNotAnothers() {
        personNav.opened(person("team.cara", "Users"), DASH);
        personNav.opened(person("team.cara", "Users"), "/apps/apps/?scope=risk&app=engine");
        assertThat(recent.opens).isEmpty();
        personNav.opened(person("kate", "Users", "Admins"), DASH);
        assertThat(personNav.navFor(person("quant.anna", "Users", "app-dash")).yourApps()).noneMatch(YourApp::recent);
    }

    @Test
    void theAppARequestOpensIsTheRowsHref() {
        assertThat(portal.appOpenedBy("/apps/dash-starter/")).contains(DASH);
        assertThat(portal.appOpenedBy("/apps/nextjs-starter")).as("Next.js drops the slash").contains(NEXTJS);
        assertThat(portal.appOpenedBy("/apps/deploys/")).as("a product, not an app").isEmpty();
        assertThat(portal.appOpenedBy("/screens/apps/")).as("My apps is the UI app's screen: this BFF never sees its page").isEmpty();
    }
}
