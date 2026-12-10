package dev.mantlekeep.portal.bff.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.mantlekeep.portal.bff.MovableClock;
import dev.mantlekeep.portal.bff.apps.ChildApp;
import dev.mantlekeep.portal.bff.apps.ConfiguredAppRegistry;
import dev.mantlekeep.portal.bff.nav.ChildOpensReader;
import dev.mantlekeep.portal.bff.nav.ChildReader;
import dev.mantlekeep.portal.bff.nav.PersonNav;
import dev.mantlekeep.portal.bff.nav.RecentApps;
import dev.mantlekeep.portal.bff.nav.Summaries;
import dev.mantlekeep.portal.bff.portal.PortalAccess;
import dev.mantlekeep.portal.bff.portal.PortalComponent;
import dev.mantlekeep.portal.bff.portal.PortalManifest;
import dev.mantlekeep.portal.bff.portal.PortalView;
import dev.mantlekeep.portal.bff.portal.ScopeTree;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * The live menu on a tab's stream: a change is sent as {@code event: nav} with only what changed, nothing when nothing
 * did, only ever the stream's own person's menu; a closed stream is forgotten; signing out ends the person's streams.
 */
class PersonNavStreamsTest {

    private static final String SUMMARY_PATH = "/api/sdlc/summary";

    /** A stream that keeps what it was sent, as text and objects, and whether it ended. */
    static final class RecordingStream extends SseEmitter {
        final List<Object> sent = new ArrayList<>();
        boolean ended;

        @Override
        public void send(SseEventBuilder event) {
            event.build().forEach(part -> sent.add(part.getData()));
        }

        @Override
        public void complete() {
            ended = true;
        }

        String text() {
            return sent.stream().filter(String.class::isInstance).map(String.class::cast).reduce("", String::concat);
        }

        List<NavDiff> diffs() {
            return sent.stream().filter(NavDiff.class::isInstance).map(NavDiff.class::cast).toList();
        }
    }

    private final ChildApp deploys = new ChildApp("deploys", "Deploys", URI.create("http://127.0.0.1:1"), null, null, null);
    private final ConfiguredAppRegistry registry = new ConfiguredAppRegistry(List.of(deploys));
    private final PortalManifest manifest = new PortalManifest("beta", "Beta", List.of("Admins"), null, List.of(
            new PortalComponent("deploys", "Deploys", List.of(), List.of(new PortalView("All runs", "/", List.of()),
                    new PortalView("Flow", "/flow", List.of())), "▶", SUMMARY_PATH, null, null, null)), null, null);
    private final ChildReader reader = mock(ChildReader.class);
    private final MovableClock clock = new MovableClock(Instant.parse("2026-10-26T10:00:00Z"));
    private final PersonNav personNav = new PersonNav(new PortalAccess(manifest, registry), person -> new ScopeTree(),
            new Summaries(manifest, registry, reader, clock), new ChildOpensReader(registry, reader, clock), RecentApps.NONE, clock);
    private final ShellEventBroadcaster broadcaster = mock(ShellEventBroadcaster.class);
    private final PersonNavStreams streams = new PersonNavStreams(personNav, broadcaster, clock);

    private static Authentication person(String name) {
        OidcIdToken token = OidcIdToken.withTokenValue("t").claim("sub", name).claim("preferred_username", name)
                .claim("groups", List.of("Admins")).build();
        return new OAuth2AuthenticationToken(new DefaultOidcUser(List.of(new SimpleGrantedAuthority("OIDC_USER")), token,
                "preferred_username"), List.of(), "keycloak");
    }

    private void waiting(int count) {
        when(reader.read(eq(deploys), eq(SUMMARY_PATH), any())).thenReturn(Optional.of("{\"waiting\":" + count + "}"));
    }

    @Test
    void anApprovalArrivingIsSentAsTheOneRowThatChangedAndNothingElse() {
        waiting(0);
        when(broadcaster.holds(any())).thenReturn(true);
        RecordingStream tab = new RecordingStream();
        streams.watch(tab, person("kate"), "/beta");
        streams.checkNow();
        assertThat(tab.sent).as("nothing changed: nothing sent").isEmpty();

        waiting(1);
        clock.advance(Duration.ofSeconds(15));
        streams.checkNow();
        assertThat(tab.text()).contains("event:nav");
        NavDiff diff = tab.diffs().getFirst();
        assertThat(diff.changed()).singleElement().satisfies(row -> {
            assertThat(row.node().label()).isEqualTo("Deploys");
            assertThat(row.node().count()).isEqualTo(1);
            assertThat(row.node().countWords()).isEqualTo("1 waiting for you now");
        });
        assertThat(diff.added()).isEmpty();
        assertThat(diff.removed()).isEmpty();

        clock.advance(Duration.ofSeconds(15));
        streams.checkNow();
        assertThat(tab.diffs()).as("sent once: the same menu again is no change").hasSize(1);
    }

    @Test
    void aStreamThisReplicaNoLongerHoldsIsForgotten() {
        waiting(0);
        when(broadcaster.holds(any())).thenReturn(false);
        streams.watch(new RecordingStream(), person("kate"), "/beta");
        streams.checkNow();
        assertThat(streams.watching()).isZero();
    }

    @Test
    void signingOutEndsThatPersonsStreamsOnlyAndSaysSo() {
        waiting(0);
        when(broadcaster.holds(any())).thenReturn(true);
        RecordingStream kate = new RecordingStream();
        RecordingStream stella = new RecordingStream();
        streams.watch(kate, person("kate"), "/beta");
        streams.watch(stella, person("stella"), "/beta");
        streams.end("kate");
        assertThat(kate.text()).contains("event:signed-out");
        assertThat(kate.ended).isTrue();
        assertThat(stella.ended).isFalse();
        assertThat(streams.watching()).isEqualTo(1);
    }
}
