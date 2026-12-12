package dev.mantlekeep.portal.bff.childtoken;

import dev.mantlekeep.portal.bff.apps.ChildApp;
import dev.mantlekeep.portal.bff.childtoken.ChildTokenUnavailableException.Reason;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;

/**
 * The {@code keycloak-exchange} adapter of {@link ChildTokenIssuer}: the person's login token
 * exchanged at Keycloak for one whose audience is that child alone, served from this replica's memory until
 * shortly before it expires. A child's token is never another child's, never the login token, never stored at rest.
 */
public final class ChildTokenExchange implements ChildTokenIssuer {

    private final OAuth2AuthorizedClientManager childTokens;
    private final ChildTokenCache cache;

    public ChildTokenExchange(OAuth2AuthorizedClientManager childTokens, ChildTokenCache cache) {
        this.childTokens = childTokens;
        this.cache = cache;
    }

    @Override
    public String accessTokenFor(ChildApp child, Authentication person) {
        if (child.tokenSettings().isEmpty()) {
            throw new IllegalArgumentException("child " + child.id() + " receives no token");
        }
        OAuth2AuthorizedClient exchanged;
        try {
            exchanged = childTokens.authorize(OAuth2AuthorizeRequest
                    .withClientRegistrationId(ChildTokenRegistrations.registrationIdFor(child)).principal(person).build());
        } catch (OAuth2AuthorizationException e) {
            throw new ChildTokenUnavailableException(Reason.EXCHANGE_REFUSED,
                    "child " + child.id() + ": " + e.getError().getErrorCode());
        }
        if (exchanged == null) {
            throw new ChildTokenUnavailableException(Reason.EXCHANGE_REFUSED, "child " + child.id() + ": no token");
        }
        return exchanged.getAccessToken().getTokenValue();
    }

    @Override
    public void forgetPerson(String principalName) {
        cache.forgetPerson(principalName);
    }
}
