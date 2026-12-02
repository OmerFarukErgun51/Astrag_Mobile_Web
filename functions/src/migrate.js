"use strict";

// Hesap taşıma: profili eski Google hesabının e-postasından yeni hesabınkine taşır.
// İstemci bunu kurallar içinde yapamıyordu: yeni belge rolsüz/adminsiz oluşturulmak zorunda,
// eski belgeyi silmek için de yeni hesabın yetkisi yok. Burada iki kimlik de doğrulanır:
// yeni hesap çağrının oturumuyla, eski hesap ise değiştirmeden hemen önce alınan ID token'ıyla.

const USERS = "Kullanicilar";
const WORKSPACES = "Santiyeler";
const DEVICES = "PushCihazlari";
const { FieldValue } = require('firebase-admin/firestore');
const EMAIL_FIELDS = new Set(['email', 'creatorEmail', 'assigneeEmail', 'foremanEmail', 'uploaderEmail', 'workerEmail',
  'recordedByEmail', 'decidedByEmail', 'authorEmail', 'lastMessageByEmail', 'resolvedByEmail', 'updatedBy']);

function identityPatch(data, oldEmail, newEmail) {
  const fields = {};
  for (const [key, value] of Object.entries(data)) {
    if (EMAIL_FIELDS.has(key) && typeof value === 'string' && value.toLowerCase() === oldEmail) fields[key] = newEmail;
    if (['activeAssigneeEmails', 'conversationEmails'].includes(key) && Array.isArray(value) && value.some(email => String(email).toLowerCase() === oldEmail)) {
      fields[key] = [...new Set(value.map(email => String(email).toLowerCase() === oldEmail ? newEmail : email))];
    }
    if (key === 'assignees' && Array.isArray(value) && value.some(person => person.email?.toLowerCase() === oldEmail)) {
      fields[key] = value.map(person => person.email?.toLowerCase() === oldEmail ? { ...person, email: newEmail } : person);
    }
  }
  return fields;
}

async function relatedWrites(db, tx, workspaces, oldEmail, newEmail) {
  const writes = new Map();
  function add(snapshot) {
    if (!snapshot.exists) return;
    const fields = identityPatch(snapshot.data(), oldEmail, newEmail);
    if (Object.keys(fields).length) writes.set(snapshot.ref.path, { ref: snapshot.ref, fields });
  }
  async function scan(collection) {
    const snapshots = await tx.get(collection);
    const seen = new Set(snapshots.docs.map(row => row.id));
    for (const row of snapshots.docs) {
      add(row);
      if (row.ref.path.includes('/Mesajlar/') || (row.ref.path.includes('/Fisler/') && row.ref.path.split('/').length >= 6)) continue;
      for (const child of await row.ref.listCollections()) await scan(child);
    }
    // Receipt category/month containers may not have their own documents.
    for (const ref of await collection.listDocuments()) {
      if (seen.has(ref.id)) continue;
      for (const child of await ref.listCollections()) await scan(child);
    }
  }
  for (const workspace of workspaces) {
    const ref = db.doc(`${WORKSPACES}/${workspace}`);
    add(await tx.get(ref));
    for (const name of ['GorevKategorileri', 'Izinler', 'Fisler', 'BekleyenFisler']) await scan(ref.collection(name));
  }
  const personnel = await tx.get(db.collection('Personeller').where('foremanEmail', '==', oldEmail));
  for (const row of personnel.docs) {
    const history = row.ref.collection('Gecmis').doc();
    const person = row.data();
    const sites = person.workspaceIds || [person.workspaceId];
    writes.set(row.ref.path, { ref: row.ref, fields: { foremanEmail: newEmail, updatedBy: newEmail,
      updatedAt: FieldValue.serverTimestamp(), lastEventId: history.id } });
    writes.set(history.path, { ref: history, create: { actorEmail: newEmail, action: 'updated', createdAt: FieldValue.serverTimestamp(),
      workspaceId: person.workspaceId, workspaceIds: sites, previousWorkspaceId: person.workspaceId, previousWorkspaceIds: sites,
      previousForemanEmail: oldEmail, foremanEmail: newEmail, archived: person.archived ?? false, reason: 'Account identity migrated' } });
  }
  return [...writes.values()];
}

class MigrationError extends Error {
  constructor(code, message) {
    super(message);
    this.code = code;
  }
}

const csv = value => String(value || "").split(",").map(s => s.trim()).filter(Boolean);

function workspaceIdsOf(data) {
  return [...new Set([...csv(data.workspaceIds), ...csv(data.approvedWorkspaceIds), data.workspaceId || ""])]
    .filter(Boolean);
}

