package dev.mantlekeep.portal.bff.childtoken;

import java.time.Clock;
import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;

/**
 * Where exchanged child tokens live: this replica's memory and nowhere else (never Postgres, never the
 * browser), as {@link PersonTokenMemory} keeps them, keyed by (child registration, principal). Deliberately
 * NOT a Spring bean: the login store is the only OAuth2AuthorizedClientService the context may inject.
 */
public final class ChildTokenCache implements OAuth2AuthorizedClientService {

    private final PersonTokenMemory<OAuth2AuthorizedClient> memory;

    public ChildTokenCache(Duration refreshAhead, Clock clock) {
        this.memory = new PersonTokenMemory<>(refreshAhead, clock);
    }

    @Override
    @SuppressWarnings("unchecked") // the cache holds OAuth2AuthorizedClient; T is the caller's view of it
    public <T extends OAuth2AuthorizedClient> @Nullable T loadAuthorizedClient(String registrationId,
            String principalName) {
        return (T) memory.find(registrationId, principalName);
    }

    @Override
    public void saveAuthorizedClient(OAuth2AuthorizedClient authorizedClient, Authentication principal) {
        memory.keep(authorizedClient.getClientRegistration().getRegistrationId(), principal.getName(), authorizedClient,
                authorizedClient.getAccessToken().getExpiresAt());
    }

    @Override
    public void removeAuthorizedClient(String registrationId, String principalName) {
        memory.remove(registrationId, principalName);
    }

    /** Drops every child token held for this person: their sign-out ends them on this replica at once. */
    public void forgetPerson(String principalName) {
        memory.forgetPerson(principalName);
    }
}
