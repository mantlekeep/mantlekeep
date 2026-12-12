package dev.mantlekeep.portal.bff.nav;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.mantlekeep.portal.bff.MovableClock;
import dev.mantlekeep.portal.bff.apps.ChildApp;
import dev.mantlekeep.portal.bff.apps.ConfiguredAppRegistry;
import dev.mantlekeep.portal.bff.portal.NavNode;
import dev.mantlekeep.portal.bff.portal.PortalAccess;
import dev.mantlekeep.portal.bff.portal.PortalComponent;
import dev.mantlekeep.portal.bff.portal.PortalManifest;
import dev.mantlekeep.portal.bff.portal.PortalNav;
import dev.mantlekeep.portal.bff.portal.PortalView;
import dev.mantlekeep.portal.bff.portal.ScopeTree;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * The counts folded into the tree and the home's rows: a child that answered gives a badge WITH words, one that did
 * not is unknown (never left out), one with no summary is said so on the home; attention opens its ancestors.
 */
class PersonNavTest {

    private static final String SUMMARY = """
            {"waiting":2,"attention":1,"items":[
              {"state":"warn","words":"RUN-0003 failed","href":"/runs/RUN-0003","since":"2026-10-25T09:00:00Z"},
              {"state":"critical","words":"RUN-0007 waits for an approver","href":"/approvals"}]}""";

    private final ChildApp deploys = new ChildApp("deploys", "Deploys", URI.create("http://127.0.0.1:1"), null, null, null);
    private final ChildApp repo = new ChildApp("mantle-repo", "MANTLE repo", URI.create("http://127.0.0.1:2"), null, null, null);
    private final ChildApp estate = new ChildApp("estate", "Estate", URI.create("http://127.0.0.1:3"), null, null, "estate");
    private final PortalManifest manifest = new PortalManifest("beta", "Beta", List.of("Admins"), null, List.of(
            new PortalComponent("deploys", "Deploys", List.of(), List.of(
                    new PortalView("Approvals", "/approvals", List.of("deploys-approver")),
                    new PortalView("All runs", "/", List.of())), "▶", "/api/sdlc/summary", null, null, null),
            new PortalComponent("mantle-repo", "MANTLE repo", List.of(), List.of(new PortalView("Runs", "/", List.of())),
                    null, "/api/sdlc/summary", "deploys", null, null),
            new PortalComponent("estate", "Estate", List.of(), null, "■", null, null, null, null)), null, null);
    private final PortalAccess portal = new PortalAccess(manifest, new ConfiguredAppRegistry(List.of(deploys, repo, estate)));
    private final ChildReader reader = mock(ChildReader.class);
    private final MovableClock clock = new MovableClock(Instant.parse("2026-10-25T10:00:00Z"));
    private final PersonNav personNav = new PersonNav(portal, person -> new ScopeTree(),
            new Summaries(manifest, new ConfiguredAppRegistry(List.of(deploys, repo, estate)), reader, clock),
            new ChildOpensReader(new ConfiguredAppRegistry(List.of(deploys, repo, estate)), reader, clock), RecentApps.NONE, clock);

    private static Authentication gatekeeper() {
        OidcIdToken token = OidcIdToken.withTokenValue("t").claim("sub", "kate.gate").claim("preferred_username", "kate.gate")
                .claim("groups", List.of("Admins")).claim("roles", List.of("deploys-approver")).build();
        return new OAuth2AuthenticationToken(new DefaultOidcUser(List.of(new SimpleGrantedAuthority("OIDC_USER")), token,
                "preferred_username"), List.of(), "keycloak");
    }

    @Test
    void aChildThatAnsweredGivesItsProductABadgeWithWordsAndOpensTheProductsAncestors() {
        when(reader.read(eq(deploys), eq("/api/sdlc/summary"), any())).thenReturn(Optional.of(SUMMARY));
        when(reader.read(eq(repo), eq("/api/sdlc/summary"), any())).thenReturn(Optional.empty());
        PortalNav nav = personNav.navFor(gatekeeper());
        NavNode deploysNode = nav.nodes().get(1);
        assertThat(deploysNode.count()).isEqualTo(2);
        assertThat(deploysNode.countWords()).isEqualTo("2 waiting for you now");
        assertThat(deploysNode.tone()).isEqualTo("critical");
        NavNode repoNode = deploysNode.children().getLast();
        assertThat(repoNode.count()).isNull();
        assertThat(repoNode.tone()).as("asked and silent: unknown, as loud as an alarm").isEqualTo("unknown");
        assertThat(repoNode.countWords()).isEqualTo("MANTLE repo did not answer: unknown, not quiet");
        assertThat(deploysNode.open()).as("an unknown instance beneath is attention: the product opens").isTrue();
        assertThat(nav.nodes().get(2).tone()).as("Estate declares no summary: no badge, no claim").isNull();
    }

    @Test
    void theHomeListsEveryItemLoudestFirstAndNamesWhatCouldNotBeCounted() {
        when(reader.read(eq(deploys), eq("/api/sdlc/summary"), any())).thenReturn(Optional.of(SUMMARY));
        when(reader.read(eq(repo), eq("/api/sdlc/summary"), any())).thenReturn(Optional.empty());
        HomeView home = personNav.homeFor(gatekeeper());
        assertThat(home.asOf()).isEqualTo(clock.instant());
        assertThat(home.items()).extracting(HomeView.Item::state).containsExactly("critical", "warn");
        assertThat(home.items().getFirst().where()).isEqualTo(new HomeView.Where("Deploys", "/apps/deploys/approvals"));
        assertThat(home.items().getLast().since()).isEqualTo("2026-10-25T09:00:00Z");
        assertThat(home.unknown()).extracting(HomeView.Unknown::words).containsExactly(
                "Deploys / MANTLE repo did not answer: unknown, not quiet",
                "Estate has no summary yet: unknown, not quiet");
        assertThat(home.under("/beta").items().getFirst().where().href()).isEqualTo("/beta/apps/deploys/approvals");
    }

    @Test
    void aChildIsAskedOnlyForTheComponentsThePersonIsShown() {
        Summaries summaries = new Summaries(manifest, new ConfiguredAppRegistry(List.of(deploys, repo, estate)), reader, clock);
        Map<String, Optional<ChildSummary>> read = summaries.read(gatekeeper(), java.util.Set.of("deploys"));
        assertThat(read.keySet()).containsExactly("deploys");
        assertThat(read.get("deploys")).as("the mock answered nothing: unknown").isEmpty();
    }
}
