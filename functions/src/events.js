"use strict";

const { planEvent } = require("./planner");
const { deliverPlans } = require("./delivery");

// Snapshot paths come from the Firestore payload. Gen2 header parameters can
// corrupt non-ASCII IDs; never use those parameters for membership or routing.
function sourceContext(path, category) {
  const parts = path.split("/");
  if (parts[0] !== "Santiyeler" || !parts.every(Boolean)) return null;
  if (category === "leave") return parts.length === 4 && parts[2] === "Izinler"
    ? { wsId: parts[1], leaveId: parts[3] } : null;
  if (!["task", "task_message"].includes(category) || parts[2] !== "GorevKategorileri" || parts[4] !== "Kategoriler" ||
      !["Aktif", "Tamamlanan"].includes(parts[6]) || parts.length !== (category === "task_message" ? 10 : 8) ||
      (category === "task_message" && parts[8] !== "Mesajlar")) return null;
  return { wsId: parts[1], projectId: parts[3], categoryId: parts[5], bucket: parts[6], taskId: parts[7] };
}

async function handleEvent({ db, messaging, event, category, logger, notifySender = false }) {
  const afterSnapshot = category === "task_message" ? event.data : event.data?.after;
  if (!afterSnapshot?.exists) return;
  if (Date.now() - Date.parse(event.time) > 24 * 60 * 60 * 1000) return;
  const params = sourceContext(afterSnapshot.ref.path, category);
  if (!params) return;
  const after = { ...afterSnapshot.data(), id: params.leaveId || params.taskId };
  if (category === "task_message" && after._movedFrom) return;
  const before = event.data?.before?.exists ? event.data.before.data() : null;
  let task = category === "task_message" ? (await afterSnapshot.ref.parent.parent.get()).data() : null;
  if (task) {
    const conversation = await afterSnapshot.ref.parent.select("authorEmail").get();
    task = { ...task, conversationEmails: conversation.docs.map(doc => doc.get("authorEmail")).filter(Boolean) };
  }
  const profiles = await db.collection("Kullanicilar").get();
  const users = profiles.docs.map(doc => ({ ...doc.data(), email: doc.id.toLowerCase() }));
  const plans = planEvent({ category, before, after, users, siteId: params.wsId, bucket: params.bucket,
    task: task ? { ...task, id: params.taskId } : null, notifySender });
  logger.info("Push event planned", { category, plans: plans.length, recipients: plans.reduce((sum, p) => sum + p.recipients.length, 0),
    pathParamsMatch: Object.keys(params).every(key => params[key] === event.params?.[key]), notifySender });
  await deliverPlans({ db, messaging, event: { id: event.id, siteId: params.wsId, projectId: params.projectId,
    categoryId: params.categoryId, sourcePath: afterSnapshot.ref.path, sourceStatus: after.status || "", decisionAt: after.decidedAt || 0,
    occurredAt: Date.parse(event.time) }, plans });
}

module.exports = { sourceContext, handleEvent };
