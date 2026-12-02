"use strict";
const { test } = require("node:test");
const assert = require("node:assert/strict");
const { buildMessage, deliverPlans } = require("../src/delivery");
const { pushFixture } = require("./helpers/push-fixture");

const now = 1796200000123;
const data = { schema: "1", eventId: "event", recipientEmail: "user@test.com", workspaceId: "a",
  category: "task", kind: "task_message", referenceId: "task", projectId: "p", categoryId: "c",
  title: "Görev mesajı", body: "Yasin: Kablo hazır.", urgent: "false", sentAt: String(now),
  workspaceName: "Halkalı Metro", projectName: "T7", taskTitle: "Pano" };
const plan = { title: data.title, body: data.body, urgent: false };

test("Android message remains exactly the existing high priority data-only envelope", () => {
  assert.deepEqual(buildMessage({ platform: "android", token: "token" }, data, plan, now), {
    token: "token", data,
    android: { priority: "high", ttl: 86400000, restrictedPackageName: "com.astrag.mobile.web" }
  });
});

for (const urgent of [false, true]) {
  test(`iOS alert preserves all routing data, sound and 24-hour expiry (urgent=${urgent})`, () => {
    const message = buildMessage({ platform: "ios", token: "fcm-token" }, data, { ...plan, urgent }, now);
    assert.deepEqual(message, { token: "fcm-token", data,
      apns: {
        headers: { "apns-priority": urgent ? "10" : "5", "apns-push-type": "alert", "apns-expiration": "1796286400" },
        payload: { aps: { alert: { title: plan.title, body: plan.body }, sound: "default", "thread-id": "a", "mutable-content": 1 } }
      }
    });
    assert.equal(message.android, undefined);
    assert.deepEqual(data, { ...message.data });
  });
}

test("unknown or missing platforms cannot build or send a message", async () => {
  for (const platform of ["web", "IOS", "", undefined]) {
    assert.equal(buildMessage({ platform, token: "token" }, data, plan, now), null);
    const f = pushFixture(platform);
    f.registration.platform = platform;
    await deliverPlans(f.args);
    assert.equal(f.sent.length, 0);
    assert.equal([...f.rows.keys()].some(path => path.startsWith("PushDeliveryLog/")), false);
  }
});

test("one event reaches Android and iOS once each with the same routing data", async () => {
  const f = pushFixture();
  f.rows.set("PushCihazlari/android", { ...f.registration, token: "android-token", platform: "android" });
  f.rows.set("PushCihazlari/other-account", { ...f.registration, email: "other@test.com", token: "other-token" });
  await deliverPlans(f.args);
  await deliverPlans(f.args);
  assert.equal(f.sent.length, 2);
  const ios = f.sent.find(message => message.apns);
  const android = f.sent.find(message => message.android);
  assert.equal(ios.token, "fcm-token");
  assert.deepEqual(ios.apns.payload.aps.alert, { title: f.args.plans[0].title, body: f.args.plans[0].body });
  assert.equal(android.notification, undefined);
  const { eventId: iosEvent, ...iosData } = ios.data;
  const { eventId: androidEvent, ...androidData } = android.data;
  assert.notEqual(iosEvent, androidEvent);
  assert.deepEqual(iosData, androidData);
  assert.equal(iosData.recipientEmail, f.registration.email);
  assert.equal(iosData.sentAt, String(f.args.event.occurredAt));
});

for (const code of ["messaging/registration-token-not-registered", "messaging/invalid-registration-token"]) {
  test(`invalid iOS FCM registration is disabled: ${code}`, async () => {
    const f = pushFixture("ios", code);
    await deliverPlans(f.args);
    assert.equal(f.rows.get("PushCihazlari/device").enabled, false);
    assert.ok([...f.rows.values()].some(row => row.state === "discarded"));
  });
}

for (const code of ["messaging/invalid-argument", "messaging/third-party-auth-error", "messaging/server-unavailable"]) {
  test(`payload, APNs configuration and temporary errors do not disable an iOS device: ${code}`, async () => {
    const f = pushFixture("ios", code);
    await assert.rejects(deliverPlans(f.args), { code });
    assert.equal(f.rows.get("PushCihazlari/device").enabled, true);
    assert.ok([...f.rows.values()].some(row => row.state === "retry"));
  });
}

test("disabled iOS devices and revoked memberships still receive no push", async () => {
  for (const mode of ["disabled", "revoked", "inactive"]) {
    const f = pushFixture();
    if (mode === "disabled") f.registration.enabled = false;
    if (mode === "revoked") f.rows.get("Kullanicilar/user@test.com").approvedWorkspaceIds = "b";
    if (mode === "inactive") f.rows.get("Kullanicilar/user@test.com").isActive = false;
    await deliverPlans(f.args);
    assert.equal(f.sent.length, 0);
  }
});