/** Saf plan: hangi belgeler hangi içerikle yazılacak/silinecek. */
function planMigration({ oldEmail, newEmail, newUid, oldUid, userData, mirrors }) {
  const identity = { email: newEmail, uid: newUid, username: newEmail.split("@")[0],
    previousEmails: [...new Set([...(userData.previousEmails || []), oldEmail])].filter(email => email !== newEmail) };
  const writes = [{ path: `${USERS}/${newEmail}`, data: { ...userData, ...identity } },
    { path: `UploadIdentities/${newUid}`, data: { email: newEmail, previousEmails: identity.previousEmails } }];
  const deletes = [`${USERS}/${oldEmail}`];
  if (oldUid && oldUid !== newUid) deletes.push(`UploadIdentities/${oldUid}`);
  for (const [workspaceId, mirror] of Object.entries(mirrors)) {
    if (!mirror) continue;
    writes.push({ path: `${WORKSPACES}/${workspaceId}/${USERS}/${newEmail}`, data: { ...mirror, ...identity } });
    deletes.push(`${WORKSPACES}/${workspaceId}/${USERS}/${oldEmail}`);
  }
  return { writes, deletes };
}

async function migrateAccount({ db, auth, caller, oldIdToken }) {
  if (!caller || !caller.token || !caller.token.email) {
    throw new MigrationError("unauthenticated", "Yeni hesapla oturum açılmamış.");
  }
  if (caller.token.email_verified === false) {
    throw new MigrationError("permission-denied", "Yeni hesabın e-postası doğrulanmamış.");
  }
  if (typeof oldIdToken !== "string" || oldIdToken.length === 0) {
    throw new MigrationError("invalid-argument", "Eski hesabın oturum bilgisi eksik.");
  }
  let old;
  try {
    old = await auth.verifyIdToken(oldIdToken, true);
  } catch (_) {
    throw new MigrationError("permission-denied",
      "Eski hesabın oturumu doğrulanamadı. Eski hesapla tekrar giriş yapıp yeniden deneyin.");
  }
  const oldEmail = String(old.email || "").toLowerCase();
  const newEmail = caller.token.email.toLowerCase();
  if (!oldEmail) throw new MigrationError("permission-denied", "Eski hesabın e-postası okunamadı.");
  if (oldEmail === newEmail) throw new MigrationError("failed-precondition", "Zaten bu hesaptasın.");

  const oldRef = db.doc(`${USERS}/${oldEmail}`);
  const newRef = db.doc(`${USERS}/${newEmail}`);
  return db.runTransaction(async tx => {
    const [oldDoc, newDoc] = await Promise.all([tx.get(oldRef), tx.get(newRef)]);
    if (!oldDoc.exists) throw new MigrationError("not-found", "Eski hesabın profili bulunamadı.");
    if (newDoc.exists) {
      throw new MigrationError("already-exists", "Bu Google hesabı zaten sistemde kayıtlı. Farklı bir hesap seç.");
    }
    const userData = oldDoc.data();
    if (userData.uid && userData.uid !== old.uid) throw new MigrationError('permission-denied', 'Eski oturum bu profilin kimliğiyle eşleşmiyor.');
    const workspaceIds = workspaceIdsOf(userData);
    if (workspaceIds.some(id => id.includes('/') || ['.', '..'].includes(id))) throw new MigrationError('failed-precondition', 'Şantiye kimlikleri geçersiz.');
    const mirrorDocs = await Promise.all(
      workspaceIds.map(ws => tx.get(db.doc(`${WORKSPACES}/${ws}/${USERS}/${oldEmail}`))));
    const devices = await tx.get(db.collection(DEVICES).where("email", "==", oldEmail));
    const oldUploadIdentity = old.uid ? await tx.get(db.doc(`UploadIdentities/${old.uid}`)) : null;

    const mirrors = {};
    workspaceIds.forEach((ws, i) => { mirrors[ws] = mirrorDocs[i].exists ? mirrorDocs[i].data() : null; });
    const verifiedPreviousEmails = oldUploadIdentity?.data()?.email === oldEmail ? oldUploadIdentity.data().previousEmails || [] : [];
    const plan = planMigration({ oldEmail, newEmail, newUid: caller.uid, oldUid: old.uid,
      userData: { ...userData, previousEmails: verifiedPreviousEmails }, mirrors });
    const links = await relatedWrites(db, tx, workspaceIds, oldEmail, newEmail);
    // Refuse before any write rather than partially moving a large identity.
    if (plan.writes.length + plan.deletes.length + devices.docs.length + links.length > 450) {
      throw new MigrationError('resource-exhausted', 'Bu hesap tek seferde güvenle aktarılabilecek kayıt sınırını aşıyor. Hiçbir kayıt değiştirilmedi; yönetici desteği gerekiyor.');
    }
    plan.writes.forEach(w => tx.set(db.doc(w.path), w.data));
    plan.deletes.forEach(p => tx.delete(db.doc(p)));
    // Eski hesaba bağlı cihaz kayıtları: yeni oturum cihazı kendi e-postasıyla yeniden bağlar.
    devices.docs.forEach(d => tx.delete(d.ref));
    for (const link of links) {
      if (link.create) tx.set(link.ref, link.create);
      else tx.update(link.ref, link.fields);
    }
    return { email: newEmail, workspaces: workspaceIds.length };
  });
}

module.exports = { migrateAccount, planMigration, workspaceIdsOf, MigrationError };
