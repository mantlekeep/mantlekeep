package dev.mantlekeep.portal.bff.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

/** The lazy login registration, its backoff, the fail-closed gate and the sign-out that survives Keycloak being down. */
class LazyClientRegistrationsTest {

    private static final Duration QUICK = Duration.ofMillis(10);

    private static ClientRegistration registration() {
        return ClientRegistration.withRegistrationId("keycloak").clientId("portal-bff")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .authorizationUri("http://issuer.invalid/auth").tokenUri("http://issuer.invalid/token").build();
    }

    private static LazyClientRegistrations failingTimes(int failures, AtomicInteger attempts) {
        return new LazyClientRegistrations("keycloak", "http://issuer.invalid/realms/mantle", () -> {
            if (attempts.incrementAndGet() <= failures) {
                throw new IllegalStateException("keycloak is down");
            }
            return registration();
        }, new DiscoveryBackoff(QUICK, QUICK, RandomGenerator.getDefault()), Duration.ofSeconds(5));
    }

    @Test
    void retriesInTheBackgroundUntilItIsAnsweredThenKeepsTheRegistration() {
        AtomicInteger attempts = new AtomicInteger();
        LazyClientRegistrations login = failingTimes(3, attempts);

        login.start();
        try {
            assertThat(login.resolved()).isFalse();
            assertThat(login.findByRegistrationId("keycloak")).isNull();
            await().atMost(Duration.ofSeconds(5)).until(login::resolved);
            assertThat(login.findByRegistrationId("keycloak")).isNotNull();
            assertThat(login.lastError()).isNull();
            assertThat(attempts).hasValue(4);
        } finally {
            login.stop();
        }
    }

    @Test
    void whileUnresolvedTheReasonIsKeptForTheReadinessBody() {
        LazyClientRegistrations login = failingTimes(Integer.MAX_VALUE, new AtomicInteger());

        login.start();
        try {
            await().atMost(Duration.ofSeconds(5)).until(() -> login.lastError() != null);
            assertThat(login.lastError()).isEqualTo("keycloak is down");
            assertThat(login.resolved()).isFalse();
        } finally {
            login.stop();
        }
    }

    @Test
    void backoffDoublesFromOneSecondToThirtyAndNeverWaitsLessThanHalf() {
        DiscoveryBackoff standard = DiscoveryBackoff.standard();
        for (int failures = 1; failures < 40; failures++) {
            long expectedCeiling = Math.min(1000L << Math.min(failures - 1, 20), 30_000);
            long waited = standard.waitAfter(failures).toMillis();
            assertThat(waited).isBetween(expectedCeiling / 2, expectedCeiling);
        }
    }

    @Test
    void theGateRefusesWhatNeedsAPersonAndServesThePublicPathsWhileUnresolved() throws Exception {
        LazyClientRegistrations login = failingTimes(Integer.MAX_VALUE, new AtomicInteger());
        IdentityProviderGate gate = new IdentityProviderGate(login,
                PathPatternRequestMatcher.withDefaults().matcher("/shell/**"));

        MockHttpServletResponse refused = new MockHttpServletResponse();
        gate.doFilter(new MockHttpServletRequest("GET", "/"), refused, (request, response) -> {
            throw new AssertionError("a request needing a person reached the application");
        });
        assertThat(refused.getStatus()).isEqualTo(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        assertThat(refused.getHeader("Retry-After")).isNotBlank();
        assertThat(refused.getContentAsString()).contains("identity provider unavailable");

        AtomicInteger served = new AtomicInteger();
        gate.doFilter(new MockHttpServletRequest("GET", "/shell/portal.css"), new MockHttpServletResponse(),
                (request, response) -> served.incrementAndGet());
        assertThat(served).hasValue(1);
    }

    @Test
    void signOutWithKeycloakDownCompletesLocallyAndSkipsKeycloaks() throws Exception {
        LazyClientRegistrations login = failingTimes(Integer.MAX_VALUE, new AtomicInteger());
        LogoutSuccessHandler atKeycloak = (request, response, person) -> {
            throw new AssertionError("Keycloak's sign-out was attempted while it is unresolved");
        };
        MockHttpServletResponse response = new MockHttpServletResponse();

        new SignOutAtIdentityProvider(login, atKeycloak)
                .onLogoutSuccess(new MockHttpServletRequest("POST", "/logout"), response, null);

        assertThat(response.getStatus()).isEqualTo(HttpServletResponse.SC_FOUND);
        assertThat(response.getRedirectedUrl()).isEqualTo("/");
    }
}
