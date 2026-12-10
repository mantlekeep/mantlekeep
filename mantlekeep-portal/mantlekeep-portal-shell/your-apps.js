// "Your apps" at the top of the rail: the apps this person may open, one tap each, in
// the order the portal sent them (their recent ones first, remembered per person on the server). Only what the server
// sent, never a guess: it builds them from the same rules as the rail's tree. Small on purpose, so it moves to another
// shell technology as it is: rows of links, then the captions the rail puts around them.
import { element } from "./host.js";
import { isSafeHref } from "./chrome.js";

/** Each app as a rail row, with what the find field filters it by: { node: { label }, row, open: null }. */
export function yourAppEntries(nav) {
  return (nav.yourApps ?? []).filter((app) => isSafeHref(app.href)).map((app) => ({
    node: { label: app.label },
    open: null,
    row: element("a", { class: "rail__link", "data-depth": "0", "data-kind": "your-app", href: app.href },
      element("span", { class: "rail__icon rail__icon--leaf", "aria-hidden": "true" }, "·"),
      element("span", { class: "rail__label" }, app.label),
      app.recent ? element("span", { class: "sr" }, " (opened recently)") : null),
  }));
}

/** A caption between the rail's parts: "Your apps", "Teams". */
export function caption(words) {
  return element("p", { class: "rail__group" }, words);
}
