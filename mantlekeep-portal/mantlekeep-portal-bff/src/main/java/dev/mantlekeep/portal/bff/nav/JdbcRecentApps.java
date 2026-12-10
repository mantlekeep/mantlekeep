package dev.mantlekeep.portal.bff.nav;

import java.util.List;
import org.springframework.jdbc.core.JdbcOperations;

/**
 * {@link RecentApps} in the BFF's own database ({@code portal_recent_app}, schema/portal-bff.sql): no new service. An
 * open is an upsert of its time; then everything past the newest {@link RecentApps#KEEP} for that person goes.
 */
public class JdbcRecentApps implements RecentApps {

    private final JdbcOperations jdbc;

    public JdbcRecentApps(JdbcOperations jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void opened(String person, String href) {
        jdbc.update("INSERT INTO portal_recent_app (person, href, opened_at) VALUES (?, ?, now()) "
                + "ON CONFLICT (person, href) DO UPDATE SET opened_at = now()", person, href);
        jdbc.update("DELETE FROM portal_recent_app WHERE person = ? AND href NOT IN "
                + "(SELECT href FROM portal_recent_app WHERE person = ? ORDER BY opened_at DESC LIMIT ?)", person, person, KEEP);
    }

    @Override
    public List<String> recent(String person) {
        return jdbc.queryForList("SELECT href FROM portal_recent_app WHERE person = ? ORDER BY opened_at DESC LIMIT ?",
                String.class, person, KEEP);
    }
}
