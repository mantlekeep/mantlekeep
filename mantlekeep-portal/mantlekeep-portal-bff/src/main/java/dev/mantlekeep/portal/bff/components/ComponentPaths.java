package dev.mantlekeep.portal.bff.components;

import dev.mantlekeep.portal.bff.apps.AppRegistry;
import dev.mantlekeep.portal.bff.apps.ChildApp;
import java.util.List;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;

/**
 * Which requests are a UI-only component's API calls ({@code /apps/<id>/api/**}), for the one thing the BFF owns there
 * because no child server does: they send the shell's CSRF token, so a page elsewhere cannot make the BFF act as the
 * person with their cookie alone. The component's PAGES are the portal's UI app's, at {@code /screens/<id>/}.
 */
@Component
public class ComponentPaths {

    private final RequestMatcher apiCalls;

    public ComponentPaths(AppRegistry registry) {
        List<ChildApp> components = registry.apps().stream().filter(app -> app.componentBundle().isPresent()).toList();
        this.apiCalls = components.isEmpty() ? request -> false : new OrRequestMatcher(components.stream()
                .map(app -> (RequestMatcher) PathPatternRequestMatcher.withDefaults().matcher("/apps/" + app.id() + "/api/**"))
                .toList());
    }

    /** A component's calls to its backend, proxied with the child token. */
    public RequestMatcher apiCalls() {
        return apiCalls;
    }
}
