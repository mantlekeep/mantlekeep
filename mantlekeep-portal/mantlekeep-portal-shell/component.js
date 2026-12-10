// The words every component page reads the same way, pure (no DOM): what a backend's answer to a mutation
// means, and an app's declared name. The page RENDERS them with ui.js (answer(), facts()), the one renderer; a page
// decides nothing: it shows what its backend (a governed one: its door) answered.

/**
 * A mutation's answer in words: done, approval needed (the door's `require_approval`) or refused, as ui.js answer()
 * takes it. The backend's own sentence is shown as is; `done` is the page's sentence for a success.
 */
export function doorAnswer(status, body, done) {
  if (status >= 200 && status < 300) return { outcome: "done", title: "Done", text: done };
  const words = body?.error ?? body?.refused ?? "No reason was given (status " + status + ").";
  if (/require_approval/.test(words)) return { outcome: "approval", title: "Approval needed", text: words };
  if (status === 409) return { outcome: "refused", title: "Already decided", text: words };
  return { outcome: "refused", title: "Refused", text: words };
}

/**
 * The app name a manifest declares, from the name a backend filed: it files `<owns>-<app>`, `owns` defaulting to
 * the team, so an admission's `app` minus `<team>-` is what a person typed and a revoke sends.
 */
export function declaredName(team, app) {
  const prefix = team + "-";
  return app.startsWith(prefix) ? app.slice(prefix.length) : app;
}
