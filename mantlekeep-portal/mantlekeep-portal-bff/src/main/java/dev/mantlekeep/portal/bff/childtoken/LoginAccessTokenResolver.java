package dev.mantlekeep.portal.bff.childtoken;

import dev.mantlekeep.portal.bff.childtoken.ChildTokenUnavailableException.Reason;
import dev.mantlekeep.portal.bff.tokenstore.TokenSealException;
import java.util.function.Function;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizationContext;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.security.oauth2.core.OAuth2Token;

/**
 * The subject of every exchange: the PERSON's own login access token, refreshed first when it is about
 * to lapse (under oauth2Login the principal is not itself a token). Never a client-credentials
 * token, so the exchanged token's subject is always the person.
 */
final class LoginAccessTokenResolver implements Function<OAuth2AuthorizationContext, OAuth2Token> {

    private final OAuth2AuthorizedClientManager logins;

    LoginAccessTokenResolver(OAuth2AuthorizedClientManager logins) {
        this.logins = logins;
    }

    @Override
    public OAuth2Token apply(OAuth2AuthorizationContext context) {
        Authentication person = context.getPrincipal();
        if (!(person instanceof OAuth2AuthenticationToken login)) {
            throw new ChildTokenUnavailableException(Reason.SIGN_IN_AGAIN, "the session holds no login");
        }
        OAuth2AuthorizedClient loginClient;
        try {
            loginClient = logins.authorize(OAuth2AuthorizeRequest
                    .withClientRegistrationId(login.getAuthorizedClientRegistrationId()).principal(person).build());
        } catch (OAuth2AuthorizationException e) {
            throw new ChildTokenUnavailableException(Reason.SIGN_IN_AGAIN,
                    "the login could not be refreshed: " + e.getError().getErrorCode());
        } catch (TokenSealException e) {
            throw new ChildTokenUnavailableException(Reason.SIGN_IN_AGAIN, "the stored login does not open");
        }
        if (loginClient == null) {
            throw new ChildTokenUnavailableException(Reason.SIGN_IN_AGAIN, "no stored login for this person");
        }
        return loginClient.getAccessToken();
    }
}
