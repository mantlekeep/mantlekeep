package dev.mantlekeep.portal.bff.childtoken;

import dev.mantlekeep.portal.bff.apps.AppRegistry;
import dev.mantlekeep.portal.bff.apps.ChildApp;
import dev.mantlekeep.portal.bff.apps.TokenIssuer;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProviderBuilder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.TokenExchangeOAuth2AuthorizedClientProvider;
import org.springframework.security.oauth2.client.endpoint.RestClientTokenExchangeTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.TokenExchangeGrantRequest;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * The {@link ChildTokenIssuer} port and its two adapters, chosen per child by {@code token.issuer}.
 * {@code keycloak-exchange}: stock Spring Security RFC 8693, TokenExchangeOAuth2AuthorizedClientProvider,
 * its subject the person's refreshed login token, its audience the child's, its store {@link ChildTokenCache}; two
 * managers, never one: the login's goes to the sealed Postgres store, the children's to memory only.
 * {@code portal}: {@link PortalChildTokens}, signed with this portal's keys ({@link PortalSigningKeys}).
 */
@Configuration(proxyBeanMethods = false)
public class ChildTokenConfiguration {

    /** The one issuer the proxy and sign-out see; refuses to start a portal child without the portal's issuer and key. */
    @Bean
    public ChildTokenIssuer childTokenIssuer(AppRegistry registry, ClientRegistrationRepository registrations,
            OAuth2AuthorizedClientService loginTokens, PortalSigningKeys portalKeys,
            @Value("${mantlekeep.portal.child-token.portal.issuer:}") String portalIssuer,
            @Value("${mantlekeep.portal.child-token.portal.lifetime:5m}") Duration portalLifetime,
            @Value("${mantlekeep.portal.child-token.refresh-ahead}") Duration refreshAhead,
            @Value("${spring.http.clients.connect-timeout}") Duration connectTimeout,
            @Value("${spring.http.clients.read-timeout}") Duration readTimeout) {
        Map<TokenIssuer, ChildTokenIssuer> adapters = new EnumMap<>(TokenIssuer.class);
        adapters.put(TokenIssuer.KEYCLOAK_EXCHANGE,
                childTokenExchange(registry, registrations, loginTokens, refreshAhead, connectTimeout, readTimeout));
        List<String> portalChildren = registry.apps().stream()
                .filter(app -> app.tokenSettings().map(token -> token.issuer() == TokenIssuer.PORTAL).orElse(false))
                .map(ChildApp::id).toList();
        if (!portalChildren.isEmpty()) {
            if (portalIssuer.isBlank() || portalKeys.isEmpty()) {
                throw new IllegalStateException("children " + portalChildren + " take a portal-issued token (token.issuer "
                        + "defaults to portal): set MANTLEKEEP_BFF_CHILD_TOKEN_ISSUER (this portal's external URL) and "
                        + "MANTLEKEEP_BFF_CHILD_TOKEN_KEY_FILE (its signing keys), or give each child token.issuer: keycloak-exchange");
            }
            adapters.put(TokenIssuer.PORTAL, new PortalChildTokens(URI.create(portalIssuer.strip()), portalKeys,
                    portalLifetime, refreshAhead, Clock.systemUTC()));
        }
        return new ChildTokenIssuers(adapters);
    }

    /** This portal's signing keys when a key file is mounted (published even before a child uses them); none otherwise. */
    @Bean
    public PortalSigningKeys portalSigningKeys(@Value("${mantlekeep.portal.child-token.portal.key-file:}") String keyFile) {
        return keyFile.isBlank() ? PortalSigningKeys.none() : PortalSigningKeys.fromFile(Path.of(keyFile.strip()));
    }

    /** The {@code keycloak-exchange} adapter: its own registrations, its own memory-only store. */
    public ChildTokenExchange childTokenExchange(AppRegistry registry, ClientRegistrationRepository registrations,
            OAuth2AuthorizedClientService loginTokens, Duration refreshAhead, Duration connectTimeout,
            Duration readTimeout) {
        ChildTokenRegistrations children = new ChildTokenRegistrations(registry, registrations);

        AuthorizedClientServiceOAuth2AuthorizedClientManager logins =
                new AuthorizedClientServiceOAuth2AuthorizedClientManager(registrations, loginTokens);
        logins.setAuthorizedClientProvider(OAuth2AuthorizedClientProviderBuilder.builder().refreshToken().build());

        RestClientTokenExchangeTokenResponseClient tokenEndpoint = new RestClientTokenExchangeTokenResponseClient();
        tokenEndpoint.setRestClient(tokenEndpointClient(connectTimeout, readTimeout));
        tokenEndpoint.addParametersConverter(grant -> audienceParameter(children, grant));

        TokenExchangeOAuth2AuthorizedClientProvider exchange = new TokenExchangeOAuth2AuthorizedClientProvider();
        exchange.setAccessTokenResponseClient(tokenEndpoint);
        exchange.setSubjectTokenResolver(new LoginAccessTokenResolver(logins));
        exchange.setClockSkew(refreshAhead);

        ChildTokenCache cache = new ChildTokenCache(refreshAhead, Clock.systemUTC());
        AuthorizedClientServiceOAuth2AuthorizedClientManager childTokens =
                new AuthorizedClientServiceOAuth2AuthorizedClientManager(children, cache);
        childTokens.setAuthorizedClientProvider(exchange);
        return new ChildTokenExchange(childTokens, cache);
    }

    private static MultiValueMap<String, String> audienceParameter(ChildTokenRegistrations children,
            TokenExchangeGrantRequest grant) {
        MultiValueMap<String, String> parameters = new LinkedMultiValueMap<>();
        String audience = children.audienceOf(grant.getClientRegistration().getRegistrationId());
        if (audience != null) {
            parameters.add("audience", audience);
        }
        return parameters;
    }

    /** Spring Security's own token client, with this BFF's timeouts and no redirects. */
    private static RestClient tokenEndpointClient(Duration connectTimeout, Duration readTimeout) {
        HttpClient http = HttpClient.newBuilder()
                .connectTimeout(connectTimeout).followRedirects(HttpClient.Redirect.NEVER).build();
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(http);
        requests.setReadTimeout(readTimeout);
        return RestClient.builder()
                .requestFactory(requests)
                .configureMessageConverters(converters -> converters
                        .addCustomConverter(new FormHttpMessageConverter())
                        .addCustomConverter(new OAuth2AccessTokenResponseHttpMessageConverter()))
                .defaultStatusHandler(new OAuth2ErrorResponseErrorHandler())
                .build();
    }
}
