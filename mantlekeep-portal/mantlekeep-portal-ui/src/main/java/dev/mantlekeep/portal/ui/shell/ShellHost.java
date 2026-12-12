package dev.mantlekeep.portal.ui.shell;

import dev.mantlekeep.portal.ui.PortalLook;

/**
 * {@code /shell/host.json}: what the shell asks its host. Where the portal's home, the person, the nav,
 * the events and sign-in/out are, and how this deployment looks. Every path is under the path the portal is
 * reached under (an edge's subpath, e.g. {@code /alpha}; empty when direct); the API paths are the BFF's, reached
 * through this UI app on the same origin. Public: it names endpoints and settings, never a person or token.
 *
 * @param signInReturn  the query name sign-in takes the page to come back to in ({@code to})
 * @param apps          where a component's API is ({@code <apps>/<id>/api/...}), which its page at
 *                      {@code <screens>/<id>/} reaches by the same id
 * @param needsContract the lowest API contract number this UI works with; the BFF publishes its own on {@code me}
 */
public record ShellHost(String brand, String home, String me, String nav, String events, String csrf, String signIn,
        String signOut, ShellSettings.Environment environment, boolean crossEnvironment, String layout,
        String signInReturn, String apps, String screens, int needsContract) {

    static ShellHost of(ShellSettings settings, PortalLook look, String contextPath) {
        return new ShellHost(settings.brand(), contextPath + "/", contextPath + "/api/shell/me",
                contextPath + "/api/shell/nav", contextPath + "/api/shell/events", contextPath + "/api/shell/csrf",
                contextPath + "/api/login", contextPath + "/api/logout", settings.environment(),
                settings.crossEnvironment(), settings.layout(), "to", contextPath + "/apps/", contextPath + "/screens/",
                look.needsContract());
    }
}
