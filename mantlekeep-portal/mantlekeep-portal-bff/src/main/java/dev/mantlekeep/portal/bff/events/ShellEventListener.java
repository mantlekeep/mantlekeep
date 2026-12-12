package dev.mantlekeep.portal.bff.events;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import javax.sql.DataSource;
import org.postgresql.PGConnection;
import org.postgresql.PGNotification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.stereotype.Component;

/**
 * One LISTEN per replica, on its OWN connection straight to Postgres ({@code mantlekeep.portal.events.listen-url}):
 * LISTEN is session state, which a transaction-pooling PgBouncer does not keep, and a held connection
 * must not shrink the request pool. A notification only says "something is new": the listener then
 * reads every event after the last one it sent, so a burst or a reconnect loses nothing.
 */
@Component
public class ShellEventListener implements SmartLifecycle {

    private static final Logger LOG = LoggerFactory.getLogger(ShellEventListener.class);
    private static final String CHANNEL = "portal_shell_event";
    private static final int POLL_MILLIS = 500;
    private static final long RETRY_MILLIS = 1_000;

    private final DataSource dataSource;
    private final ShellEventStore store;
    private final ShellEventBroadcaster broadcaster;
    private final AsyncTaskExecutor executor;
    private volatile boolean running;
    private long lastSentId;

    public ShellEventListener(@Value("${mantlekeep.portal.events.listen-url}") String listenUrl,
            @Value("${spring.datasource.username}") String username,
            @Value("${spring.datasource.password}") String password, ShellEventStore store,
            ShellEventBroadcaster broadcaster, @Qualifier("applicationTaskExecutor") AsyncTaskExecutor executor) {
        this.dataSource = new DriverManagerDataSource(listenUrl, username, password);
        this.store = store;
        this.broadcaster = broadcaster;
        this.executor = executor;
    }

    @Override
    public void start() {
        lastSentId = store.latestId();
        running = true;
        executor.execute(this::listenUntilStopped);
    }

    private void listenUntilStopped() {
        while (running) {
            try (Connection connection = dataSource.getConnection()) {
                try (Statement listen = connection.createStatement()) {
                    listen.execute("LISTEN " + CHANNEL);
                }
                sendWhatIsNew();
                PGConnection notifications = connection.unwrap(PGConnection.class);
                while (running) {
                    PGNotification[] received = notifications.getNotifications(POLL_MILLIS);
                    if (received != null && received.length > 0) {
                        sendWhatIsNew();
                    }
                }
            } catch (SQLException e) {
                LOG.warn("shell events: LISTEN connection lost, retrying in {} ms: {}", RETRY_MILLIS, e.getMessage());
                pauseBeforeRetry();
            }
        }
    }

    private void sendWhatIsNew() {
        for (ShellEvent event : store.after(lastSentId)) {
            broadcaster.broadcast(event);
            lastSentId = event.id();
        }
    }

    private void pauseBeforeRetry() {
        try {
            Thread.sleep(RETRY_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            running = false;
        }
    }

    @Override
    public void stop() {
        running = false;
    }

    @Override
    public boolean isRunning() {
        return running;
    }
}
