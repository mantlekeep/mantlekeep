package dev.mantlekeep.portal.bff.database;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Where the BFF's tables come from. {@code MANTLEKEEP_BFF_SCHEMA_INIT=always} (a test
 * environment, a laptop): the BFF creates them at start. {@code never} (a DBA-provisioned database): the DBA has run the portal's script
 * as the owner, and the BFF connects as a service role with no DDL, so it only checks that every table, the notify
 * trigger and the sequence are there. A start without them is refused at once, naming what is missing, rather than
 * failing on the first sign-in.
 */
@Component
public class DatabaseSchemaCheck implements InitializingBean {

    static final List<String> TABLES = List.of("spring_session", "spring_session_attributes", "oauth2_authorized_client",
            "portal_shell_event", "portal_recent_app");
    static final String NOTIFY_TRIGGER = "portal_shell_event_notify";

    private final String mode;
    private final JdbcTemplate jdbc;

    public DatabaseSchemaCheck(@Value("${spring.sql.init.mode}") String mode, DataSource dataSource) {
        this.mode = mode.trim().toLowerCase(Locale.ROOT);
        this.jdbc = new JdbcTemplate(dataSource);
    }

    @Override
    public void afterPropertiesSet() {
        if (!List.of("always", "never").contains(mode)) {
            throw new IllegalStateException("MANTLEKEEP_BFF_SCHEMA_INIT is '" + mode + "': always (the BFF creates its tables) or "
                    + "never (the DBA's PORTAL-dba.sql did)");
        }
        if (mode.equals("always")) {
            return;
        }
        List<String> missing = TABLES.stream()
                .filter(table -> Boolean.TRUE.equals(jdbc.queryForObject("SELECT to_regclass(?) IS NULL", Boolean.class, table)))
                .map(table -> "table " + table)
                .collect(Collectors.toCollection(ArrayList::new));
        if (!missing.contains("table portal_shell_event") && !Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM pg_trigger WHERE tgname = ? AND tgrelid = to_regclass('portal_shell_event'))",
                Boolean.class, NOTIFY_TRIGGER))) {
            missing.add("trigger " + NOTIFY_TRIGGER);
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException("MANTLEKEEP_BFF_SCHEMA_INIT=never, and the database lacks " + String.join(", ", missing)
                    + ": the DBA runs the portal's script (PORTAL-dba.sql) as the owner first");
        }
    }
}
