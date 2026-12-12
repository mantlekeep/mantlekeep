package dev.mantlekeep.portal.bff.nav;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.mantlekeep.portal.bff.MovableClock;
import dev.mantlekeep.portal.bff.apps.ChildApp;
import dev.mantlekeep.portal.bff.apps.ConfiguredAppRegistry;
import dev.mantlekeep.portal.bff.portal.NavNode;
import dev.mantlekeep.portal.bff.portal.PersonRoles;
import dev.mantlekeep.portal.bff.portal.PortalAccess;
import dev.mantlekeep.portal.bff.portal.PortalComponent;
import dev.mantlekeep.portal.bff.portal.PortalManifest;
import dev.mantlekeep.portal.bff.portal.PortalNav;
import dev.mantlekeep.portal.bff.portal.PortalView;
import dev.mantlekeep.portal.bff.portal.ScopeTree;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;

/**
 * The nav follows each child's own answer of what the person may open: a
 * "no" takes the page away from the rail and from a typed URL; a silent child keeps its pages, marked
 * unknown; a "yes" never adds what the portal's groups refuse; a request never asks a child, it reads the last answer.
 */
class ChildOpensNavTest {

    private static final String DOOR_POLICY = "Door policy";
    private static final String POLICY_OPENS = "/api/policy/opens";
    private static final String DEPLOYS_OPENS = "/api/sdlc/opens";

    private final ChildApp deploys = new ChildApp("deploys", "Deploys", URI.create("http://127.0.0.1:1"), null, null, null);
    private final ChildApp policy = new ChildApp("policy", DOOR_POLICY, URI.create("http://127.0.0.1:2"), null, null, "policy");
    private final ConfiguredAppRegistry registry = new ConfiguredAppRegistry(List.of(deploys, policy));
    private final PortalManifest manifest = new PortalManifest("beta", "Beta", List.of("Admins", "Users"), null, List.of(
            new PortalComponent("deploys", "Deploys", List.of(), List.of(
                    new PortalView("Approvals", "/approvals", List.of()),
                    new PortalView("All runs", "/", List.of())), "▶", null, null, null, DEPLOYS_OPENS),
            new PortalComponent("policy", DOOR_POLICY, List.of("Admins"), null, "⚑", null, null, null, POLICY_OPENS)), null, null);
    private final PortalAccess portal = new PortalAccess(manifest, registry);
    private final ChildReader reader = mock(ChildReader.class);
    private final MovableClock clock = new MovableClock(Instant.parse("2026-10-26T10:00:00Z"));
    private final ChildOpensReader opens = new ChildOpensReader(registry, reader, clock);
    private final PersonNav personNav = new PersonNav(portal, person -> new ScopeTree(),
            new Summaries(manifest, registry, reader, clock), opens, RecentApps.NONE, clock);

    private static Authentication person(String name, String... groups) {
        OidcIdToken token = OidcIdToken.withTokenValue("t").claim("sub", name).claim("preferred_username", name)
                .claim("groups", List.of(groups)).build();
        return new OAuth2AuthenticationToken(new DefaultOidcUser(List.of(new SimpleGrantedAuthority("OIDC_USER")), token,
                "preferred_username"), List.of(), "keycloak");
    }

    private static List<String> labels(PortalNav nav) {
        return nav.nodes().stream().map(NavNode::label).toList();
    }

    private void answers(String deploys, String policy) {
        when(reader.read(eq(this.deploys), eq(DEPLOYS_OPENS), any())).thenReturn(Optional.ofNullable(deploys));
        when(reader.read(eq(this.policy), eq(POLICY_OPENS), any())).thenReturn(Optional.ofNullable(policy));
    }

    @Test
    void aChildsNoTakesItsPageOutOfTheRailAndTheFlatList() {
        answers("{\"open\":true}", "{\"open\":false,\"why\":\"the door's policy is shown to platform roles only\"}");
        PortalNav nav = personNav.navFor(person("kate.auditor", "Admins"));
        assertThat(labels(nav)).containsExactly("Overview", "Deploys");
        assertThat(nav.components()).extracting(PortalNav.Component::appId).containsExactly("deploys");
    }

    @Test
    void aViewTheChildRefusesLeavesItsOtherViews() {
        answers("{\"open\":true,\"views\":{\"/approvals\":false}}", "{\"open\":true}");
        PortalNav nav = personNav.navFor(person("kate.auditor", "Admins"));
        assertThat(nav.components().getFirst().views()).extracting(PortalNav.View::label).containsExactly("All runs");
        assertThat(nav.nodes().get(1).href()).as("one view left: the product is that link").isEqualTo("/apps/deploys/");
        assertThat(labels(nav)).contains(DOOR_POLICY);
    }

    @Test
    void aSilentChildKeepsItsPagesSaidUnknownNotRefused() {
        answers("{\"open\":true}", null);
        NavNode door = personNav.navFor(person("kate.auditor", "Admins")).nodes().getLast();
        assertThat(door.label()).isEqualTo(DOOR_POLICY);
        assertThat(door.tone()).isEqualTo("unknown");
        assertThat(door.countWords()).isEqualTo("Door policy did not answer: unknown, not refused");
    }

    @Test
    void anAnswerWithoutABooleanOpenIsNoAnswer() {
        answers("{\"open\":true}", "{\"views\":{}}");
        NavNode door = personNav.navFor(person("kate.auditor", "Admins")).nodes().getLast();
        assertThat(door.tone()).as("a malformed answer takes nothing away").isEqualTo("unknown");
    }

    @Test
    void aChildsYesNeverAddsWhatTheGroupsRefuseAndThatChildIsNotEvenAsked() {
        answers("{\"open\":true}", "{\"open\":true}");
        PortalNav nav = personNav.navFor(person("team.cara", "Users"));
        assertThat(labels(nav)).doesNotContain(DOOR_POLICY);
        verify(reader, never()).read(eq(policy), any(), any());
    }

    @Test
    void aTypedUrlToAPageTheChildSaidNoToIsRefusedFromTheLastAnswerWithoutAskingAgain() {
        Authentication auditor = person("kate.auditor", "Admins");
        var groups = PersonRoles.of(auditor);
        assertThat(portal.mayRequest("/apps/policy/", groups, opens.lastFor(auditor)))
                .as("nothing known yet: the groups decide, and the child behind them").isTrue();
        answers("{\"open\":true}", "{\"open\":false}");
        personNav.navFor(auditor);
        assertThat(portal.mayRequest("/apps/policy/", groups, opens.lastFor(auditor))).isFalse();
        assertThat(portal.mayRequest("/apps/policy/api/policy", groups, opens.lastFor(auditor))).isFalse();
        assertThat(portal.mayRequest("/apps/deploys/approvals", groups, opens.lastFor(auditor))).isTrue();
        personNav.navFor(auditor);
        verify(reader, times(1)).read(eq(policy), eq(POLICY_OPENS), any());
    }
}
