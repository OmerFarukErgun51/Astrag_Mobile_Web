"use strict";

const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { onDocumentWritten, onDocumentCreated } = require("firebase-functions/v2/firestore");
const { handleEvent } = require("./events");
const { replayDevice } = require("./replay");
const logger = require("firebase-functions/logger");
initializeApp();
const db = getFirestore();
const notifySender = process.env.PUSH_NOTIFY_OWN_TASK_MESSAGES === "true";
const taskPath = "Santiyeler/{wsId}/GorevKategorileri/{projectId}/Kategoriler/{categoryId}/{bucket}/{taskId}";
const options = document => ({ document, region: "europe-west1", retry: true, maxInstances: 3, memory: "256MiB", timeoutSeconds: 120 });

async function handle(event, category) {
  await handleEvent({ db, messaging: getMessaging(), event, category, logger, notifySender });
}
exports.pushLeaveChange = onDocumentWritten(options("Santiyeler/{wsId}/Izinler/{leaveId}"), event => handle(event, "leave"));
exports.pushTaskChange = onDocumentWritten(options(taskPath), event => handle(event, "task"));
exports.pushTaskMessage = onDocumentCreated(options(`${taskPath}/Mesajlar/{messageId}`), event => handle(event, "task_message"));
exports.pushDeviceReady = onDocumentWritten(options("PushCihazlari/{deviceId}"), async event => {
  if (!event.data?.after?.exists) return;
  const after = event.data.after.data();
  const before = event.data.before.exists ? event.data.before.data() : null;
  if (!after.enabled || (before?.enabled && before.email === after.email && before.token === after.token)) return;
  await replayDevice({ db, messaging: getMessaging(), deviceId: event.params.deviceId, registration: after, notifySender });
});
