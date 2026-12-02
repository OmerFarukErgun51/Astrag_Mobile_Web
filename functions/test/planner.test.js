"use strict";
const { test } = require("node:test");
const assert = require("node:assert/strict");
const { planEvent, assignees, canReplayPlan } = require("../src/planner");
const users = ["boss", "manager", "hr", "engineer", "foreman"].map(role => ({ email: `${role}@test.com`, role, approvedWorkspaceIds: role === "boss" ? "" : "a", isActive: true }));
users.push({ email: "foreign@test.com", role: "engineer", approvedWorkspaceIds: "b" }, { email: "inactive@test.com", role: "manager", approvedWorkspaceIds: "a", isActive: false });
const task = { id: "task", status: "pending", priority: "medium", creatorEmail: "engineer@test.com", assigneeEmail: "foreman@test.com" };

test("task moves never re-notify copied historical messages", () => {
  const after = { authorEmail: "engineer@test.com", text: "Old message", _movedFrom: "Aktif" };
  assert.deepEqual(planEvent({ category: "task_message", after, task, users, siteId: "a", bucket: "Tamamlanan" }), []);
  assert.equal(canReplayPlan({ kind: "task_message" }, { siteId: "a" }, after, task,
    "foreman@test.com", users.find(user => user.role === "foreman")), false);
});
const leave = { id: "leave", role: "foreman", workerEmail: "foreman@test.com", status: "pending", startDate: "2026-11-26", endDate: "2026-11-27" };
const plan = (category, after, before = null, extra = {}) => planEvent({ category, after, before, users, siteId: "a", bucket: "Aktif", ...extra });

test("receipts never produce push notifications", () => { for (const category of ["receipt", "pending_receipt", "finance"]) assert.deepEqual(plan(category, { paid: false }), []); });
test("pending leave notifies only eligible superiors in the site", () => {
  const [notice] = plan("leave", leave);
  assert.deepEqual(notice.recipients.sort(), ["boss@test.com", "engineer@test.com", "hr@test.com", "manager@test.com"]);
  assert.equal(notice.kind, "leave_request");
});
test("HR personal leave goes to management, never HR or engineers", () => {
  const [notice] = plan("leave", { ...leave, role: "hr", workerEmail: "hr@test.com" });
  assert.deepEqual(notice.recipients.sort(), ["boss@test.com", "manager@test.com"]);
});
test("leave decision reaches requester and excludes decision maker", () => {
  const [notice] = plan("leave", { ...leave, status: "approved", decidedByEmail: "engineer@test.com", decidedAt: 100 }, leave);
  assert.ok(notice.recipients.includes("foreman@test.com"));
  assert.ok(!notice.recipients.includes("engineer@test.com"));
  assert.ok(!notice.body.includes("reason"));
});
test("worker without a login routes decision to its recorder", () => {
  const [notice] = plan("leave", { ...leave, employeeId: "worker", role: "worker", workerEmail: "", recordedByEmail: "foreman@test.com", status: "rejected", decidedAt: 100, decidedByEmail: "hr@test.com" });
  assert.ok(notice.recipients.includes("foreman@test.com"));
  assert.ok(!notice.recipients.includes("hr@test.com"));
});
test("unchanged leave and task metadata are silent", () => {
  assert.deepEqual(plan("leave", { ...leave }, leave), []);
  assert.deepEqual(plan("task", { ...task, lastMessageAt: 99, updatedBy: "foreman@test.com" }, task), []);
});
test("new task notifies only new active assignees", () => {
  const [notice] = plan("task", task);
  assert.deepEqual(notice.recipients, ["foreman@test.com"]);
  assert.equal(notice.kind, "task_assigned");
  assert.deepEqual(assignees({ assigneeEmail: "old@test.com", assignees: [{ email: "foreman@test.com", isActive: true }, { email: "old@test.com", isActive: false }] }), ["foreman@test.com"]);
});
test("urgent escalation and blocked task go to task participants and management", () => {
  for (const after of [{ ...task, priority: "urgent", updatedBy: "foreman@test.com" }, { ...task, status: "blocked", blockedReason: "Material missing", updatedBy: "foreman@test.com" }]) {
    const [notice] = plan("task", after, task);
    assert.equal(notice.urgent, true);
    assert.deepEqual(notice.recipients.sort(), ["boss@test.com", "engineer@test.com", "manager@test.com"]);
  }
});
test("moving completed tasks does not send a second assignment", () => {
  const notices = plan("task", { ...task, status: "completed", updatedBy: "engineer@test.com" }, null, { bucket: "Tamamlanan" });
  assert.equal(notices.length, 1);
  assert.equal(notices[0].kind, "task_completed");
  assert.deepEqual(plan("task", null, task), []);
});
test("normal messages show sender and preview, excluding sender and revoked memberships", () => {
  const [notice] = plan("task_message", { authorEmail: "engineer@test.com", authorName: "Mühendis", text: "Kabloyu kontrol edin." }, null, { task: { ...task, title: "Kablo" } });
  assert.deepEqual(notice.recipients, ["foreman@test.com"]);
  assert.equal(notice.body, "Mühendis: Kabloyu kontrol edin.");
  assert.ok(notice.title.includes("Kablo"));
  assert.deepEqual(plan("task_message", { authorEmail: "engineer@test.com" }, null, { task: { ...task, assigneeEmail: "foreign@test.com" } }), []);
});
test("a management user who joined the conversation receives subsequent replies", () => {
  const [notice] = plan("task_message", { authorEmail: "foreman@test.com", authorName: "Formen", text: "Tamam" }, null,
    { task: { ...task, conversationEmails: ["manager@test.com", "foreign@test.com"] } });
  assert.deepEqual(notice.recipients.sort(), ["engineer@test.com", "manager@test.com"]);
});

