package dev.mantlekeep.portal.bff.tokenstore;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;

/**
 * A short per-replica cache of OPENED login tokens in front of the sealed store, so a signed-in request
 * does not re-read and re-open {@code oauth2_authorized_client} every time. Memory only: nothing more
 * is written anywhere. An entry lives at most {@code timeToLive} and never past its access token's
 * expiry; a save or remove on this replica drops it at once; a removal by another replica is seen
 * within one TTL. Keyed as the store is, by (registration, principal).
 */
public final class CachingAuthorizedClientService implements OAuth2AuthorizedClientService {

    /** Above this many entries, a miss first drops the stale ones (entries are one per signed-in person). */
    private static final int SWEEP_ABOVE = 10_000;

    private record Key(String registrationId, String principalName) {}

    private record Entry(OAuth2AuthorizedClient client, Instant freshUntil) {}

    private final OAuth2AuthorizedClientService delegate;
    private final Duration timeToLive;
    private final Clock clock;
    private final Map<Key, Entry> entries = new ConcurrentHashMap<>();

    public CachingAuthorizedClientService(OAuth2AuthorizedClientService delegate, Duration timeToLive, Clock clock) {
        if (timeToLive.isNegative() || timeToLive.isZero()) {
            throw new IllegalArgumentException("the login-token cache TTL must be positive: " + timeToLive);
        }
        this.delegate = delegate;
        this.timeToLive = timeToLive;
        this.clock = clock;
    }

    @Override
    @SuppressWarnings("unchecked") // the store holds OAuth2AuthorizedClient; T is the caller's view of it
    public <T extends OAuth2AuthorizedClient> @Nullable T loadAuthorizedClient(String registrationId,
            String principalName) {
        Key key = new Key(registrationId, principalName);
        Instant now = clock.instant();
        Entry cached = entries.get(key);
        if (cached != null && now.isBefore(cached.freshUntil())) {
            return (T) cached.client();
        }
        OAuth2AuthorizedClient loaded = delegate.loadAuthorizedClient(registrationId, principalName);
        if (loaded == null) {
            entries.remove(key);
            return null;
        }
        remember(key, loaded, now);
        return (T) loaded;
    }

    @Override
    public void saveAuthorizedClient(OAuth2AuthorizedClient authorizedClient, Authentication principal) {
        delegate.saveAuthorizedClient(authorizedClient, principal);
        entries.remove(new Key(authorizedClient.getClientRegistration().getRegistrationId(), principal.getName()));
    }

    @Override
    public void removeAuthorizedClient(String registrationId, String principalName) {
        delegate.removeAuthorizedClient(registrationId, principalName);
        entries.remove(new Key(registrationId, principalName));
    }

    private void remember(Key key, OAuth2AuthorizedClient client, Instant now) {
        if (entries.size() > SWEEP_ABOVE) {
            entries.values().removeIf(entry -> !now.isBefore(entry.freshUntil()));
        }
        Instant freshUntil = now.plus(timeToLive);
        Instant expiresAt = client.getAccessToken().getExpiresAt();
        if (expiresAt != null && expiresAt.isBefore(freshUntil)) {
            freshUntil = expiresAt;
        }
        entries.put(key, new Entry(client, freshUntil));
    }
}
