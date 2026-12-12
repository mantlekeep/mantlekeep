// The marks a page's content renders with, as the Go panels render them, so a Java page and a Go panel say the same thing the same way. Each returns
// an element built with createElement and textContent only: no DOM sink takes a string (Trusted Types).
import { element } from "./host.js";

/** The four meanings. Unknown is an alarm, painted as loudly as critical, never a quiet grey. */
export const STATES = ["ok", "warn", "critical", "unknown"];

const stateOf = (state) => (STATES.includes(state) ? state : "unknown");

/**
 * A state pill: `<span class="pill pill--ok">admitted</span>`. A null state is a plain pill (chrome, a fact with
 * no meaning to alarm on); any other state not in STATES is unknown.
 */
export function pill(state, label) {
  return element("span", { class: state === null ? "pill" : "pill pill--" + stateOf(state) }, label);
}

/**
 * A verdict or a rule: `<span class="badge">require approval</span>`, square and upper-case, so it never reads as
 * a status pill. A null state is a plain badge (a rule has no meaning to alarm on); otherwise as pill().
 */
export function badge(state, label) {
  return element("span", { class: state === null ? "badge" : "badge badge--" + stateOf(state) }, label);
}

/** The accent pill: identity, always true, never a reading ("governed by one door"). */
export function accentPill(label) {
  return element("span", { class: "pill pill--accent" }, element("span", { class: "dot", "aria-hidden": "true" }), label);
}

const STALE_AFTER_MS = 5 * 60 * 1000;
const DEAD_AFTER_MS = 30 * 60 * 1000;

/**
 * How old a reading is, and what that means: under 5 minutes ok, under 30 warn, older critical, no time at all
 * unknown. A reading nobody can date is not a fresh one.
 */
export function age(observedAt, now = Date.now()) {
  const at = observedAt ? new Date(observedAt).getTime() : Number.NaN;
  if (!Number.isFinite(at) || at <= 0) return { text: "age unknown", state: "unknown" };
  const elapsed = Math.max(0, now - at);
  return { text: shortDuration(elapsed) + " ago", state: ageState(elapsed) };
}

function ageState(elapsed) {
  if (elapsed >= DEAD_AFTER_MS) return "critical";
  if (elapsed >= STALE_AFTER_MS) return "warn";
  return "ok";
}

/** 42s, 7m, 3h, 3h5m, 2d: the Go shell's shortDuration. */
export function shortDuration(milliseconds) {
  const seconds = Math.floor(milliseconds / 1000);
  if (seconds < 60) return seconds + "s";
  const minutes = Math.floor(seconds / 60);
  if (minutes < 60) return minutes + "m";
  const hours = Math.floor(minutes / 60);
  if (hours < 24) return minutes % 60 === 0 ? hours + "h" : hours + "h" + (minutes % 60) + "m";
  return Math.floor(hours / 24) + "d";
}

/** An age as text with its state: `<span class="age age--warn">7m ago</span>` (ok stays muted). */
export function ageMark(observedAt, now = Date.now()) {
  const { text, state } = age(observedAt, now);
  return element("span", { class: state === "ok" ? "age" : "age age--" + state }, text);
}

/** A finding's severity as a state: critical/high are critical, medium/low warn, info ok, anything else unknown. */
export function severityState(severity) {
  switch (String(severity ?? "").toLowerCase()) {
    case "critical": case "high": return "critical";
    case "medium": case "low": return "warn";
    case "info": return "ok";
    default: return "unknown";
  }
}

/**
 * The ONE primary action, first in the reading order, with why it is there beside it. Given a `blockedBecause`,
 * it renders disabled with that reason, tied to it by aria-describedby: a grey button with no reason is a
 * question nobody can answer. `form` binds the button to a form rendered below it (Go's submitAction); `href`
 * makes it a link styled as a button (linkAction), which stays a link.
 */
export function action({ id, label, why, blockedBecause = "", form, href }) {
  const reason = String(blockedBecause ?? "").trim();
  const whyNote = element("span", { class: "action__why", id: reason ? id + "-why" : null }, reason || why);
  if (href && !reason) {
    return element("div", { class: "action" }, element("a", { class: "button button--primary", id, href }, label), whyNote);
  }
  const button = element("button", {
    type: form ? "submit" : "button", form: form ?? null, class: "button button--primary", id,
    disabled: Boolean(reason), "aria-disabled": reason ? "true" : null, "aria-describedby": reason ? id + "-why" : null,
  }, label);
  return element("div", { class: "action" }, button, whyNote);
}

/** The rule this screen embodies, said once at the bottom: the bold lead is the rule, the rest is why. */
export function teach(rule, why) {
  return element("p", { class: "teach" }, element("span", {}, element("b", {}, rule), " " + why));
}

/** A source that could not be read says so, loud, in the unknown state: never empty, which reads as healthy. */
export function unreachable(what, reason) {
  return element("p", { class: "unreachable", role: "alert" }, what + " unreachable — " + reason);
}

/**
 * A backend's answer: done (ok), held for a second person (warn), refused (critical), or unknown when the backend
 * could not say (a 503: no reading is not a refusal, and is as loud as one in its own mark).
 */
export function answer(outcome, title, text) {
  const tone = { done: "ok", approval: "warn", unknown: "unknown" }[outcome] ?? "critical";
  return element("div", { class: "callout callout--" + tone + " answer", "data-outcome": outcome, role: "status" },
    element("strong", {}, title), text);
}

/** Key/value facts as Go's `.kv`; a pair with no value is left out. */
export function facts(pairs) {
  const list = element("dl", { class: "kv" });
  for (const [term, value] of pairs) {
    if (value === undefined || value === null || value === "") continue;
    list.append(element("dt", {}, term), element("dd", {}, value));
  }
  return list;
}
