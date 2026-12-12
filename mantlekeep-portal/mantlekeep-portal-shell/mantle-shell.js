// <mantle-shell>: the Go shell's frame around a page. The environment banner, the top bar (where you are, as the tree
// path, and "governed by one door"), the rail (a tree: products, views, instances, teams), ONE card holding the page's
// own content, and the status line (who the shell resolved, live or not, the colour mode). The page puts its content
// inside the element:
//
//   <mantle-shell><h1 slot="title">Estate</h1><span slot="note">live — read as alice</span> ...content</mantle-shell>
//
// The content stays in the page's DOM (styled by panel.css); the chrome lives in a shadow root, so a page's own
// CSS cannot restyle the rail. The host chooses the layout (survey or task) and the environment, never the page.
// The person chooses the rail's state (wide, narrow, hidden; a drawer on a phone) and full screen per page.
// Chrome only, not a security boundary: it runs with the page's full rights.
import { element, getJson, host } from "./host.js";
import { contractProblem } from "./contract.js";
import { onThemeChange, toggleTheme } from "./theme.js";
import { crumbPath, environmentBanner, isSafeHref, layoutOf } from "./chrome.js";
import { links, rail, toggles } from "./rail.js";
import { applyRail, drawerOpen, isPhone, onPhoneChange, railState, setDrawer } from "./rail-state.js";
import { focusButton } from "./focus.js";
import { hintWideTables } from "./wide-tables.js";
import { recall, remember } from "./menu-memory.js";

const RETRY_HOST_MS = 3000;

/** The two governance pills: in the top bar on a desk, in the status line on a phone (frame.css shows one set). */
function governance(className) {
  return element("span", { class: className, "aria-label": "governance" },
    element("span", { class: "pill pill--unknown", title: "this portal does not read the hash-chain itself" },
      element("span", { class: "dot", "aria-hidden": "true" }), "actions recorded: unknown"),
    element("span", { class: "pill pill--accent" }, element("span", { class: "dot", "aria-hidden": "true" }), "governed by one door"));
}

const STYLESHEETS = ["tokens.css", "brand.css", "frame.css"].map((name) => new URL(name, import.meta.url).href);

class MantleShell extends HTMLElement {
  connectedCallback() {
    if (this.shadowRoot) return;
    const root = this.attachShadow({ mode: "open" });
    for (const href of STYLESHEETS) root.append(element("link", { rel: "stylesheet", href }));
    this.banner = element("header", { class: "env", role: "banner", hidden: true });
    this.crumbs = element("nav", { class: "crumbs", "aria-label": "where you are" });
    this.rail = element("nav", { class: "rail", "aria-label": "portal" });
    this.panes = element("div", { class: "panes" });
    this.connection = element("span", { class: "status__value text--unknown", role: "status" }, "connecting");
    this.connectionDot = element("span", { class: "dot dot--unknown", "aria-hidden": "true" });
    this.who = element("span", { class: "status__value" }, "…");
    this.mode = element("span", { class: "status__value" });
    const modeButton = element("button", { class: "status__mode", type: "button" }, "colour mode: ", this.mode);
    modeButton.addEventListener("click", toggleTheme);
    const main = element("main", { class: "main", id: "main", tabindex: "-1" },
      element("div", { class: "slot__head" }, element("slot", { name: "title" }), element("slot", { name: "note" }),
        focusButton(this, window.location.pathname)),
      element("div", { class: "slot__body" }, element("slot")));
    this.panes.append(main);
    // The first Tab stop. In a shadow root "#main" names nothing the browser can scroll to, so it focuses itself.
    const skip = element("a", { class: "skip", href: "#main" }, "skip to the page");
    skip.addEventListener("click", (event) => {
      event.preventDefault();
      main.focus();
    });
    // One menu button, in words for what it does: on a phone "menu" opens the drawer (the same tree); on a desk
    // "show the rail" brings a hidden rail back.
    this.menuWord = element("span", { class: "top__menu-word" }, "menu");
    this.menu = element("button", { class: "top__menu", type: "button", "aria-expanded": "false" },
      element("span", { "aria-hidden": "true" }, "☰"), this.menuWord);
    this.menu.addEventListener("click", () => (isPhone() ? this.toggleDrawer(!drawerOpen(this)) : this.setRail("wide")));
    onPhoneChange((phone) => { this.menuWord.textContent = this.menuWords(phone); });
    root.append(skip, this.banner,
      element("div", { class: "top" }, this.menu, this.crumbs, element("span", { class: "top__spacer" }), governance("gov")),
      element("div", { class: "frame" }, this.rail, this.panes),
      element("footer", { class: "status", role: "contentinfo" },
        element("span", {}, this.connectionDot, " ", this.connection),
        element("span", {}, "signed in as ", this.who),
        governance("status__gov"),
        modeButton));
    this.dataset.rail = railState();
    setDrawer(this, false);
    this.panes.addEventListener("click", () => { if (drawerOpen(this)) this.toggleDrawer(false); });
    window.addEventListener("keydown", (event) => { if (event.key === "Escape" && drawerOpen(this)) this.toggleDrawer(false); });
    onThemeChange((theme) => {
      this.dataset.theme = theme;
      this.mode.textContent = theme;
    });
    // The rail this tab drew last, at once: the portal is asked next, and only a difference is redrawn.
    const memory = recall();
    if (memory) this.paint(memory.config, memory.person, memory.nav);
    this.start().catch(reportError); // start() says a failure to reach the host in words; anything else is a bug
    hintWideTables(this);
  }

