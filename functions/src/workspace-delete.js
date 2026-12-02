"use strict";
const { FieldValue } = require('firebase-admin/firestore');
const csv = value => String(value || '').split(',').map(s => s.trim()).filter(Boolean);
class WorkspaceDeleteError extends Error {
  constructor(code, message) { super(message); this.code = code; }
}
function withoutSite(data, workspaceId) {
  const approved = csv(data.approvedWorkspaceIds).filter(id => id !== workspaceId);
  const fields = { workspaceIds: csv(data.workspaceIds).filter(id => id !== workspaceId).join(','), approvedWorkspaceIds: approved.join(',') };
  if (data.workspaceId === workspaceId) { fields.workspaceId = approved[0] || ''; fields.status = approved.length ? 'approved' : ''; }
  for (const key of ['workspaceJoinedAt', 'approvedByEmail', 'pendingSinceMillis', 'bannedWorkspaces']) {
    if (data[key] && Object.hasOwn(data[key], workspaceId)) {
      fields[key] = { ...data[key] }; delete fields[key][workspaceId];
    }
  }
  return fields;
}
async function deleteWorkspace({ db, bucket, caller, workspaceId }) {
  if (!caller?.uid || !caller.token?.email) throw new WorkspaceDeleteError('unauthenticated', 'Oturum açmanız gerekiyor.');
  if (typeof workspaceId !== 'string' || !workspaceId || ['.', '..'].includes(workspaceId) || workspaceId.includes('/')) {
    throw new WorkspaceDeleteError('invalid-argument', 'Şantiye kimliği geçersiz.');
  }
  const email = caller.token.email.toLowerCase();
  const workspace = db.doc(`Santiyeler/${workspaceId}`);
  const job = db.doc(`WorkspaceDeletions/${workspaceId}`);
  const [profile, site, priorJob] = await Promise.all([db.doc(`Kullanicilar/${email}`).get(), workspace.get(), job.get()]);
  const actor = profile.data();
  const data = site.data();
  const allowed = actor?.isActive !== false && (actor?.role === 'boss' || (actor?.role === 'manager' &&
    (csv(actor.approvedWorkspaceIds).includes(workspaceId) || data?.creatorEmail?.toLowerCase() === email || priorJob.data()?.requestedBy === caller.uid)));
  if (!allowed) throw new WorkspaceDeleteError('permission-denied', 'Bu şantiyeyi silme yetkiniz yok.');
  // Keep the parent and original requester until every cleanup stage succeeds.
  await job.set({ requestedBy: caller.uid, actorEmail: email, workspaceId, state: 'running', updatedAt: FieldValue.serverTimestamp() }, { merge: true });
  const users = await db.collection('Kullanicilar').get();
  for (const row of users.docs) {
    await db.runTransaction(async tx => {
      const fresh = await tx.get(row.ref);
      if (!fresh.exists) return;
      const value = fresh.data();
      if (value.workspaceId === workspaceId || csv(value.workspaceIds).includes(workspaceId) || csv(value.approvedWorkspaceIds).includes(workspaceId)) {
        tx.update(row.ref, withoutSite(value, workspaceId));
      }
    });
  }
  const personnel = await db.collection('Personeller').get();
  for (const row of personnel.docs) {
    await db.runTransaction(async tx => {
      const fresh = await tx.get(row.ref);
      if (!fresh.exists) return;
      const person = fresh.data();
      const sites = person.workspaceIds || [person.workspaceId];
      if (!sites.includes(workspaceId)) return;
      const remaining = sites.filter(id => id !== workspaceId);
      const fields = remaining.length ? { workspaceId: remaining.includes(person.workspaceId) ? person.workspaceId : remaining[0], workspaceIds: remaining, foremanEmail: '' }
        : { archived: true, foremanEmail: '' };
      if (Object.entries(fields).every(([key, value]) => JSON.stringify(person[key]) === JSON.stringify(value))) return;
      const history = row.ref.collection('Gecmis').doc();
      tx.update(row.ref, { ...fields, updatedBy: email, updatedAt: FieldValue.serverTimestamp(), lastEventId: history.id });
      tx.set(history, { actorEmail: email, action: 'updated', createdAt: FieldValue.serverTimestamp(),
        workspaceId: fields.workspaceId || person.workspaceId, workspaceIds: fields.workspaceIds || sites,
        previousWorkspaceId: person.workspaceId, previousWorkspaceIds: sites, previousForemanEmail: person.foremanEmail || '',
        foremanEmail: '', archived: fields.archived ?? person.archived ?? false, reason: 'Workspace deleted' });
    });
  }
  // Admin SDK traverses all actual child collections, including old receipt month names.
  for (const collection of await workspace.listCollections()) await db.recursiveDelete(collection);
  await bucket.deleteFiles({ prefix: `Santiyeler/${workspaceId}/` });
  await workspace.delete();
  await job.set({ state: 'complete', updatedAt: FieldValue.serverTimestamp() }, { merge: true });
  return { deleted: true };
}
module.exports = { deleteWorkspace, withoutSite, WorkspaceDeleteError };
