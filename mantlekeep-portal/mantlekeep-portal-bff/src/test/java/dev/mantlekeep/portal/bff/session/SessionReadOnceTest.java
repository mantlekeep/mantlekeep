package dev.mantlekeep.portal.bff.session;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.session.MapSession;
import org.springframework.session.MapSessionRepository;
import org.springframework.session.Session;
import org.springframework.session.web.http.SessionRepositoryFilter;

/**
 * Spring Session's filter commits the session twice when the response is committed early (a proxied
 * or streamed body), and the second commit READS the session again. Behind the read-once filter a
 * request reads its session from the repository once, however often it commits.
 */
class SessionReadOnceTest {

    private final CountingRepository stored = new CountingRepository();
    private final SessionRepositoryFilter<Session> sessionFilter =
            new SessionRepositoryFilter<>(new RequestScopedSessionRepository(stored));

    @Test
    void aRequestWhoseResponseCommitsEarlyReadsItsSessionOnce() throws Exception {
        String sessionId = storedSession();

        run(sessionId, new HttpServlet() {
            @Override
            protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
                request.getSession(false);
                response.getWriter().write("proxied body");
                response.flushBuffer();
            }
        });

        assertThat(stored.reads).isEqualTo(1);
    }

    @Test
    void eachRequestReadsAfresh() throws Exception {
        String sessionId = storedSession();
        HttpServlet readsTheSession = new HttpServlet() {
            @Override
            protected void doGet(HttpServletRequest request, HttpServletResponse response) {
                request.getSession(false);
            }
        };

        run(sessionId, readsTheSession);
        run(sessionId, readsTheSession);

        assertThat(stored.reads).isEqualTo(2);
    }

    @Test
    void outsideARequestEveryReadReachesTheRepository() {
        String sessionId = storedSession();
        RequestScopedSessionRepository sessions = new RequestScopedSessionRepository(stored);

        sessions.findById(sessionId);
        sessions.findById(sessionId);

        assertThat(stored.reads).isEqualTo(2);
    }

    private String storedSession() {
        MapSession session = stored.createSession();
        session.setAttribute("person", "kate");
        stored.save(session);
        return session.getId();
    }

    private void run(String sessionId, HttpServlet servlet) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/apps/stub/ping");
        String cookie = Base64.getEncoder().encodeToString(sessionId.getBytes(StandardCharsets.UTF_8));
        request.setCookies(new Cookie("SESSION", cookie));
        new MockFilterChain(servlet, new SessionReadOnceFilter(), sessionFilter)
                .doFilter(request, new MockHttpServletResponse());
    }

    /** The stored sessions, counting how often they are read. */
    private static final class CountingRepository extends MapSessionRepository {
        private int reads;

        CountingRepository() {
            super(new ConcurrentHashMap<>());
        }

        @Override
        public MapSession findById(String id) {
            reads++;
            return super.findById(id);
        }
    }
}
