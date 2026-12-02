"use strict";
const { test } = require("node:test");
const assert = require("node:assert/strict");
const { migrateAccount, planMigration } = require("../src/migrate");
const { memoryFirestore } = require('./helpers/firestore-fixture');

function fixture(extra = {}) {
  const { db, rows } = memoryFirestore(Object.fromEntries([
    ["Kullanicilar/old@test.com", { email: "old@test.com", uid: "old-uid", role: "engineer", workspaceId: "A",
      workspaceIds: "A,B", approvedWorkspaceIds: "A", name: "Ali" }],
    ["Santiyeler/A/Kullanicilar/old@test.com", { email: "old@test.com", role: "engineer", status: "approved" }],
    ["PushCihazlari/device1", { email: "old@test.com", uid: "old-uid", token: "t" }],
    ...Object.entries(extra)
  ]));
  const auth = { verifyIdToken: async token => {
    if (token !== "old-token") throw new Error("bad token");
    return { email: "Old@test.com", uid: "old-uid" };
  } };
  const caller = { uid: "new-uid", token: { email: "New@test.com", email_verified: true } };
  return { rows, db, auth, caller };
}

test("moves the profile, workspace mirrors and drops old devices", async () => {
  const f = fixture();
  const result = await migrateAccount({ db: f.db, auth: f.auth, caller: f.caller, oldIdToken: "old-token" });
  assert.equal(result.email, "new@test.com");
  assert.equal(f.rows.has("Kullanicilar/old@test.com"), false);
  const moved = f.rows.get("Kullanicilar/new@test.com");
  assert.equal(moved.role, "engineer");
  assert.equal(moved.uid, "new-uid");
  assert.equal(moved.username, "new");
  assert.equal(f.rows.get("Santiyeler/A/Kullanicilar/new@test.com").status, "approved");
  assert.equal(f.rows.has("Santiyeler/A/Kullanicilar/old@test.com"), false);
  assert.equal(f.rows.has("Santiyeler/B/Kullanicilar/new@test.com"), false);
  assert.equal(f.rows.has("PushCihazlari/device1"), false);
});

test("rejects an unverified old session", async () => {
  const f = fixture();
  await assert.rejects(migrateAccount({ db: f.db, auth: f.auth, caller: f.caller, oldIdToken: "forged" }),
    e => e.code === "permission-denied");
  assert.equal(f.rows.has("Kullanicilar/old@test.com"), true);
});

test("refuses to overwrite an existing account", async () => {
  const f = fixture({ "Kullanicilar/new@test.com": { role: "boss" } });
  await assert.rejects(migrateAccount({ db: f.db, auth: f.auth, caller: f.caller, oldIdToken: "old-token" }),
    e => e.code === "already-exists");
  assert.equal(f.rows.get("Kullanicilar/new@test.com").role, "boss");
});

test("refuses migrating to the same account", async () => {
  const f = fixture();
  const caller = { uid: "old-uid", token: { email: "old@test.com" } };
  await assert.rejects(migrateAccount({ db: f.db, auth: f.auth, caller, oldIdToken: "old-token" }),
    e => e.code === "failed-precondition");
});

test("plan skips workspaces without a mirror", () => {
  const plan = planMigration({ oldEmail: "o@x", newEmail: "n@x", newUid: "u", userData: {}, mirrors: { A: { a: 1 }, B: null } });
  assert.deepEqual(plan.writes.map(w => w.path), ["Kullanicilar/n@x", "UploadIdentities/u", "Santiyeler/A/Kullanicilar/n@x"]);
  assert.deepEqual(plan.deletes, ["Kullanicilar/o@x", "Santiyeler/A/Kullanicilar/o@x"]);
});