  /** The rail's state (wide, narrow, hidden), remembered; its buttons re-worded for it. */
  setRail(state) {
    const chosen = applyRail(this, state);
    this.rail.querySelector(".rail__toggles")?.replaceWith(toggles(chosen, (next) => this.setRail(next)));
  }

  /** The menu button's words: on a phone it opens or closes the drawer; on a desk it brings a hidden rail back. */
  menuWords(phone) {
    if (!phone) return "show the rail";
    return drawerOpen(this) ? "close menu" : "menu";
  }

  toggleDrawer(open) {
    setDrawer(this, open);
    this.menu.setAttribute("aria-expanded", String(open));
    if (isPhone()) this.menuWord.textContent = open ? "close menu" : "menu";
    if (open) this.rail.querySelector('.rail__link[aria-current="page"], .rail__link')?.focus();
  }

  /** Reads the host; one that cannot be read is said in words and asked again, never "connecting" forever. */
  async start() {
    let config;
    try {
      config = await host();
    } catch {
      if (!this.railBuilt) this.paintFrame({ brand: "MantleKeep" }, null, null);
      this.showConnection("can't reach the portal host — retrying", "warn");
      setTimeout(() => this.start(), RETRY_HOST_MS);
      return;
    }
    this.showConnection("connecting", "unknown");
    await this.refresh(config);
    this.follow(config);
  }

  showConnection(state, tone) {
    this.connection.textContent = state;
    this.connection.className = "status__value text--" + tone;
    this.connectionDot.className = "dot dot--" + tone;
  }

  /** Reads the person and the nav again, and repaints the chrome. */
  async refresh(config) {
    let person = null;
    let nav = null;
    try {
      [person, nav] = await Promise.all([getJson(config.me), getJson(config.nav)]);
    } catch (error) {
      // The chrome still paints: a page with no nav is better than no page.
      if (error.name === "SignInUnavailable") {
        this.paintFrame(config, null, null);
        this.showConnection("sign-in unavailable — retrying", "warn");
        setTimeout(() => this.refresh(config), RETRY_HOST_MS);
        return;
      }
    }
    const tooOld = contractProblem(config, person);
    if (tooOld) this.showConnection(tooOld, "warn");
    if (person && nav) {
      this.paint(config, person, nav);
      remember(config, person, nav);
    } else {
      this.paintFrame(config, person, nav);
    }
    if (nav) this.dispatchEvent(new CustomEvent("mantle-nav", { detail: nav, bubbles: true, composed: true }));
  }

