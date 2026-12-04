import { readFileSync } from 'node:fs';
import { after, before, beforeEach, test } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { collection, deleteDoc, doc, getDoc, getDocs, query, runTransaction, serverTimestamp, setDoc, setLogLevel, Timestamp, updateDoc, where, writeBatch } from 'firebase/firestore';
import { deleteObject, getBytes, ref, uploadBytes } from 'firebase/storage';
import { clearStorage } from './helpers.mjs';

setLogLevel('silent');
const projectId = 'demo-astrag-security';
let env;
const baseDate = Timestamp.fromMillis(1000);
const profile = (email, role, approved = 'a') => ({ email, role, approvedWorkspaceIds: approved, workspaceIds: approved, isActive: true });
const accounts = {
  'hr@test.com': profile('hr@test.com', 'hr'),
  'engineer@test.com': profile('engineer@test.com', 'engineer'),
  'other-engineer@test.com': profile('other-engineer@test.com', 'engineer', 'b'),
  'manager@test.com': profile('manager@test.com', 'manager'),
  'boss@test.com': profile('boss@test.com', 'boss', ''),
  'foreman@test.com': profile('foreman@test.com', 'foreman'),
  'other-foreman@test.com': profile('other-foreman@test.com', 'foreman'),
  'foreign-foreman@test.com': profile('foreign-foreman@test.com', 'foreman', 'b'),
  'worker@test.com': profile('worker@test.com', 'worker'),
  'pending@test.com': profile('pending@test.com', '', ''),
  'inactive@test.com': { ...profile('inactive@test.com', 'hr'), isActive: false }
};
const employee = (patch = {}) => ({ name: 'Ali', surname: 'Yılmaz', jobTitle: 'Elektrikçi', phone: '', hireDate: '2026-11-26', workspaceId: 'a', foremanEmail: 'foreman@test.com', archived: false,
  createdBy: 'hr@test.com', createdAt: baseDate, updatedBy: 'hr@test.com', updatedAt: baseDate, lastEventId: 'seed', ...patch });
const employeeRef = (db, id = 'employeeA') => doc(db, 'Personeller', id);
const documentRef = (db, id = 'pdfA', employeeId = 'employeeA') => doc(db, 'Personeller', employeeId, 'Belgeler', id);
const pdfRecord = (patch = {}) => ({ employeeId: 'employeeA', groupId: 'pdfA', previousVersionId: '', title: 'Sertifika', category: 'Eğitim / Sertifika', documentDate: '2026-11-26', expiresOn: '',
  storagePath: 'Personeller/employeeA/Belgeler/pdfA.pdf', fileName: 'certificate.pdf', sizeBytes: 16, uploadedBy: 'hr@test.com', createdAt: baseDate, status: 'ready', archived: false, ...patch });
const contextFor = email => env.authenticatedContext(`uid-${email}`, { email, email_verified: true });
const dbFor = email => contextFor(email).firestore();
const storageFor = email => contextFor(email).storage();
const sitesFor = data => data?.workspaceIds ?? (data?.workspaceId ? [data.workspaceId] : []);
const eventData = (email, before, after) => ({ actorEmail: email, action: before ? 'updated' : 'created', createdAt: serverTimestamp(),
  workspaceId: after.workspaceId, foremanEmail: after.foremanEmail, archived: after.archived,
  workspaceIds: sitesFor(after), previousWorkspaceIds: sitesFor(before),
  previousWorkspaceId: before?.workspaceId ?? '', previousForemanEmail: before?.foremanEmail ?? '' });
const createEmployee = (db, email, patch = {}, id = 'newEmployee') => {
  const data = employee({ createdBy: email, updatedBy: email, createdAt: serverTimestamp(), updatedAt: serverTimestamp(), ...patch });
  const eventRef = doc(collection(db, 'Personeller', id, 'Gecmis'));
  data.lastEventId = eventRef.id;
  const batch = writeBatch(db);
  batch.set(employeeRef(db, id), data);
  batch.set(eventRef, eventData(email, null, data));
  return batch.commit();
};
const updateEmployee = (db, email, patch = {}, before = employee()) => {
  const data = { ...before, updatedBy: email, updatedAt: serverTimestamp(), ...patch };
  const eventRef = doc(collection(db, 'Personeller', 'employeeA', 'Gecmis'));
  const batch = writeBatch(db);
  batch.update(employeeRef(db), { ...patch, updatedBy: email, updatedAt: serverTimestamp(), lastEventId: eventRef.id });
  batch.set(eventRef, eventData(email, before, data));
  return batch.commit();
};
const createPdf = (db, email = 'hr@test.com', patch = {}, id = 'newPdf') => setDoc(documentRef(db, id), pdfRecord({ groupId: id, storagePath: `Personeller/employeeA/Belgeler/${id}.pdf`, uploadedBy: email, createdAt: serverTimestamp(), status: 'uploading', ...patch }));

