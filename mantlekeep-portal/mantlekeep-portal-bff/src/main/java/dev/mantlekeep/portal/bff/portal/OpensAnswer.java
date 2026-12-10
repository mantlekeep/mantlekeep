package dev.mantlekeep.portal.bff.portal;

import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * A child's answer to "what may this person open of you?" ({@code GET <opens>}, as the person): the component as a
 * whole, and optionally its views by their own paths ({@code "/approvals": false}). A view it does not name follows
 * {@code open}. {@code why} is its words, kept for the logs. It can only narrow what the portal's groups open.
 */
public record OpensAnswer(boolean open, Map<String, Boolean> views, @Nullable String why) {

    public OpensAnswer {
        views = views == null ? Map.of() : Map.copyOf(views);
    }

    /** Whether the child opens the view at {@code viewPath} to the person. */
    public boolean opens(String viewPath) {
        return open && views.getOrDefault(viewPath, true);
    }
}
