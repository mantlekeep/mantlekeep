package dev.mantlekeep.portal.bff.tokenstore;

import java.util.function.UnaryOperator;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;

/**
 * Seals the access and refresh token values before the delegate (JdbcOAuth2AuthorizedClientService)
 * stores them, and opens them on load. The associated data binds each value to its own row, so a
 * value copied to another principal or registration does not open.
 */
public final class EncryptingAuthorizedClientService implements OAuth2AuthorizedClientService {

    private final OAuth2AuthorizedClientService delegate;
    private final TokenCipher cipher;

    public EncryptingAuthorizedClientService(OAuth2AuthorizedClientService delegate, TokenCipher cipher) {
        this.delegate = delegate;
        this.cipher = cipher;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends OAuth2AuthorizedClient> T loadAuthorizedClient(String registrationId, String principalName) {
        OAuth2AuthorizedClient stored = delegate.loadAuthorizedClient(registrationId, principalName);
        if (stored == null) {
            return null;
        }
        String context = context(registrationId, principalName);
        return (T) withTokenValues(stored, sealed -> cipher.open(sealed, context));
    }

    @Override
    public void saveAuthorizedClient(OAuth2AuthorizedClient authorizedClient, Authentication principal) {
        String context = context(authorizedClient.getClientRegistration().getRegistrationId(), principal.getName());
        delegate.saveAuthorizedClient(withTokenValues(authorizedClient, plain -> cipher.seal(plain, context)), principal);
    }

    @Override
    public void removeAuthorizedClient(String registrationId, String principalName) {
        delegate.removeAuthorizedClient(registrationId, principalName);
    }

    private static String context(String registrationId, String principalName) {
        return registrationId + "|" + principalName;
    }

    private static OAuth2AuthorizedClient withTokenValues(OAuth2AuthorizedClient client, UnaryOperator<String> transform) {
        OAuth2AccessToken access = client.getAccessToken();
        OAuth2AccessToken transformedAccess = new OAuth2AccessToken(access.getTokenType(),
                transform.apply(access.getTokenValue()), access.getIssuedAt(), access.getExpiresAt(), access.getScopes());
        OAuth2RefreshToken refresh = client.getRefreshToken();
        OAuth2RefreshToken transformedRefresh = refresh == null ? null
                : new OAuth2RefreshToken(transform.apply(refresh.getTokenValue()), refresh.getIssuedAt(), refresh.getExpiresAt());
        return new OAuth2AuthorizedClient(client.getClientRegistration(), client.getPrincipalName(),
                transformedAccess, transformedRefresh);
    }
}
