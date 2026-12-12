package dev.mantlekeep.portal.bff.childtoken;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

/**
 * Child tokens in this replica's memory and nowhere else, keyed by (child, person), whoever issued them.
 * An entry is served until {@code refreshAhead} before its token expires, so a child never receives a token
 * about to lapse; a token without an expiry is not kept at all.
 */
final class PersonTokenMemory<T> {

    /** Above this many entries, a save first drops the lapsed ones (one per person per child). */
    private static final int SWEEP_ABOVE = 10_000;

    private record Key(String child, String principalName) {}

    private record Entry<T>(T token, Instant servedUntil) {}

    private final Duration refreshAhead;
    private final Clock clock;
    private final Map<Key, Entry<T>> entries = new ConcurrentHashMap<>();

    PersonTokenMemory(Duration refreshAhead, Clock clock) {
        if (refreshAhead.isNegative()) {
            throw new IllegalArgumentException("the child-token refresh margin cannot be negative: " + refreshAhead);
        }
        this.refreshAhead = refreshAhead;
        this.clock = clock;
    }

    @Nullable T find(String child, String principalName) {
        Key key = new Key(child, principalName);
        Entry<T> entry = entries.get(key);
        if (entry == null) {
            return null;
        }
        if (!clock.instant().isBefore(entry.servedUntil())) {
            entries.remove(key, entry);
            return null;
        }
        return entry.token();
    }

    void keep(String child, String principalName, T token, @Nullable Instant expiresAt) {
        Key key = new Key(child, principalName);
        if (expiresAt == null) {
            entries.remove(key);
            return;
        }
        Instant now = clock.instant();
        if (entries.size() > SWEEP_ABOVE) {
            entries.values().removeIf(entry -> !now.isBefore(entry.servedUntil()));
        }
        entries.put(key, new Entry<>(token, expiresAt.minus(refreshAhead)));
    }

    void remove(String child, String principalName) {
        entries.remove(new Key(child, principalName));
    }

    void forgetPerson(String principalName) {
        entries.keySet().removeIf(key -> key.principalName().equals(principalName));
    }
}
