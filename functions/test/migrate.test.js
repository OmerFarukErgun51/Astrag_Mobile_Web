"use strict";
const { test } = require("node:test");
const assert = require("node:assert/strict");
const { migrateAccount, planMigration } = require("../src/migrate");

function fixture(extra = {}) {
  const rows = new Map([
    ["Kullanicilar/old@test.com", { email: "old@test.com", uid: "old-uid", role: "engineer", workspaceId: "A",
      workspaceIds: "A,B", approvedWorkspaceIds: "A", name: "Ali" }],
    ["Santiyeler/A/Kullanicilar/old@test.com", { email: "old@test.com", role: "engineer", status: "approved" }],
    ["PushCihazlari/device1", { email: "old@test.com", uid: "old-uid", token: "t" }],
    ...Object.entries(extra)
  ]);
  const snap = path => ({ exists: rows.has(path), data: () => rows.get(path), ref: { path } });
  const db = {
    doc: path => ({ path }),
    collection: name => ({ where: (field, _, value) => ({ query: true, name, field, value }) }),
    runTransaction: async fn => {
      const ops = [];
      const tx = {
        get: async target => target.query
          ? { docs: [...rows.keys()].filter(p => p.startsWith(target.name + "/") && rows.get(p)[target.field] === target.value).map(snap) }
          : snap(target.path),
        set: (ref, data) => ops.push(() => rows.set(ref.path, data)),
        delete: ref => ops.push(() => rows.delete(ref.path))
      };
      const result = await fn(tx);
      ops.forEach(op => op());
      return result;
    }
  };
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
  assert.deepEqual(plan.writes.map(w => w.path), ["Kullanicilar/n@x", "Santiyeler/A/Kullanicilar/n@x"]);
  assert.deepEqual(plan.deletes, ["Kullanicilar/o@x", "Santiyeler/A/Kullanicilar/o@x"]);
});
