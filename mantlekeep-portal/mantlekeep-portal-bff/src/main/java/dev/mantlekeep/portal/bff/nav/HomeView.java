package dev.mantlekeep.portal.bff.nav;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * {@code GET /api/shell/home}: what needs the person now, folded from every shown component's summary.
 * {@code items} loudest first, each a link into the tree; {@code unknown} names every
 * component that could not be counted and why, so quiet never passes for healthy. Paths are browser paths.
 */
public record HomeView(Instant asOf, List<Item> items, List<Unknown> unknown) {

    public HomeView {
        items = items == null ? List.of() : List.copyOf(items);
        unknown = unknown == null ? List.of() : List.copyOf(unknown);
    }

    /** One row: its state in words, what, where (the component's label and the page that acts on it), since when. */
    public record Item(String state, String words, Where where, @Nullable String since) {}

    public record Where(String label, @Nullable String href) {}

    /** A component with no count: {@code words} says why ("has no summary yet", "did not answer"). */
    public record Unknown(String appId, String label, String words) {}

    /** The same view for a portal reached under {@code contextPath}. */
    public HomeView under(String contextPath) {
        if (contextPath.isEmpty()) {
            return this;
        }
        return new HomeView(asOf, items.stream().map(item -> new Item(item.state(), item.words(),
                new Where(item.where().label(), item.where().href() == null ? null : contextPath + item.where().href()),
                item.since())).toList(), unknown);
    }
}
