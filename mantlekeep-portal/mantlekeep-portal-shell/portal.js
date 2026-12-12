// The portal's home: the Overview. What needs the person now, folded from every
// component's summary by the host: the figures (every count in the rail, as a link to the page that acts on it),
// the "needs you now" table loudest first, and the rule the page embodies said once at the bottom. A component that
// could not be counted is a row in the unknown state, never left out. The rail is the map; this page is what needs
// you. Redraws on the shell's `mantle-apps` event. Holds no token; every answer comes from the host.
import "./mantle-shell.js";
import { element, getJson, host } from "./host.js";
import { age, pill, teach, unreachable } from "./ui.js";
import { isSafeHref } from "./chrome.js";
import { badgeText, landingOf } from "./nav-tree.js";

const byId = (id) => document.getElementById(id);
const RETRY_MS = 3000;

/** Every node in the tree carrying a count that MEANS something (a tone), or the unknown mark: a plain count is chrome. */
function counted(nodes) {
  const found = [];
  const walk = (node) => {
    if (node.tone) found.push(node);
    (node.children ?? []).forEach(walk);
  };
  (nodes ?? []).forEach(walk);
  return found;
}

function figure(node) {
  const href = landingOf(node);
  const parts = [element("span", { class: "figure__value" }, badgeText(node)),
    element("span", { class: "figure__label" }, node.label)];
  const tone = node.tone ? " figure--" + node.tone : "";
  return isSafeHref(href)
    ? element("a", { class: "figure" + tone, href, title: node.countWords ?? "", "aria-label": node.label + ": " + (node.countWords ?? badgeText(node)) }, ...parts)
    : element("span", { class: "figure" + tone, title: node.countWords ?? "" }, ...parts);
}

function since(item) {
  if (!item.since) return element("td", { class: "age age--unknown" }, "since unknown");
  const read = age(item.since);
  return element("td", { class: "age age--" + read.state }, read.text);
}

function row(item) {
  const where = isSafeHref(item.where?.href)
    ? element("a", { href: item.where.href }, item.where.label) : element("span", {}, item.where?.label ?? "—");
  return element("tr", { class: "flag--" + item.state },
    element("td", {}, pill(item.state, item.state === "critical" ? "waiting for you" : item.state)),
    element("td", { class: "wrap" }, item.words),
    element("td", { class: "where" }, where),
    since(item));
}

function unknownRow(entry) {
  return element("tr", { class: "flag--unknown" },
    element("td", {}, pill("unknown", "unknown")),
    element("td", { class: "wrap" }, entry.words),
    element("td", { class: "where" }, "—"),
    element("td", { class: "age age--unknown" }, "unknown"));
}

function showOverview(nav, home, brand, person) {
  document.title = nav.home?.label ?? "Overview";
  document.title += " · " + nav.portal.label + " · " + brand;
  byId("greeting").textContent = nav.home?.label ?? "Overview";
  const needs = home.items.length + home.unknown.length;
  const asOf = home.asOf ? new Date(home.asOf).toISOString().slice(11, 19) + " UTC" : "time unknown";
  byId("note").textContent = "live — read as " + person.username + " · "
    + (needs === 1 ? "1 thing needs you" : needs + " things need you") + " · as of " + asOf;
  const figures = counted(nav.nodes).map(figure);
  const rows = [...home.items.map(row), ...home.unknown.map(unknownRow)];
  const table = element("div", { class: "scroll" }, element("table", { class: "table table--stack", "aria-label": "needs you now, loudest first" },
    element("thead", {}, element("tr", {}, ...["state", "what", "where", "since"].map((heading) => element("th", {}, heading)))),
    element("tbody", {}, ...rows)));
  byId("overview").replaceChildren(
    figures.length ? element("div", { class: "figures", "aria-label": "what needs you, counted" }, ...figures) : "",
    rows.length ? table : element("p", { class: "note" }, "Nothing needs you now, and every component said so."),
    teach("The rail is the map; this page is what needs you.",
      "Loudest first, each row a link to the page that acts on it. A component that did not answer, or has no "
      + "summary yet, is listed as unknown, never left out: quiet here means nothing is waiting, not that nobody looked."));
}

async function start() {
  try {
    const config = await host();
    // The host's home endpoint sits beside its nav (…/api/shell/nav → …/api/shell/home), under the same subpath.
    const homeUrl = config.nav.replace(/nav$/, "home");
    const reload = async () => {
      const [nav, home, person] = await Promise.all([getJson(config.nav), getJson(homeUrl), getJson(config.me)]);
      showOverview(nav, home, config.brand, person);
    };
    await reload();
    document.querySelector("mantle-shell").addEventListener("mantle-apps", reload);
  } catch (error) {
    if (error.name === "SignInUnavailable") {
      byId("note").textContent = "sign-in unavailable — retrying";
      byId("overview").replaceChildren(unreachable("sign-in", "the identity provider or the portal's API is not answering; this page asks again"));
      setTimeout(start, RETRY_MS);
      return;
    }
    byId("note").textContent = "could not load the portal";
    byId("overview").replaceChildren(unreachable("the portal", error.message));
  }
}

await start();
