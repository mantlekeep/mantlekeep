// The host contract: the shell asks its HOST (a BFF, the Go core, ...) where things are, by reading
// host.json next to this file. The shell holds no endpoint, token or secret of its own.
const HOST_FILE = new URL("host.json", import.meta.url);

let hostPromise;

/**
 * The host's config: { brand, home, me, nav, events, csrf, signIn, signOut } (home: optional, since 0.3.0). Optional, since
 * 0.7.0, for a host whose UI and API are two apps behind one origin: signInReturn (the query name sign-in takes the
 * page to come back to in), apps and screens (where a screen's API is, and where its page is), needsContract (the
 * lowest API contract number the pages need; the API says its own on `me`).
 */
export function host() {
  hostPromise ??= fetch(HOST_FILE, { credentials: "same-origin" }).then((response) => {
    if (!response.ok) {
      throw new Error("host.json answered " + response.status);
    }
    return response.json();
  }).catch((error) => {
    hostPromise = undefined; // not cached: the next ask tries the host again
    throw error;
  });
  return hostPromise;
}

/**
 * The host's sign-in, coming back to this page after it when the host takes a return path. Only a path on this site is
 * sent back: one that is not ("//host/...") is left out and the sign-in is sent plain.
 */
export function signInUrl(config, here = window.location) {
  const page = here.pathname + here.search;
  if (!config.signInReturn || !page.startsWith("/") || page.startsWith("//")) return config.signIn;
  const back = config.signInReturn + "=" + encodeURIComponent(page);
  return config.signIn + (config.signIn.includes("?") ? "&" : "?") + back;
}

/**
 * Where a signed-out person is sent: the host's sign-in as an absolute address, refused unless it is on this page's own
 * origin. A host.json that named another site (or a javascript: address) can never send anyone there.
 */
export function signInTarget(config, here = window.location) {
  const page = new URL(here.href);
  const target = new URL(signInUrl(config, here), page);
  if (target.origin !== page.origin) {
    throw new Error("the host's sign-in is not on this portal's origin: " + config.signIn);
  }
  const path = target.pathname + target.search + target.hash;
  if (!SITE_PATH.test(path)) {
    throw new Error("the host's sign-in is not a path on this portal: " + config.signIn);
  }
  return page.origin + path; // this page's own origin, then a path that passed SITE_PATH: nothing the host wrote leads off-site
}

