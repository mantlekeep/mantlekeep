// The rail's tree, as pure functions over the host's `nodes[]`: which leaf this page
// is under, the ancestors that must be open to show it, the crumb path, and the "find an app" filter. No DOM here,
// so node --test covers them (test/nav-tree.test.mjs). Nothing here authorises: the server already filtered the tree.

/** The node's own target: its href, or the first href beneath it (a product opens its first view). */
export function landingOf(node) {
  if (node.href) return node.href;
  for (const child of node.children ?? []) {
    const landing = landingOf(child);
    if (landing) return landing;
  }
  return null;
}

/** Every node with an href, depth first. */
export function leaves(nodes) {
  const found = [];
  const walk = (node) => {
    if (node.href) found.push(node);
    (node.children ?? []).forEach(walk);
  };
  (nodes ?? []).forEach(walk);
  return found;
}

/**
 * Whether the page at `path` + `search` is under `href`: a path-only href covers itself and everything beneath it
 * (`/apps/reports/` covers `/apps/reports/runs/r-1`); an href with a query (`?scope=payments&app=api`) covers only
 * a page at that path carrying every one of its parameters.
 */
export function covers(href, path, search = "") {
  const at = String(href ?? "").indexOf("?");
  const hrefPath = at < 0 ? href : href.slice(0, at);
  if (at >= 0) {
    if (path !== hrefPath && path !== hrefPath.replace(/\/$/, "")) return false;
    const wanted = new URLSearchParams(href.slice(at + 1));
    const given = new URLSearchParams(search);
    return [...wanted].every(([name, value]) => given.get(name) === value);
  }
  const base = hrefPath.endsWith("/") ? hrefPath.slice(0, -1) : hrefPath;
  return path === base || path === base + "/" || path.startsWith(base + "/");
}

/** The leaf this page is under: the most specific href that covers it (query beats path, longer path beats shorter). */
export function currentLeaf(nodes, path, search = "") {
  let best = null;
  for (const leaf of leaves(nodes)) {
    // The home covers only itself: every page is beneath the portal's root, and none of them is the home.
    if (leaf.kind === "home" ? !exactly(leaf.href, path) : !covers(leaf.href, path, search)) continue;
    if (!best || specificity(leaf.href) > specificity(best.href)) best = leaf;
  }
  return best;
}

function exactly(href, path) {
  const hrefPath = String(href ?? "").split("?")[0];
  return path === hrefPath || path + "/" === hrefPath || path === hrefPath + "/";
}

function specificity(href) {
  const at = href.indexOf("?");
  return at < 0 ? href.length : 10000 + href.length;
}

/** The nodes from a root down to `leaf` (inclusive), or [] when it is not in the tree. */
export function pathTo(nodes, leaf) {
  const walk = (list, trail) => {
    for (const node of list) {
      if (node === leaf) return [...trail, node];
      const found = walk(node.children ?? [], [...trail, node]);
      if (found) return found;
    }
    return null;
  };
  return walk(nodes ?? [], []) ?? [];
}

/** Whether a node, or one beneath it, carries attention: a toned count, or the unknown mark (no number, as loud). */
export function carriesAttention(node) {
  const own = Boolean(node.tone) && (node.tone === "unknown" || (node.count ?? 0) > 0);
  return own || (node.children ?? []).some(carriesAttention);
}

/** Whether a disclosure starts open: the server said so, it leads to the current leaf, or something below needs the person. */
export function openByDefault(node, ancestorsOfCurrent) {
  return Boolean(node.open) || ancestorsOfCurrent.includes(node) || carriesAttention(node);
}

/** The nodes whose label (or a descendant's) contains `query`, case-insensitively; every node when the query is blank. */
export function matches(node, query) {
  const needle = String(query ?? "").trim().toLowerCase();
  if (!needle) return true;
  if (String(node.label ?? "").toLowerCase().includes(needle)) return true;
  return (node.children ?? []).some((child) => matches(child, needle));
}

/** The badge's text: the number, or "?" for a mark with no number (unknown). */
export function badgeText(node) {
  return node.count === null || node.count === undefined ? "?" : String(node.count);
}
