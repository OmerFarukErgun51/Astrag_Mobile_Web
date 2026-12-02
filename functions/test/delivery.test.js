"use strict";
const { test } = require("node:test");
const assert = require("node:assert/strict");
const { deliverPlans } = require("../src/delivery");
const { replayDevice } = require("../src/replay");
function fixture(errorCode) {
  const rows = new Map([["Kullanicilar/user@test.com", { role: "foreman", approvedWorkspaceIds: "a" }], ["PushCihazlari/device", { email: "user@test.com", token: "token", enabled: true, platform: "android" }]]);
  const ref = path => ({ path, get: async () => ({ exists: rows.has(path), data: () => rows.get(path) }), set: async (data, options) => rows.set(path, options?.merge ? { ...rows.get(path), ...data } : data) });
  const db = { doc: ref, collection: collection => ({ where: (field, _, value) => ({ get: async () => ({ docs: [...rows.entries()]
    .filter(([path, data]) => path.startsWith(collection + "/") && data[field] === value)
    .map(([path]) => ({ id: path.split('/').pop(), ref: ref(path), data: () => rows.get(path) })) }) }) }),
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
test("iOS registrations receive an APNs alert with shared routing data", async () => {
  const f = fixture();
  f.rows.get("PushCihazlari/device").platform = "ios";
  await deliverPlans(f.args);
  assert.equal(f.sent.length, 1);
  assert.equal(f.sent[0].android, undefined);
  assert.equal(f.sent[0].apns.headers["apns-push-type"], "alert");
  assert.deepEqual(f.sent[0].apns.payload.aps.alert, { title: "Task", body: "New task" });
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

test("assignment before first device registration is replayed once after device becomes ready", async () => {
  const f = fixture();
  const registration = f.rows.get("PushCihazlari/device");
  f.rows.delete("PushCihazlari/device");
  f.args.event.sourcePath = "Santiyeler/a/tasks/task";
  f.rows.set(f.args.event.sourcePath, { status: "pending", assigneeEmail: "user@test.com" });
  await deliverPlans(f.args);
  assert.equal(f.sent.length, 0);
  assert.ok([...f.rows.keys()].some(key => key.startsWith("PushPending/")));
  f.rows.set("PushCihazlari/device", registration);
  await replayDevice({ db: f.args.db, messaging: f.args.messaging, deviceId: "device", registration });
  await replayDevice({ db: f.args.db, messaging: f.args.messaging, deviceId: "device", registration });
  assert.equal(f.sent.length, 1);
  assert.equal(f.sent[0].data.kind, "task_assigned");
});

test("pending assignments are not replayed after the employee is unassigned", async () => {
  const f = fixture();
  const registration = f.rows.get("PushCihazlari/device");
  f.rows.delete("PushCihazlari/device");
  f.args.event.sourcePath = "Santiyeler/a/tasks/task";
  await deliverPlans(f.args);
  f.rows.set(f.args.event.sourcePath, { status: "pending", assigneeEmail: "other@test.com" });
  f.rows.set("PushCihazlari/device", registration);
  await replayDevice({ db: f.args.db, messaging: f.args.messaging, deviceId: "device", registration });
  assert.equal(f.sent.length, 0);
});

test("notifications follow the recipient's signed-in phones and never another account's device", async () => {
  const f = fixture();
  f.rows.set("PushCihazlari/second-phone", { ...f.rows.get("PushCihazlari/device"), token: "second-token" });
  f.rows.set("PushCihazlari/other-account", { email: "other@test.com", token: "other-token", enabled: true, platform: "android" });
  await deliverPlans(f.args);
  assert.deepEqual(f.sent.map(p => p.token).sort(), ["second-token", "token"]);
  f.sent.length = 0;
  f.args.event.id = "after-account-switch";
  f.rows.get("PushCihazlari/device").email = "other@test.com";
  f.rows.get("PushCihazlari/second-phone").enabled = false;
  await deliverPlans(f.args);
  assert.equal(f.sent.length, 0);
});

test("notification timestamps preserve the event time instead of retry or login time", async () => {
  const f = fixture();
  f.args.event.occurredAt = Date.now() - 3600_000;
  await deliverPlans(f.args);
  assert.equal(f.sent[0].data.sentAt, String(f.args.event.occurredAt));
  assert.ok([...f.rows.entries()].some(([path, data]) => path.startsWith("PushPending/") && data.event.occurredAt === f.args.event.occurredAt));
});

test("display names and task context reach both the phone and pending queue", async () => {
  const f = fixture();
  f.args.event.projectId = "p";
  f.args.event.categoryId = "c";
  f.args.plans[0].taskTitle = "Pano";
  f.rows.set("Santiyeler/a", { name: "Halkalı Metro" });
  f.rows.set("Santiyeler/a/GorevKategorileri/p", { name: "SCADA Otomasyon" });
  f.rows.set("Santiyeler/a/GorevKategorileri/p/Kategoriler/c", { name: "Kablo çekimi" });
  await deliverPlans(f.args);
  assert.equal(f.sent[0].data.workspaceName, "Halkalı Metro");
  assert.equal(f.sent[0].data.projectName, "SCADA Otomasyon");
  assert.equal(f.sent[0].data.taskCategoryName, "Kablo çekimi");
  assert.equal(f.sent[0].data.taskTitle, "Pano");
  const pending = [...f.rows.entries()].find(([path]) => path.startsWith("PushPending/"))[1];
  assert.equal(pending.event.projectName, "SCADA Otomasyon");
  assert.equal(pending.event.taskCategoryName, "Kablo çekimi");
});

test("replayed notifications retain the category name and old queues resolve it from the category path", async () => {
  for (const cached of [true, false]) {
    const f = fixture();
    Object.assign(f.args.event, { projectId: "p", categoryId: "c", ...(cached ? { taskCategoryName: "Kablo çekimi" } : {}) });
    f.rows.set("Santiyeler/a/GorevKategorileri/p/Kategoriler/c", { name: "Kablo çekimi" });
    await deliverPlans(f.args);
    assert.equal(f.sent[0].data.taskCategoryName, "Kablo çekimi");
  }
});
