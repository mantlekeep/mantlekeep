// <mantle-shell-bar>: the portal's chrome on any page, the shell's own or a child's. It shows the
// portal's name, its component nav, who is signed in and the theme toggle, all read same-origin from
// the host. It is CHROME ONLY, not a security boundary: it runs with the page's full rights.
import { element, getJson, host } from "./host.js";
import { onThemeChange, toggleTheme } from "./theme.js";
import { currentHref, isSafeHref, seat } from "./chrome.js";

const STYLESHEETS = ["tokens.css", "brand.css", "shell-bar.css"].map((name) => new URL(name, import.meta.url).href);
const SIGN_OUT_PAGE = new URL("sign-out.html", import.meta.url).href;

class MantleShellBar extends HTMLElement {
  connectedCallback() {
    if (this.shadowRoot) return;
    const root = this.attachShadow({ mode: "open" });
    for (const href of STYLESHEETS) root.append(element("link", { rel: "stylesheet", href }));
    this.bar = element("header", { class: "bar", part: "bar" });
    root.append(this.bar);
    onThemeChange((theme) => this.paintTheme(theme));
    this.refresh().catch(reportError); // refresh() paints a bar with no person when the host does not answer
  }

  /** Reads the person and the nav again (the shell calls this on the `apps` event). */
  async refresh() {
    let config;
    let person;
    let nav;
    try {
      config = await host();
      [person, nav] = await Promise.all([getJson(config.me), getJson(config.nav)]);
    } catch {
      // The host or its API did not answer: the bar still paints, with no person and no apps.
      this.render(config, null, null);
      return;
    }
    this.render(config, person, nav);
    this.dispatchEvent(new CustomEvent("mantle-nav", { detail: nav, bubbles: true, composed: true }));
  }

  /** The pushed theme: the shadow root's tokens follow the host attribute. */
  paintTheme(theme) {
    this.dataset.theme = theme;
    if (!this.theme) return;
    this.theme.replaceChildren(theme === "light" ? "☀" : "☾");
    this.theme.setAttribute("aria-label", theme === "light" ? "Switch to dark theme" : "Switch to light theme");
  }

  /** The host's `home` is the portal's root, under an edge's subpath when there is one; "/" when not named. */
  render(config, person, nav) {
    const brand = config?.brand ?? "MantleKeep";
    const home = element("a", { class: "home", href: isSafeHref(config?.home) ? config.home : "/" },
      element("span", { class: "mark", "aria-hidden": "true" }),
      element("span", { class: "brand" }, brand),
      nav ? element("span", { class: "portal" }, nav.portal.label) : "");
    this.theme = element("button", { class: "icon", type: "button" });
    this.theme.addEventListener("click", toggleTheme);
    this.paintTheme(this.dataset.theme);
    const parts = [home, element("span", { class: "spacer" })];
    if (nav) parts.push(appSwitcher(nav));
    parts.push(this.theme);
    if (person) parts.push(personMenu(person));
    this.bar.replaceChildren(...parts);
  }
}

function appSwitcher(nav) {
  const current = currentHref(nav, window.location.pathname);
  const list = element("ul", { class: "menu" });
  for (const component of nav.components) {
    list.append(element("li", { class: "group" }, component.label));
    for (const view of component.views) {
      if (!isSafeHref(view.href)) continue;
      list.append(element("li", {},
        element("a", { href: view.href, "aria-current": view.href === current ? "page" : null }, view.label)));
    }
  }
  if (nav.components.length === 0) list.append(element("li", { class: "empty" }, "No apps for you here yet."));
  if (nav.switchTo && isSafeHref(nav.switchTo.url)) {
    list.append(element("li", { class: "switch" }, element("a", { href: nav.switchTo.url }, "Open " + nav.switchTo.label)));
  }
  return element("details", { class: "apps" }, element("summary", { "aria-label": "Apps in " + nav.portal.label }, "Apps"),
    element("nav", { "aria-label": nav.portal.label }, list));
}

function personMenu(person) {
  return element("details", { class: "person" },
    element("summary", { "aria-label": "Signed in as " + person.displayName }, seat(person.displayName)),
    element("div", { class: "menu" },
      element("p", { class: "name" }, person.displayName),
      element("p", { class: "who" }, person.username),
      element("a", { href: SIGN_OUT_PAGE }, "Sign out")));
}

if (!customElements.get("mantle-shell-bar")) customElements.define("mantle-shell-bar", MantleShellBar);
