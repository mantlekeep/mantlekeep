package dev.mantlekeep.portal.bff.nav;

import java.util.List;

/**
 * The apps each person opened lately, per person on the server (a phone and a desk agree), newest first,
 * at most {@link #KEEP} each. Keyed by the app's href as the rail has it ({@code /apps/<id>/}, or My apps' row for an
 * app the team directory knows). Only an app the person may open is recorded; the list is read through their nav again, so an
 * app they may no longer open is never shown either.
 */
public interface RecentApps {

    int KEEP = 5;

    /** Nothing kept (no database in this context): "Your apps" is the rail's order. */
    RecentApps NONE = new RecentApps() {
        @Override
        public void opened(String person, String href) {
            // nothing kept: without a database, "Your apps" stays in the rail's order
        }

        @Override
        public List<String> recent(String person) {
            return List.of();
        }
    };

    void opened(String person, String href);

    /** Newest first, at most {@link #KEEP}. */
    List<String> recent(String person);
}
