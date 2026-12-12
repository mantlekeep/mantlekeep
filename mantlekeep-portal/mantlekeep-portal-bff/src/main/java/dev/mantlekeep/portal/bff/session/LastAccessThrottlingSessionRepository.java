package dev.mantlekeep.portal.bff.session;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;

/**
 * Writes a session's last-access time at most once per {@code writeInterval}. Spring Session marks a
 * session changed on EVERY request (the filter touches its last-access time), so each request costs a
 * write transaction; with this decorator an untouched session costs only its read. Attribute changes
 * are written at once, as before.
 * <p>
 * The price: the stored last access lags by less than one interval, so an idle session ends up to one
 * interval EARLY, never late.
 */
public final class LastAccessThrottlingSessionRepository
        implements SessionRepository<LastAccessThrottlingSessionRepository.ThrottledSession> {

    private final SessionRepository<Session> delegate;
    private final Duration writeInterval;

    /** Generic so any repository fits (Spring Session JDBC's session type is not public). */
    @SuppressWarnings("unchecked") // every session handed back to the delegate is one it created or found
    public <S extends Session> LastAccessThrottlingSessionRepository(SessionRepository<S> delegate,
            Duration writeInterval) {
        if (writeInterval.isNegative() || writeInterval.isZero()) {
            throw new IllegalArgumentException("the last-access write interval must be positive: " + writeInterval);
        }
        this.delegate = (SessionRepository<Session>) delegate;
        this.writeInterval = writeInterval;
    }

    @Override
    public ThrottledSession createSession() {
        return new ThrottledSession(delegate.createSession(), writeInterval);
    }

    @Override
    public void save(ThrottledSession session) {
        delegate.save(session.delegate);
    }

    @Override
    public @Nullable ThrottledSession findById(String id) {
        Session found = delegate.findById(id);
        return found == null ? null : new ThrottledSession(found, writeInterval);
    }

    @Override
    public void deleteById(String id) {
        delegate.deleteById(id);
    }

    /** The stored session, except that a last-access touch inside the interval is not recorded. */
    public static final class ThrottledSession implements Session {

        private final Session delegate;
        private final Duration writeInterval;

        ThrottledSession(Session delegate, Duration writeInterval) {
            this.delegate = delegate;
            this.writeInterval = writeInterval;
        }

        @Override
        public void setLastAccessedTime(Instant lastAccessedTime) {
            if (!lastAccessedTime.isBefore(delegate.getLastAccessedTime().plus(writeInterval))) {
                delegate.setLastAccessedTime(lastAccessedTime);
            }
        }

        @Override
        public String getId() {
            return delegate.getId();
        }

        @Override
        public String changeSessionId() {
            return delegate.changeSessionId();
        }

        @Override
        public <T> @Nullable T getAttribute(String attributeName) {
            return delegate.getAttribute(attributeName);
        }

        @Override
        public Set<String> getAttributeNames() {
            return delegate.getAttributeNames();
        }

        @Override
        public void setAttribute(String attributeName, @Nullable Object attributeValue) {
            delegate.setAttribute(attributeName, attributeValue);
        }

        @Override
        public void removeAttribute(String attributeName) {
            delegate.removeAttribute(attributeName);
        }

        @Override
        public Instant getCreationTime() {
            return delegate.getCreationTime();
        }

        @Override
        public Instant getLastAccessedTime() {
            return delegate.getLastAccessedTime();
        }

        @Override
        public void setMaxInactiveInterval(Duration interval) {
            delegate.setMaxInactiveInterval(interval);
        }

        @Override
        public Duration getMaxInactiveInterval() {
            return delegate.getMaxInactiveInterval();
        }

        @Override
        public boolean isExpired() {
            return delegate.isExpired();
        }
    }
}
