// Full screen for one page: the rail, the top bar and the banner go, the card takes the screen, the status line stays
// (what is true must stay said). A visible "exit full screen" button sits in the card's head; Esc exits too. Remembered
// per page in localStorage behind try/catch, so a canvas or a wide table a person opened full screen stays so.
import { element } from "./host.js";

const KEY = "mantle-focus:";

function key(path) {
  return KEY + String(path ?? "/");
}

/** Whether this page was left in full screen. */
export function focusRemembered(path) {
  try { return localStorage.getItem(key(path)) === "on"; } catch (storageBlocked) { return false; }
}

export function rememberFocus(path, on) {
  try {
    if (on) localStorage.setItem(key(path), "on");
    else localStorage.removeItem(key(path));
  } catch (storageBlocked) { /* this page only */ }
}

export function inFocus(host) {
  return host.getAttribute("data-focus") === "true";
}

/** Puts the host in or out of full screen, says so on the button, and remembers it for this page. */
export function setFocus(host, button, path, on) {
  host.setAttribute("data-focus", on ? "true" : "false");
  button.setAttribute("aria-pressed", String(on));
  button.replaceChildren(element("span", { class: "focus__icon", "aria-hidden": "true" }, on ? "⤡" : "⤢"),
    element("span", { class: "focus__label" }, on ? "exit full screen" : "full screen"));
  rememberFocus(path, on);
}

/** The toggle for the card's head; Esc anywhere in the page exits. */
export function focusButton(host, path) {
  const button = element("button", { class: "focus", type: "button", title: "full screen: the page alone, with the status line" });
  button.addEventListener("click", () => setFocus(host, button, path, !inFocus(host)));
  window.addEventListener("keydown", (event) => {
    if (event.key === "Escape" && inFocus(host)) setFocus(host, button, path, false);
  });
  setFocus(host, button, path, focusRemembered(path));
  return button;
}
