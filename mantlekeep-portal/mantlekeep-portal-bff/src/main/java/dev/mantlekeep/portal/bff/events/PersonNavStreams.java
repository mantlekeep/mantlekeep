package dev.mantlekeep.portal.bff.events;

import dev.mantlekeep.portal.bff.logging.LogText;
import dev.mantlekeep.portal.bff.nav.PersonNav;
import dev.mantlekeep.portal.bff.portal.PortalNav;
import java.io.IOException;
import java.time.Clock;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.Authentication;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * The live menu: each tab's one stream also carries
 * that person's menu changes. Every 15 s the BFF reads the person's nav again, with the same rules as
 * {@code /api/shell/nav} ({@link PersonNav}: the groups, each child's {@code opens}, the counts as the person), and
 * sends {@code event: nav} with only what changed ({@link NavDiff}); nothing when nothing did. The children's answers
 * are kept 10 s per person, so a person's many tabs cost about one read of each child per tick. Signing out ends the
 * person's streams on this replica with {@code event: signed-out}. Reads only and governs nothing: not a Manager.
 */
public class PersonNavStreams {

    private static final Logger LOG = LoggerFactory.getLogger(PersonNavStreams.class);

    private record Watch(SseEmitter stream, Authentication person, String browserPath, AtomicReference<PortalNav> sent) {}

    private final PersonNav personNav;
    private final ShellEventBroadcaster broadcaster;
    private final Clock clock;
    private final Set<Watch> watches = ConcurrentHashMap.newKeySet();

    public PersonNavStreams(PersonNav personNav, ShellEventBroadcaster broadcaster, Clock clock) {
        this.personNav = personNav;
        this.broadcaster = broadcaster;
        this.clock = clock;
    }

    /** Watches the person's menu on their tab's stream, from the menu they have now (the page read it at load). */
    public void watch(SseEmitter stream, Authentication person, String browserPath) {
        PortalNav now;
        try {
            now = nav(person, browserPath);
        } catch (RuntimeException failed) {
            // The stream still opens; the first menu read that works is then sent whole, as rows added.
            LOG.warn("live menu: {}'s menu not read at the stream's start: {}", LogText.of(person.getName()), LogText.of(failed.getMessage()));
            now = new PortalNav(null, null, null, null, null, null);
        }
        watches.add(new Watch(stream, person, browserPath, new AtomicReference<>(now)));
    }

    /** Every 15 s: each open stream's person's menu, read again; each its own thread, so one slow child stalls no one. */
    @Scheduled(fixedRate = 15_000, initialDelay = 15_000)
    public void tick() {
        watches.removeIf(watch -> !broadcaster.holds(watch.stream()));
        watches.forEach(watch -> Thread.ofVirtual().start(() -> check(watch)));
    }

    /** The same, one stream after another (for a test, and for a caller that must know it is done). */
    void checkNow() {
        watches.removeIf(watch -> !broadcaster.holds(watch.stream()));
        watches.forEach(this::check);
    }

    /** The person signed out: their streams on this replica say so and end. */
    public void end(String personName) {
        watches.removeIf(watch -> {
            if (!watch.person().getName().equals(personName)) {
                return false;
            }
            try {
                watch.stream().send(SseEmitter.event().name("signed-out").data("signed out"));
            } catch (IOException | IllegalStateException gone) {
                // Already closed: nothing to tell.
            }
            watch.stream().complete();
            return true;
        });
    }

    int watching() {
        return watches.size();
    }

    private void check(Watch watch) {
        try {
            PortalNav now = nav(watch.person(), watch.browserPath());
            NavDiff diff = NavDiff.between(watch.sent().get(), now, clock.instant());
            if (diff.isEmpty()) {
                return;
            }
            watch.stream().send(SseEmitter.event().name("nav").data(diff, MediaType.APPLICATION_JSON));
            watch.sent().set(now);
        } catch (IOException | IllegalStateException gone) {
            watches.remove(watch);
        } catch (RuntimeException failed) {
            LOG.warn("live menu: {}'s menu not read again: {}", LogText.of(watch.person().getName()), LogText.of(failed.getMessage()));
        }
    }

    private PortalNav nav(Authentication person, String browserPath) {
        return personNav.navFor(person).under(browserPath);
    }
}
