package dev.mantlekeep.portal.bff.events;

import dev.mantlekeep.portal.bff.forwarded.PortalPathFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * The shell's event stream (SSE), one per tab: the portal's events (Postgres LISTEN/NOTIFY) and, for the signed-in
 * person, their menu's changes ({@link PersonNavStreams}, the live menu).
 */
@RestController
public class ShellEventController {

    private final ShellEventStreams streams;
    private final PersonNavStreams liveMenus;

    public ShellEventController(ShellEventStreams streams, PersonNavStreams liveMenus) {
        this.streams = streams;
        this.liveMenus = liveMenus;
    }

    @GetMapping(path = "/api/shell/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter events(@RequestHeader(name = "Last-Event-ID", required = false) Long lastEventId,
            Authentication person, HttpServletRequest request) {
        SseEmitter stream = streams.open(lastEventId);
        if (person != null) {
            liveMenus.watch(stream, person, PortalPathFilter.browserPath(request));
        }
        return stream;
    }
}
