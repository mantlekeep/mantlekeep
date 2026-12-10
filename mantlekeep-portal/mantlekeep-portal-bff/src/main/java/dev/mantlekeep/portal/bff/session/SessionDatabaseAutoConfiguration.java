package dev.mantlekeep.portal.bff.session;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.session.autoconfigure.SessionProperties;
import org.springframework.boot.session.autoconfigure.SessionTimeout;
import org.springframework.boot.session.jdbc.autoconfigure.JdbcSessionAutoConfiguration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;

/**
 * What a request costs the session database: one read, and a write only when something changed. Puts
 * {@link RequestScopedSessionRepository} over {@link LastAccessThrottlingSessionRepository} over Spring
 * Session JDBC as the {@code @Primary} repository the session filter takes, and binds the per-request
 * memo just outside that filter. An auto-configuration ordered AFTER Boot's: a SessionRepository bean
 * declared in ordinary configuration would make Boot's JDBC session setup back off entirely.
 */
@AutoConfiguration(after = JdbcSessionAutoConfiguration.class)
@ConditionalOnBean(JdbcIndexedSessionRepository.class)
public class SessionDatabaseAutoConfiguration {

    @Bean
    @Primary
    public RequestScopedSessionRepository requestScopedSessionRepository(JdbcIndexedSessionRepository jdbcSessions,
            SessionTimeout sessionTimeout,
            @Value("${mantlekeep.portal.session.last-access-write-interval}") Duration writeInterval) {
        Duration timeout = sessionTimeout.getTimeout();
        if (timeout != null && writeInterval.compareTo(timeout) >= 0) {
            throw new IllegalStateException("mantlekeep.portal.session.last-access-write-interval (" + writeInterval
                    + ") must be shorter than the session timeout (" + timeout + ")");
        }
        LastAccessThrottlingSessionRepository throttled = new LastAccessThrottlingSessionRepository(jdbcSessions,
                writeInterval);
        return new RequestScopedSessionRepository(throttled);
    }

    /** Just before Spring Session's filter, so its closing commit still sees the request's memo. */
    @Bean
    public FilterRegistrationBean<SessionReadOnceFilter> sessionReadOnceFilter(SessionProperties sessionProperties) {
        FilterRegistrationBean<SessionReadOnceFilter> registration =
                new FilterRegistrationBean<>(new SessionReadOnceFilter());
        registration.setOrder(sessionProperties.getServlet().getFilterOrder() - 1);
        return registration;
    }
}
