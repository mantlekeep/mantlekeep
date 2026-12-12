package dev.mantlekeep.portal.bff.database;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.mantlekeep.portal.bff.nav.JdbcRecentApps;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.postgresql.PGConnection;
import org.postgresql.PGNotification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * A DBA-provisioned database, in a real Postgres: the DBA ran the portal's script as the owner, and the BFF connects as the
 * service role (MANTLEKEEP_BFF_SCHEMA_INIT=never). Everything the BFF does to its tables works; any DDL is refused; a database
 * the script never touched is refused at start, naming what is missing. Run against two databases on a throwaway
 * server: BFF_TEST_SERVICE_JDBC_URL (scripted, as the service) and
 * BFF_TEST_EMPTY_JDBC_URL (empty, same role). Never a running portal's own database.
 */
@EnabledIfEnvironmentVariable(named = "BFF_TEST_SERVICE_JDBC_URL", matches = ".+")
class ServiceRoleDatabaseTest {

    private final String serviceUrl = System.getenv("BFF_TEST_SERVICE_JDBC_URL");
    private final DriverManagerDataSource service = new DriverManagerDataSource(serviceUrl);
    private final JdbcTemplate jdbc = new JdbcTemplate(service);

    @Test
    void theSchemaCheckPassesOnTheScriptedDatabaseAndRefusesAnEmptyOneNamingWhatIsMissing() {
        new DatabaseSchemaCheck("never", service).afterPropertiesSet();
        DriverManagerDataSource empty = new DriverManagerDataSource(System.getenv("BFF_TEST_EMPTY_JDBC_URL"));
        assertThatThrownBy(() -> new DatabaseSchemaCheck("never", empty).afterPropertiesSet())
                .hasMessageContaining("table spring_session").hasMessageContaining("table portal_recent_app")
                .hasMessageContaining("PORTAL-dba.sql");
    }

    @Test
    void theServiceRoleCannotCreateAlterOrDropAnything() {
        for (String ddl : new String[] {"CREATE TABLE proof_ddl (x int)", "ALTER TABLE portal_recent_app ADD COLUMN x int",
                "DROP TABLE portal_shell_event", "TRUNCATE spring_session", "CREATE INDEX proof_ix ON spring_session (creation_time)"}) {
            assertThatThrownBy(() -> jdbc.execute(ddl)).as(ddl).satisfies(ServiceRoleDatabaseTest::insufficientPrivilege);
        }
    }

    @Test
    void sessionsAreCreatedReadAndEndedThroughSpringSessionsOwnRepository() {
        roundTrip(new JdbcIndexedSessionRepository(jdbc, new TransactionTemplate(new DataSourceTransactionManager(service))));
    }

    private static <S extends Session> void roundTrip(SessionRepository<S> sessions) {
        S session = sessions.createSession();
        session.setAttribute("proof", "service role");
        sessions.save(session);
        assertThat(sessions.findById(session.getId()).<String>getAttribute("proof")).isEqualTo("service role");
        sessions.deleteById(session.getId());
        assertThat(sessions.findById(session.getId())).isNull();
    }

    @Test
    void loginTokensAndRecentAppsAreWrittenChangedAndRemoved() {
        jdbc.update("INSERT INTO oauth2_authorized_client (client_registration_id, principal_name, access_token_type,"
                + " access_token_value, access_token_issued_at, access_token_expires_at) VALUES ('keycloak', 'proof', 'Bearer',"
                + " '\\x00'::bytea, now(), now())");
        jdbc.update("UPDATE oauth2_authorized_client SET access_token_value = '\\x01'::bytea WHERE principal_name = 'proof'");
        jdbc.update("DELETE FROM oauth2_authorized_client WHERE principal_name = 'proof'");
        JdbcRecentApps recent = new JdbcRecentApps(jdbc);
        recent.opened("service-proof", "/apps/nextjs-starter/");
        assertThat(recent.recent("service-proof")).containsExactly("/apps/nextjs-starter/");
        jdbc.update("DELETE FROM portal_recent_app WHERE person = 'service-proof'");
    }

    @Test
    void anEventInsertedAsTheServiceIsAnnouncedToAListenerOnItsOwnConnection() throws Exception {
        try (Connection listener = DriverManager.getConnection(serviceUrl); Statement listen = listener.createStatement()) {
            listen.execute("LISTEN portal_shell_event");
            Long id = jdbc.queryForObject("INSERT INTO portal_shell_event (kind, body) VALUES ('proof', ?) RETURNING id",
                    Long.class, Instant.now().toString());
            PGNotification[] heard = listener.unwrap(PGConnection.class).getNotifications(5_000);
            assertThat(heard).extracting(PGNotification::getParameter).contains(String.valueOf(id));
        }
        assertThatThrownBy(() -> jdbc.update("DELETE FROM portal_shell_event WHERE kind = 'proof'"))
                .satisfies(ServiceRoleDatabaseTest::insufficientPrivilege);
    }

    /** Postgres's own answer, whatever its words ("permission denied", "must be owner"): SQLSTATE 42501. */
    private static void insufficientPrivilege(Throwable refused) {
        Throwable cause = refused;
        while (cause.getCause() != null && !(cause instanceof SQLException)) {
            cause = cause.getCause();
        }
        assertThat(cause).isInstanceOf(SQLException.class);
        assertThat(((SQLException) cause).getSQLState()).as(cause.getMessage()).isEqualTo("42501");
    }
}
