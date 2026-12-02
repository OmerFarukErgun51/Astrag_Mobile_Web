"use strict";
const { test } = require("node:test");
const assert = require("node:assert/strict");
const { handleEvent, sourceContext } = require("../src/events");

function fixture(site) {
  const recipient = "manager@test.com", author = "engineer@test.com";
  const rows = new Map([
    [`Kullanicilar/${recipient}`, { role: "manager", approvedWorkspaceIds: site }],
    [`Kullanicilar/${author}`, { role: "engineer", approvedWorkspaceIds: site }],
    ["PushCihazlari/phone", { email: recipient, enabled: true, platform: "android", token: "current-account-token" }]
  ]);
  const snapshot = path => ({ id: path.split("/").pop(), exists: rows.has(path), ref: ref(path), data: () => rows.get(path), get: key => rows.get(path)?.[key] });
  const ref = path => ({ path, get: async () => snapshot(path), set: async (data, options) => rows.set(path, options?.merge ? { ...rows.get(path), ...data } : data) });
  const docs = (collection, predicate = () => true) => [...rows.keys()].filter(p => p.startsWith(collection + "/") && predicate(rows.get(p))).map(snapshot);
  const db = { doc: ref, collection: collection => ({ get: async () => ({ docs: docs(collection) }),
    where: (field, _, value) => ({ get: async () => ({ docs: docs(collection, row => row[field] === value) }) }) }),
    runTransaction: fn => fn({ get: r => r.get(), set: (r, data) => rows.set(r.path, data) }) };
  const path = `Santiyeler/${site}/GorevKategorileri/T7/Kategoriler/Grafik İzleme/Aktif/iş takibi/Mesajlar/message`;
  const task = { creatorEmail: recipient, assigneeEmail: author, title: "İş takibi" };
  const source = { exists: true, ref: { path, parent: { parent: { get: async () => ({ data: () => task }) },
    select: () => ({ get: async () => ({ docs: [{ get: () => author }] }) }) } },
    data: () => ({ authorEmail: author, authorName: "Mühendis", text: "Kontrol tamamlandı." }) };
  const sent = [], logs = [];
  return { rows, sent, logs, args: { db, messaging: { send: async payload => sent.push(payload) },
    event: { id: "message-event", time: new Date().toISOString(), params: { wsId: Buffer.from(site).toString("latin1"), bucket: "Aktif" }, data: source },
    category: "task_message", logger: { info: (_, data) => logs.push(data) } } };
}

for (const site of ["Halkalı Metro", "GAÜ Metro", "Şantiye %20"]) test(`task messages use Firestore IDs despite corrupted event headers: ${site}`, async () => {
  const f = fixture(site);
  await handleEvent(f.args);
  assert.equal(f.sent.length, 1);
  assert.equal(f.sent[0].data.workspaceId, site);
  assert.equal(f.sent[0].data.referenceId, "iş takibi");
  assert.equal(f.sent[0].data.kind, "task_message");
  assert.equal(f.sent[0].data.recipientEmail, "manager@test.com");
  assert.equal(f.sent[0].data.body, "Mühendis: Kontrol tamamlandı.");
  assert.equal(f.logs[0].recipients, 1);
});

test("the sender's signed-in phone receives the message while an offline recipient stays queued", async () => {
  const f = fixture("Halkalı Metro");
  f.args.notifySender = true;
  f.rows.get("PushCihazlari/phone").email = "engineer@test.com";
  await handleEvent(f.args);
  assert.equal(f.sent.length, 1);
  assert.equal(f.sent[0].data.recipientEmail, "engineer@test.com");
  assert.ok([...f.rows.entries()].some(([path, row]) => path.startsWith("PushPending/") && row.recipient === "manager@test.com"));
});

test("unsupported source paths cannot use header parameters to impersonate a valid site", () => {
  assert.equal(sourceContext("Santiyeler/a/GorevKategorileri/p/Kategoriler/c/Bogus/t/Mesajlar/m", "task_message"), null);
  assert.equal(sourceContext("Santiyeler/a/Fisler/r", "leave"), null);
  assert.equal(sourceContext("Santiyeler/a/Izinler/l", "leave").leaveId, "l");
});
