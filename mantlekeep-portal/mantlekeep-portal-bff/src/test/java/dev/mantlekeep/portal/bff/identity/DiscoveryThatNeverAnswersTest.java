package dev.mantlekeep.portal.bff.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.client.registration.ClientRegistrations;

/**
 * A Keycloak that accepts the connection and never answers (its database down, a half-open load balancer) must not
 * hold the resolver forever: the attempt is abandoned, counted as a failure, and the next one finds Keycloak healthy.
 */
class DiscoveryThatNeverAnswersTest {

    @Test
    void anAttemptThatNeverAnswersIsAbandonedAndTheResolverRecoversWhenKeycloakDoes() throws Exception {
        try (StubIdentityProvider keycloak = new StubIdentityProvider(null)) {
            keycloak.hangUntilStarted();
            LazyClientRegistrations login = new LazyClientRegistrations("keycloak", keycloak.issuer(),
                    () -> ClientRegistrations.fromIssuerLocation(keycloak.issuer()).clientId("portal-bff").build(),
                    new DiscoveryBackoff(Duration.ofMillis(50), Duration.ofMillis(50), RandomGenerator.getDefault()),
                    Duration.ofMillis(300));
            login.start();
            try {
                await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(3)).until(() -> !login.resolved());

                keycloak.start();

                await().atMost(Duration.ofSeconds(8)).until(login::resolved);
                assertThat(login.findByRegistrationId("keycloak")).isNotNull();
            } finally {
                login.stop();
            }
        }
    }
}
