package dev.mantlekeep.portal.bff.identity;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.security.web.authentication.logout.SimpleUrlLogoutSuccessHandler;

/**
 * After the local sign-out (already done by the logout filter's handlers), also end the person's session at Keycloak
 * when its {@code end_session_endpoint} is known. Keycloak not resolved: the local sign-out stands, Keycloak's is
 * skipped and logged, and the person is sent home.
 */
public final class SignOutAtIdentityProvider implements LogoutSuccessHandler {

    private static final Logger LOG = LoggerFactory.getLogger(SignOutAtIdentityProvider.class);

    private final LazyClientRegistrations registrations;
    private final LogoutSuccessHandler atKeycloak;
    private final LogoutSuccessHandler localOnly = new SimpleUrlLogoutSuccessHandler();

    public SignOutAtIdentityProvider(LazyClientRegistrations registrations, LogoutSuccessHandler atKeycloak) {
        this.registrations = registrations;
        this.atKeycloak = atKeycloak;
    }

    @Override
    public void onLogoutSuccess(HttpServletRequest request, HttpServletResponse response, Authentication person)
            throws IOException, ServletException {
        if (registrations.resolved()) {
            atKeycloak.onLogoutSuccess(request, response, person);
            return;
        }
        LOG.warn("signed out locally only: identity provider {} is not resolved, its sign-out was skipped",
                registrations.issuer());
        localOnly.onLogoutSuccess(request, response, person);
    }
}
