package dev.mantlekeep.portal.bff.proxy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.mantlekeep.portal.bff.apps.ChildApp;
import dev.mantlekeep.portal.bff.apps.ChildTokenSettings;
import dev.mantlekeep.portal.bff.apps.TokenIssuer;
import dev.mantlekeep.portal.bff.childtoken.ChildTokenCache;
import dev.mantlekeep.portal.bff.childtoken.ChildTokenExchange;
import dev.mantlekeep.portal.bff.childtoken.ChildTokenUnavailableException;
import dev.mantlekeep.portal.bff.childtoken.ChildTokenUnavailableException.Reason;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.web.servlet.function.HandlerFunction;
import org.springframework.web.servlet.function.ServerRequest;
import org.springframework.web.servlet.function.ServerResponse;

/** No token, no call: the child is reached only with the token exchanged for it. */
class ChildTokenRelayTest {

    private static final ChildApp STUB = new ChildApp("stub", "Stub", URI.create("http://127.0.0.1:1"),
            new ChildTokenSettings("portal-child-stub", null, TokenIssuer.KEYCLOAK_EXCHANGE), null, null);

    private final AtomicReference<ServerRequest> reachedChild = new AtomicReference<>();
    private final HandlerFunction<ServerResponse> child = request -> {
        reachedChild.set(request);
        return ServerResponse.ok().build();
    };

    @Test
    void theExchangedTokenIsHandedToTheHeaderFilterAndTheChildIsCalled() throws Exception {
        ChildTokenRelay relay = new ChildTokenRelay(STUB, exchangeAnswering(issued("exchanged-for-stub")));

        ServerResponse response = relay.filter(signedIn(), child);

        assertThat(response.statusCode().value()).isEqualTo(200);
        assertThat(reachedChild.get().attribute(ChildTokenHeaderFilter.CHILD_TOKEN)).contains("exchanged-for-stub");
    }

    @Test
    void aRefusedExchangeIsABadGatewayAndTheChildIsNeverCalled() throws Exception {
        ChildTokenRelay relay = new ChildTokenRelay(STUB, exchangeAnswering(
                refusal(new ChildTokenUnavailableException(Reason.EXCHANGE_REFUSED, "child stub: invalid_client"))));

        assertThat(relay.filter(signedIn(), child).statusCode().value()).isEqualTo(502);
        assertThat(reachedChild.get()).isNull();
    }

    @Test
    void aLoginThatCannotBeRefreshedIsUnauthorizedAndTheChildIsNeverCalled() throws Exception {
        ChildTokenRelay relay = new ChildTokenRelay(STUB, exchangeAnswering(
                refusal(new ChildTokenUnavailableException(Reason.SIGN_IN_AGAIN, "invalid_grant"))));

        assertThat(relay.filter(signedIn(), child).statusCode().value()).isEqualTo(401);
        assertThat(reachedChild.get()).isNull();
    }

    @Test
    void withoutASignedInPersonNothingIsExchangedAndTheChildIsNeverCalled() throws Exception {
        ChildTokenRelay relay = new ChildTokenRelay(STUB, exchangeAnswering(request -> {
            throw new AssertionError("no exchange without a person");
        }));
        ServerRequest anonymous = ServerRequest.create(new MockHttpServletRequest("GET", "/apps/stub/"), List.of());

        assertThat(relay.filter(anonymous, child).statusCode().value()).isEqualTo(401);
        assertThat(reachedChild.get()).isNull();
    }

    private static ChildTokenExchange exchangeAnswering(OAuth2AuthorizedClientManager keycloak) {
        return new ChildTokenExchange(keycloak, new ChildTokenCache(Duration.ofSeconds(30), Clock.systemUTC()));
    }

    private static OAuth2AuthorizedClientManager issued(String token) {
        ClientRegistration registration = ClientRegistration.withRegistrationId("child-stub").clientId("portal-bff")
                .authorizationGrantType(AuthorizationGrantType.TOKEN_EXCHANGE).tokenUri("http://issuer.invalid/token").build();
        Instant now = Instant.now();
        return request -> new OAuth2AuthorizedClient(registration, "kate", new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER, token, now, now.plusSeconds(300)));
    }

    private static OAuth2AuthorizedClientManager refusal(ChildTokenUnavailableException refusal) {
        return request -> {
            throw refusal;
        };
    }

    private static ServerRequest signedIn() {
        MockHttpServletRequest servletRequest = new MockHttpServletRequest("GET", "/apps/stub/");
        servletRequest.setUserPrincipal(new TestingAuthenticationToken("kate", null, "ROLE_USER"));
        return ServerRequest.create(servletRequest, List.of());
    }
}
