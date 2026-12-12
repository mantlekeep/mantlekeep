import { test } from "node:test";
import assert from "node:assert/strict";
import { badgeText, carriesAttention, covers, currentLeaf, landingOf, leaves, matches, openByDefault, pathTo } from "../nav-tree.js";

const approvals = { kind: "view", label: "Approvals", href: "/granite/apps/deploys/approvals", count: 3, tone: "critical" };
const runs = { kind: "view", label: "All runs", href: "/granite/apps/deploys/" };
const repoRuns = { kind: "view", label: "Runs", href: "/granite/apps/mantle-repo/" };
const repo = { kind: "instance", appId: "mantle-repo", label: "MANTLE repo", instanceOf: "Deploys", children: [repoRuns] };
const deploys = { kind: "product", appId: "deploys", label: "Deploys", glyph: "▶", children: [approvals, runs, repo] };
const estate = { kind: "product", appId: "estate", label: "Estate", glyph: "■", href: "/granite/apps/estate/" };
const cardsWeb = { kind: "app", label: "cards-web", href: "/granite/apps/estate/?scope=payments/cards&app=cards-web" };
const cards = { kind: "scope", label: "cards", href: "/granite/apps/estate/?scope=payments/cards", children: [cardsWeb] };
const payments = { kind: "scope", label: "payments", href: "/granite/apps/estate/?scope=payments", children: [cards] };
const teams = { kind: "group", label: "Team apps", children: [payments] };
const home = { kind: "home", label: "Overview", href: "/granite/" };
const nodes = [home, deploys, estate, teams];

test("the current leaf is the most specific href covering the page", () => {
  assert.equal(currentLeaf(nodes, "/granite/apps/deploys/runs/r-1"), runs);
  assert.equal(currentLeaf(nodes, "/granite/apps/deploys/approvals"), approvals);
  assert.equal(currentLeaf(nodes, "/granite/apps/mantle-repo/runs/RUN-1"), repoRuns, "an instance's page is under the instance");
  assert.equal(currentLeaf(nodes, "/granite/"), home);
  assert.equal(currentLeaf(nodes, "/granite/apps/policy/"), null, "a page no node names is under nothing");
});

test("a query href covers only a page carrying its parameters; the deepest wins", () => {
  assert.equal(currentLeaf(nodes, "/granite/apps/estate/", "?scope=payments"), payments);
  assert.equal(currentLeaf(nodes, "/granite/apps/estate/", "?scope=payments/cards&app=cards-web"), cardsWeb);
  assert.equal(currentLeaf(nodes, "/granite/apps/estate/", "?scope=risk"), estate, "an unknown scope falls back to the product");
  assert.equal(covers("/a/?x=1", "/a/", "?x=2"), false);
  assert.equal(covers("/a/", "/ab/", ""), false, "never a prefix match across a segment");
});

test("the crumb path is the tree path, and a product lands on its first view", () => {
  assert.deepEqual(pathTo(nodes, repoRuns).map((node) => node.label), ["Deploys", "MANTLE repo", "Runs"]);
  assert.deepEqual(pathTo(nodes, cardsWeb).map((node) => node.label), ["Team apps", "payments", "cards", "cards-web"]);
  assert.deepEqual(pathTo(nodes, { label: "elsewhere" }), []);
  assert.equal(landingOf(deploys), "/granite/apps/deploys/approvals");
  assert.equal(landingOf(repo), "/granite/apps/mantle-repo/");
  assert.equal(leaves(nodes).length, 8);
});

test("a disclosure opens for the current leaf's ancestors and for attention, unknown included", () => {
  const ancestors = pathTo(nodes, repoRuns);
  assert.equal(openByDefault(deploys, ancestors), true);
  assert.equal(openByDefault(teams, ancestors), false);
  assert.equal(carriesAttention(deploys), true, "Approvals carries 3, critical");
  assert.equal(carriesAttention({ label: "x", tone: "unknown" }), true, "unknown has no number and is still attention");
  assert.equal(carriesAttention({ label: "x", count: 0, tone: "warn" }), false);
  assert.equal(carriesAttention({ label: "x", count: 21 }), false, "a plain count is chrome, not attention");
  assert.equal(openByDefault({ label: "x", open: true }, []), true);
});

test("find an app matches labels anywhere beneath; the badge says ? for a mark with no number", () => {
  assert.equal(matches(teams, "cards-WEB"), true);
  assert.equal(matches(deploys, "cards"), false);
  assert.equal(matches(deploys, "  "), true);
  assert.equal(badgeText({ count: 3 }), "3");
  assert.equal(badgeText({ tone: "unknown" }), "?");
});
