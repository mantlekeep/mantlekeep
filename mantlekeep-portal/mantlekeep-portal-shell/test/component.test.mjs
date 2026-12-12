// node --test test/component.test.mjs: component.js's pure rules, without a browser.
import assert from "node:assert/strict";
import test from "node:test";
import { declaredName, doorAnswer } from "../component.js";

test("the declared name is the filed name without `<team>-` (the estate files `<owns>-<app>`, owns = team)", () => {
  assert.equal(declaredName("payments", "payments-ledger"), "ledger");
  assert.equal(declaredName("payments", "ledger"), "ledger", "a name filed without the prefix is shown as filed");
  assert.equal(declaredName("payments", "payments-risk-engine"), "risk-engine");
  assert.equal(declaredName("risk/models", "risk/models-pricer"), "pricer", "the WHOLE team, not its last segment");
  assert.equal(declaredName("risk/models", "models-pricer"), "models-pricer");
});

test("the door's answer in words: done, approval needed, refused", () => {
  assert.equal(doorAnswer(201, {}, "it is admitted").outcome, "done");
  const approval = doorAnswer(422, { error: "estate.admit x: require_approval: needs a second person" }, "");
  assert.deepEqual([approval.outcome, approval.title], ["approval", "Approval needed"]);
  assert.equal(doorAnswer(422, { error: "deny: no role permits" }, "").title, "Refused");
  assert.equal(doorAnswer(409, { error: "already admitted" }, "").title, "Already decided");
  assert.equal(doorAnswer(403, { refused: "not a member" }, "").text, "not a member");
  assert.equal(doorAnswer(502, null, "").text, "No reason was given (status 502).");
});
