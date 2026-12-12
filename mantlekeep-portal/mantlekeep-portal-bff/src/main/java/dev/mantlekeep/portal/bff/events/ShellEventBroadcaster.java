package dev.mantlekeep.portal.bff.events;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.SmartLifecycle;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * The open SSE streams on THIS replica. On shutdown it ends them first (highest phase), so each
 * browser reconnects, with Last-Event-ID, to a replica that is staying up.
 */
@Component
public class ShellEventBroadcaster implements SmartLifecycle {

    /** How long a browser waits before it reconnects a dropped stream. */
    static final long RECONNECT_MILLIS = 3_000;

    private final Set<SseEmitter> streams = ConcurrentHashMap.newKeySet();
    private volatile boolean running;

    public SseEmitter open() {
        SseEmitter stream = new SseEmitter(0L);
        stream.onCompletion(() -> streams.remove(stream));
        stream.onTimeout(() -> streams.remove(stream));
        stream.onError(error -> streams.remove(stream));
        streams.add(stream);
        // A first line now, so the browser sees the stream open at once (the shell's status line says
        // "live") instead of "connecting" until the first keep-alive, up to 15 s later. It also sets the browser's
        // reconnect pace: 3 s after a drop, never a tight loop.
        try {
            stream.send(SseEmitter.event().comment("open").reconnectTime(RECONNECT_MILLIS));
        } catch (IOException | IllegalStateException e) {
            streams.remove(stream);
        }
        return stream;
    }

    /** Whether this replica still holds the stream open (a closed one is forgotten at its next send). */
    public boolean holds(SseEmitter stream) {
        return streams.contains(stream);
    }

    private void comment(SseEmitter stream, String text) {
        try {
            stream.send(SseEmitter.event().comment(text));
        } catch (IOException | IllegalStateException e) {
            streams.remove(stream);
        }
    }

    public void send(SseEmitter stream, ShellEvent event) {
        try {
            stream.send(SseEmitter.event().id(Long.toString(event.id())).name(event.kind()).data(event.body()));
        } catch (IOException | IllegalStateException e) {
            streams.remove(stream);
        }
    }

    public void broadcast(ShellEvent event) {
        streams.forEach(stream -> send(stream, event));
    }

    /** A comment line every 15 s keeps idle streams open through proxies. */
    @Scheduled(fixedRate = 15_000)
    public void keepAlive() {
        streams.forEach(stream -> comment(stream, "keep-alive"));
    }

    public int openStreams() {
        return streams.size();
    }

    @Override
    public void start() {
        running = true;
    }

    @Override
    public void stop() {
        running = false;
        streams.forEach(SseEmitter::complete);
        streams.clear();
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public int getPhase() {
        return Integer.MAX_VALUE;
    }
}
