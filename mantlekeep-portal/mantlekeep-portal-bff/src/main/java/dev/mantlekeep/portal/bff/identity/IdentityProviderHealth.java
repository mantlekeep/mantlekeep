package dev.mantlekeep.portal.bff.identity;

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;

/**
 * The {@code oidc} readiness check: up once the identity provider has been resolved, down (naming the issuer and the
 * last error) until then. In the readiness group only: in liveness, Kubernetes would kill the pod again.
 */
public final class IdentityProviderHealth implements HealthIndicator {

    private final LazyClientRegistrations registrations;

    IdentityProviderHealth(LazyClientRegistrations registrations) {
        this.registrations = registrations;
    }

    @Override
    public Health health() {
        if (registrations.resolved()) {
            return Health.up().withDetail("issuer", registrations.issuer()).build();
        }
        return Health.down().withDetail("issuer", registrations.issuer())
                .withDetail("error", String.valueOf(registrations.lastError())).build();
    }
}
