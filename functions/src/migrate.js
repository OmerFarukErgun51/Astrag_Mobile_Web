"use strict";

// Hesap taşıma: profili eski Google hesabının e-postasından yeni hesabınkine taşır.
// İstemci bunu kurallar içinde yapamıyordu: yeni belge rolsüz/adminsiz oluşturulmak zorunda,
// eski belgeyi silmek için de yeni hesabın yetkisi yok. Burada iki kimlik de doğrulanır:
// yeni hesap çağrının oturumuyla, eski hesap ise değiştirmeden hemen önce alınan ID token'ıyla.

const USERS = "Kullanicilar";
const WORKSPACES = "Santiyeler";
const DEVICES = "PushCihazlari";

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
function planMigration({ oldEmail, newEmail, newUid, userData, mirrors }) {
  const identity = { email: newEmail, uid: newUid, username: newEmail.split("@")[0] };
  const writes = [{ path: `${USERS}/${newEmail}`, data: { ...userData, ...identity } }];
  const deletes = [`${USERS}/${oldEmail}`];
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
    const workspaceIds = workspaceIdsOf(userData);
    const mirrorDocs = await Promise.all(
      workspaceIds.map(ws => tx.get(db.doc(`${WORKSPACES}/${ws}/${USERS}/${oldEmail}`))));
    const devices = await tx.get(db.collection(DEVICES).where("email", "==", oldEmail));

    const mirrors = {};
    workspaceIds.forEach((ws, i) => { mirrors[ws] = mirrorDocs[i].exists ? mirrorDocs[i].data() : null; });
    const plan = planMigration({ oldEmail, newEmail, newUid: caller.uid, userData, mirrors });
    plan.writes.forEach(w => tx.set(db.doc(w.path), w.data));
    plan.deletes.forEach(p => tx.delete(db.doc(p)));
    // Eski hesaba bağlı cihaz kayıtları: yeni oturum cihazı kendi e-postasıyla yeniden bağlar.
    devices.docs.forEach(d => tx.delete(d.ref));
    return { email: newEmail, workspaces: workspaceIds.length };
  });
}

module.exports = { migrateAccount, planMigration, workspaceIdsOf, MigrationError };
