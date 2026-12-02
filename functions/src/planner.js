"use strict";

const email = value => typeof value === "string" ? value.trim().toLowerCase() : "";
const ids = value => typeof value === "string" ? value.split(",").map(s => s.trim()).filter(Boolean) : [];
const roleLevel = role => ({ boss: 6, manager: 5, hr: 4, engineer: 3, foreman: 2, worker: 1 }[role] || 0);
const member = (user, site) => user.isActive !== false && roleLevel(user.role) >= 2 && (user.role === "boss" || ids(user.approvedWorkspaceIds).includes(site));
const assignees = task => [...new Set([
  ...(Array.isArray(task.assignees) ? task.assignees.filter(a => a.isActive !== false).map(a => email(a.email)) : []),
  ...(Array.isArray(task.assignees) && task.assignees.length ? [] : [email(task.assigneeEmail)])
].filter(Boolean))];
const managers = users => users.filter(u => ["boss", "manager", "engineer"].includes(u.role)).map(u => email(u.email));
const canApprove = (viewer, owner) => roleLevel(viewer) > roleLevel(owner) && ["boss", "manager", "hr", "engineer"].includes(viewer);

function planEvent({ category, before, after, users, siteId, task, bucket, notifySender = false }) {
  if (!after || !siteId) return [];
  if (category === "task_message" && after._movedFrom) return [];
  const members = users.filter(user => member(user, siteId));
  const allowed = new Set(members.map(user => email(user.email)));
  const plans = [];
  function add(kind, title, body, recipients, actor, referenceId, urgent = false) {
    const ownTest = notifySender && ["task_message", "task_blocked", "task_resolved"].includes(kind);
    const targets = [...new Set([...recipients, ...(ownTest ? [actor] : [])].map(email))].filter(target => target &&
      (ownTest || target !== email(actor)) && allowed.has(target));
    if (targets.length) plans.push({ kind, title, body, recipients: targets, referenceId, urgent, actorEmail: email(actor),
      taskTitle: String((category === "task_message" ? task : after)?.title || "").slice(0, 160) });
  }
  if (category === "leave") {
    const contact = after.employeeId ? email(after.recordedByEmail) : email(after.workerEmail);
    const decisionChanged = ["approved", "rejected"].includes(after.status) && (!before || before.status !== after.status || before.decidedAt !== after.decidedAt);
    const pendingChanged = after.status === "pending" && (!before || before.status !== "pending" || before.startDate !== after.startDate || before.endDate !== after.endDate);
    if (pendingChanged) add("leave_request", "Yeni izin talebi", "Şantiyenizde değerlendirilmesi gereken bir izin talebi var.",
      members.filter(u => canApprove(u.role, after.role)).map(u => u.email), contact, after.id);
    if (decisionChanged) add("leave_decision", after.status === "approved" ? "İzin onaylandı" : "İzin kararı güncellendi",
      after.employeeId ? "Kaydettiğiniz işçi izni için bir karar var." : "İzin talebinizin sonucu hazır.",
      [contact, ...members.filter(u => canApprove(u.role, after.role)).map(u => u.email)], after.decidedByEmail, after.id);
  }
  if (category === "task" && ["Aktif", "Tamamlanan"].includes(bucket)) {
    const owners = assignees(after);
    const previousOwners = before ? assignees(before) : [];
    const participants = [...owners, email(after.creatorEmail)];
    const actor = after.updatedBy || (!before ? after.creatorEmail : "");
    const actorProfile = users.find(user => email(user.email) === email(actor));
    const actorName = actorProfile ? [actorProfile.name, actorProfile.surname].filter(Boolean).join(" ").trim().slice(0, 80) : "";
    if (bucket === "Aktif") {
      const newlyAssigned = owners.filter(owner => !previousOwners.includes(owner));
      add("task_assigned", after.priority === "urgent" ? "Acil görev atandı" : "Yeni görev atandı", "Size atanan görevi uygulamadan inceleyin.", newlyAssigned, actor, after.id, after.priority === "urgent");
      if (before && after.priority === "urgent" && before.priority !== "urgent") add("task_urgent", "Görev acil olarak işaretlendi", "Şantiyenizde acil bir görev güncellemesi var.", [...participants, ...managers(members)], actor, after.id, true);
      if (after.status === "blocked" && (!before || before.status !== "blocked" || before.blockedReason !== after.blockedReason)) {
        const reason = typeof after.blockedReason === "string" ? after.blockedReason.replace(/\s+/g, " ").trim().slice(0, 180) : "";
        add("task_blocked", after.title ? `Görevde sorun · ${String(after.title).slice(0, 80)}` : "Görevde sorun bildirildi",
          `${actorName ? actorName + ': ' : ''}${reason || 'Şantiyenizde ilgilenilmesi gereken bir görev sorunu var.'}`,
          [...participants, ...managers(members)], actor, after.id, true);
      } else if (before?.status === "blocked" && after.status !== "blocked") {
        add("task_resolved", after.title ? `Sorun çözüldü · ${String(after.title).slice(0, 80)}` : "Görevdeki sorun çözüldü",
          `${actorName ? actorName + ': ' : ''}Görevdeki sorun çözüldü.`, [...participants, ...managers(members)], actor, after.id);
      } else if (before && before.status !== after.status) {
        add("task_status", "Görev durumu güncellendi", "İlgili görevin son durumunu uygulamadan inceleyin.", [...participants, ...managers(members)], actor, after.id);
      }
    } else if ((!before || before.status !== "completed") && after.status === "completed") {
      add("task_completed", "Görev tamamlandı", "Şantiyenizde bir görev tamamlandı.", [...participants, ...managers(members)], actor, after.id);
    }
  }
  if (category === "task_message" && task && ["Aktif", "Tamamlanan"].includes(bucket)) {
    const sender = typeof after.authorName === "string" ? after.authorName.trim().slice(0, 80) : "";
    const preview = typeof after.text === "string" ? after.text.replace(/\s+/g, " ").trim().slice(0, 180) : "";
    const title = task.title ? `Görev mesajı · ${String(task.title).slice(0, 80)}` : "Görevde yeni mesaj";
    const body = `${sender ? sender + ': ' : ''}${preview || (after.photoUrl ? 'Fotoğraf gönderdi.' : 'Yeni bir görev mesajı var.')}`;
    // Sender copies are enabled only by the temporary server test setting.
    add("task_message", title, body, [...assignees(task), email(task.creatorEmail), ...(task.conversationEmails || []), email(after.authorEmail)], after.authorEmail, task.id);
  }
  // No receipt/finance event can produce a phone notification.
  return plans;
}
function canReplayPlan(plan, event, source, parentTask, recipient, profile, notifySender = false) {
  if (!source || !member(profile, event.siteId)) return false;
  if (plan.kind === "task_message" && source._movedFrom) return false;
  if (plan.kind === "leave_request") return source.status === "pending" && canApprove(profile.role, source.role);
  if (plan.kind === "leave_decision") return String(source.decidedAt || 0) === String(event.decisionAt || 0) &&
    ["approved", "rejected"].includes(source.status) && (email(source.employeeId ? source.recordedByEmail : source.workerEmail) === recipient || canApprove(profile.role, source.role));
  const task = parentTask || source;
  if (plan.kind === "task_blocked" && email(plan.actorEmail || source.updatedBy) === recipient) {
    return notifySender && task.status === "blocked";
  }
  if (plan.kind === "task_resolved") {
    if (task.status === "blocked") return false;
    if (email(plan.actorEmail || source.resolvedByEmail || source.updatedBy) === recipient) return notifySender;
  }
  if (plan.kind === "task_assigned") return task.status !== "completed" && assignees(task).includes(recipient);
  if (plan.kind === "task_urgent" && task.priority !== "urgent") return false;
  if (plan.kind === "task_blocked" && task.status !== "blocked") return false;
  if (plan.kind === "task_status" && task.status !== event.sourceStatus) return false;
  const participants = [...assignees(task), email(task.creatorEmail), ...(task.conversationEmails || [])];
  if (plan.kind === "task_message") {
    if (!notifySender && email(source.authorEmail) === recipient) return false;
    if (notifySender) participants.push(email(source.authorEmail));
  }
  return participants.includes(recipient) || (plan.kind !== "task_message" && ["boss", "manager", "engineer"].includes(profile.role));
}
module.exports = { planEvent, canReplayPlan, member, assignees, email };
