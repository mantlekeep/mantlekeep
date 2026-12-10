package dev.mantlekeep.portal.bff.portal;

import org.jspecify.annotations.Nullable;

/**
 * One row of "Your apps": an app this person may open, one tap from the top of the
 * rail. Built from the rail's own app rows, so the same rules decide (an app they may not open is never here). A
 * registered team app keeps its label ("Dash starter"); an app the team directory knows reads "team / app" ("payments / api").
 * {@code recent} marks one they opened lately (newest first, before the rest).
 */
public record YourApp(String label, String href, @Nullable String scope, boolean recent) {

    YourApp under(String contextPath) {
        return new YourApp(label, contextPath + href, scope, recent);
    }
}
