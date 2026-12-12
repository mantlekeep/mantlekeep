package dev.mantlekeep.portal.bff.proxy;

import dev.mantlekeep.portal.bff.logging.LogText;
import static org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.stripPrefix;
import static org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.uri;
import static org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions.route;
import static org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions.http;
import static org.springframework.web.servlet.function.RequestPredicates.path;

import dev.mantlekeep.portal.bff.apps.AppRegistry;
import dev.mantlekeep.portal.bff.apps.ChildApp;
import dev.mantlekeep.portal.bff.apps.PathPrefix;
import dev.mantlekeep.portal.bff.childtoken.ChildTokenIssuer;
import dev.mantlekeep.portal.bff.forwarded.PortalPathFilter;
import dev.mantlekeep.portal.bff.portal.PortalManifest;
import java.net.URI;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.function.HandlerFilterFunction;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerRequest;
import org.springframework.web.servlet.function.ServerResponse;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * One Gateway Server MVC route per registered child: {@code /apps/<id>/**} within this portal to its upstream.
 * A child's browser path is {@code /<portal>/apps/<id>}, the same in every environment (the edge serves
 * each portal at {@code /<portal>/}): X-Forwarded-Prefix always names it, and a child that keeps its route
 * ({@link PathPrefix#KEEP}, a Next.js basePath) receives it whole; any other child receives the rest. Through
 * the edge or on the direct port (which serves the portal's path too, {@link PortalPathFilter}), a child is
 * sent the same. On the direct port a page asked for at the bare {@code /apps/<id>} moves (308) to the portal's
 * path, so the browser's address is the child's own; an edge serving this portal under any other subpath is
 * refused (500), loudly, since every child link would miss. No match, no proxy; a child that cannot be reached
 * is a 502 for that route only. A child configured for a token gets its own on its route
 * ({@link ChildTokenRelay}); any other child gets none. A UI-only component proxies only
 * {@code /apps/<id>/api/**} (never moved: its pages, a screen of the portal's UI app, call it from wherever they
 * are served).
 */
@Configuration(proxyBeanMethods = false)
public class ChildRoutes {

    private static final Logger LOG = LoggerFactory.getLogger(ChildRoutes.class);
    private static final int APP_PREFIX_SEGMENTS = 2;

    @Bean
    public RouterFunction<ServerResponse> childAppRoutes(AppRegistry registry, ChildTokenIssuer childTokens,
            PortalManifest portal) {
        String portalPath = "/" + portal.id();
        return registry.apps().stream()
                .map(app -> routeTo(app, portalPath, childTokens))
                .reduce(RouterFunction::and)
                .orElseGet(() -> RouterFunctions.route(request -> false, request -> ServerResponse.notFound().build()));
    }

    private static RouterFunction<ServerResponse> routeTo(ChildApp app, String portalPath, ChildTokenIssuer childTokens) {
        String route = "/apps/" + app.id();
        String browserPrefix = portalPath + route;
        boolean component = app.componentBundle().isPresent();
        // The API route first: for a component it is the only path that reaches the upstream.
        String proxied = component ? route + "/api/**" : route + "/**";
        RouterFunctions.Builder builder = route("child-" + app.id())
                .route(path(proxied), http())
                .filter(atThePortalsPath(portalPath, browserPrefix, !component))
                .before(uri(app.upstream()))
                .before(ChildRoutes::withoutContextPath)
                .before(pathFor(app, portalPath))
                .before(request -> {
                    request.attributes().put(ChildRequestHeadersFilter.CHILD_PREFIX, browserPrefix);
                    return request;
                });
        if (app.tokenSettings().isPresent()) {
            builder = builder.filter(new ChildTokenRelay(app, childTokens));
        }
        RouterFunction<ServerResponse> proxy = builder.onError(error -> true, (error, request) -> badGateway(app, error)).build();
        return proxy;
    }

    /** The browser must be at the portal's path: refuse an edge's other subpath; move a direct page to it. */
    private static HandlerFilterFunction<ServerResponse, ServerResponse> atThePortalsPath(String portalPath,
            String browserPrefix, boolean movePages) {
        return (request, next) -> {
            String contextPath = request.servletRequest().getContextPath();
            if (!contextPath.isEmpty() && !contextPath.equals(portalPath)) {
                LOG.error("this portal is served under {}, but its children's path is {}: route {}/ to it",
                        contextPath, browserPrefix, portalPath);
                return ServerResponse.status(HttpStatus.INTERNAL_SERVER_ERROR).contentType(MediaType.TEXT_PLAIN)
                        .body("This portal is served under " + contextPath + ", but its children's path is "
                                + browserPrefix + ": the edge must serve it at " + portalPath + "/.\n");
            }
            boolean page = HttpMethod.GET.equals(request.method()) || HttpMethod.HEAD.equals(request.method());
            if (movePages && contextPath.isEmpty() && page && request.attribute(PortalPathFilter.AT_PORTAL_PATH).isEmpty()) {
                String query = request.uri().getRawQuery();
                return ServerResponse.status(HttpStatus.PERMANENT_REDIRECT)
                        .location(URI.create(portalPath + request.uri().getRawPath() + (query == null ? "" : "?" + query)))
                        .build();
            }
            return next.handle(request);
        };
    }

    /** The request within the portal's context path: an edge's subpath is put back only by {@link #pathFor}. */
    private static ServerRequest withoutContextPath(ServerRequest request) {
        String contextPath = request.servletRequest().getContextPath();
        String path = request.uri().getRawPath();
        if (contextPath.isEmpty() || !path.startsWith(contextPath + "/")) {
            return request;
        }
        return withPath(request, path.substring(contextPath.length()));
    }

    /** What the child receives: its route under the portal's path, whole, or the rest after {@code /apps/<id>}. */
    private static Function<ServerRequest, ServerRequest> pathFor(ChildApp app, String portalPath) {
        return app.pathPrefix() == PathPrefix.KEEP
                ? request -> withPath(request, portalPath + request.uri().getRawPath())
                : stripPrefix(APP_PREFIX_SEGMENTS);
    }

    private static ServerRequest withPath(ServerRequest request, String rawPath) {
        URI moved = UriComponentsBuilder.fromUri(request.uri()).replacePath(rawPath).build(true).toUri();
        return ServerRequest.from(request).uri(moved).build();
    }

    /** The cause is logged (class and message only: never a header or body), the browser gets a bare 502. */
    private static ServerResponse badGateway(ChildApp app, Throwable error) {
        LOG.warn("child {} unreachable: {}: {}", app.id(), error.getClass().getSimpleName(), LogText.of(error.getMessage()));
        return ServerResponse.status(HttpStatus.BAD_GATEWAY).build();
    }
}
