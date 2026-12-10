package dev.mantlekeep.portal.bff.shell;

import dev.mantlekeep.portal.bff.apps.ChildApp;

/** One entry in the shell's app list: what the browser may see of a child (never its upstream). */
public record ShellApp(String id, String label, String route) {

    static ShellApp from(ChildApp app) {
        return new ShellApp(app.id(), app.label(), app.route());
    }
}
