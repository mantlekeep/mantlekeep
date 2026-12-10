package dev.mantlekeep.portal.bff.apps;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** The embedded adapter: children listed under {@code mantlekeep.portal.apps} (a ConfigMap in the cluster). */
@ConfigurationProperties("mantlekeep.portal")
public record ConfiguredAppRegistry(List<ChildApp> apps) implements AppRegistry {

    public ConfiguredAppRegistry {
        apps = apps == null ? List.of() : List.copyOf(apps);
        Set<String> seen = new HashSet<>();
        for (ChildApp app : apps) {
            if (!seen.add(app.id())) {
                throw new IllegalArgumentException("child app id listed twice: " + app.id());
            }
        }
    }
}
