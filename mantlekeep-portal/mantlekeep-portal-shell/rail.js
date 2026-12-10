// The rail of <mantle-shell>: the wordmark and the portal's name, the tree of what the person may open (rail-tree.js),
// the two buttons that narrow or hide it, and the person with their account menu. Built from the host's answers
// with createElement only. The state (wide, narrow, hidden; the drawer on a phone) is the host's: rail-state.js.
import { element } from "./host.js";
import { seat } from "./chrome.js";
import { treeRows, wireKeys } from "./rail-tree.js";
import { railWords } from "./rail-state.js";

const SIGN_OUT_PAGE = new URL("sign-out.html", import.meta.url).href;

/**
 * @param home     the portal's root (the host's `home`, under an edge's subpath when there is one)
 * @param state    wide | narrow | hidden, for the buttons' words
 * @param onState  called with the state a button asks for
 */
export function rail({ brand, home, person, nav, path, search, state, onState }) {
  const root = element("nav", { class: "rail", "aria-label": "portal" });
  root.append(element("a", { class: "rail__brand", href: home, "aria-label": brand + " " + (nav?.portal.label ?? "") + ": home" },
    element("span", { class: "rail__mark", "aria-hidden": "true" }),
    element("span", { class: "rail__text" },
      element("span", { class: "rail__wordmark brand" }, brand),
      nav ? element("span", { class: "rail__product portal" }, nav.portal.label) : "")));
  const rows = element("div", { class: "rail__links" }, ...(nav ? links(nav, path, search) : []));
  wireKeys(rows);
  root.append(rows, toggles(state, onState));
  if (person) root.append(account(person));
  return root;
}

/** The rail's rows alone: what an `apps` event rebuilds, so focus and an open account menu stay put. */
export function links(nav, path, search) {
  return treeRows(nav, path, search);
}

/** "narrow the rail" / "widen the rail" and "hide the rail"; the top bar's menu button brings a hidden rail back. */
export function toggles(state, onState) {
  const words = railWords(state);
  const width = element("button", { class: "rail__toggle rail__toggle--width", type: "button", "aria-pressed": String(state === "narrow") },
    element("span", { class: "rail__icon", "aria-hidden": "true" }, "≡"),
    element("span", { class: "rail__label" }, words.width));
  width.addEventListener("click", () => onState?.(state === "narrow" ? "wide" : "narrow"));
  const hide = element("button", { class: "rail__toggle rail__toggle--hide", type: "button", title: words.hide },
    element("span", { class: "rail__icon", "aria-hidden": "true" }, "⟨"),
    element("span", { class: "rail__label" }, words.hide));
  hide.addEventListener("click", () => onState?.("hidden"));
  return element("div", { class: "rail__toggles" }, width, hide);
}

function account(person) {
  const groups = person.groups?.length ? person.groups.join(", ") : "no groups in the login";
  return element("details", { class: "acct" },
    element("summary", { class: "rail__who acct__summary", "aria-label": "your account: " + person.displayName },
      element("span", { class: "rail__seat", "aria-hidden": "true" }, seat(person.displayName)),
      element("span", { class: "rail__text" },
        element("span", { class: "rail__name" }, person.displayName),
        element("span", { class: "rail__role" }, groups)),
      element("span", { class: "acct__caret", "aria-hidden": "true" }, "▾")),
    element("div", { class: "acct__menu" },
      element("dl", { class: "acct__facts" },
        element("dt", {}, "login"), element("dd", { class: "rail__id" }, person.username),
        element("dt", {}, "groups"), element("dd", { class: "rail__id" }, groups)),
      element("p", { class: "acct__note" }, "From your identity provider, shown so you can check your login. "
        + "Each app's backend decides what you may do."),
      element("a", { class: "acct__outbtn", href: SIGN_OUT_PAGE }, "↩ sign out")));
}
