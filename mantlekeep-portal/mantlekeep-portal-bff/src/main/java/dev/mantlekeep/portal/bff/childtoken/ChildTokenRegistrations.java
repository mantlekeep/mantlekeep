package dev.mantlekeep.portal.bff.childtoken;

import dev.mantlekeep.portal.bff.apps.AppRegistry;
import dev.mantlekeep.portal.bff.apps.ChildApp;
import dev.mantlekeep.portal.bff.apps.ChildTokenSettings;
import dev.mantlekeep.portal.bff.apps.TokenIssuer;
import dev.mantlekeep.portal.bff.security.SecurityConfiguration;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;

/**
 * One token-exchange registration per child whose token Keycloak exchanges, fed from the registry port.
 * Each is the BFF's own client (the login client's id and secret) asking for that child's scope
 * and audience. Kept apart from the login registrations, so no login page or login store ever sees them.
 */
final class ChildTokenRegistrations implements ClientRegistrationRepository {

    private record ChildRegistration(ClientRegistration registration, String audience) {}

    private static final String REGISTRATION_PREFIX = "child-";

    private final AppRegistry registry;
    private final ClientRegistrationRepository logins;
    private volatile @Nullable Map<String, ChildRegistration> byRegistrationId;

    /** Built on first use from the login registration, which may not be resolved yet at boot (the IdP may be down). */
    ChildTokenRegistrations(AppRegistry registry, ClientRegistrationRepository logins) {
        this.registry = registry;
        this.logins = logins;
    }

    private @Nullable Map<String, ChildRegistration> registrations() {
        Map<String, ChildRegistration> built = byRegistrationId;
        if (built == null) {
            ClientRegistration login = logins.findByRegistrationId(SecurityConfiguration.LOGIN_REGISTRATION);
            if (login == null) {
                return null;
            }
            built = registry.apps().stream()
                    .filter(app -> app.tokenSettings().map(token -> token.issuer() == TokenIssuer.KEYCLOAK_EXCHANGE).orElse(false))
                    .collect(Collectors.toUnmodifiableMap(ChildTokenRegistrations::registrationIdFor,
                            app -> exchangeFor(app, app.tokenSettings().orElseThrow(), login)));
            byRegistrationId = built;
        }
        return built;
    }

    static String registrationIdFor(ChildApp app) {
        return REGISTRATION_PREFIX + app.id();
    }

    @Override
    public @Nullable ClientRegistration findByRegistrationId(String registrationId) {
        ChildRegistration child = registration(registrationId);
        return child == null ? null : child.registration();
    }

    /** The audience the exchange asks Keycloak for; the token Keycloak returns carries it alone. */
    @Nullable String audienceOf(String registrationId) {
        ChildRegistration child = registration(registrationId);
        return child == null ? null : child.audience();
    }

    private @Nullable ChildRegistration registration(String registrationId) {
        Map<String, ChildRegistration> built = registrations();
        return built == null ? null : built.get(registrationId);
    }

    private static ChildRegistration exchangeFor(ChildApp app, ChildTokenSettings token, ClientRegistration login) {
        ClientRegistration registration = ClientRegistration.withRegistrationId(registrationIdFor(app))
                .clientId(login.getClientId())
                .clientSecret(login.getClientSecret())
                .clientAuthenticationMethod(login.getClientAuthenticationMethod())
                .authorizationGrantType(AuthorizationGrantType.TOKEN_EXCHANGE)
                .scope(token.scope())
                .tokenUri(login.getProviderDetails().getTokenUri())
                .build();
        return new ChildRegistration(registration, token.audience());
    }
}
