package dev.mantlekeep.portal.bff.nav;

import dev.mantlekeep.portal.bff.apps.AppRegistry;
import dev.mantlekeep.portal.bff.apps.ChildApp;
import dev.mantlekeep.portal.bff.portal.PortalComponent;
import dev.mantlekeep.portal.bff.portal.PortalManifest;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import org.springframework.security.core.Authentication;
import tools.jackson.databind.json.JsonMapper;

/**
 * Every shown component's summary, read as the person, all at once (one slow child never stalls the rail), kept per
 * person for a short while. A component with no {@code summary} path is not asked; one that did not answer is an
 * empty value, which the nav and the home say in words ("did not answer"), never leave out.
 */
public class Summaries {

    static final Duration KEEP_FOR = Duration.ofSeconds(10);

    private final PortalManifest manifest;
    private final AppRegistry registry;
    private final ChildReader reader;
    private final JsonMapper json = JsonMapper.builder().build();
    private final Recent<Map<String, Optional<ChildSummary>>> recent;

    public Summaries(PortalManifest manifest, AppRegistry registry, ChildReader reader, Clock clock) {
        this.manifest = manifest;
        this.registry = registry;
        this.reader = reader;
        this.recent = new Recent<>(KEEP_FOR, clock);
    }

    /** Per app id (of the components shown to the person that declare a summary): the answer, or empty. */
    public Map<String, Optional<ChildSummary>> read(Authentication person, Set<String> shownAppIds) {
        return recent.get(person.getName() + "\u0000" + String.join(",", shownAppIds), () -> readNow(person, shownAppIds));
    }

    private Map<String, Optional<ChildSummary>> readNow(Authentication person, Set<String> shownAppIds) {
        Map<String, CompletableFuture<Optional<ChildSummary>>> pending = new LinkedHashMap<>();
        for (PortalComponent component : manifest.components()) {
            Optional<ChildApp> child = registry.find(component.appId());
            if (component.summary() == null || child.isEmpty() || !shownAppIds.contains(component.appId())) {
                continue;
            }
            pending.put(component.appId(), CompletableFuture.supplyAsync(
                    () -> reader.read(child.get(), component.summary(), person).map(body -> ChildSummary.from(json.readTree(body))),
                    Thread.ofVirtual()::start));
        }
        Map<String, Optional<ChildSummary>> read = new LinkedHashMap<>();
        pending.forEach((appId, future) -> read.put(appId, future.exceptionally(error -> Optional.empty()).join()));
        return read;
    }
}
