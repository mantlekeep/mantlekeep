// The rail's three states on a desk (wide, narrow: glyphs only, hidden) and the drawer on a phone, remembered in
// localStorage behind try/catch (a blocked store means "this page only", never an error). The state lives on the
// <mantle-shell> host (`data-rail`, `data-drawer`), so the top bar, the frame and the rail all read one attribute.

const RAIL_KEY = "mantle-rail";
export const RAIL_STATES = ["wide", "narrow", "hidden"];
const narrowScreen = window.matchMedia("(max-width: 40rem)");

/** True on a phone-sized screen, where the rail is a drawer whatever the remembered state says. */
export function isPhone() {
  return narrowScreen.matches;
}

/** Calls back now and whenever the screen crosses the phone width (a window resized, a phone turned). */
export function onPhoneChange(callback) {
  narrowScreen.addEventListener("change", () => callback(narrowScreen.matches));
  callback(narrowScreen.matches);
}

/** The remembered state, or wide; 0.5.0's "narrow"/"wide" values still read. */
export function railState() {
  let chosen = null;
  try { chosen = localStorage.getItem(RAIL_KEY); } catch (storageBlocked) { /* follow the default */ }
  return RAIL_STATES.includes(chosen) ? chosen : "wide";
}

export function rememberRail(state) {
  try { localStorage.setItem(RAIL_KEY, state); } catch (storageBlocked) { /* this page only */ }
}

/** Applies a state to the host and remembers it. */
export function applyRail(host, state) {
  const chosen = RAIL_STATES.includes(state) ? state : "wide";
  host.setAttribute("data-rail", chosen);
  rememberRail(chosen);
  return chosen;
}

/** The drawer (phone): open or closed, never remembered — a page starts with its content, not its menu. */
export function setDrawer(host, open) {
  host.setAttribute("data-drawer", open ? "open" : "closed");
}

export function drawerOpen(host) {
  return host.getAttribute("data-drawer") === "open";
}

/** The words on the rail's own buttons for a state. */
export function railWords(state) {
  return {
    width: state === "narrow" ? "widen the rail" : "narrow the rail",
    hide: "hide the rail",
  };
}
