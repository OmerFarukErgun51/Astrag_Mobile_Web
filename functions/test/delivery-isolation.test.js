"use strict";
const { test } = require("node:test");
const assert = require("node:assert/strict");
const { deliverPlans, hash } = require("../src/delivery");
const { pushFixture } = require("./helpers/push-fixture");

test("invalid APNs credentials do not prevent a different recipient's Android notification", async () => {
  const f = pushFixture("android");
  f.rows.set("Kullanicilar/iphone@test.com", { role: "engineer", approvedWorkspaceIds: "a", isActive: true });
  f.rows.set("PushCihazlari/iphone", { email: "iphone@test.com", token: "ios-token", enabled: true, platform: "ios" });
  f.args.plans[0].recipients.unshift("iphone@test.com");
  f.args.messaging.send = async message => {
    if (message.apns) throw Object.assign(new Error("Invalid APNs credential"), { code: "messaging/third-party-auth-error" });
    f.sent.push(message);
  };
  await assert.rejects(deliverPlans(f.args), { code: "messaging/third-party-auth-error" });
  assert.equal(f.sent.length, 1);
  assert.equal(f.sent[0].token, "fcm-token");
  await assert.rejects(deliverPlans(f.args));
  assert.equal(f.sent.length, 1, "retry does not resend the successful Android delivery");
  assert.equal(f.rows.get("PushCihazlari/iphone").enabled, true);
});

test("a failed iPhone delivery does not block the same account's Android device", async () => {
  const f = pushFixture("ios");
  f.rows.set("PushCihazlari/android", { ...f.registration, token: "android-token", platform: "android" });
  f.args.messaging.send = async message => {
    if (message.apns) throw Object.assign(new Error("Invalid APNs credential"), { code: "messaging/third-party-auth-error" });
    f.sent.push(message);
  };
  await assert.rejects(deliverPlans(f.args));
  assert.deepEqual(f.sent.map(message => message.token), ["android-token"]);
  const states = [...f.rows.entries()].filter(([path]) => path.startsWith("PushDeliveryLog/")).map(([,data]) => data.state).sort();
  assert.deepEqual(states, ["retry", "sent"]);
});

test("a leased delivery does not block other devices and still schedules a retry", async () => {
  const f = pushFixture("ios");
  f.rows.set("PushCihazlari/android", { ...f.registration, token: "android-token", platform: "android" });
  f.rows.set(`PushDeliveryLog/${hash("event|task_assigned|user@test.com|device")}`, {
    state: "sending", leaseUntil: { toMillis: () => Date.now() + 60_000 }
  });
  await assert.rejects(deliverPlans(f.args), /leased/);
  assert.deepEqual(f.sent.map(message => message.token), ["android-token"]);
});
