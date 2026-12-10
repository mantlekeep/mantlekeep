package dev.mantlekeep.portal.bff.identity;

import java.time.Duration;
import java.util.random.RandomGenerator;

/**
 * How long to wait before asking the identity provider again: the initial delay, doubling to the maximum, each wait
 * shortened by up to half at random so replicas that lost Keycloak together do not all ask together. Fixed in code:
 * the outage handling adds no setting.
 */
record DiscoveryBackoff(Duration initial, Duration maximum, RandomGenerator random) {

    private static final Duration ONE_SECOND = Duration.ofSeconds(1);
    private static final Duration THIRTY_SECONDS = Duration.ofSeconds(30);

    static DiscoveryBackoff standard() {
        return new DiscoveryBackoff(ONE_SECOND, THIRTY_SECONDS, RandomGenerator.getDefault());
    }

    /** The wait after {@code failedAttempts} (1 for the first failure) failures in a row. */
    Duration waitAfter(int failedAttempts) {
        long doubled = initial.toMillis() << Math.min(failedAttempts - 1, 20);
        long capped = Math.min(doubled, maximum.toMillis());
        return Duration.ofMillis(capped - (long) (random.nextDouble() * capped / 2));
    }
}