before(async () => {
  env = await initializeTestEnvironment({ projectId,
    firestore: { host: '127.0.0.1', port: 8089, rules: readFileSync(new URL('../../firestore.rules', import.meta.url), 'utf8') },
    storage: { host: '127.0.0.1', port: 9199, rules: readFileSync(new URL('../../storage.rules', import.meta.url), 'utf8') }
  });
});
after(async () => { if (env) await env.cleanup(); });
beforeEach(async () => {
  await clearStorage(env);
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async context => {
    const db = context.firestore();
    const batch = writeBatch(db);
    for (const [email, data] of Object.entries(accounts)) batch.set(doc(db, 'Kullanicilar', email), data);
    for (const id of ['a', 'b']) batch.set(doc(db, 'Santiyeler', id), { name: id });
    batch.set(employeeRef(db), employee());
    batch.set(employeeRef(db, 'employeeOther'), employee({ foremanEmail: 'other-foreman@test.com' }));
    batch.set(employeeRef(db, 'employeeB'), employee({ workspaceId: 'b', foremanEmail: 'foreign-foreman@test.com' }));
    batch.set(employeeRef(db, 'employeeArchived'), employee({ archived: true }));
    batch.set(documentRef(db), pdfRecord());
    await batch.commit();
    await uploadBytes(ref(context.storage(), 'Personeller/employeeA/Belgeler/pdfA.pdf'), new TextEncoder().encode('%PDF-1.4\nfixture'), { contentType: 'application/pdf' });
  });
});

