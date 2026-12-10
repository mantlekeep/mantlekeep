package dev.mantlekeep.portal.bff.identity;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;

/**
 * The login registration, built from the identity provider's discovery in the background, never at boot: the portal
 * starts with Keycloak down and finds the registration when Keycloak answers. Until then
 * {@code findByRegistrationId} says "none" and {@link #resolved()} is false, which the request gate and the readiness
 * indicator read. Resolved once, cached. A failure is logged when its reason changes, not once per retry.
 */
public final class LazyClientRegistrations implements ClientRegistrationRepository {

    private static final Logger LOG = LoggerFactory.getLogger(LazyClientRegistrations.class);

    private final String registrationId;
    private final String issuer;
    private final Supplier<ClientRegistration> discovery;
    private final DiscoveryBackoff backoff;
    private final Duration attemptTimeout;
    private volatile @Nullable ClientRegistration resolved;
    private volatile @Nullable String lastError;
    private volatile @Nullable Thread retrying;

    LazyClientRegistrations(String registrationId, String issuer, Supplier<ClientRegistration> discovery,
            DiscoveryBackoff backoff, Duration attemptTimeout) {
        this.registrationId = registrationId;
        this.issuer = issuer;
        this.discovery = discovery;
        this.backoff = backoff;
        this.attemptTimeout = attemptTimeout;
    }

    /** Starts asking in the background: the first attempt at once, then by the backoff, until it is answered. */
    void start() {
        retrying = Thread.ofPlatform().daemon().name("oidc-discovery").start(this::resolveUntilAnswered);
    }

    void stop() {
        Thread thread = retrying;
        if (thread != null) {
            thread.interrupt();
        }
    }

    public boolean resolved() {
        return resolved != null;
    }

    String issuer() {
        return issuer;
    }

    /** Why the provider is not usable yet; null once it is. */
    @Nullable String lastError() {
        return lastError;
    }

    @Override
    public @Nullable ClientRegistration findByRegistrationId(String requestedId) {
        return registrationId.equals(requestedId) ? resolved : null;
    }

    private void resolveUntilAnswered() {
        int failures = 0;
        while (!Thread.currentThread().isInterrupted()) {
            try {
                resolved = Objects.requireNonNull(discoverWithinTimeout());
                lastError = null;
                LOG.info("identity provider {} resolved; sign-in is open", issuer);
                return;
            } catch (RuntimeException failure) {
                failures++;
                noteFailure(failure);
            }
            try {
                Thread.sleep(backoff.waitAfter(failures));
            } catch (InterruptedException interrupted) {
                return;
            }
        }
    }

    /**
     * One attempt, abandoned after {@code attemptTimeout}: Spring's discovery has no read timeout, and a Keycloak that
     * accepts the connection and never answers would otherwise hold this loop for good. An abandoned attempt ends
     * when its socket does; it never delays the next one.
     */
    private ClientRegistration discoverWithinTimeout() {
        FutureTask<ClientRegistration> attempt = new FutureTask<>(discovery::get);
        Thread.ofVirtual().name("oidc-discovery-attempt").start(attempt);
        try {
            return attempt.get(attemptTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException unanswered) {
            attempt.cancel(true);
            throw new IllegalStateException("no answer within " + attemptTimeout.toSeconds() + "s");
        } catch (ExecutionException failed) {
            throw failed.getCause() instanceof RuntimeException cause ? cause : new IllegalStateException(failed.getCause());
        } catch (InterruptedException interrupted) {
            attempt.cancel(true);
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while resolving");
        }
    }

    private void noteFailure(RuntimeException failure) {
        String reason = Objects.requireNonNullElse(failure.getMessage(), failure.getClass().getSimpleName());
        if (!reason.equals(lastError)) {
            LOG.warn("identity provider {} is not usable, retrying until it is: {}", issuer, reason);
        }
        lastError = reason;
    }
}
