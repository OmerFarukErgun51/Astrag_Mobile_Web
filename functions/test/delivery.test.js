"use strict";
const { test } = require("node:test");
const assert = require("node:assert/strict");
const { deliverPlans } = require("../src/delivery");
function fixture(errorCode) {
  const rows = new Map([["Kullanicilar/user@test.com", { role: "foreman", approvedWorkspaceIds: "a" }], ["PushCihazlari/device", { email: "user@test.com", token: "token", enabled: true, platform: "android" }]]);
  const ref = path => ({ path, get: async () => ({ exists: rows.has(path), data: () => rows.get(path) }), set: async (data, options) => rows.set(path, options?.merge ? { ...rows.get(path), ...data } : data) });
  const db = { doc: ref, collection: () => ({ where: () => ({ get: async () => ({ docs: [{ id: "device", ref: ref("PushCihazlari/device"), data: () => rows.get("PushCihazlari/device") }] }) }) }),
    runTransaction: fn => fn({ get: r => r.get(), set: (r, data) => rows.set(r.path, data), update: (r, data) => rows.set(r.path, { ...rows.get(r.path), ...data }) }) };
  const sent = [];
  const messaging = { send: async payload => { if (errorCode) { const error = new Error("failure"); error.code = errorCode; throw error; } sent.push(payload); } };
  const args = { db, messaging, event: { id: "same-event", siteId: "a" }, plans: [{ kind: "task_assigned", recipients: ["user@test.com"], referenceId: "task", title: "Task", body: "New task", urgent: false }] };
  return { rows, sent, args };
}
test("duplicate trigger events send once, with high priority data-only payload", async () => {
  const f = fixture();
  await deliverPlans(f.args); await deliverPlans(f.args);
  assert.equal(f.sent.length, 1);
  assert.equal(f.sent[0].android.priority, "high");
  assert.equal(f.sent[0].notification, undefined);
  assert.equal(f.sent[0].data.recipientEmail, "user@test.com");
});
test("inactive devices and revoked site memberships receive no push", async () => {
  for (const mode of ["disabled", "revoked"]) {
    const f = fixture();
    if (mode === "disabled") f.rows.get("PushCihazlari/device").enabled = false;
    else f.rows.get("Kullanicilar/user@test.com").approvedWorkspaceIds = "b";
    await deliverPlans(f.args); assert.equal(f.sent.length, 0);
  }
});
test("expired FCM token is disabled instead of retried endlessly", async () => {
  const f = fixture("messaging/registration-token-not-registered");
  await deliverPlans(f.args);
  assert.equal(f.rows.get("PushCihazlari/device").enabled, false);
  assert.ok([...f.rows.values()].some(row => row.state === "discarded"));
});
test("temporary send error remains retryable", async () => {
  const f = fixture("messaging/server-unavailable");
  await assert.rejects(deliverPlans(f.args));
  assert.ok([...f.rows.values()].some(row => row.state === "retry"));
});
