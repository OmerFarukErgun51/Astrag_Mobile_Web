"use strict";
const { test } = require("node:test");
const assert = require("node:assert/strict");
const { Timestamp } = require("firebase-admin/firestore");
const { deliverPlans } = require("../src/delivery");
const { replayDevice } = require("../src/replay");
const { pushFixture } = require("./helpers/push-fixture");

async function pendingAssignment() {
  const f = pushFixture();
  f.rows.delete("PushCihazlari/device");
  f.args.event.sourcePath = "Santiyeler/a/GorevKategorileri/p/Kategoriler/c/Aktif/task";
  f.rows.set(f.args.event.sourcePath, { status: "pending", assigneeEmail: f.registration.email });
  // The account already has an Android phone. Replay must target only the new iPhone.
  f.rows.set("PushCihazlari/android", { ...f.registration, platform: "android", token: "android-token" });
  await deliverPlans(f.args);
  assert.equal(f.sent.length, 1);
  assert.equal(f.sent[0].token, "android-token");
  f.sent.length = 0;
  f.rows.set("PushCihazlari/device", f.registration);
  return f;
}

const replay = f => replayDevice({ db: f.args.db, messaging: f.args.messaging, deviceId: "device", registration: f.registration });

test("a newly connected iPhone receives a pending assignment once using the common APNs envelope", async () => {
  const f = await pendingAssignment();
  await replay(f);
  await replay(f);
  assert.equal(f.sent.length, 1);
  assert.equal(f.sent[0].token, "fcm-token");
  assert.equal(f.sent[0].android, undefined);
  assert.deepEqual(f.sent[0].apns.payload.aps.alert, { title: "Yeni görev", body: "Panoyu kontrol edin." });
  assert.equal(f.sent[0].apns.payload.aps.sound, "default");
  assert.equal(f.sent[0].data.sentAt, String(f.args.event.occurredAt));
  assert.equal(f.sent[0].data.projectId, "p");
  assert.equal(f.sent[0].data.categoryId, "c");
  assert.equal(f.sent[0].data.referenceId, "task");
  assert.equal(f.sent[0].data.recipientEmail, "user@test.com");
});

for (const reason of ["expired", "revoked", "unassigned", "deleted", "completed", "disabled", "unknown-platform", "account-switched"]) {
  test(`an iPhone cannot replay an ineligible assignment: ${reason}`, async () => {
    const f = await pendingAssignment();
    if (reason === "expired") {
      const pending = [...f.rows.entries()].find(([path]) => path.startsWith("PushPending/"))[1];
      pending.expireAt = Timestamp.fromMillis(Date.now() - 1);
    }
    if (reason === "revoked") f.rows.get("Kullanicilar/user@test.com").approvedWorkspaceIds = "b";
    if (reason === "unassigned") f.rows.get(f.args.event.sourcePath).assigneeEmail = "other@test.com";
    if (reason === "deleted") f.rows.delete(f.args.event.sourcePath);
    if (reason === "completed") f.rows.get(f.args.event.sourcePath).status = "completed";
    if (reason === "disabled") f.registration.enabled = false;
    if (reason === "unknown-platform") f.registration.platform = "web";
    if (reason === "account-switched") f.rows.set("PushCihazlari/device", { ...f.registration, email: "other@test.com" });
    await replay(f);
    assert.equal(f.sent.length, 0);
  });
}

test("an iPhone replays only the current leave decision", async () => {
  for (const changed of [false, true]) {
    const f = pushFixture();
    f.rows.delete("PushCihazlari/device");
    f.args.event.sourcePath = "Santiyeler/a/Izinler/leave";
    f.args.event.decisionAt = 1796200000000;
    f.args.plans[0] = { kind: "leave_decision", referenceId: "leave", recipients: [f.registration.email],
      title: "İzin onaylandı", body: "İzin talebinizin sonucu hazır.", urgent: false };
    f.rows.set(f.args.event.sourcePath, { status: "approved", workerEmail: f.registration.email,
      role: "foreman", decidedAt: f.args.event.decisionAt + (changed ? 1 : 0) });
    await deliverPlans(f.args);
    f.rows.set("PushCihazlari/device", f.registration);
    await replay(f);
    assert.equal(f.sent.length, changed ? 0 : 1);
    if (!changed) {
      assert.equal(f.sent[0].data.category, "leave");
      assert.equal(f.sent[0].apns.payload.aps.alert.title, "İzin onaylandı");
    }
  }
});
