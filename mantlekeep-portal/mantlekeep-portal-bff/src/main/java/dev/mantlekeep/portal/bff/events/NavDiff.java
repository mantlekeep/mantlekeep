package dev.mantlekeep.portal.bff.events;

import dev.mantlekeep.portal.bff.portal.NavNode;
import dev.mantlekeep.portal.bff.portal.PortalNav;
import dev.mantlekeep.portal.bff.portal.YourApp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * What changed in one person's menu between two reads (the live menu):
 * the rows whose own fields changed, the rows that appeared (with the row they sit under) and the ids of rows that
 * went. A row is sent without its children (they are rows of their own), so a change to one badge sends one row.
 * A row's id is what a browser can compute from the same row in {@code /api/shell/nav}: kind, app id, href, scope and
 * label joined by "|" ({@link #id}). {@code yourApps} is the whole "Your apps" list when it changed (an app opened
 * moves to the top), else null. Only ever built from that person's own nav: never a row they may not see.
 */
public record NavDiff(Instant at, List<Row> changed, List<Row> added, List<String> removed, @Nullable List<YourApp> yourApps) {

    /** One row: its id, the id of the row it sits under (null at the top), and the row itself, without children. */
    public record Row(String id, @Nullable String parent, NavNode node) {}

    public NavDiff {
        changed = List.copyOf(changed);
        added = List.copyOf(added);
        removed = List.copyOf(removed);
        yourApps = yourApps == null ? null : List.copyOf(yourApps);
    }

    /** Two reads of one person's nav: the tree's rows, and "Your apps" whole when it changed. */
    public static NavDiff between(PortalNav before, PortalNav after, Instant at) {
        NavDiff rows = between(before.nodes(), after.nodes(), at);
        List<YourApp> apps = before.yourApps().equals(after.yourApps()) ? null : after.yourApps();
        return new NavDiff(at, rows.changed(), rows.added(), rows.removed(), apps);
    }

    public static NavDiff between(List<NavNode> before, List<NavNode> after, Instant at) {
        Map<String, Row> was = rows(before);
        Map<String, Row> is = rows(after);
        List<Row> changed = new ArrayList<>();
        List<Row> added = new ArrayList<>();
        is.forEach((id, row) -> {
            Row old = was.get(id);
            if (old == null) {
                added.add(row);
            } else if (!old.equals(row)) {
                changed.add(row);
            }
        });
        List<String> removed = was.keySet().stream().filter(id -> !is.containsKey(id)).toList();
        return new NavDiff(at, changed, added, removed, null);
    }

    public boolean isEmpty() {
        return changed.isEmpty() && added.isEmpty() && removed.isEmpty() && yourApps == null;
    }

    /** A row's id: what the browser computes from the same row of {@code /api/shell/nav}. */
    public static String id(NavNode node) {
        return String.join("|", node.kind(), orEmpty(node.appId()), orEmpty(node.href()), orEmpty(node.scope()), node.label());
    }

    private static Map<String, Row> rows(List<NavNode> nodes) {
        Map<String, Row> rows = new LinkedHashMap<>();
        collect(nodes, null, rows);
        return rows;
    }

    private static void collect(List<NavNode> nodes, @Nullable String parent, Map<String, Row> rows) {
        for (NavNode node : nodes) {
            String id = id(node);
            rows.put(id, new Row(id, parent, node.withChildren(List.of())));
            collect(node.children(), id, rows);
        }
    }

    private static String orEmpty(@Nullable String value) {
        return value == null ? "" : value;
    }
}
