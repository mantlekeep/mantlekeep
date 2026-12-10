package dev.mantlekeep.portal.bff.nav;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * One answer per key, kept for a short while: the rail asks for the nav on every page and the status line's
 * interval, and a child need not be asked each time. Per replica, in memory, never a token.
 */
public final class Recent<T> {

    private record Kept<T>(T value, Instant until) {}

    private final Duration keepFor;
    private final Clock clock;
    private final Map<String, Kept<T>> kept = new ConcurrentHashMap<>();

    public Recent(Duration keepFor, Clock clock) {
        this.keepFor = keepFor;
        this.clock = clock;
    }

    public T get(String key, Supplier<T> fresh) {
        Instant now = clock.instant();
        Kept<T> held = kept.get(key);
        if (held != null && held.until().isAfter(now)) {
            return held.value();
        }
        T value = fresh.get();
        kept.put(key, new Kept<>(value, now.plus(keepFor)));
        return value;
    }

    /** The last answer kept for {@code key}, however old: what was last shown, never a new call. */
    public Optional<T> last(String key) {
        Kept<T> held = kept.get(key);
        return held == null ? Optional.empty() : Optional.of(held.value());
    }

    /** Forgets a person's answers (their sign-out, or a test). */
    public void forget(String key) {
        kept.remove(key);
    }
}