for (const actor of ['boss@test.com', 'manager@test.com', 'hr@test.com', 'engineer@test.com']) {
  test(`${actor} can create and edit an employee without creating a login`, async () => {
    const db = dbFor(actor);
    await assertSucceeds(createEmployee(db, actor));
    await assertSucceeds(updateEmployee(db, actor, { name: 'Updated' }));
    await assertSucceeds(createPdf(db, actor));
  });
}
for (const actor of ['foreman@test.com', 'worker@test.com', 'pending@test.com', 'inactive@test.com', 'other-engineer@test.com']) {
  test(`${actor} cannot create or edit personnel in workspace A`, async () => {
    const db = dbFor(actor);
    await assertFails(createEmployee(db, actor));
    await assertFails(updateEmployee(db, actor, { name: 'Forged' }));
    await assertFails(createPdf(db, actor));
  });
}
test('a foreman can query exactly its assigned crew but cannot list all employees', async () => {
  const db = dbFor('foreman@test.com');
  await assertSucceeds(getDoc(employeeRef(db)));
  await assertFails(getDoc(employeeRef(db, 'employeeOther')));
  await assertFails(getDoc(employeeRef(db, 'employeeB')));
  await assertSucceeds(getDocs(query(collection(db, 'Personeller'), where('workspaceId', '==', 'a'), where('foremanEmail', '==', 'foreman@test.com'))));
  await assertFails(getDocs(collection(db, 'Personeller')));
  await assertFails(getDocs(query(collection(db, 'Personeller'), where('workspaceId', '==', 'a'))));
});
test('scoped management queries are authorized and director can list all', async () => {
  const engineerDb = dbFor('engineer@test.com');
  await assertSucceeds(getDocs(query(collection(engineerDb, 'Personeller'), where('workspaceId', '==', 'a'))));
  await assertFails(getDocs(collection(engineerDb, 'Personeller')));
  await assertFails(getDoc(employeeRef(engineerDb, 'employeeB')));
  await assertSucceeds(getDocs(collection(dbFor('boss@test.com'), 'Personeller')));
});
test('birth date is optional for old records and can be stored with a new worker', async () => {
  const db = dbFor('hr@test.com');
  await assertSucceeds(createEmployee(db, 'hr@test.com', { foremanEmail: '', birthDate: '1996-02-29' }));
  const saved = await getDoc(employeeRef(db, 'newEmployee'));
  if (saved.data().foremanEmail !== '' || saved.data().birthDate !== '1996-02-29') throw new Error('Registration fields were not preserved');
  await assertSucceeds(updateEmployee(db, 'hr@test.com', { birthDate: '1990-06-15' }));
  await assertFails(updateEmployee(db, 'hr@test.com', { birthDate: 123 }));
  await assertFails(updateEmployee(db, 'hr@test.com', { birthDate: '15.06.1990' }));
  await assertFails(updateEmployee(db, 'hr@test.com', { birthDate: '2027-01-01' }));
});
for (const actor of ['foreman@test.com', 'worker@test.com', 'pending@test.com', 'other-engineer@test.com', 'inactive@test.com']) {
  test(`${actor} cannot read personnel PDF metadata or bytes`, async () => {
    await assertFails(getDoc(documentRef(dbFor(actor))));
    await assertFails(getBytes(ref(storageFor(actor), 'Personeller/employeeA/Belgeler/pdfA.pdf')));
  });
}
for (const actor of ['hr@test.com', 'engineer@test.com', 'manager@test.com', 'boss@test.com']) {
  test(`${actor} can read authorized PDF metadata and bytes`, async () => {
    await assertSucceeds(getDoc(documentRef(dbFor(actor))));
    await assertSucceeds(getBytes(ref(storageFor(actor), 'Personeller/employeeA/Belgeler/pdfA.pdf')));
  });
}
for (const patch of [{ createdBy: 'boss@test.com' }, { createdAt: serverTimestamp() }, { unknown: 'secret' }, { name: '' }, { foremanEmail: 'foreign-foreman@test.com' }, { foremanEmail: 'engineer@test.com' }, { workspaceId: 'b', foremanEmail: '' }]) {
  test(`employee edits reject forged identity or invalid assignment: ${Object.keys(patch)}`, async () => {
    await assertFails(updateEmployee(dbFor('hr@test.com'), 'hr@test.com', patch));
  });
}
test('new records cannot forge authors or server timestamps', async () => {
  await assertFails(createEmployee(dbFor('hr@test.com'), 'hr@test.com', { createdBy: 'boss@test.com' }));
  await assertFails(createEmployee(dbFor('hr@test.com'), 'hr@test.com', { createdAt: baseDate }));
});
test('cross-workspace transfer requires authority in source and destination and preserves identity', async () => {
  const db = dbFor('hr@test.com');
  await assertFails(updateEmployee(db, 'hr@test.com', { workspaceId: 'b', foremanEmail: 'foreign-foreman@test.com' }));
  await env.withSecurityRulesDisabled(context => updateDoc(doc(context.firestore(), 'Kullanicilar', 'hr@test.com'), { approvedWorkspaceIds: 'a,b' }));
  await assertSucceeds(updateEmployee(db, 'hr@test.com', { workspaceId: 'b', foremanEmail: 'foreign-foreman@test.com' }));
  await assertFails(getDoc(employeeRef(dbFor('foreman@test.com'))));
  await assertSucceeds(getDoc(employeeRef(dbFor('foreign-foreman@test.com'))));
  await assertFails(getBytes(ref(storageFor('engineer@test.com'), 'Personeller/employeeA/Belgeler/pdfA.pdf')));
  await assertSucceeds(getBytes(ref(storageFor('other-engineer@test.com'), 'Personeller/employeeA/Belgeler/pdfA.pdf')));
});
test('archiving preserves the employee and existing PDFs but blocks new uploads', async () => {
  const db = dbFor('hr@test.com');
  await assertSucceeds(updateEmployee(db, 'hr@test.com', { archived: true }));
  await assertSucceeds(getDoc(employeeRef(db)));
  await assertSucceeds(getBytes(ref(storageFor('hr@test.com'), 'Personeller/employeeA/Belgeler/pdfA.pdf')));
  await assertFails(createPdf(db));
  await assertFails(uploadBytes(ref(storageFor('hr@test.com'), 'Personeller/employeeA/Belgeler/new.pdf'), new Uint8Array([1]), { contentType: 'application/pdf' }));
  await assertFails(deleteDoc(employeeRef(db)));
});
test('PDF versions preserve immutable originals and record their relationship', async () => {
  const db = dbFor('hr@test.com');
  await assertSucceeds(createPdf(db, 'hr@test.com', { groupId: 'pdfA', previousVersionId: 'pdfA' }));
  await assertFails(createPdf(db, 'hr@test.com', { groupId: 'wrongGroup', previousVersionId: 'pdfA' }, 'forgedVersion'));
  await assertFails(createPdf(db, 'hr@test.com', { groupId: 'pdfA', previousVersionId: 'missing' }, 'missingVersion'));
  await assertFails(updateDoc(documentRef(db), { storagePath: 'Personeller/employeeA/Belgeler/overwritten.pdf' }));
  await assertFails(updateDoc(documentRef(db), { uploadedBy: 'boss@test.com' }));
  await assertFails(deleteDoc(documentRef(db)));
});
test('upload completion and archiving have separate limited state transitions', async () => {
  const db = dbFor('hr@test.com');
  await assertSucceeds(createPdf(db));
  await assertSucceeds(updateDoc(documentRef(db, 'newPdf'), { status: 'ready' }));
  await assertFails(updateDoc(documentRef(db, 'newPdf'), { status: 'uploading' }));
  await assertSucceeds(updateDoc(documentRef(db, 'newPdf'), { archived: true, archivedBy: 'hr@test.com', archivedAt: serverTimestamp() }));
  await assertFails(updateDoc(documentRef(db, 'newPdf'), { archived: false, archivedBy: 'boss@test.com', archivedAt: serverTimestamp() }));
});
for (const patch of [{ storagePath: 'Santiyeler/a/private.pdf' }, { sizeBytes: 0 }, { sizeBytes: 10485761 }, { uploadedBy: 'boss@test.com' }, { createdAt: baseDate }, { status: 'ready' }, { category: 'unknown' }]) {
  test(`PDF reservation rejects invalid fields: ${Object.keys(patch)}`, async () => {
    await assertFails(createPdf(dbFor('hr@test.com'), 'hr@test.com', patch));
  });
}
test('directors and scoped managers HR and engineers can create immutable PDF objects', async () => {
  const bytes = new TextEncoder().encode('%PDF-1.4\nfixture');
  for (const actor of ['boss@test.com', 'manager@test.com', 'hr@test.com', 'engineer@test.com']) {
    await assertSucceeds(uploadBytes(ref(storageFor(actor), `Personeller/employeeA/Belgeler/${actor.split('@')[0]}.pdf`), bytes, { contentType: 'application/pdf' }));
  }
  for (const actor of ['foreman@test.com', 'worker@test.com', 'other-engineer@test.com']) {
    await assertFails(uploadBytes(ref(storageFor(actor), 'Personeller/employeeA/Belgeler/unauthorized.pdf'), bytes, { contentType: 'application/pdf' }));
  }
  await assertFails(uploadBytes(ref(storageFor('hr@test.com'), 'Personeller/employeeA/Belgeler/pdfA.pdf'), bytes, { contentType: 'application/pdf' }));
  await assertFails(deleteObject(ref(storageFor('hr@test.com'), 'Personeller/employeeA/Belgeler/pdfA.pdf')));
  await assertFails(uploadBytes(ref(storageFor('hr@test.com'), 'Personeller/employeeA/Belgeler/image.pdf'), bytes, { contentType: 'image/jpeg' }));
  await assertFails(uploadBytes(ref(storageFor('hr@test.com'), 'Personeller/employeeA/Belgeler/large.pdf'), new Uint8Array(10485761), { contentType: 'application/pdf' }));
});
test('audit events are attributed and append-only', async () => {
  const db = dbFor('hr@test.com');
  await assertSucceeds(updateEmployee(db, 'hr@test.com', { name: 'Updated' }));
  const saved = await getDoc(employeeRef(db));
  const eventRef = doc(db, 'Personeller', 'employeeA', 'Gecmis', saved.data().lastEventId);
  const event = eventData('hr@test.com', employee(), employee());
  await assertFails(updateDoc(eventRef, { action: 'created' }));
  await assertFails(deleteDoc(eventRef));
  await assertFails(setDoc(doc(db, 'Personeller', 'employeeA', 'Gecmis', 'forged'), { ...event, actorEmail: 'boss@test.com' }));
  await assertFails(getDoc(doc(dbFor('foreman@test.com'), 'Personeller', 'employeeA', 'Gecmis', eventRef.id)));
});
test('personnel writes require a matching atomic history entry', async () => {
  const db = dbFor('hr@test.com');
  await assertFails(setDoc(employeeRef(db, 'noHistory'), employee({ createdAt: serverTimestamp(), updatedAt: serverTimestamp() })));
  await assertFails(updateDoc(employeeRef(db), { name: 'Hidden edit', updatedBy: 'hr@test.com', updatedAt: serverTimestamp() }));
  await assertFails(setDoc(doc(db, 'Personeller', 'employeeA', 'Gecmis', 'fabricated'), eventData('hr@test.com', employee(), employee())));
});
test('history cannot disguise an assignment change', async () => {
  const db = dbFor('hr@test.com');
  const eventRef = doc(collection(db, 'Personeller', 'employeeA', 'Gecmis'));
  const batch = writeBatch(db);
  batch.update(employeeRef(db), { foremanEmail: 'other-foreman@test.com', updatedBy: 'hr@test.com', updatedAt: serverTimestamp(), lastEventId: eventRef.id });
  batch.set(eventRef, eventData('hr@test.com', employee(), employee()));
  await assertFails(batch.commit());
});
test('unauthenticated clients cannot read personnel or PDF files', async () => {
  const context = env.unauthenticatedContext();
  await assertFails(getDoc(employeeRef(context.firestore())));
  await assertFails(getBytes(ref(context.storage(`gs://${projectId}.appspot.com`), 'Personeller/employeeA/Belgeler/pdfA.pdf')));
});

