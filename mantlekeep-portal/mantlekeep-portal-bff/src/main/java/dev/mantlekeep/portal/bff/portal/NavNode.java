package dev.mantlekeep.portal.bff.portal;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One row of the rail's tree, as the browser sees it: names, paths and counts only,
 * never a role rule. {@code kind} is one of home, product, view, instance, group, scope, app. A node with
 * {@code children} is a disclosure; one with an {@code href} is a link (a one-view product is both a product and
 * a link). {@code count} with {@code countWords} is Go's badge, a number WITH its words; {@code tone} colours it
 * (ok, warn, critical, unknown; null for a plain count). {@code opens} is a registered team app's own page.
 * Defaults in the compact constructor: an old or partial node still renders.
 */
public record NavNode(String kind, @Nullable String appId, String label, @Nullable String glyph, @Nullable String href,
        @Nullable String instanceOf, @Nullable String scope, @Nullable String opens, @Nullable Integer count,
        @Nullable String countWords, @Nullable String tone, boolean open, List<NavNode> children) {

    public NavNode {
        kind = kind == null || kind.isBlank() ? "view" : kind;
        label = label == null ? "" : label;
        children = children == null ? List.of() : List.copyOf(children);
    }

    public static NavNode leaf(String kind, @Nullable String appId, String label, @Nullable String glyph, String href) {
        return new NavNode(kind, appId, label, glyph, href, null, null, null, null, null, null, false, List.of());
    }

    static NavNode branch(String kind, @Nullable String appId, String label, @Nullable String glyph, List<NavNode> children) {
        return new NavNode(kind, appId, label, glyph, null, null, null, null, null, null, null, false, children);
    }

    public NavNode withChildren(List<NavNode> replaced) {
        return new NavNode(kind, appId, label, glyph, href, instanceOf, scope, opens, count, countWords, tone, open, replaced);
    }

    public NavNode withCount(@Nullable Integer number, @Nullable String words, @Nullable String meaning) {
        return new NavNode(kind, appId, label, glyph, href, instanceOf, scope, opens, number, words, meaning, open, children);
    }

    public NavNode withOpen(boolean isOpen) {
        return new NavNode(kind, appId, label, glyph, href, instanceOf, scope, opens, count, countWords, tone, isOpen, children);
    }

    NavNode withInstanceOf(String productLabel) {
        return new NavNode(kind, appId, label, glyph, href, productLabel, scope, opens, count, countWords, tone, open, children);
    }

    NavNode withScope(String scopePath, @Nullable String opensHref) {
        return new NavNode(kind, appId, label, glyph, href, instanceOf, scopePath, opensHref, count, countWords, tone, open, children);
    }

    /** The same node for a portal reached under {@code contextPath}: every path in it moved, recursively. */
    NavNode under(String contextPath) {
        return new NavNode(kind, appId, label, glyph, href == null ? null : contextPath + href, instanceOf, scope,
                opens == null ? null : contextPath + opens, count, countWords, tone, open,
                children.stream().map(child -> child.under(contextPath)).toList());
    }

    /**
     * Whether this node, or one beneath it, carries attention: a count with a tone, or the unknown mark (which has no
     * number and is as loud as critical). Its ancestors open by default so the rail shows it without a click.
     */
    public boolean carriesAttention() {
        boolean own = tone != null && ("unknown".equals(tone) || count != null && count > 0);
        return own || children.stream().anyMatch(NavNode::carriesAttention);
    }
}
