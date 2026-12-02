"use strict";

const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { onDocumentWritten, onDocumentCreated } = require("firebase-functions/v2/firestore");
const { planEvent } = require("./planner");
const { deliverPlans } = require("./delivery");
const { replayDevice } = require("./replay");
const logger = require("firebase-functions/logger");
initializeApp();
const db = getFirestore();
const taskPath = "Santiyeler/{wsId}/GorevKategorileri/{projectId}/Kategoriler/{categoryId}/{bucket}/{taskId}";
const options = document => ({ document, region: "europe-west1", retry: true, maxInstances: 3, memory: "256MiB", timeoutSeconds: 120 });

async function handle(event, category) {
  const params = event.params;
  if (category !== "leave" && !["Aktif", "Tamamlanan"].includes(params.bucket)) return;
  const afterSnapshot = category === "task_message" ? event.data : event.data?.after;
  if (!afterSnapshot?.exists) return;
  // Discard very old retries rather than alerting people about stale activity.
  if (Date.now() - Date.parse(event.time) > 24 * 60 * 60 * 1000) return;
  const after = { ...afterSnapshot.data(), id: params.leaveId || params.taskId };
  const before = event.data?.before?.exists ? event.data.before.data() : null;
  let task = category === "task_message" ? (await afterSnapshot.ref.parent.parent.get()).data() : null;
  if (task) {
    const conversation = await afterSnapshot.ref.parent.select("authorEmail").get();
    task = { ...task, conversationEmails: conversation.docs.map(doc => doc.get("authorEmail")).filter(Boolean) };
  }
  const profiles = await db.collection("Kullanicilar").get();
  const users = profiles.docs.map(doc => ({ ...doc.data(), email: doc.id.toLowerCase() }));
  const plans = planEvent({ category, before, after, users, siteId: params.wsId, bucket: params.bucket,
    task: task ? { ...task, id: params.taskId } : null });
  logger.info("Push event planned", { category, plans: plans.length, recipients: plans.reduce((sum, p) => sum + p.recipients.length, 0) });
  await deliverPlans({ db, messaging: getMessaging(), event: { id: event.id, siteId: params.wsId, projectId: params.projectId,
    categoryId: params.categoryId, sourcePath: afterSnapshot.ref.path, sourceStatus: after.status || "", decisionAt: after.decidedAt || 0 }, plans });
}
exports.pushLeaveChange = onDocumentWritten(options("Santiyeler/{wsId}/Izinler/{leaveId}"), event => handle(event, "leave"));
exports.pushTaskChange = onDocumentWritten(options(taskPath), event => handle(event, "task"));
exports.pushTaskMessage = onDocumentCreated(options(`${taskPath}/Mesajlar/{messageId}`), event => handle(event, "task_message"));
exports.pushDeviceReady = onDocumentWritten(options("PushCihazlari/{deviceId}"), async event => {
  if (!event.data?.after?.exists) return;
  const after = event.data.after.data();
  const before = event.data.before.exists ? event.data.before.data() : null;
  if (!after.enabled || (before?.enabled && before.email === after.email && before.token === after.token)) return;
  await replayDevice({ db, messaging: getMessaging(), deviceId: event.params.deviceId, registration: after });
});
