package dev.mantlekeep.portal.bff.nav;

import java.util.List;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * What a child says needs the person ({@code GET …/summary}): how many things wait for
 * them ({@code waiting}: critical), how many need attention ({@code attention}: warn), and the items behind the
 * numbers, each with its state in words and the child's own path to act on it. Role-filtered by the child, as the
 * person. Defaults: a child that sends numbers only still counts.
 */
public record ChildSummary(int waiting, int attention, List<Item> items) {

    public ChildSummary {
        waiting = Math.max(0, waiting);
        attention = Math.max(0, attention);
        items = items == null ? List.of() : List.copyOf(items);
    }

    /** One thing that needs the person: {@code state} ok | warn | critical | unknown, {@code since} an instant or null. */
    public record Item(String state, String words, @Nullable String href, @Nullable String since) {
        public Item {
            state = state == null || state.isBlank() ? "unknown" : state;
            words = words == null ? "" : words;
            href = href == null || href.isBlank() ? null : href;
            since = since == null || since.isBlank() ? null : since;
        }
    }

    static ChildSummary from(JsonNode node) {
        List<Item> items = new java.util.ArrayList<>();
        for (JsonNode item : node.path("items")) {
            items.add(new Item(item.path("state").asString(null), item.path("words").asString(""),
                    item.path("href").asString(null), item.path("since").asString(null)));
        }
        return new ChildSummary(node.path("waiting").asInt(0), node.path("attention").asInt(0), items);
    }

    /** The badge: waiting first (critical), else attention (warn), else none. */
    @Nullable Badge badge() {
        if (waiting > 0) {
            return new Badge(waiting, waiting + " waiting for you now", "critical");
        }
        if (attention > 0) {
            return new Badge(attention, attention + (attention == 1 ? " needs" : " need") + " attention", "warn");
        }
        return null;
    }

    record Badge(int count, String words, String tone) {}
}
