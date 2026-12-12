package dev.mantlekeep.portal.bff.childtoken;

import static org.assertj.core.api.Assertions.assertThat;

import dev.mantlekeep.portal.bff.apps.ChildApp;
import dev.mantlekeep.portal.bff.apps.ChildTokenSettings;
import dev.mantlekeep.portal.bff.apps.ConfiguredAppRegistry;
import dev.mantlekeep.portal.bff.apps.TokenIssuer;
import java.net.URI;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;

/** The IdP may be down at boot: the child registrations need the login's token endpoint, which may not exist at boot. */
class ChildTokenRegistrationsLazyTest {

    private static final ChildApp STUB = new ChildApp("stub", "stub", URI.create("http://127.0.0.1:1"),
            new ChildTokenSettings("portal-child-stub", null, TokenIssuer.KEYCLOAK_EXCHANGE), null, null);

    @Test
    void areBuiltFromTheLoginWhenItResolvesNotWhenTheyAreCreated() {
        AtomicReference<ClientRegistration> login = new AtomicReference<>();
        ChildTokenRegistrations children = new ChildTokenRegistrations(new ConfiguredAppRegistry(List.of(STUB)),
                registrationId -> login.get());

        assertThat(children.findByRegistrationId("child-stub")).isNull();

        login.set(ClientRegistration.withRegistrationId("keycloak").clientId("portal-bff").clientSecret("secret")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .authorizationUri("http://issuer.invalid/auth").tokenUri("http://issuer.invalid/token").build());

        assertThat(children.findByRegistrationId("child-stub")).isNotNull()
                .extracting(registration -> registration.getProviderDetails().getTokenUri())
                .isEqualTo("http://issuer.invalid/token");
        assertThat(children.audienceOf("child-stub")).isEqualTo("portal-child-stub");
    }
}
