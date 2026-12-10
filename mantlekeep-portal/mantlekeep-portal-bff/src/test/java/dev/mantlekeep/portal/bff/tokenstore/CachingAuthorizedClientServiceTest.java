package dev.mantlekeep.portal.bff.tokenstore;

import static org.assertj.core.api.Assertions.assertThat;

import dev.mantlekeep.portal.bff.MovableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;

/** The per-replica cache of opened login tokens: short, bounded by the token's expiry, and never stale on this replica. */
class CachingAuthorizedClientServiceTest {

    private static final Duration TTL = Duration.ofSeconds(10);
    private static final String REGISTRATION = "keycloak";
    private static final String PERSON = "kate";

    private final MovableClock clock = new MovableClock(Instant.parse("2026-10-20T00:00:00Z"));
    private final CountingStore store = new CountingStore();
    private final CachingAuthorizedClientService logins = new CachingAuthorizedClientService(store, TTL, clock);
    private final ClientRegistration registration = ClientRegistration.withRegistrationId(REGISTRATION)
            .clientId("portal-bff").authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
            .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
            .authorizationUri("http://issuer.invalid/auth").tokenUri("http://issuer.invalid/token").build();

    @Test
    void aSecondLoadInsideTheTtlDoesNotReachTheStore() {
        store.put(login("access-1", Duration.ofMinutes(5)));

        logins.loadAuthorizedClient(REGISTRATION, PERSON);
        clock.advance(Duration.ofSeconds(9));
        OAuth2AuthorizedClient second = logins.loadAuthorizedClient(REGISTRATION, PERSON);

        assertThat(store.loads).isEqualTo(1);
        assertThat(second.getAccessToken().getTokenValue()).isEqualTo("access-1");
    }

    @Test
    void aLoadAfterTheTtlReadsTheStoreAgain() {
        store.put(login("access-1", Duration.ofMinutes(5)));

        logins.loadAuthorizedClient(REGISTRATION, PERSON);
        clock.advance(TTL);
        logins.loadAuthorizedClient(REGISTRATION, PERSON);

        assertThat(store.loads).isEqualTo(2);
    }

    @Test
    void aLoginIsNeverServedFromTheCachePastItsAccessTokenExpiry() {
        store.put(login("access-1", Duration.ofSeconds(3)));

        logins.loadAuthorizedClient(REGISTRATION, PERSON);
        clock.advance(Duration.ofSeconds(3));
        logins.loadAuthorizedClient(REGISTRATION, PERSON);

        assertThat(store.loads).as("the token expired inside the TTL").isEqualTo(2);
    }

    @Test
    void aLoginRemovedOnThisReplicaIsGoneAtOnce() {
        store.put(login("access-1", Duration.ofMinutes(5)));
        logins.loadAuthorizedClient(REGISTRATION, PERSON);

        logins.removeAuthorizedClient(REGISTRATION, PERSON);

        assertThat((OAuth2AuthorizedClient) logins.loadAuthorizedClient(REGISTRATION, PERSON)).isNull();
    }

    @Test
    void aLoginRevokedByAnotherReplicaEndsWithinOneTtl() {
        store.put(login("access-1", Duration.ofMinutes(5)));
        logins.loadAuthorizedClient(REGISTRATION, PERSON);

        store.clients.clear(); // another replica removed the row
        clock.advance(TTL);

        assertThat((OAuth2AuthorizedClient) logins.loadAuthorizedClient(REGISTRATION, PERSON)).isNull();
    }

    @Test
    void aSavedLoginReplacesTheCachedOne() {
        store.put(login("access-1", Duration.ofMinutes(5)));
        logins.loadAuthorizedClient(REGISTRATION, PERSON);

        logins.saveAuthorizedClient(login("access-2", Duration.ofMinutes(5)), new TestingAuthenticationToken(PERSON, null));

        OAuth2AuthorizedClient loaded = logins.loadAuthorizedClient(REGISTRATION, PERSON);
        assertThat(loaded.getAccessToken().getTokenValue()).isEqualTo("access-2");
    }

    @Test
    void anotherPersonNeverGetsThisPersonsLogin() {
        store.put(login("access-1", Duration.ofMinutes(5)));
        logins.loadAuthorizedClient(REGISTRATION, PERSON);

        assertThat((OAuth2AuthorizedClient) logins.loadAuthorizedClient(REGISTRATION, "stella")).isNull();
    }

    private OAuth2AuthorizedClient login(String accessToken, Duration lifetime) {
        Instant issued = clock.instant();
        return new OAuth2AuthorizedClient(registration, PERSON, new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER,
                accessToken, issued, issued.plus(lifetime), Set.of("openid")));
    }

    /** The store behind the cache, counting how often it is read. */
    private static final class CountingStore implements OAuth2AuthorizedClientService {
        private final Map<String, OAuth2AuthorizedClient> clients = new HashMap<>();
        private int loads;

        void put(OAuth2AuthorizedClient client) {
            clients.put(client.getClientRegistration().getRegistrationId() + "|" + client.getPrincipalName(), client);
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T extends OAuth2AuthorizedClient> T loadAuthorizedClient(String registrationId, String principalName) {
            loads++;
            return (T) clients.get(registrationId + "|" + principalName);
        }

        @Override
        public void saveAuthorizedClient(OAuth2AuthorizedClient client, Authentication principal) {
            put(client);
        }

        @Override
        public void removeAuthorizedClient(String registrationId, String principalName) {
            clients.remove(registrationId + "|" + principalName);
        }
    }
}
