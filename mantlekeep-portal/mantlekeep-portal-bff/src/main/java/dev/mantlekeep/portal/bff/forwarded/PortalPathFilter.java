package dev.mantlekeep.portal.bff.forwarded;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * The portal's own path ({@code /<portal-id>/}, where the edge serves it) answers on the direct port
 * too: a request reaching the BFF at its root (no edge's subpath, so no context path) for {@code /alpha/x}
 * is served exactly as {@code /x}. A child's links name its path under the portal ({@code /alpha/apps/<id>/…})
 * in every environment, so they resolve on the direct port as they do through the edge. Nothing else moves:
 * security, the session cookie and the login redirect see the path without the prefix, as for {@code /x}.
 * Marks the request {@link #AT_PORTAL_PATH} so a child route knows the browser already uses the portal's path.
 */
public final class PortalPathFilter extends OncePerRequestFilter {

    /** Request attribute: the portal's path ({@code /<portal-id>}), present when the browser asked for it on the direct port. */
    public static final String AT_PORTAL_PATH = PortalPathFilter.class.getName() + ".atPortalPath";
    /** The BFF's own top-level paths: a portal named like one would hide it on the direct port. */
    private static final Set<String> RESERVED = Set.of("apps", "api", "shell", "screens", "actuator",
            "oauth2", "login", "logout", "error");

    private final String portalPath;

    public PortalPathFilter(String portalId) {
        if (RESERVED.contains(portalId)) {
            throw new IllegalArgumentException("a portal id cannot be one of the portal's own paths " + RESERVED
                    + ": " + portalId);
        }
        this.portalPath = "/" + portalId;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String uri = request.getRequestURI();
        boolean atPortalPath = request.getContextPath().isEmpty()
                && (uri.equals(portalPath) || uri.startsWith(portalPath + "/"));
        if (!atPortalPath) {
            chain.doFilter(request, response);
            return;
        }
        request.setAttribute(AT_PORTAL_PATH, portalPath);
        chain.doFilter(new WithoutPortalPath(request, portalPath), response);
    }

    /**
     * The path the browser reaches this portal under, for the links an answer names: the edge's subpath (the
     * context path), else {@code /<portal-id>} when the browser asked for the portal's own path on the direct
     * port, else "". A page at {@code /alpha/apps/reports/} on the direct port is then given
     * {@code /alpha/…} links, so the shell finds the nav entry it is under.
     */
    public static String browserPath(HttpServletRequest request) {
        String contextPath = request.getContextPath();
        if (!contextPath.isEmpty()) {
            return contextPath;
        }
        return request.getAttribute(AT_PORTAL_PATH) instanceof String portalPath ? portalPath : "";
    }

    // Like ForwardedHeaderFilter: an async or error dispatch must see the same (wrapped) request.
    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }

    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

    /** The request as if it had asked for the path without the portal's prefix. */
    private static final class WithoutPortalPath extends HttpServletRequestWrapper {

        private final String uri;
        private final String servletPath;

        WithoutPortalPath(HttpServletRequest request, String portalPath) {
            super(request);
            String rest = request.getRequestURI().substring(portalPath.length());
            this.uri = rest.isEmpty() ? "/" : rest;
            String servlet = request.getServletPath();
            this.servletPath = servlet.startsWith(portalPath) ? servlet.substring(portalPath.length()) : servlet;
        }

        @Override
        public String getRequestURI() {
            return uri;
        }

        @Override
        public String getServletPath() {
            return servletPath.isEmpty() && getPathInfo() == null ? "/" : servletPath;
        }

        @Override
        public StringBuffer getRequestURL() {
            StringBuffer url = new StringBuffer(getScheme()).append("://").append(getServerName());
            int port = getServerPort();
            if (!("http".equals(getScheme()) && port == 80) && !("https".equals(getScheme()) && port == 443)) {
                url.append(':').append(port);
            }
            return url.append(uri);
        }
    }
}
