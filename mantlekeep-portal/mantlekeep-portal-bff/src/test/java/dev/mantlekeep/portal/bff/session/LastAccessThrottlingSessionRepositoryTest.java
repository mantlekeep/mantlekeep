package dev.mantlekeep.portal.bff.session;

import static org.assertj.core.api.Assertions.assertThat;

import dev.mantlekeep.portal.bff.session.LastAccessThrottlingSessionRepository.ThrottledSession;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The real Spring Session JDBC repository on a real Postgres: a write is seen as a new row version
 * ({@code xmin}) of the session row, so "no write" is read from the database, not assumed.
 */
@EnabledIfEnvironmentVariable(named = "BFF_TEST_JDBC_URL", matches = ".+")
class LastAccessThrottlingSessionRepositoryTest {

    private static final Duration WRITE_INTERVAL = Duration.ofSeconds(60);

    private final DataSource dataSource = new DriverManagerDataSource(System.getenv("BFF_TEST_JDBC_URL"));
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);
    private final LastAccessThrottlingSessionRepository sessions =
            new LastAccessThrottlingSessionRepository(jdbcSessions(dataSource), WRITE_INTERVAL);

    @BeforeEach
    void createTheSessionSchema() {
        if (jdbc.queryForObject("SELECT to_regclass('spring_session') IS NULL", Boolean.class)) {
            new ResourceDatabasePopulator(new ClassPathResource("org/springframework/session/jdbc/schema-postgresql.sql"))
                    .execute(dataSource);
        }
    }

    @Test
    void anUnchangedSessionTouchedInsideTheIntervalIsNotWritten() {
        String id = signedInSession();
        StoredRow before = stored(id);

        ThrottledSession request = sessions.findById(id);
        request.setLastAccessedTime(before.lastAccess().plusSeconds(30));
        assertThat((String) request.getAttribute("person")).isEqualTo("kate");
        sessions.save(request);

        assertThat(stored(id)).as("the session row after an unchanged request").isEqualTo(before);
    }

    @Test
    void lastAccessIsWrittenAtMostOncePerInterval() {
        String id = signedInSession();
        Instant created = stored(id).lastAccess();

        touch(id, created.plusSeconds(30));
        assertThat(stored(id).lastAccess()).as("+30 s").isEqualTo(created);
        touch(id, created.plusSeconds(61));
        assertThat(stored(id).lastAccess()).as("+61 s").isEqualTo(created.plusSeconds(61));
        touch(id, created.plusSeconds(90));
        assertThat(stored(id).lastAccess()).as("+90 s").isEqualTo(created.plusSeconds(61));
        touch(id, created.plusSeconds(122));
        assertThat(stored(id).lastAccess()).as("+122 s").isEqualTo(created.plusSeconds(122));
    }

    @Test
    void anAttributeChangeIsWrittenAtOnce() {
        String id = signedInSession();
        Instant created = stored(id).lastAccess();

        ThrottledSession request = sessions.findById(id);
        request.setLastAccessedTime(created.plusSeconds(5));
        request.setAttribute("person", "stella");
        sessions.save(request);

        assertThat((String) sessions.findById(id).getAttribute("person")).isEqualTo("stella");
    }

    @Test
    void aSessionIdlePastItsTimeoutStillEnds() throws InterruptedException {
        ThrottledSession session = sessions.createSession();
        session.setMaxInactiveInterval(Duration.ofSeconds(1));
        session.setAttribute("person", "kate");
        sessions.save(session);
        touch(session.getId(), Instant.now());

        Thread.sleep(1_200);

        assertThat(sessions.findById(session.getId())).as("a session idle past its timeout").isNull();
    }

    private String signedInSession() {
        ThrottledSession session = sessions.createSession();
        session.setAttribute("person", "kate");
        sessions.save(session);
        return session.getId();
    }

    private void touch(String id, Instant at) {
        ThrottledSession request = sessions.findById(id);
        request.setLastAccessedTime(at);
        sessions.save(request);
    }

    private record StoredRow(String version, Instant lastAccess) {}

    private StoredRow stored(String id) {
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT xmin::text AS version, last_access_time FROM spring_session WHERE session_id = ?", id);
        return new StoredRow((String) row.get("version"), Instant.ofEpochMilli((Long) row.get("last_access_time")));
    }

    /** As Spring Session's own configuration builds it: each operation in a new transaction. */
    private static JdbcIndexedSessionRepository jdbcSessions(DataSource dataSource) {
        TransactionTemplate transactions = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return new JdbcIndexedSessionRepository(new JdbcTemplate(dataSource), transactions);
    }
}