test('shared personnel requires every assigned workspace to create or change the identity', async () => {
  const db = dbFor('hr@test.com');
  const patch = { workspaceIds: ['a', 'b'], foremanEmail: '' };
  await assertFails(createEmployee(db, 'hr@test.com', patch));
  await assertFails(updateEmployee(db, 'hr@test.com', patch));
  await env.withSecurityRulesDisabled(context => updateDoc(doc(context.firestore(), 'Kullanicilar', 'hr@test.com'), { approvedWorkspaceIds: 'a,b' }));
  await assertSucceeds(createEmployee(db, 'hr@test.com', patch));
  await assertSucceeds(updateEmployee(db, 'hr@test.com', patch));
  const shared = employee(patch);
  // A single-workspace engineer can read the shared identity, but cannot alter or detach it.
  await assertFails(updateEmployee(dbFor('engineer@test.com'), 'engineer@test.com', { name: 'Forged' }, shared));
  await assertFails(updateEmployee(dbFor('engineer@test.com'), 'engineer@test.com', { workspaceIds: ['a'] }, shared));
  await assertFails(updateEmployee(dbFor('engineer@test.com'), 'engineer@test.com', { workspaceIds: ['a', 'b', 'c'] }, shared));
  await assertSucceeds(updateEmployee(db, 'hr@test.com', { workspaceIds: ['a'], name: 'Updated' }, shared));
});

