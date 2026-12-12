// node --test test/host.test.mjs: host.js and contract.js, without a browser. A host whose UI
// and API are two apps behind one origin: the sign-in comes back to the page, a screen's API is `<apps>/<id>/api`, a
// refusal goes to the "not open to you" page, an API that does not answer is "sign-in unavailable" and never a
// navigation, and an API older than the pages need is said in words.
import assert from "node:assert/strict";
import test from "node:test";
import { contractProblem } from "../contract.js";

const HOST = { brand: "MANTLE", home: "/cobalt/", me: "/api/shell/me", nav: "/api/shell/nav", csrf: "/api/shell/csrf",
  signIn: "/cobalt/api/login", signOut: "/cobalt/api/logout", signInReturn: "to", apps: "/cobalt/apps/",
  screens: "/cobalt/screens/", needsContract: 1 };

/** What the browser gives host.js: where the page is, the answers fetch gives, and where `assign` was sent. */
function browser(answers, hostConfig = HOST) {
  const assigned = [];
  globalThis.window = { location: { href: "http://localhost/cobalt/screens/apps/?scope=payments", pathname: "/cobalt/screens/apps/", search: "?scope=payments", assign: (to) => assigned.push(String(to)) } };
  globalThis.document = { cookie: "XSRF-TOKEN=t" };
  globalThis.fetch = async (url) => {
    const path = new URL(String(url), "http://localhost").pathname;
    if (path.endsWith("/host.json")) return { ok: true, status: 200, json: async () => hostConfig };
    const status = answers[path] ?? 200;
    return { ok: status < 400, status, json: async () => ({ ok: true }), text: async () => "{}" };
  };
  return assigned;
}

// host.js memoises the host's config; each test imports a fresh copy so it reads its own.
let copies = 0;
const freshHost = () => import("../host.js?copy=" + copies++);

test("sign-in comes back to the page the person was on, when the host takes a return path", async () => {
  browser({});
  const { signInUrl } = await freshHost();
  assert.equal(signInUrl(HOST), "/cobalt/api/login?to=%2Fcobalt%2Fscreens%2Fapps%2F%3Fscope%3Dpayments");
  assert.equal(signInUrl({ ...HOST, signInReturn: undefined }), "/cobalt/api/login", "a host with no return path is sent plain");
  assert.equal(signInUrl(HOST, { pathname: "//elsewhere.example/x", search: "" }), "/cobalt/api/login",
    "a page path that names another host is never sent back");
});

test("a screen's relative api/ address moves from its page to the API of its own id", async () => {
  browser({});
  const { apiAddress } = await freshHost();
  assert.equal(apiAddress(HOST, "api/admissions"), "/cobalt/apps/apps/api/admissions");
  assert.equal(apiAddress(HOST, "api/estate/payments%2Fcards/logs?team=x"), "/cobalt/apps/apps/api/estate/payments%2Fcards/logs?team=x");
  assert.equal(apiAddress(HOST, "../../api/shell/topology"), "../../api/shell/topology", "an address outside the screens is left as it is");
  assert.equal(apiAddress({ ...HOST, apps: undefined, screens: undefined }, "api/me"), "api/me", "an older host names neither: nothing moves");
});

test("a 401 sends the browser to the sign-in with the page to return to", async () => {
  const assigned = browser({ "/api/shell/me": 401 });
  const { getJson } = await freshHost();
  await assert.rejects(getJson("/api/shell/me"), /signed out/);
  assert.deepEqual(assigned, ["/cobalt/api/login?to=%2Fcobalt%2Fscreens%2Fapps%2F%3Fscope%3Dpayments"], "a path on this site, never an address built from the page");
});

test("a sign-in that is not on the page's own origin is refused, and the browser goes nowhere", async () => {
  for (const signIn of ["https://elsewhere.example/login", "//elsewhere.example/login", "javascript:alert(1)"]) {
    const assigned = browser({ "/api/shell/me": 401, "/cobalt/apps/apps/api/admissions": 401 }, { ...HOST, signIn });
    const { getJson, callJson } = await freshHost();
    await assert.rejects(getJson("/api/shell/me"), /not on this portal's origin/, signIn);
    await assert.rejects(callJson("api/admissions"), /not on this portal's origin/, signIn);
    assert.deepEqual(assigned, [], signIn + ": never navigated to");
  }
});

test("regression guard: whatever host.json says, only a same-origin path ever reaches location.assign", async () => {
  const bad = ["https://elsewhere.example/login", "//elsewhere.example/login", "/\\elsewhere.example/login", "\\\\elsewhere.example",
    "javascript:alert(1)", "JaVaScRiPt:alert(1)", "data:text/html,x", "https:elsewhere.example", "http://localhost.evil.example/x",
    "http://localhost/cobalt/api/login", "cobalt/api/login", ""];
  for (const signIn of bad) {
    const assigned = browser({ "/api/shell/me": 401 }, { ...HOST, signIn });
    const { getJson } = await freshHost();
    await assert.rejects(getJson("/api/shell/me"), undefined, JSON.stringify(signIn));
    assert.deepEqual(assigned, [], JSON.stringify(signIn) + ": never navigated to");
  }
  const assigned = browser({ "/api/shell/me": 401 }, { ...HOST, signIn: "/cobalt/api/login?x=1", signInReturn: "to" });
  const { getJson } = await freshHost();
  await assert.rejects(getJson("/api/shell/me"), /signed out/);
  assert.deepEqual(assigned, ["/cobalt/api/login?x=1&to=%2Fcobalt%2Fscreens%2Fapps%2F%3Fscope%3Dpayments"]);
});

test("a 403 goes to the not-open-to-you page, never a retry", async () => {
  const assigned = browser({ "/api/shell/me": 403 });
  const { getJson } = await freshHost();
  await assert.rejects(getJson("/api/shell/me"), /not open to you/);
  assert.equal(assigned.length, 1);
  assert.match(assigned[0], /forbidden\.html$/);
});

test("a 503 (or a 502, or a 504) is sign-in unavailable and never navigates anywhere", async () => {
  for (const status of [502, 503, 504]) {
    const assigned = browser({ "/api/shell/me": status });
    const { getJson, SignInUnavailable } = await freshHost();
    await assert.rejects(getJson("/api/shell/me"), (error) => error instanceof SignInUnavailable && error.name === "SignInUnavailable");
    assert.deepEqual(assigned, [], "status " + status + ": the page stays where it is");
  }
});

test("a component's API refusal is returned in the backend's words, not navigated on (only a 401 signs in)", async () => {
  const assigned = browser({ "/cobalt/apps/apps/api/admissions": 403 });
  const { callJson } = await freshHost();
  const answer = await callJson("api/admissions");
  assert.equal(answer.status, 403);
  assert.deepEqual(assigned, []);
});

test("an API older than the pages need is said in words; one new enough, or a host that names no need, is not", () => {
  assert.match(contractProblem({ needsContract: 2 }, { contract: 1 }), /older than its pages need \(API contract 1, pages need 2\)/);
  assert.match(contractProblem({ needsContract: 1 }, {}), /API contract 0/, "an API that says no number is the oldest");
  assert.equal(contractProblem({ needsContract: 1 }, { contract: 1 }), null);
  assert.equal(contractProblem({ needsContract: 1 }, { contract: 5 }), null);
  assert.equal(contractProblem({}, { contract: 1 }), null);
  assert.equal(contractProblem({ needsContract: 1 }, null), null);
});
