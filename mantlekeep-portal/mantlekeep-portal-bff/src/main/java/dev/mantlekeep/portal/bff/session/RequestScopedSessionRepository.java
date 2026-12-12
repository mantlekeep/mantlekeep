package dev.mantlekeep.portal.bff.session;

import java.util.HashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;

/**
 * Reads a session from the delegate at most once per request. Spring Session's filter commits twice
 * when the response is committed early (every proxied or streamed body), and the second commit reads
 * the session again: a second database transaction for nothing. Inside a request bound by
 * {@link SessionReadOnceFilter}, a session already read is handed back; outside one (async
 * dispatches, background work) every call reaches the delegate. Nothing outlives the request.
 */
public final class RequestScopedSessionRepository implements SessionRepository<Session> {

    /** The sessions this request has read, by id. Bound only for the length of one request. */
    static final ScopedValue<Map<String, Session>> READ_THIS_REQUEST = ScopedValue.newInstance();

    private final SessionRepository<Session> delegate;

    /** Generic so any repository fits (Spring Session JDBC's session type is not public). */
    @SuppressWarnings("unchecked") // every session handed back to the delegate is one it created or found
    public <S extends Session> RequestScopedSessionRepository(SessionRepository<S> delegate) {
        this.delegate = (SessionRepository<Session>) delegate;
    }

    /** A fresh, empty memo for one request. */
    static Map<String, Session> newRequestMemo() {
        return new HashMap<>();
    }

    @Override
    public Session createSession() {
        return delegate.createSession();
    }

    @Override
    public void save(Session session) {
        delegate.save(session);
    }

    @Override
    public @Nullable Session findById(String id) {
        if (!READ_THIS_REQUEST.isBound()) {
            return delegate.findById(id);
        }
        Map<String, Session> read = READ_THIS_REQUEST.get();
        Session session = read.get(id);
        if (session != null && session.getId().equals(id)) {
            return session;
        }
        session = delegate.findById(id);
        if (session != null) {
            read.put(id, session);
        }
        return session;
    }

    @Override
    public void deleteById(String id) {
        if (READ_THIS_REQUEST.isBound()) {
            READ_THIS_REQUEST.get().remove(id);
        }
        delegate.deleteById(id);
    }
}
