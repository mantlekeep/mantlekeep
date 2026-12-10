// The chrome's decisions, as pure functions shared by <mantle-shell> and <mantle-shell-bar>: which environment
// banner to paint, which nav entry this page is under, which hrefs may become links. Ported from the Go shell
// (shell/views.go envView, shell/lens.go seat) so both shells answer the same way.
import { currentLeaf, landingOf, pathTo } from "./nav-tree.js";

/** The banner's three tones, loudest first. An environment is identity, not health: brand tokens, never state. */
export const TONES = ["production", "preproduction", "local"];

/**
 * The banner for what the host declared. No name: "environment undeclared", painted as production, because the
 * safe reading of a portal nobody configured is the one that makes a person look twice. An unknown tone is
 * production too, never refused: a typo must not take the console down. Null when the portal spans
 * environments: one banner would name only one of them.
 */
export function environmentBanner(environment, crossEnvironment) {
  if (crossEnvironment) return null;
  const name = String(environment?.name ?? "").trim();
  if (!name) {
    return { name: "environment undeclared", tone: "production",
      label: "this portal was not told which environment it is serving — treat it as production" };
  }
  const tone = String(environment?.tone ?? "").trim().toLowerCase();
  const known = TONES.includes(tone) ? tone : "production";
  return { name: name.toUpperCase(), tone: known, label: String(environment?.label ?? "").trim() || toneLabel(known) };
}

function toneLabel(tone) {
  if (tone === "local") return "a local run — nothing here reaches an estate";
  if (tone === "preproduction") return "changes here are real, and this is not production";
  return "changes here are real";
}

/** "survey" (full width: forty rows and six columns) unless the host chose "task" (one reading column). */
export function layoutOf(layout) {
  return layout === "task" ? "task" : "survey";
}

/** The one-letter mark beside a name: a worse avatar than a photograph, a better one than a failing request. */
export function seat(name) {
  const first = String(name ?? "").trim().charAt(0);
  return first ? first.toUpperCase() : "?";
}

/** The nav entry this page is under: the longest view href that prefixes the path. */
export function currentHref(nav, path) {
  let best = null;
  for (const component of nav?.components ?? []) {
    for (const view of component.views) {
      const under = path === view.href || path.startsWith(view.href.endsWith("/") ? view.href : view.href + "/");
      if (under && (!best || view.href.length > best.length)) best = view.href;
    }
  }
  return best;
}

/** The component this page belongs to, for the crumbs; null on the portal's home. */
export function currentComponent(nav, path) {
  const href = currentHref(nav, path);
  return (nav?.components ?? []).find((component) => component.views.some((view) => view.href === href)) ?? null;
}

/**
 * The crumbs of a page: the tree path to the leaf it is under, each step with the href it
 * lands on (a product: its first view). The portal itself is the frame's first crumb, added by the caller. A nav
 * without a tree (an older host) falls back to the owning component.
 */
export function crumbPath(nav, path, search) {
  const nodes = nav?.nodes ?? [];
  if (nodes.length) {
    const leaf = currentLeaf(nodes, path, search);
    const steps = leaf ? pathTo(nodes, leaf) : [];
    return steps.filter((node) => node.kind !== "home" || steps.length === 1)
      .map((node) => ({ label: node.label, href: landingOf(node) }));
  }
  const component = currentComponent(nav, path);
  return component ? [{ label: component.label, href: currentHref(nav, path) }] : [];
}

/** Only same-origin paths and http(s) URLs become links; never javascript: or data:. */
export function isSafeHref(href) {
  return typeof href === "string" && (/^\/(?!\/)/.test(href) || /^https?:\/\//.test(href));
}
