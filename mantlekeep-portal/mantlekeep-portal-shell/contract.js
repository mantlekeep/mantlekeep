// The API contract number: the API behind a portal publishes one integer on `me`; this UI was built with the
// lowest it needs (`needsContract` in the host's config). An API that is older is said so, in words, never guessed at.

/** The words for an API older than these pages need, or null when it is new enough (or the host names no need). */
export function contractProblem(config, person) {
  const needs = config?.needsContract;
  if (!needs || !person) return null;
  const has = Number.isInteger(person.contract) ? person.contract : 0;
  return has >= needs ? null : "this portal's API is older than its pages need (API contract " + has + ", pages need " + needs + ")";
}
