package dev.mantlekeep.portal.bff.nav;

import dev.mantlekeep.portal.bff.portal.NavNode;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Folds the children's summaries into the rail's tree: a product or instance that answered carries its badge (a
 * count WITH words and a tone); one that was asked and did not answer carries the unknown mark; one with no summary
 * carries nothing. Ancestors of a node carrying attention are opened, so the rail shows the product with a
 * problem without a click. Pure.
 */
final class NavCounts {

    private NavCounts() {}

    static List<NavNode> fold(List<NavNode> nodes, Map<String, Optional<ChildSummary>> summaries) {
        return nodes.stream().map(node -> fold(node, summaries)).toList();
    }

    private static NavNode fold(NavNode node, Map<String, Optional<ChildSummary>> summaries) {
        NavNode folded = node.withChildren(fold(node.children(), summaries));
        if (folded.appId() != null && summaries.containsKey(folded.appId())) {
            Optional<ChildSummary> answer = summaries.get(folded.appId());
            if (answer.isEmpty()) {
                folded = folded.withCount(null, folded.label() + " did not answer: unknown, not quiet", "unknown");
            } else {
                ChildSummary.Badge badge = answer.get().badge();
                folded = badge == null ? folded : folded.withCount(badge.count(), badge.words(), badge.tone());
            }
        }
        boolean attentionBelow = folded.children().stream().anyMatch(NavNode::carriesAttention);
        return attentionBelow ? folded.withOpen(true) : folded;
    }
}
