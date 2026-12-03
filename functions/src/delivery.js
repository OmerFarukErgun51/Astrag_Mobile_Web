"use strict";

const { createHash } = require("node:crypto");
const { Timestamp, FieldValue } = require("firebase-admin/firestore");
const { member } = require("./planner");
const hash = value => createHash("sha256").update(value).digest("hex");
const invalidTokenCodes = new Set(["messaging/registration-token-not-registered", "messaging/invalid-registration-token"]);

// The caller supplies the clock so envelope construction is deterministic.
function buildMessage(registration, payloadData, plan, nowMillis) {
  if (registration.platform === "android") {
    return { token: registration.token, data: payloadData,
      android: { priority: "high", ttl: 24 * 60 * 60 * 1000, restrictedPackageName: "com.astrag.mobile.web" }
    };
  }
  if (registration.platform === "ios") {
    return { token: registration.token, data: payloadData,
      apns: {
        headers: { "apns-priority": plan.urgent ? "10" : "5", "apns-push-type": "alert",
          "apns-expiration": String(Math.floor(nowMillis / 1000) + 86400) },
        payload: { aps: { alert: { title: plan.title, body: plan.body }, sound: "default",
          "thread-id": payloadData.workspaceId, "mutable-content": 1 } }
      }
    };
  }
  return null;
}

async function deliverPlans({ db, messaging, event, plans, onlyDeviceId }) {
  if (!plans.length) return;
  const retryErrors = [];
  const workspace = event.workspaceName ? null : await db.doc(`Santiyeler/${event.siteId}`).get();
  const project = !event.projectName && event.projectId ? await db.doc(`Santiyeler/${event.siteId}/GorevKategorileri/${event.projectId}`).get() : null;
  const taskCategory = !event.taskCategoryName && event.projectId && event.categoryId
    ? await db.doc(`Santiyeler/${event.siteId}/GorevKategorileri/${event.projectId}/Kategoriler/${event.categoryId}`).get() : null;
  const displayName = (value, fallback) => typeof value === "string" && value.trim() ? value.replace(/\s+/g, " ").trim().slice(0, 160) : fallback;
  const workspaceName = displayName(event.workspaceName || workspace?.data()?.name, event.siteId);
  const projectName = displayName(event.projectName || project?.data()?.name, event.projectId || "");
  const taskCategoryName = displayName(event.taskCategoryName || taskCategory?.data()?.name, event.categoryId || "");
  for (const plan of plans) {
    for (const recipient of plan.recipients) {
      const profile = await db.doc(`Kullanicilar/${recipient}`).get();
      if (!profile.exists || !member(profile.data(), event.siteId)) continue;
      // Persist before checking devices. A first login racing with an assignment
      // can then replay the event instead of losing it when no device exists yet.
      const pending = db.doc(`PushPending/${hash(`${event.id}|${plan.kind}|${recipient}`)}`);
      await db.runTransaction(async tx => {
        const existing = await tx.get(pending);
        if (!existing.exists) tx.set(pending, {
          recipient, plan: { ...plan, recipients: [recipient] },
          event: { id: event.id, siteId: event.siteId, projectId: event.projectId || "", categoryId: event.categoryId || "",
            sourcePath: event.sourcePath || "", sourceStatus: event.sourceStatus || "", decisionAt: String(event.decisionAt || 0),
            occurredAt: event.occurredAt || Date.now(), workspaceName, projectName, taskCategoryName },
          expireAt: Timestamp.fromMillis(Date.now() + 86400_000)
        });
      });
      const devices = await db.collection("PushCihazlari").where("email", "==", recipient).get();
      for (const device of devices.docs) {
        if (onlyDeviceId && device.id !== onlyDeviceId) continue;
        const registration = device.data();
        if (registration.enabled !== true || !["android", "ios"].includes(registration.platform) || typeof registration.token !== "string" || !registration.token) continue;
        const eventId = hash(`${event.id}|${plan.kind}|${recipient}|${device.id}`);
        const log = db.doc(`PushDeliveryLog/${eventId}`);
        let claimed;
        try {
          claimed = await db.runTransaction(async tx => {
            const existing = await tx.get(log);
            if (existing.data()?.state === "sent" || existing.data()?.state === "discarded") return false;
            if (existing.data()?.leaseUntil?.toMillis() > Date.now()) throw new Error("Push delivery is leased; retry later");
            tx.set(log, { state: "sending", leaseUntil: Timestamp.fromMillis(Date.now() + 60_000), expireAt: Timestamp.fromMillis(Date.now() + 7 * 86400_000) });
            return true;
          });
        } catch (error) {
          retryErrors.push(error);
          continue;
        }
        if (!claimed) continue;
        try {
          // Re-read the binding immediately before sending to avoid an old account/device match.
          const fresh = await device.ref.get();
          const current = fresh.data();
          if (!current || current.email !== recipient || current.token !== registration.token || current.platform !== registration.platform || current.enabled !== true) {
            await log.set({ state: "discarded", leaseUntil: FieldValue.delete() }, { merge: true }); continue;
          }
          const payloadData = { schema: "1", eventId, recipientEmail: recipient, workspaceId: event.siteId,
              category: plan.kind.startsWith("leave_") ? "leave" : "task", kind: plan.kind,
              referenceId: String(plan.referenceId || ""), projectId: event.projectId || "", categoryId: event.categoryId || "",
              title: plan.title, body: plan.body, urgent: String(plan.urgent), sentAt: String(event.occurredAt || Date.now()),
              workspaceName, projectName, taskCategoryName, taskTitle: plan.taskTitle || "" };
          await messaging.send(buildMessage(registration, payloadData, plan, Date.now()));
          await log.set({ state: "sent", sentAt: FieldValue.serverTimestamp(), leaseUntil: FieldValue.delete() }, { merge: true });
        } catch (error) {
          try {
            if (invalidTokenCodes.has(error.code)) {
              await db.runTransaction(async tx => {
                const fresh = await tx.get(device.ref);
                if (fresh.data()?.token === registration.token) tx.update(device.ref, { enabled: false });
              });
              await log.set({ state: "discarded", leaseUntil: FieldValue.delete() }, { merge: true });
            } else {
              await log.set({ state: "retry", leaseUntil: FieldValue.delete() }, { merge: true });
            }
          } catch (stateError) {
            retryErrors.push(stateError);
          }
          if (!invalidTokenCodes.has(error.code)) retryErrors.push(error);
        }
      }
    }
  }
  // Retry failed targets after attempting the others. Successful per-device logs
  // prevent retries from repeating a notification on a healthy phone.
  if (retryErrors.length) throw retryErrors[0];
}
module.exports = { buildMessage, deliverPlans, hash, invalidTokenCodes };
