package dev.mantlekeep.portal.bff.portal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Team scopes and the apps under them, nested as the team directory covers them (My apps' {@code appTree}, in Java): a
 * scope's rows are its own apps then its sub-scopes; a scope nobody is a member of but whose sub-scope they are
 * becomes a root named by its whole path. A scope with nothing under it is dropped: never an empty folder.
 * Pure: it authorises nothing. What goes in was already limited to the person (the team directory's answer, the
 * portal's role rules).
 */
public final class ScopeTree {

    private final Map<String, List<NavNode>> appsByScope = new TreeMap<>();
    private final boolean unknown;

    public ScopeTree() {
        this(false);
    }

    private ScopeTree(boolean unknown) {
        this.unknown = unknown;
    }

    /** A copy to add to: a source's tree is kept per person and must never grow with every nav built from it. */
    public ScopeTree copy() {
        ScopeTree copied = new ScopeTree(unknown);
        appsByScope.forEach((scope, apps) -> copied.appsByScope.put(scope, new ArrayList<>(apps)));
        return copied;
    }

    /** The tree of a source that did not answer: shown as unknown, never as "no teams". */
    public static ScopeTree unknown() {
        return new ScopeTree(true);
    }

    public boolean isUnknown() {
        return unknown;
    }

    /** Declares a scope (a membership) with no app yet; it shows only once an app lands under it. */
    public void scope(ScopePath scope) {
        appsByScope.computeIfAbsent(scope.path(), unused -> new ArrayList<>());
    }

    /** An app leaf under {@code scope}; the leaf already carries its href (and {@code opens} when registered). */
    public void app(ScopePath scope, NavNode leaf) {
        appsByScope.computeIfAbsent(scope.path(), unused -> new ArrayList<>()).add(leaf);
    }

    public boolean isEmpty() {
        return appsByScope.values().stream().allMatch(List::isEmpty);
    }

    /** How many apps the whole tree holds. */
    public int appCount() {
        return appsByScope.values().stream().mapToInt(List::size).sum();
    }

    /** How many roots (teams) the tree shows. */
    public int rootCount() {
        return roots().size();
    }

    /** The scope nodes, roots first, each with its apps then its sub-scopes; {@code teamApps} says where a scope opens. */
    public List<NavNode> nodes(PortalTeamApps teamApps) {
        return roots().stream().map(root -> node(root, root, teamApps)).filter(node -> !node.children().isEmpty()).toList();
    }

    private List<ScopePath> roots() {
        List<ScopePath> known = appsByScope.keySet().stream().map(ScopePath::of).toList();
        return known.stream()
                .filter(scope -> countApps(scope) > 0)
                .filter(scope -> known.stream().noneMatch(other -> !other.equals(scope) && other.covers(scope)))
                .sorted(Comparator.comparing(ScopePath::path)).toList();
    }

    private NavNode node(ScopePath scope, ScopePath root, PortalTeamApps teamApps) {
        List<NavNode> children = new ArrayList<>(appsByScope.getOrDefault(scope.path(), List.of()));
        children.sort(Comparator.comparing(NavNode::label));
        List<ScopePath> subScopes = appsByScope.keySet().stream().map(ScopePath::of)
                .filter(other -> scope.covers(other) && other.depth() > scope.depth()
                        && other.parent() != null && nearestKnown(other.parent()).equals(scope))
                .sorted(Comparator.comparing(ScopePath::path)).toList();
        for (ScopePath sub : subScopes) {
            NavNode child = node(sub, root, teamApps);
            if (!child.children().isEmpty()) {
                children.add(child);
            }
        }
        int apps = countApps(scope);
        String label = scope.equals(root) ? scope.path() : scope.name();
        return NavNode.leaf("scope", null, label, null, teamApps.href(scope.path(), null))
                .withScope(scope.path(), null).withChildren(children)
                .withCount(apps, apps + (apps == 1 ? " app under " : " apps under ") + scope.path(), null);
    }

    /** The deepest declared scope covering {@code scope} (itself when declared): where an orphan sub-scope hangs. */
    private ScopePath nearestKnown(ScopePath scope) {
        ScopePath at = scope;
        while (at != null && !appsByScope.containsKey(at.path())) {
            at = at.parent();
        }
        return at == null ? scope : at;
    }

    private int countApps(ScopePath scope) {
        return appsByScope.entrySet().stream().filter(entry -> scope.covers(ScopePath.of(entry.getKey())))
                .mapToInt(entry -> entry.getValue().size()).sum();
    }
}