for (const workspaceIds of [[], ['b'], ['a', 'a'], ['a', ''], ['a', 12], 'a,b']) {
  test(`workspace membership rejects malformed values: ${JSON.stringify(workspaceIds)}`, async () => {
    const db = dbFor('hr@test.com');
    await env.withSecurityRulesDisabled(context => updateDoc(doc(context.firestore(), 'Kullanicilar', 'hr@test.com'), { approvedWorkspaceIds: 'a,b' }));
    await assertFails(createEmployee(db, 'hr@test.com', { workspaceIds, foremanEmail: '' }));
  });
}

test('secondary-workspace queries and files use the same membership and foreman boundaries', async () => {
  await env.withSecurityRulesDisabled(async context => {
    await updateDoc(employeeRef(context.firestore()), { workspaceIds: ['a', 'b'] });
    await updateDoc(doc(context.firestore(), 'Kullanicilar', 'foreman@test.com'), { approvedWorkspaceIds: 'a,b' });
  });
  const secondary = dbFor('other-engineer@test.com');
  await assertSucceeds(getDocs(query(collection(secondary, 'Personeller'), where('workspaceIds', 'array-contains', 'b'))));
  await assertFails(getDocs(collection(secondary, 'Personeller')));
  await assertSucceeds(getDoc(employeeRef(secondary)));
  await assertSucceeds(getDoc(documentRef(secondary)));
  await assertSucceeds(getBytes(ref(storageFor('other-engineer@test.com'), 'Personeller/employeeA/Belgeler/pdfA.pdf')));
  await assertSucceeds(createPdf(secondary, 'other-engineer@test.com'));
  await assertSucceeds(uploadBytes(ref(storageFor('other-engineer@test.com'), 'Personeller/employeeA/Belgeler/newPdf.pdf'), new Uint8Array([1]), { contentType: 'application/pdf' }));
  const foreman = dbFor('foreman@test.com');
  await assertSucceeds(getDocs(query(collection(foreman, 'Personeller'), where('workspaceIds', 'array-contains', 'b'), where('foremanEmail', '==', 'foreman@test.com'))));
  await assertFails(getDocs(query(collection(foreman, 'Personeller'), where('workspaceIds', 'array-contains', 'b'))));
  await assertFails(getDoc(employeeRef(dbFor('other-foreman@test.com'))));
  await assertFails(getDoc(documentRef(foreman)));
  await assertFails(getBytes(ref(storageFor('foreman@test.com'), 'Personeller/employeeA/Belgeler/pdfA.pdf')));
});

