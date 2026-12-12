package dev.mantlekeep.portal.bff.events;

import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Opens a stream; a reconnect names its last event and gets what it missed, from any replica.
 * Reads only and governs nothing, so it is not a Manager.
 */
@Service
public class ShellEventStreams {

    private final ShellEventStore store;
    private final ShellEventBroadcaster broadcaster;

    public ShellEventStreams(ShellEventStore store, ShellEventBroadcaster broadcaster) {
        this.store = store;
        this.broadcaster = broadcaster;
    }

    public SseEmitter open(Long lastEventId) {
        SseEmitter stream = broadcaster.open();
        if (lastEventId != null) {
            // Registered first, replayed second: a live event during replay may arrive twice, never zero times.
            store.after(lastEventId).forEach(event -> broadcaster.send(stream, event));
        }
        return stream;
    }
}
