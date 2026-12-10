package dev.mantlekeep.portal.bff.events;

import java.util.List;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.stereotype.Repository;

/** The shared event log in Postgres; any replica reads what came after an id. */
@Repository
public class ShellEventStore {

    private static final int REPLAY_LIMIT = 500;

    private final JdbcOperations jdbc;

    public ShellEventStore(JdbcOperations jdbc) {
        this.jdbc = jdbc;
    }

    public List<ShellEvent> after(long lastEventId) {
        return jdbc.query("SELECT id, kind, body FROM portal_shell_event WHERE id > ? ORDER BY id LIMIT ?",
                (row, number) -> new ShellEvent(row.getLong("id"), row.getString("kind"), row.getString("body")),
                lastEventId, REPLAY_LIMIT);
    }

    public long latestId() {
        Long latest = jdbc.queryForObject("SELECT coalesce(max(id), 0) FROM portal_shell_event", Long.class);
        return latest == null ? 0 : latest;
    }
}