test('removing a secondary assignment revokes its file access and audits every membership', async () => {
  const shared = employee({ workspaceIds: ['a', 'b'], foremanEmail: '' });
  await env.withSecurityRulesDisabled(async context => {
    await updateDoc(employeeRef(context.firestore()), shared);
    await updateDoc(doc(context.firestore(), 'Kullanicilar', 'hr@test.com'), { approvedWorkspaceIds: 'a,b' });
  });
  const db = dbFor('hr@test.com');
  const eventRef = doc(collection(db, 'Personeller', 'employeeA', 'Gecmis'));
  const forged = writeBatch(db);
  forged.update(employeeRef(db), { workspaceIds: ['a'], updatedBy: 'hr@test.com', updatedAt: serverTimestamp(), lastEventId: eventRef.id });
  forged.set(eventRef, { ...eventData('hr@test.com', shared, { ...shared, workspaceIds: ['a'] }), previousWorkspaceIds: ['a'] });
  await assertFails(forged.commit());
  await assertSucceeds(updateEmployee(db, 'hr@test.com', { workspaceIds: ['a'] }, shared));
  const saved = await getDoc(employeeRef(db));
  const audit = await getDoc(doc(db, 'Personeller', 'employeeA', 'Gecmis', saved.data().lastEventId));
  if (audit.data().previousWorkspaceIds.join(',') !== 'a,b' || audit.data().workspaceIds.join(',') !== 'a') throw new Error('Workspace history was not preserved');
  await assertFails(getDoc(employeeRef(dbFor('other-engineer@test.com'))));
  await assertFails(getBytes(ref(storageFor('other-engineer@test.com'), 'Personeller/employeeA/Belgeler/pdfA.pdf')));
  await assertSucceeds(getBytes(ref(storageFor('engineer@test.com'), 'Personeller/employeeA/Belgeler/pdfA.pdf')));
});

const crewLeaveRef = db => doc(db, 'Santiyeler', 'a', 'Izinler', 'crewLeave');
const crewReceiptRef = db => doc(db, 'Santiyeler', 'a', 'Fisler', 'fuel', 'Kasim_2026', 'workerReceipt');
const crewMirrorRef = db => doc(db, 'Santiyeler', 'a', 'BekleyenFisler', 'workerReceipt');
const workerLeave = (email, patch = {}) => ({ id: 'crewLeave', employeeId: 'employeeA', workerName: 'Ali Yılmaz', workerEmail: '', role: 'worker',
  recordedByEmail: email, recordedByName: 'Test', startDate: '2026-11-26', endDate: '2026-11-27', reason: 'İzin', leaveType: 'Yıllık İzin', totalDays: 2,
  status: 'approved', rejectionReason: '', decidedBy: 'Test', decidedByEmail: email, decidedByRole: accounts[email].role, decidedAt: 123, createdAt: 123, ...patch });
const workerReceipt = (email, patch = {}) => ({ id: 'workerReceipt', employeeId: 'employeeA', employeeName: 'Ali Yılmaz', category: 'fuel', date: '26.11.2026',
  amount: 100, vendor: 'İşletme', uploadedBy: 'Test', uploaderEmail: email, uploaderRole: accounts[email].role, photoPath: '', paid: false, createdAt: 123, ...patch });

test('worker receipt and pending mirror can be saved atomically for first upload and edits', async () => {
  const db = dbFor('foreman@test.com');
  for (const amount of [100, 120]) {
    const receipt = workerReceipt('foreman@test.com', { amount });
    const batch = writeBatch(db);
    batch.set(crewReceiptRef(db), receipt);
    batch.set(crewMirrorRef(db), { ...receipt, monthFolder: 'Kasim_2026' });
    await assertSucceeds(batch.commit());
  }
});

for (const email of ['foreman@test.com', 'engineer@test.com', 'hr@test.com']) {
  test(`${email} can grant worker leave and upload an attributed receipt`, async () => {
    const db = dbFor(email);
    await assertSucceeds(setDoc(crewLeaveRef(db), workerLeave(email)));
    await assertSucceeds(updateDoc(crewLeaveRef(db), { endDate: '2026-11-28', totalDays: 3, decidedAt: 124 }));
    const receipt = workerReceipt(email);
    await assertSucceeds(setDoc(crewReceiptRef(db), receipt));
    await assertSucceeds(setDoc(crewMirrorRef(db), { ...receipt, monthFolder: 'Kasim_2026' }));
    await assertSucceeds(updateDoc(crewReceiptRef(db), { amount: 120 }));
    await assertSucceeds(updateDoc(crewMirrorRef(db), { amount: 120 }));
    await assertFails(updateDoc(crewReceiptRef(db), { paid: true }));
  });
}

test('foremen cannot record other crews, foreign sites, archived workers or account roles as worker leave', async () => {
  const db = dbFor('foreman@test.com');
  for (const patch of [{ employeeId: 'employeeOther' }, { employeeId: 'employeeB' }, { employeeId: 'employeeArchived' }, { employeeId: 'missing' },
    { workerName: 'Forged' }, { role: 'engineer' }, { workerEmail: 'engineer@test.com' }, { recordedByEmail: 'hr@test.com' }, { decidedByRole: 'manager' }, { status: 'pending' }]) {
    await assertFails(setDoc(crewLeaveRef(db), workerLeave('foreman@test.com', patch)));
  }
  for (const patch of [{ employeeId: 'employeeOther' }, { employeeId: 'employeeB' }, { employeeId: 'employeeArchived' }, { employeeName: 'Forged' },
    { uploaderEmail: 'hr@test.com' }, { uploaderRole: 'manager' }, { paid: true }, { amount: -1 }]) {
    await assertFails(setDoc(crewReceiptRef(db), workerReceipt('foreman@test.com', patch)));
  }
});