test("a sender who was not previously a task participant gets one copy of their own message", () => {
  const [notice] = plan("task_message", { authorEmail: "manager@test.com", text: "Kontrol edin." }, null, { task, notifySender: true });
  assert.deepEqual(notice.recipients.sort(), ["engineer@test.com", "foreman@test.com", "manager@test.com"]);
  const [own] = plan("task_message", { authorEmail: "engineer@test.com" }, null,
    { task: { ...task, assigneeEmail: "engineer@test.com", conversationEmails: ["engineer@test.com"] }, notifySender: true });
  assert.deepEqual(own.recipients, ["engineer@test.com"]);
});

test("a queued own message follows the sender's next login only while site access remains valid", () => {
  const plan = { kind: "task_message" }, event = { siteId: "a" }, source = { authorEmail: "manager@test.com" };
  assert.equal(canReplayPlan(plan, event, source, task, "manager@test.com", users.find(u => u.role === "manager"), true), true);
  assert.equal(canReplayPlan(plan, event, source, task, "manager@test.com", { role: "manager", approvedWorkspaceIds: "b" }, true), false);
  assert.equal(canReplayPlan(plan, event, source, { ...task, creatorEmail: "manager@test.com" }, "manager@test.com", users.find(u => u.role === "manager")), false);
});

test("problem alerts identify the task, reporter and reason and use the urgent channel", () => {
  const [notice] = plan("task", { ...task, title: "Pano", status: "blocked", blockedReason: "Enerji yok.\nKontrol gerekli.", updatedBy: "foreman@test.com" }, task,
    { users: users.map(user => user.role === "foreman" ? { ...user, name: "Ali", surname: "Yılmaz" } : user) });
  assert.equal(notice.title, "Görevde sorun · Pano");
  assert.equal(notice.body, "Ali Yılmaz: Enerji yok. Kontrol gerekli.");
  assert.equal(notice.urgent, true);
});

test("test mode includes the problem reporter once; normal mode excludes their own report", () => {
  const after = { ...task, status: "blocked", blockedReason: "Pano arızalı.", updatedBy: "manager@test.com" };
  const [normal] = plan("task", after, task);
  assert.ok(!normal.recipients.includes("manager@test.com"));
  const [testing] = plan("task", after, task, { notifySender: true });
  assert.equal(testing.kind, "task_blocked");
  assert.equal(testing.urgent, true);
  assert.equal(testing.recipients.filter(e => e === "manager@test.com").length, 1);
  assert.ok(normal.recipients.every(e => testing.recipients.includes(e)));
  assert.equal(canReplayPlan(testing, { siteId: "a" }, after, null, "manager@test.com", users.find(u => u.role === "manager"), true), true);
  assert.equal(canReplayPlan(testing, { siteId: "a" }, after, null, "manager@test.com", users.find(u => u.role === "manager")), false);
  assert.equal(canReplayPlan(testing, { siteId: "a" }, { ...after, status: "pending" }, null, "manager@test.com", users.find(u => u.role === "manager"), true), false);
});
test("foreign buckets and missing task parents are ignored", () => {
  assert.deepEqual(plan("task", task, null, { bucket: "Bogus" }), []);
  assert.deepEqual(plan("task_message", { text: "x" }), []);
});

test("resolving a problem emits one resolution event instead of a generic status change", () => {
  const after = { ...task, title: "Pano", status: "in_progress", blockedReason: "", updatedBy: "manager@test.com" };
  const before = { ...after, status: "blocked", blockedReason: "Enerji yok." };
  const notices = plan("task", after, before, { users: users.map(u => u.role === "manager" ? { ...u, name: "Ali", surname: "Yılmaz" } : u) });
  assert.equal(notices.length, 1);
  assert.equal(notices[0].kind, "task_resolved");
  assert.equal(notices[0].title, "Sorun çözüldü · Pano");
  assert.equal(notices[0].body, "Ali Yılmaz: Görevdeki sorun çözüldü.");
  assert.ok(!notices[0].recipients.includes("manager@test.com"));
  const [testing] = plan("task", after, before, { notifySender: true });
  assert.ok(testing.recipients.includes("manager@test.com"));
  const profile = users.find(u => u.role === "manager");
  assert.equal(canReplayPlan(testing, { siteId: "a" }, after, null, "manager@test.com", profile, true), true);
  assert.equal(canReplayPlan(testing, { siteId: "a" }, after, null, "manager@test.com", profile), false);
  assert.equal(canReplayPlan(testing, { siteId: "a" }, before, null, "manager@test.com", profile, true), false);
});