  /** Paints only what differs from what is on screen; another person's rail is rebuilt whole, never patched. */
  paint(config, person, nav) {
    const drawn = JSON.stringify([config, person, nav]);
    if (drawn === this.drawn) return;
    if (this.drawnFor !== undefined && this.drawnFor !== person.username) this.railBuilt = false;
    this.paintFrame(config, person, nav);
    this.drawn = drawn;
    this.drawnFor = person.username;
  }

  paintFrame(config, person, nav) {
    const banner = environmentBanner(config.environment, config.crossEnvironment);
    this.banner.hidden = !banner;
    if (banner) {
      this.banner.className = "env env--" + banner.tone;
      this.banner.replaceChildren(element("span", { class: "env__name" }, banner.name), element("span", { class: "env__note" }, banner.label));
    }
    this.panes.className = layoutOf(config.layout) === "task" ? "panes panes--task" : "panes";
    this.dataset.layout = layoutOf(config.layout);
    const path = window.location.pathname;
    const search = window.location.search;
    const home = isSafeHref(config.home) ? config.home : "/";
    this.paintCrumbs(nav?.portal.label ?? config.brand, home, crumbPath(nav, path, search));
    // Built once with a person; after that only the rows are rebuilt, so focus and an open menu stay.
    if (this.railBuilt && nav) {
      this.rail.querySelector(".rail__links").replaceChildren(...links(nav, path, search));
    } else {
      const built = rail({ brand: config.brand, home, person, nav, path, search,
        state: this.dataset.rail, onState: (state) => this.setRail(state) });
      this.rail.replaceWith(built);
      this.rail = built;
      this.railBuilt = Boolean(person && nav);
    }
    this.who.textContent = person ? person.username : "nobody: the host did not say";
  }

  /** The crumbs: the portal, then the tree path; on a phone only the last two steps stay and "…" opens the drawer. */
  paintCrumbs(portal, home, steps) {
    const more = element("button", { class: "crumbs__more", type: "button", title: "earlier steps are in the menu",
      "aria-label": "earlier steps: open the menu" }, "…");
    more.addEventListener("click", () => this.toggleDrawer(true));
    const crumbs = [more, element("span", { class: "crumbx" },
      element(steps.length ? "a" : "span", { class: steps.length ? "crumb" : "crumb crumb--current", href: steps.length ? home : null,
        "aria-current": steps.length ? null : "page" }, portal))];
    steps.forEach((step, at) => {
      const last = at === steps.length - 1;
      crumbs.push(element("span", { class: "crumbx" }, element("span", { class: "crumb__sep", "aria-hidden": "true" }, "/"),
        last || !isSafeHref(step.href) ? element("span", { class: "crumb crumb--current", "aria-current": last ? "page" : null }, step.label)
          : element("a", { class: "crumb", href: step.href }, step.label)));
    });
    this.crumbs.className = steps.length >= 2 ? "crumbs crumbs--deep" : "crumbs";
    this.crumbs.replaceChildren(...crumbs);
  }

  /** The host's live events: the status line says whether they flow; `apps` repaints the rail and is passed on. */
  follow(config) {
    if (!config.events) return;
    const events = new EventSource(config.events);
    events.onopen = () => this.showConnection("live", "ok");
    events.onerror = () => this.showConnection("reconnecting", "warn");
    events.addEventListener("apps", async () => {
      await this.refresh(config);
      this.dispatchEvent(new CustomEvent("mantle-apps", { bubbles: true, composed: true }));
    });
  }
}

if (!customElements.get("mantle-shell")) customElements.define("mantle-shell", MantleShell);