for (const email of ['worker@test.com', 'pending@test.com', 'manager@test.com', 'inactive@test.com', 'other-engineer@test.com']) {
  test(`${email} cannot grant leave or submit worker receipts outside the recorder matrix`, async () => {
    await assertFails(setDoc(crewLeaveRef(dbFor(email)), workerLeave(email)));
    await assertFails(setDoc(crewReceiptRef(dbFor(email)), workerReceipt(email)));
  });
}

test('worker leave keeps its recorder and identity and protects superior decisions', async () => {
  const db = dbFor('foreman@test.com');
  await assertSucceeds(setDoc(crewLeaveRef(db), workerLeave('foreman@test.com')));
  for (const patch of [{ employeeId: '' }, { employeeId: 'employeeOther' }, { workerName: 'Other worker' }, { recordedByEmail: 'hr@test.com' }, { createdAt: 456 }]) {
    await assertFails(updateDoc(crewLeaveRef(db), patch));
  }
  await assertSucceeds(updateDoc(crewLeaveRef(dbFor('hr@test.com')), { status: 'rejected', decidedByEmail: 'hr@test.com', decidedByRole: 'hr', decidedBy: 'HR', decidedAt: 456 }));
  await assertFails(updateDoc(crewLeaveRef(db), { status: 'approved', decidedByEmail: 'foreman@test.com', decidedByRole: 'foreman', decidedAt: 789 }));
  await assertFails(updateDoc(crewLeaveRef(dbFor('engineer@test.com')), { status: 'approved', decidedByEmail: 'engineer@test.com', decidedByRole: 'engineer', decidedAt: 789 }));
});

test('personal leave stays pending and cannot be converted into worker leave', async () => {
  const db = dbFor('foreman@test.com');
  const personal = workerLeave('foreman@test.com', { employeeId: '', workerEmail: 'foreman@test.com', role: 'foreman', status: 'pending', decidedBy: '', decidedByEmail: '', decidedByRole: '', decidedAt: 0 });
  await assertSucceeds(setDoc(crewLeaveRef(db), personal));
  await assertFails(updateDoc(crewLeaveRef(db), { status: 'approved' }));
  await assertFails(setDoc(crewLeaveRef(db), workerLeave('foreman@test.com')));
});

test('worker receipts cannot forge identity, detach workers or fabricate pending mirrors', async () => {
  const db = dbFor('foreman@test.com');
  const receipt = workerReceipt('foreman@test.com');
  await assertSucceeds(setDoc(crewReceiptRef(db), receipt));
  for (const patch of [{ employeeId: '' }, { employeeId: 'employeeOther' }, { employeeName: 'Forged' }, { uploaderEmail: 'hr@test.com' }, { uploaderRole: 'manager' }, { createdAt: 456 }]) {
    await assertFails(updateDoc(crewReceiptRef(db), patch));
  }
  await assertFails(setDoc(crewMirrorRef(db), { ...receipt, monthFolder: 'Kasim_2026', amount: 999 }));
  await assertSucceeds(setDoc(crewMirrorRef(db), { ...receipt, monthFolder: 'Kasim_2026' }));
  await assertSucceeds(updateDoc(crewReceiptRef(dbFor('manager@test.com')), { paid: true }));
  await assertFails(updateDoc(crewReceiptRef(db), { paid: false }));
  await assertSucceeds(deleteDoc(crewMirrorRef(dbFor('manager@test.com'))));
});

test('crew reassignment revokes further worker record changes by the former foreman', async () => {
  const db = dbFor('foreman@test.com');
  await assertSucceeds(setDoc(crewLeaveRef(db), workerLeave('foreman@test.com')));
  await assertSucceeds(setDoc(crewReceiptRef(db), workerReceipt('foreman@test.com')));
  await env.withSecurityRulesDisabled(context => updateDoc(employeeRef(context.firestore()), { foremanEmail: 'other-foreman@test.com' }));
  await assertFails(updateDoc(crewLeaveRef(db), { endDate: '2026-11-28', totalDays: 3 }));
  await assertFails(updateDoc(crewReceiptRef(db), { amount: 200 }));
  await assertSucceeds(updateDoc(crewLeaveRef(dbFor('other-foreman@test.com')), { endDate: '2026-11-28', totalDays: 3, decidedByEmail: 'other-foreman@test.com' }));
});

