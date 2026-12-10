package dev.mantlekeep.portal.ui.screens;

import static org.springframework.web.servlet.function.RequestPredicates.GET;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * A UI-only component's pages: its bundle, packaged at build from {@code portal-components/<id>/} into this UI app's
 * jar, served at {@code /screens/<id>/} by this app itself. No new server per page. Every bundle the jar holds gets
 * its routes; only GET; a path a bundle does not hold is a 404. A bundle names the shell relatively
 * ({@code ../../shell/}) and its API through the host's {@code apps} base ({@code callJson("api/...")}), so the same
 * files work directly and under an edge's subpath ({@code /beta/screens/<id>/}).
 */
@Configuration(proxyBeanMethods = false)
public class ScreenBundleRoutes {

    /** Where the build puts the bundles in the jar: outside the static locations, so nothing serves them but these routes. */
    static final String CLASSPATH_ROOT = "portal-components/";

    private static final Pattern BUNDLE_INDEX = Pattern.compile(".*/" + CLASSPATH_ROOT + "([a-z0-9][a-z0-9-]*)/index\\.html$");

    @Bean
    public RouterFunction<ServerResponse> screenRoutes() {
        List<RouterFunction<ServerResponse>> screens = new ArrayList<>();
        for (String id : bundlesInTheJar()) {
            screens.add(pagesOf(id));
        }
        return screens.stream().reduce(RouterFunction::and)
                .orElseGet(() -> RouterFunctions.route(request -> false, request -> ServerResponse.notFound().build()));
    }

    /** The ids of the bundles packaged in this jar, each a folder of {@code portal-components/} with an index page. */
    static List<String> bundlesInTheJar() {
        try {
            List<String> ids = new ArrayList<>();
            for (Resource index : new PathMatchingResourcePatternResolver()
                    .getResources("classpath*:" + CLASSPATH_ROOT + "*/index.html")) {
                Matcher found = BUNDLE_INDEX.matcher(index.getURL().toString());
                if (found.matches()) {
                    ids.add(found.group(1));
                }
            }
            return ids.stream().sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException("could not list the screens packaged in the jar", e);
        }
    }

    private static RouterFunction<ServerResponse> pagesOf(String id) {
        ClassPathResource root = new ClassPathResource(CLASSPATH_ROOT + id + "/");
        Resource index = root.createRelative("index.html");
        String prefix = "/screens/" + id;
        // Relative, so it stays under an edge's subpath (/beta/screens/<id> to /beta/screens/<id>/).
        URI slash = URI.create(id + "/");
        return RouterFunctions.route(GET(prefix), request -> ServerResponse.status(302).location(slash).build())
                .andRoute(GET(prefix + "/"), request -> ServerResponse.ok().contentType(MediaType.TEXT_HTML).body(index))
                .and(RouterFunctions.resources(prefix + "/**", root));
    }
}
