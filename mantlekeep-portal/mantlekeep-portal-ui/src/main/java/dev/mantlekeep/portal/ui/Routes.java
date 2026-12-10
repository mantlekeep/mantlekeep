package dev.mantlekeep.portal.ui;

import jakarta.servlet.http.HttpServletRequest;

/** The UI app's two kinds of path: its own (the shell, the hosted pages, the screens) and the ones it only forwards. */
public final class Routes {

    private Routes() {}

    /** The request's path within this app: without an edge's subpath (the context path). */
    public static String within(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }

    /** True for the BFF's API and a child's pages ({@code /api}, {@code /apps}) and this app's own probes. */
    public static boolean forwarded(HttpServletRequest request) {
        String path = within(request);
        return underOrAt(path, "/api") || underOrAt(path, "/apps") || underOrAt(path, "/actuator");
    }

    /** True for a child's pages and its API: what the BFF answers for, in JSON. */
    public static boolean apps(HttpServletRequest request) {
        return underOrAt(within(request), "/apps");
    }

    private static boolean underOrAt(String path, String root) {
        return path.equals(root) || path.startsWith(root + "/");
    }
}
