"use strict";

const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { onDocumentWritten, onDocumentCreated } = require("firebase-functions/v2/firestore");
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { getAuth } = require("firebase-admin/auth");
const { getStorage } = require("firebase-admin/storage");
const { deleteWorkspace, WorkspaceDeleteError } = require("./workspace-delete");
const { migrateAccount, MigrationError } = require("./migrate");
const { handleEvent } = require("./events");
const { replayDevice } = require("./replay");
const logger = require("firebase-functions/logger");
initializeApp();
const db = getFirestore();
const notifySender = process.env.PUSH_NOTIFY_OWN_TASK_EVENTS === "true";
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

exports.migrateAccount = onCall({ region: "europe-west1", maxInstances: 3, memory: "256MiB", timeoutSeconds: 180 }, async request => {
  try {
    return await migrateAccount({ db, auth: getAuth(), caller: request.auth, oldIdToken: request.data?.oldIdToken });
  } catch (e) {
    if (e instanceof MigrationError) throw new HttpsError(e.code, e.message);
    logger.error("migrateAccount failed", e);
    throw new HttpsError("internal", "Hesap taşınamadı.");
  }
});

exports.deleteWorkspace = onCall({ region: "europe-west1", maxInstances: 3, memory: "256MiB", timeoutSeconds: 540 }, async request => {
  try {
    return await deleteWorkspace({ db, bucket: getStorage().bucket(), caller: request.auth, workspaceId: request.data?.workspaceId });
  } catch (error) {
    if (error instanceof WorkspaceDeleteError) throw new HttpsError(error.code, error.message);
    logger.error("deleteWorkspace failed", error);
    throw new HttpsError("internal", "Şantiye temizliği tamamlanamadı. Aynı işlemi tekrar deneyebilirsiniz.");
  }
});
