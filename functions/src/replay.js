"use strict";
const { canReplayPlan } = require("./planner");
const { deliverPlans } = require("./delivery");

async function replayDevice({ db, messaging, deviceId, registration, notifySender = false }) {
  if (!registration?.enabled || !["android", "ios"].includes(registration.platform) || !registration.email) return;
  const profile = await db.doc(`Kullanicilar/${registration.email}`).get();
  if (!profile.exists) return;
  const pending = await db.collection("PushPending").where("recipient", "==", registration.email).get();
  for (const row of pending.docs) {
    const { plan, event, expireAt } = row.data();
    if (!plan || !event?.sourcePath || !expireAt || expireAt.toMillis() <= Date.now()) continue;
    const source = await db.doc(event.sourcePath).get();
    if (!source.exists) continue;
    let task;
    if (plan.kind === "task_message") {
      const taskRef = source.ref.parent.parent;
      const taskSnapshot = await taskRef.get();
      if (!taskSnapshot.exists) continue;
      const messages = await taskRef.collection("Mesajlar").select("authorEmail").get();
      task = { ...taskSnapshot.data(), conversationEmails: messages.docs.map(doc => doc.get("authorEmail")).filter(Boolean) };
    }
    if (!canReplayPlan(plan, event, source.data(), task, registration.email, profile.data(), notifySender)) continue;
    await deliverPlans({ db, messaging, event, plans: [plan], onlyDeviceId: deviceId });
  }
}
module.exports = { replayDevice };