test('director edits every workspace while manager stays within all assigned scopes', async () => {
  const boss = dbFor('boss@test.com');
  await assertSucceeds(createEmployee(boss, 'boss@test.com', { workspaceId: 'b', foremanEmail: 'foreign-foreman@test.com' }));
  await assertSucceeds(updateEmployee(boss, 'boss@test.com', { workspaceIds: ['a', 'b'] }));
  await assertFails(updateEmployee(dbFor('manager@test.com'), 'manager@test.com', { name: 'Forbidden' }, employee({ workspaceIds: ['a', 'b'] })));
  await env.withSecurityRulesDisabled(context => updateDoc(doc(context.firestore(), 'Kullanicilar', 'manager@test.com'), { approvedWorkspaceIds: 'a,b' }));
  await assertSucceeds(updateEmployee(dbFor('manager@test.com'), 'manager@test.com', { name: 'Updated' }, employee({ workspaceIds: ['a', 'b'] })));
});

test('foreman finance reads require an owned record or a currently assigned employee query', async () => {
  const hr = dbFor('hr@test.com');
  const leaveCollection = collection(hr, 'Santiyeler', 'a', 'Izinler');
  await assertSucceeds(setDoc(crewLeaveRef(hr), workerLeave('hr@test.com')));
  await assertSucceeds(setDoc(doc(leaveCollection, 'otherCrew'), workerLeave('hr@test.com', { id: 'otherCrew', employeeId: 'employeeOther' })));
  await assertSucceeds(setDoc(crewReceiptRef(hr), workerReceipt('hr@test.com')));
  const otherReceipt = doc(hr, 'Santiyeler', 'a', 'Fisler', 'fuel', 'Kasim_2026', 'otherCrew');
  const other = workerReceipt('hr@test.com', { id: 'otherCrew', employeeId: 'employeeOther' });
  await assertSucceeds(setDoc(otherReceipt, other));
  await assertSucceeds(setDoc(doc(hr, 'Santiyeler', 'a', 'BekleyenFisler', 'otherCrew'), { ...other, monthFolder: 'Kasim_2026' }));
  const db = dbFor('foreman@test.com');
  const leaves = collection(db, 'Santiyeler', 'a', 'Izinler');
  const receipts = collection(db, 'Santiyeler', 'a', 'Fisler', 'fuel', 'Kasim_2026');
  await assertSucceeds(getDocs(query(leaves, where('workerEmail', '==', 'foreman@test.com'))));
  await assertSucceeds(getDocs(query(leaves, where('employeeId', '==', 'employeeA'))));
  await assertSucceeds(getDocs(query(receipts, where('uploaderEmail', '==', 'foreman@test.com'))));
  await assertSucceeds(getDocs(query(receipts, where('employeeId', '==', 'employeeA'))));
  await assertFails(getDocs(leaves));
  await assertFails(getDocs(receipts));
  await assertFails(getDoc(doc(leaves, 'otherCrew')));
  await assertFails(getDoc(doc(receipts, 'otherCrew')));
  await assertFails(getDoc(doc(db, 'Santiyeler', 'a', 'BekleyenFisler', 'otherCrew')));
  await assertSucceeds(getDocs(leavesForManager()));
  await env.withSecurityRulesDisabled(context => updateDoc(employeeRef(context.firestore()), { foremanEmail: 'other-foreman@test.com' }));
  await assertFails(getDoc(crewLeaveRef(db)));
  await assertFails(getDoc(crewReceiptRef(db)));
  await assertSucceeds(getDoc(crewLeaveRef(dbFor('other-foreman@test.com'))));
});
const leavesForManager = () => collection(dbFor('manager@test.com'), 'Santiyeler', 'a', 'Izinler');

test('queued worker receipt photo and existing pending mirror can be published in one transaction', async () => {
  const db = dbFor('foreman@test.com');
  const receipt = workerReceipt('foreman@test.com', { photoPath: '/device/queued.jpg' });
  const create = writeBatch(db);
  create.set(crewReceiptRef(db), receipt);
  create.set(crewMirrorRef(db), { ...receipt, monthFolder: 'Kasim_2026' });
  await assertSucceeds(create.commit());
  const url = 'https://example.invalid/receipt.jpg';
  await assertSucceeds(runTransaction(db, async transaction => {
    const saved = await transaction.get(crewReceiptRef(db));
    const pending = await transaction.get(crewMirrorRef(db));
    if (saved.data().photoPath === receipt.photoPath && !saved.data().paid) {
      transaction.update(crewReceiptRef(db), { photoPath: url });
      if (pending.data()?.monthFolder === 'Kasim_2026' && pending.data()?.photoPath === receipt.photoPath) {
        transaction.update(crewMirrorRef(db), { photoPath: url });
      }
    }
  }));
  for (const ref of [crewReceiptRef(db), crewMirrorRef(db)]) {
    if ((await getDoc(ref)).data().photoPath !== url) throw new Error('Photo publication was not atomic');
  }
});
