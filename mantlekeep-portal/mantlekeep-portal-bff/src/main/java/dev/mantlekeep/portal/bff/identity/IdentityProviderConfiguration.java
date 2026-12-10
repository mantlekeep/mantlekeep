package dev.mantlekeep.portal.bff.identity;

import dev.mantlekeep.portal.bff.security.SecurityConfiguration;
import java.time.Duration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientProperties;
import org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientPropertiesMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.util.StringUtils;

/**
 * The login registration, from the same {@code spring.security.oauth2.client} settings Spring Boot reads, but resolved
 * lazily ({@link LazyClientRegistrations}) so a Keycloak that is down never stops the portal from starting. What needs
 * no network is still checked at start: a missing issuer or client id refuses to boot, as it always did.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(OAuth2ClientProperties.class)
public class IdentityProviderConfiguration {

    /** Longest one discovery attempt may take, connect and read together; fixed in code (settings +0). */
    static final Duration ATTEMPT_TIMEOUT = Duration.ofSeconds(10);

    @Bean(initMethod = "start", destroyMethod = "stop")
    public LazyClientRegistrations clientRegistrations(OAuth2ClientProperties settings) {
        OAuth2ClientProperties.Registration login = settings.getRegistration().get(SecurityConfiguration.LOGIN_REGISTRATION);
        OAuth2ClientProperties.Provider provider = settings.getProvider().get(SecurityConfiguration.LOGIN_REGISTRATION);
        if (login == null || !StringUtils.hasText(login.getClientId()) || provider == null
                || !StringUtils.hasText(provider.getIssuerUri())) {
            throw new IllegalStateException("the login needs spring.security.oauth2.client.registration.keycloak.client-id "
                    + "and provider.keycloak.issuer-uri (MANTLEKEEP_BFF_OIDC_CLIENT_ID, MANTLEKEEP_BFF_OIDC_ISSUER)");
        }
        return new LazyClientRegistrations(SecurityConfiguration.LOGIN_REGISTRATION, provider.getIssuerUri(),
                () -> discover(settings), DiscoveryBackoff.standard(), ATTEMPT_TIMEOUT);
    }

    /** Spring Boot's own mapping, run when asked: it fetches discovery and refuses a mismatched issuer or a missing endpoint. */
    private static ClientRegistration discover(OAuth2ClientProperties settings) {
        return new OAuth2ClientPropertiesMapper(settings).asClientRegistrations().get(SecurityConfiguration.LOGIN_REGISTRATION);
    }

    @Bean
    public IdentityProviderHealth oidc(LazyClientRegistrations registrations) {
        return new IdentityProviderHealth(registrations);
    }
}