/** A path on this site: one leading "/" (never "//"), no backslash, no scheme, only address characters. */
const SITE_PATH = /^\/(?![/\\])[A-Za-z0-9\-._~!$&'()*+,;=:@%/?#[\]]*$/;

/** Sends the browser to the host's sign-in; the Leaving to throw while it goes. */
function leaveForSignIn(config) {
  window.location.assign(signInTarget(config));
  return new Leaving("signed out");
}

/** The answers that mean the sign-in or its API cannot be reached now, not that the person is refused: said in words, never navigated on. */
const UNAVAILABLE = new Set([502, 503, 504]);

/** The host's refusal page: this shell's own forbidden.html, beside this file (the versioned root serves it too). */
const FORBIDDEN_PAGE = new URL("forbidden.html", import.meta.url);

/** Thrown while the browser is already on its way to the sign-in or to the refusal page: expected, never a console error. */
export class Leaving extends Error {
  constructor(why) {
    super(why);
    this.name = "Leaving";
  }
}

if (typeof globalThis.window?.addEventListener === "function") {
  window.addEventListener("unhandledrejection", (event) => {
    if (event.reason instanceof Leaving) event.preventDefault();
  });
}

/** Thrown when the sign-in or the API behind the host is not reachable. The page stays up and says so, then asks again. */
export class SignInUnavailable extends Error {
  constructor(path, status) {
    super("sign-in unavailable: " + path + " answered " + status);
    this.name = "SignInUnavailable";
  }
}

/** GET JSON as the signed-in person; a 401 sends the browser to the host's sign-in, a 403 to the refusal page. */
export async function getJson(path) {
  const config = await host();
  const response = await fetch(path, { headers: { Accept: "application/json" }, credentials: "same-origin" });
  if (response.status === 401) {
    throw leaveForSignIn(config);
  }
  if (response.status === 403) {
    window.location.assign(FORBIDDEN_PAGE);
    throw new Leaving("not open to you");
  }
  if (UNAVAILABLE.has(response.status)) {
    throw new SignInUnavailable(path, response.status);
  }
  if (!response.ok) {
    throw new Error(path + " answered " + response.status);
  }
  return response.json();
}

/**
 * Where a component's API call goes. A screen's page is at `<screens>/<id>/` and its API at `<apps>/<id>/api/...`, two
 * paths of one origin; a screen writes `api/...` relative to itself, so that address is moved from the first to the
 * second. Any other address, and a host that names no `apps` and `screens`, is used as it is.
 */
export function apiAddress(config, path, here = window.location) {
  if (!config.screens || !config.apps) return path;
  const asked = new URL(path, new URL(here.href));
  const screens = new URL(config.screens, asked).pathname;
  if (!asked.pathname.startsWith(screens)) return path;
  return new URL(config.apps + asked.pathname.slice(screens.length) + asked.search, asked).href.slice(asked.origin.length);
}

/**
 * Calls a component's API as the signed-in person and returns `{ status, body }` whatever the status, so a
 * page can show a refusal in the backend's own words. A non-GET carries the shell's CSRF token in
 * X-XSRF-TOKEN (the host checks it on a UI-only component's API); a 401 sends the browser to sign in.
 */
export async function callJson(path, { method = "GET", body } = {}) {
  const config = await host();
  const headers = { Accept: "application/json" };
  if (method !== "GET") {
    headers["Content-Type"] = "application/json";
    headers["X-XSRF-TOKEN"] = await csrfToken(config);
  }
  const response = await fetch(apiAddress(config, path), {
    method, headers, credentials: "same-origin", body: body === undefined ? undefined : JSON.stringify(body),
  });
  if (response.status === 401) {
    throw leaveForSignIn(config);
  }
  const text = await response.text();
  let parsed = null;
  try {
    parsed = text ? JSON.parse(text) : null;
  } catch {
    parsed = { error: text.trim() };
  }
  return { status: response.status, body: parsed };
}

/** The raw CSRF token from the host's XSRF-TOKEN cookie; asking the host's `csrf` endpoint sets it first. */
async function csrfToken(config) {
  let token = cookie("XSRF-TOKEN");
  if (!token) {
    await getJson(config.csrf);
    token = cookie("XSRF-TOKEN");
  }
  return token ?? "";
}

function cookie(name) {
  const pair = document.cookie.split("; ").find((entry) => entry.startsWith(name + "="));
  return pair ? decodeURIComponent(pair.slice(name.length + 1)) : null;
}

/**
 * Sign out with a real form POST, so the browser follows the host's redirect to the IdP. The host's
 * `csrf` endpoint answers the form field to send: { parameterName, token }.
 */
export async function signOut() {
  const config = await host();
  const csrf = await getJson(config.csrf);
  const form = document.createElement("form");
  form.method = "post";
  form.action = config.signOut;
  const token = document.createElement("input");
  token.type = "hidden";
  token.name = csrf.parameterName;
  token.value = csrf.token;
  form.append(token);
  document.body.append(form);
  form.submit();
}

/** A small element builder: createElement + textContent only (no DOM sink takes a string). */
export function element(tag, attributes = {}, ...children) {
  const node = document.createElement(tag);
  for (const [name, value] of Object.entries(attributes)) {
    if (value !== undefined && value !== null && value !== false) {
      node.setAttribute(name, value === true ? "" : String(value));
    }
  }
  for (const child of children) {
    // Nothing to show is nothing: a missing part (a badge with no count) must never print as the word "null".
    if (child === null || child === undefined || child === false) continue;
    node.append(typeof child === "string" ? document.createTextNode(child) : child);
  }
  return node;
}