test('migration preserves personnel, task, leave and receipt ownership and original progress', async () => {
  const taskPath = 'Santiyeler/A/GorevKategorileri/p/Kategoriler/c/Aktif/task';
  const f = fixture({
    'Santiyeler/A': { creatorEmail: 'old@test.com' },
    'Personeller/employee': { foremanEmail: 'old@test.com', workspaceId: 'A', workspaceIds: ['A'] },
    [taskPath]: { creatorEmail: 'old@test.com', activeAssigneeEmails: ['old@test.com', 'other@test.com'],
      assignees: [{ email: 'old@test.com', contributedValue: 12 }, { email: 'other@test.com', contributedValue: 7 }], currentValue: 19 },
    [taskPath + '/Mesajlar/m']: { authorEmail: 'old@test.com', text: 'old@test.com', timestamp: 1 },
    'Santiyeler/A/Izinler/leave': { workerEmail: 'old@test.com', decidedByEmail: 'other@test.com' },
    'Santiyeler/A/Fisler/meal/Month/receipt': { uploaderEmail: 'old@test.com', paid: false },
    'Santiyeler/A/BekleyenFisler/receipt': { uploaderEmail: 'old@test.com', paid: false }
  });
  await migrateAccount({ ...f, oldIdToken: 'old-token' });
  assert.equal(f.rows.get('Personeller/employee').foremanEmail, 'new@test.com');
  assert.equal([...f.rows.entries()].find(([path]) => path.startsWith('Personeller/employee/Gecmis/'))[1].archived, false);
  assert.equal(f.rows.get('Santiyeler/A').creatorEmail, 'new@test.com');
  assert.deepEqual(f.rows.get(taskPath).activeAssigneeEmails, ['new@test.com', 'other@test.com']);
  assert.equal(f.rows.get(taskPath).assignees[0].contributedValue, 12);
  assert.equal(f.rows.get(taskPath).currentValue, 19);
  assert.equal(f.rows.get(taskPath + '/Mesajlar/m').authorEmail, 'new@test.com');
  assert.equal(f.rows.get(taskPath + '/Mesajlar/m').text, 'old@test.com');
  assert.equal(f.rows.get('Santiyeler/A/Izinler/leave').workerEmail, 'new@test.com');
  assert.equal(f.rows.get('Santiyeler/A/Fisler/meal/Month/receipt').uploaderEmail, 'new@test.com');
  assert.equal(f.rows.get('Santiyeler/A/BekleyenFisler/receipt').uploaderEmail, 'new@test.com');
  assert.deepEqual(f.rows.get('Kullanicilar/new@test.com').previousEmails, ['old@test.com']);
});

test('a migration exceeding the atomic write limit leaves the old account and all links intact', async () => {
  const leaves = Object.fromEntries(Array.from({ length: 451 }, (_, i) => [`Santiyeler/A/Izinler/leave${i}`, { workerEmail: 'old@test.com' }]));
  const f = fixture(leaves);
  await assert.rejects(migrateAccount({ ...f, oldIdToken: 'old-token' }), error => error.code === 'resource-exhausted');
  assert.ok(f.rows.has('Kullanicilar/old@test.com'));
  assert.equal(f.rows.has('Kullanicilar/new@test.com'), false);
  assert.equal(f.rows.get('Santiyeler/A/Izinler/leave0').workerEmail, 'old@test.com');
});

test('legacy public fields cannot forge verified upload aliases', async () => {
  const f = fixture();
  f.rows.get('Kullanicilar/old@test.com').previousEmails = ['victim@test.com'];
  await migrateAccount({ ...f, oldIdToken: 'old-token' });
  assert.deepEqual(f.rows.get('UploadIdentities/new-uid').previousEmails, ['old@test.com']);
});

test('a verified alias chain survives repeated account transfers', async () => {
  const f = fixture({ 'UploadIdentities/old-uid': { email: 'old@test.com', previousEmails: ['first@test.com'] } });
  await migrateAccount({ ...f, oldIdToken: 'old-token' });
  assert.deepEqual(f.rows.get('UploadIdentities/new-uid').previousEmails, ['first@test.com', 'old@test.com']);
  assert.equal(f.rows.has('UploadIdentities/old-uid'), false);
});
