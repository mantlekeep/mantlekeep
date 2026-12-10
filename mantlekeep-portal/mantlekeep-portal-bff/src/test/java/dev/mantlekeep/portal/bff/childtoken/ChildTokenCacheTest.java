package dev.mantlekeep.portal.bff.childtoken;

import static org.assertj.core.api.Assertions.assertThat;

import dev.mantlekeep.portal.bff.MovableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;

/** Exchanged child tokens: memory only, served until shortly before expiry, dropped when the person signs out. */
class ChildTokenCacheTest {

    private static final Duration REFRESH_AHEAD = Duration.ofSeconds(30);
    private static final String KATE = "kate";
    private static final String STELLA = "stella";

    private final MovableClock clock = new MovableClock(Instant.parse("2026-10-23T00:00:00Z"));
    private final ChildTokenCache cache = new ChildTokenCache(REFRESH_AHEAD, clock);

    @Test
    void aTokenIsServedUntilTheRefreshMarginBeforeItExpires() {
        cache.saveAuthorizedClient(childToken("stub", KATE, "token-1", Duration.ofMinutes(5)), person(KATE));

        clock.advance(Duration.ofMinutes(5).minus(REFRESH_AHEAD).minusSeconds(1));
        assertThat(load("stub", KATE)).as("one second inside the margin").isNotNull();

        clock.advance(Duration.ofSeconds(1));
        assertThat(load("stub", KATE)).as("at the margin: exchanged again, never sent about to lapse").isNull();
    }

    @Test
    void aTokenWithoutAnExpiryIsNeverKept() {
        OAuth2AccessToken noExpiry = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "token-1", null, null);
        cache.saveAuthorizedClient(new OAuth2AuthorizedClient(registration("stub"), KATE, noExpiry), person(KATE));

        assertThat(load("stub", KATE)).isNull();
    }

    @Test
    void eachChildAndEachPersonHasItsOwnEntry() {
        cache.saveAuthorizedClient(childToken("stub", KATE, "kate-stub", Duration.ofMinutes(5)), person(KATE));

        assertThat(load("strict", KATE)).as("another child").isNull();
        assertThat(load("stub", STELLA)).as("another person").isNull();
        assertThat(load("stub", KATE).getAccessToken().getTokenValue()).isEqualTo("kate-stub");
    }

    @Test
    void signingOutDropsEveryChildTokenOfThatPersonAndNoOneElses() {
        cache.saveAuthorizedClient(childToken("stub", KATE, "kate-stub", Duration.ofMinutes(5)), person(KATE));
        cache.saveAuthorizedClient(childToken("strict", KATE, "kate-strict", Duration.ofMinutes(5)), person(KATE));
        cache.saveAuthorizedClient(childToken("stub", STELLA, "stella-stub", Duration.ofMinutes(5)), person(STELLA));

        cache.forgetPerson(KATE);

        assertThat(load("stub", KATE)).isNull();
        assertThat(load("strict", KATE)).isNull();
        assertThat(load("stub", STELLA)).isNotNull();
    }

    @Test
    void aRemovedTokenIsGoneAtOnce() {
        cache.saveAuthorizedClient(childToken("stub", KATE, "token-1", Duration.ofMinutes(5)), person(KATE));

        cache.removeAuthorizedClient("child-stub", KATE);

        assertThat(load("stub", KATE)).isNull();
    }

    private OAuth2AuthorizedClient load(String child, String principal) {
        return cache.loadAuthorizedClient("child-" + child, principal);
    }

    private OAuth2AuthorizedClient childToken(String child, String principal, String value, Duration lifetime) {
        Instant issued = clock.instant();
        return new OAuth2AuthorizedClient(registration(child), principal, new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER, value, issued, issued.plus(lifetime), Set.of()));
    }

    private static ClientRegistration registration(String child) {
        return ClientRegistration.withRegistrationId("child-" + child).clientId("portal-bff")
                .authorizationGrantType(AuthorizationGrantType.TOKEN_EXCHANGE)
                .tokenUri("http://issuer.invalid/token").build();
    }

    private static TestingAuthenticationToken person(String name) {
        return new TestingAuthenticationToken(name, null);
    }
}
