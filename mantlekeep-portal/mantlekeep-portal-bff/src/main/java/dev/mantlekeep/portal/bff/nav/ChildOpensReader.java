package dev.mantlekeep.portal.bff.nav;

import dev.mantlekeep.portal.bff.apps.AppRegistry;
import dev.mantlekeep.portal.bff.apps.ChildApp;
import dev.mantlekeep.portal.bff.portal.ChildOpens;
import dev.mantlekeep.portal.bff.portal.KnownOpens;
import dev.mantlekeep.portal.bff.portal.OpensAnswer;
import dev.mantlekeep.portal.bff.portal.PortalComponent;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.springframework.security.core.Authentication;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Asks each child that registers {@code opens} what this person may open of it, as the person, all at once (one slow
 * child never stalls the rail), kept per person for a short while. A
 * child that did not answer, refused the question, or answered without {@code open} is unknown: its pages stay,
 * marked so, never hidden on a guess. The last answers are what the request check reads ({@link KnownOpens}).
 */
public class ChildOpensReader implements KnownOpens {

    static final Duration KEEP_FOR = Duration.ofSeconds(10);

    private final AppRegistry registry;
    private final ChildReader reader;
    private final JsonMapper json = JsonMapper.builder().build();
    private final Recent<ChildOpens> recent;

    public ChildOpensReader(AppRegistry registry, ChildReader reader, Clock clock) {
        this.registry = registry;
        this.reader = reader;
        this.recent = new Recent<>(KEEP_FOR, clock);
    }

    /** The answers of the children behind {@code asking}, for the person. */
    public ChildOpens read(Authentication person, List<PortalComponent> asking) {
        if (asking.isEmpty()) {
            return ChildOpens.EVERYTHING;
        }
        return recent.get(person.getName(), () -> readNow(person, asking));
    }

    @Override
    public ChildOpens lastFor(Authentication person) {
        return recent.last(person.getName()).orElse(ChildOpens.EVERYTHING);
    }

    private ChildOpens readNow(Authentication person, List<PortalComponent> asking) {
        Map<String, CompletableFuture<Optional<OpensAnswer>>> pending = new LinkedHashMap<>();
        for (PortalComponent component : asking) {
            Optional<ChildApp> child = registry.find(component.appId());
            if (child.isEmpty() || component.opens() == null) {
                continue;
            }
            pending.put(component.appId(), CompletableFuture.supplyAsync(
                    () -> reader.read(child.get(), component.opens(), person).flatMap(this::answer),
                    Thread.ofVirtual()::start));
        }
        Map<String, Optional<OpensAnswer>> answers = new LinkedHashMap<>();
        pending.forEach((appId, future) -> answers.put(appId, future.exceptionally(error -> Optional.empty()).join()));
        return new ChildOpens(answers);
    }

    /** {"open": bool, "views": {"/path": bool}, "why": "..."}; no boolean {@code open} is no answer. */
    private Optional<OpensAnswer> answer(String body) {
        JsonNode node = json.readTree(body);
        if (!node.path("open").isBoolean()) {
            return Optional.empty();
        }
        Map<String, Boolean> views = new LinkedHashMap<>();
        node.path("views").properties().forEach(view -> {
            if (view.getValue().isBoolean()) {
                views.put(view.getKey(), view.getValue().booleanValue());
            }
        });
        return Optional.of(new OpensAnswer(node.path("open").booleanValue(), views, node.path("why").asString(null)));
    }
}
