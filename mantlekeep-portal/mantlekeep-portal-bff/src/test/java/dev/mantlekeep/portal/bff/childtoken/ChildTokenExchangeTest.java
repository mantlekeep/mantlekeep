package dev.mantlekeep.portal.bff.childtoken;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.mantlekeep.portal.bff.apps.ChildApp;
import dev.mantlekeep.portal.bff.apps.ChildTokenSettings;
import dev.mantlekeep.portal.bff.apps.ConfiguredAppRegistry;
import dev.mantlekeep.portal.bff.apps.TokenIssuer;
import dev.mantlekeep.portal.bff.childtoken.ChildTokenUnavailableException.Reason;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.InMemoryOAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;

/** The real wiring of {@link ChildTokenConfiguration} against a token endpoint that records what it is asked. */
class ChildTokenExchangeTest {

    private static final ChildApp STUB = child("stub", "portal-child-stub");
    private static final ChildApp STRICT = child("strict", "portal-child-strict");
    private static final ChildApp UNKNOWN = child("unknown", FakeTokenEndpoint.UNKNOWN_AUDIENCE);

    private FakeTokenEndpoint keycloak;
    private ClientRegistration login;
    private InMemoryOAuth2AuthorizedClientService loginTokens;
    private ChildTokenExchange exchange;
    private final OAuth2AuthenticationToken kate = person("kate");

    @BeforeEach
    void start() throws Exception {
        keycloak = new FakeTokenEndpoint();
        login = ClientRegistration.withRegistrationId("keycloak").clientId("portal-bff").clientSecret("bff-secret")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .authorizationUri("http://issuer.invalid/auth").tokenUri(keycloak.tokenUri()).build();
        InMemoryClientRegistrationRepository registrations = new InMemoryClientRegistrationRepository(login);
        loginTokens = new InMemoryOAuth2AuthorizedClientService(registrations);
        exchange = new ChildTokenConfiguration().childTokenExchange(
                new ConfiguredAppRegistry(List.of(STUB, STRICT, UNKNOWN)), registrations, loginTokens,
                Duration.ofSeconds(30), Duration.ofSeconds(2), Duration.ofSeconds(10));
    }

    @AfterEach
    void stop() {
        keycloak.close();
    }

    @Test
    void thePersonsLoginTokenIsExchangedForOneWithTheChildsAudience() {
        storeLogin("kate", "login-kate", Duration.ofMinutes(5));

        String token = exchange.accessTokenFor(STUB, kate);

        assertThat(token).isEqualTo("exchanged-portal-child-stub-1");
        Map<String, String> asked = keycloak.exchanges().getFirst();
        assertThat(asked).containsEntry("subject_token", "login-kate")
                .containsEntry("subject_token_type", "urn:ietf:params:oauth:token-type:access_token")
                .containsEntry("audience", "portal-child-stub")
                .containsEntry("scope", "portal-child-stub");
    }

    @Test
    void aSecondRequestIsServedFromMemoryAndEachChildHasItsOwnToken() {
        storeLogin("kate", "login-kate", Duration.ofMinutes(5));

        String first = exchange.accessTokenFor(STUB, kate);
        String again = exchange.accessTokenFor(STUB, kate);
        String strict = exchange.accessTokenFor(STRICT, kate);

        assertThat(again).isEqualTo(first);
        assertThat(strict).isEqualTo("exchanged-portal-child-strict-2");
        assertThat(keycloak.exchanges()).hasSize(2);
    }

    @Test
    void signingOutMeansTheNextRequestExchangesAgain() {
        storeLogin("kate", "login-kate", Duration.ofMinutes(5));
        exchange.accessTokenFor(STUB, kate);

        exchange.forgetPerson("kate");

        assertThat(exchange.accessTokenFor(STUB, kate)).isEqualTo("exchanged-portal-child-stub-2");
    }

    @Test
    void aLapsingLoginIsRefreshedFirstAndTheRefreshedTokenIsTheSubject() {
        storeLogin("kate", "login-old", Duration.ofSeconds(10));

        exchange.accessTokenFor(STUB, kate);

        assertThat(keycloak.forms().getFirst()).containsEntry("grant_type", "refresh_token");
        assertThat(keycloak.exchanges().getFirst()).containsEntry("subject_token", "login-refreshed-1");
        OAuth2AuthorizedClient saved = loginTokens.loadAuthorizedClient("keycloak", "kate");
        assertThat(saved.getAccessToken().getTokenValue()).as("the refreshed LOGIN is kept").isEqualTo("login-refreshed-1");
    }

    @Test
    void aRefusedExchangeNamesTheChildAndTheErrorCodeButNoToken() {
        storeLogin("kate", "login-kate", Duration.ofMinutes(5));

        assertThatThrownBy(() -> exchange.accessTokenFor(UNKNOWN, kate))
                .isInstanceOfSatisfying(ChildTokenUnavailableException.class,
                        refused -> assertThat(refused.reason()).isEqualTo(Reason.EXCHANGE_REFUSED))
                .hasMessage("EXCHANGE_REFUSED: child unknown: invalid_client")
                .hasNoCause();
    }

    @Test
    void withoutAStoredLoginThePersonMustSignInAgainAndKeycloakIsNotAsked() {
        assertThatThrownBy(() -> exchange.accessTokenFor(STUB, kate))
                .isInstanceOfSatisfying(ChildTokenUnavailableException.class,
                        missing -> assertThat(missing.reason()).isEqualTo(Reason.SIGN_IN_AGAIN));
        assertThat(keycloak.forms()).isEmpty();
    }

    private void storeLogin(String principal, String accessToken, Duration lifetime) {
        Instant now = Instant.now();
        OAuth2AccessToken access = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, accessToken, now,
                now.plus(lifetime), Set.of("openid"));
        loginTokens.saveAuthorizedClient(new OAuth2AuthorizedClient(login, principal, access,
                new OAuth2RefreshToken("refresh-0", now)), person(principal));
    }

    private static OAuth2AuthenticationToken person(String name) {
        DefaultOAuth2User user = new DefaultOAuth2User(AuthorityUtils.NO_AUTHORITIES, Map.of("preferred_username", name),
                "preferred_username");
        return new OAuth2AuthenticationToken(user, AuthorityUtils.NO_AUTHORITIES, "keycloak");
    }

    private static ChildApp child(String id, String audience) {
        return new ChildApp(id, id, URI.create("http://127.0.0.1:1"),
                new ChildTokenSettings(audience, null, TokenIssuer.KEYCLOAK_EXCHANGE), null, null);
    }
}
