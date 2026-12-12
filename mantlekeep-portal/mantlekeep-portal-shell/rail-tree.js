// The rail's tree as DOM: each node a row, a node with children a <details> (open for
// the current leaf's ancestors and for attention), every count a badge WITH its words, and the arrow keys between
// rows. Above it, "Your apps" and a search that is always shown. Built with createElement only (Trusted Types); depth is a data attribute
// (an inline style is refused by the strict CSP).
import { element } from "./host.js";
import { isSafeHref } from "./chrome.js";
import { badgeText, currentLeaf, matches, openByDefault, pathTo } from "./nav-tree.js";
import { caption, yourAppEntries } from "./your-apps.js";

const KIND_WORDS = { instance: "instance", app: "app" };

/**
 * The rows for `.rail__links`: "Your apps" first, one tap each; the search, always; then "Teams", the
 * tree as before; then the switch to the other portal. The search filters the apps and the tree's rows by name.
 */
export function treeRows(nav, path, search) {
  const nodes = (nav.nodes ?? []).filter(safe);
  const current = currentLeaf(nodes, path, search);
  const ancestors = current ? pathTo(nodes, current) : [];
  const rows = [];
  const apps = yourAppEntries(nav);
  const built = [...apps];
  const render = (node, depth) => {
    const kids = (node.children ?? []).filter(safe);
    const row = kids.length ? branch(node, depth, current, ancestors, kids.map((kid) => render(kid, depth + 1)))
      : leaf(node, depth, current);
    built.push({ node, row, open: kids.length ? openByDefault(node, ancestors) : null });
    return row;
  };
  if (apps.length) rows.push(caption("Your apps"), ...apps.map((app) => app.row));
  rows.push(find(built));
  if (apps.length) rows.push(caption("Teams"));
  nodes.forEach((node) => rows.push(render(node, 0)));
  if (nodes.length === 0) rows.push(element("p", { class: "rail__group" }, "no apps for you here yet"));
  if (nav.switchTo && isSafeHref(nav.switchTo.url)) {
    rows.push(element("a", { class: "rail__link rail__switch", "data-depth": "0", href: nav.switchTo.url },
      element("span", { class: "rail__icon", "aria-hidden": "true" }, "⇄"),
      element("span", { class: "rail__label" }, "Open " + nav.switchTo.label)));
  }
  return rows;
}

function safe(node) {
  return !node.href || isSafeHref(node.href);
}

function leaf(node, depth, current) {
  return element("a", { class: "rail__link", "data-depth": String(Math.min(depth, 3)), "data-kind": node.kind, href: node.href,
    "aria-current": node === current ? "page" : null }, ...rowParts(node, depth));
}

function branch(node, depth, current, ancestors, kidRows) {
  const label = node.href
    ? element("a", { class: "rail__label rail__label--link", href: node.href }, node.label)
    : element("span", { class: "rail__label" }, node.label);
  const summary = element("summary", { class: "rail__link", "data-depth": String(Math.min(depth, 3)), "data-kind": node.kind,
    "aria-current": node === current ? "page" : null },
  icon(node, depth), stack(node, label), badge(node), element("span", { class: "node__caret", "aria-hidden": "true" }));
  const details = element("details", { class: "node" }, summary, element("div", { class: "node__kids" }, ...kidRows));
  details.open = openByDefault(node, ancestors);
  return details;
}

function rowParts(node, depth) {
  return [icon(node, depth), stack(node, element("span", { class: "rail__label" }, node.label)), badge(node)].filter(Boolean);
}

/** A glyph at the top level (and for an instance, its product's); a dot beneath, so the column stays aligned. */
function icon(node, depth) {
  const glyph = node.glyph && (depth === 0 || node.kind === "instance");
  return element("span", { class: glyph ? "rail__icon" : "rail__icon rail__icon--leaf", "aria-hidden": "true" },
    glyph ? node.glyph : "·");
}

function kindWord(node) {
  if (node.kind === "instance") return KIND_WORDS.instance;
  return node.kind === "app" && node.opens ? KIND_WORDS.app : null;
}

/** The label, with the kind said in words beneath it for an instance ("instance") or a registered team app ("app"). */
function stack(node, label) {
  const word = kindWord(node);
  if (!word) return label;
  const title = node.kind === "instance" ? "another " + (node.instanceOf ?? "deployment") + ", pointed at something else"
    : "a registered app: opens it";
  return element("span", { class: "rail__stack" }, label, element("span", { class: "rail__kind", title }, word));
}

/** Go's badge: the number (or ? for unknown) with its words in the title and, visually hidden, in the text. */
function badge(node) {
  if (node.count === null || node.count === undefined) {
    if (!node.tone) return null;
  }
  const tone = node.tone ?? "count";
  const words = node.countWords ?? "";
  return element("span", { class: "rail__badge rail__badge--" + tone + " num", title: words || null },
    badgeText(node), words ? element("span", { class: "sr" }, " " + words) : "");
}

/** The search: a filter over the labels the server sent (apps and pages), never a search of a backend. */
function find(built) {
  const input = element("input", { type: "search", placeholder: "search apps and pages",
    "aria-label": "search your apps and pages by name", autocomplete: "off" });
  input.addEventListener("input", () => {
    const query = input.value.trim();
    for (const { node, row, open } of built) {
      row.hidden = !matches(node, query);
      if (row instanceof HTMLDetailsElement) row.open = query ? matches(node, query) : open;
    }
  });
  return element("div", { class: "rail__find" }, input);
}

/** Arrow keys between the visible rows: up/down move, right opens or enters, left closes or leaves, Home/End. */
export function wireKeys(links) {
  links.addEventListener("keydown", (event) => {
    const row = event.target.closest?.(".rail__link");
    if (!row || !["ArrowDown", "ArrowUp", "ArrowRight", "ArrowLeft", "Home", "End"].includes(event.key)) return;
    // checkVisibility, not offsetParent: a closed <details>' rows keep a box (content-visibility) and must be skipped.
    const rows = [...links.querySelectorAll(".rail__link")].filter((candidate) => candidate.checkVisibility());
    const at = rows.indexOf(row);
    const details = row.tagName === "SUMMARY" ? row.parentElement : null;
    let next = null;
    if (event.key === "ArrowDown") next = rows[at + 1];
    if (event.key === "ArrowUp") next = rows[at - 1];
    if (event.key === "Home") next = rows[0];
    if (event.key === "End") next = rows.at(-1);
    if (event.key === "ArrowRight" && details) {
      if (details.open) next = details.querySelector(".node__kids .rail__link");
      else details.open = true;
    }
    if (event.key === "ArrowLeft") {
      if (details?.open) details.open = false;
      else next = row.closest(".node__kids")?.parentElement?.querySelector(":scope > summary") ?? null;
    }
    event.preventDefault();
    next?.focus();
  });
}
