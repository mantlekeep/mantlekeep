package dev.mantlekeep.portal.bff.shell;

import dev.mantlekeep.portal.bff.apps.AppRegistry;
import dev.mantlekeep.portal.bff.nav.HomeView;
import dev.mantlekeep.portal.bff.nav.PersonNav;
import dev.mantlekeep.portal.bff.portal.PortalNav;
import dev.mantlekeep.portal.bff.tokenstore.TokenSealException;
import java.util.List;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;

/**
 * The shell's questions: who is signed in, which apps are registered, and what this portal shows them.
 * Reads only and governs nothing, so it is not a Manager.
 */
@Service
public class ShellView {

    private final AppRegistry registry;
    private final OAuth2AuthorizedClientService loginTokens;
    private final PersonNav personNav;

    public ShellView(AppRegistry registry, OAuth2AuthorizedClientService loginTokens, PersonNav personNav) {
        this.registry = registry;
        this.loginTokens = loginTokens;
        this.personNav = personNav;
    }

    /** This portal's tree for the person: role-filtered here, counted and extended by what the children answer. */
    public PortalNav nav(OAuth2AuthenticationToken authentication) {
        return personNav.navFor(authentication);
    }

    /** What needs the person now, from every shown component's summary. */
    public HomeView home(OAuth2AuthenticationToken authentication) {
        return personNav.homeFor(authentication);
    }

    /** The person behind this session; their login tokens must load on THIS replica, or they sign in again. */
    public SignedInUser signedInUser(OAuth2AuthenticationToken authentication) {
        OAuth2AuthorizedClient login = loadLogin(authentication);
        OidcUser person = (OidcUser) authentication.getPrincipal();
        return new SignedInUser(authentication.getName(), person.getFullName(),
                person.getClaimAsStringList("groups"), login.getAccessToken().getExpiresAt());
    }

    public List<ShellApp> apps() {
        return registry.apps().stream().map(ShellApp::from).toList();
    }

    private OAuth2AuthorizedClient loadLogin(OAuth2AuthenticationToken authentication) {
        try {
            OAuth2AuthorizedClient login = loginTokens.loadAuthorizedClient(
                    authentication.getAuthorizedClientRegistrationId(), authentication.getName());
            if (login == null) {
                throw new LoginTokensMissingException(authentication.getName(), null);
            }
            return login;
        } catch (TokenSealException e) {
            throw new LoginTokensMissingException(authentication.getName(), e);
        }
    }
}
