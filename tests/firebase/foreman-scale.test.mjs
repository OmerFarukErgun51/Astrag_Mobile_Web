import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { after, before, test } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { collection, doc, getDoc, getDocs, query, setDoc, setLogLevel, updateDoc, where, writeBatch } from 'firebase/firestore';

// Deliberately uses a demo project: this scenario must never populate production.
const projectId = 'demo-astrag-security';
const site = 'test-3-formen-30-isci';
const foremen = [1, 2, 3].map(n => ({ email: `formen${n}@example.invalid`, name: `Test Formen ${n}` }));
const workers = Array.from({ length: 30 }, (_, i) => ({
  id: `test-isci-${String(i + 1).padStart(2, '0')}`, name: 'Test', surname: `İşçi ${i + 1}`,
  workspaceId: site, workspaceIds: [site], foremanEmail: foremen[Math.floor(i / 10)].email,
  jobTitle: ['Elektrikçi', 'Kalıpçı', 'Demirci'][Math.floor(i / 10)], archived: false,
  createdBy: 'ik@example.invalid', updatedBy: 'ik@example.invalid',
}));
let env;
setLogLevel('silent');
const dbFor = email => env.authenticatedContext(`test-${email}`, { email, email_verified: true }).firestore();
const leaveRef = (db, worker) => doc(db, 'Santiyeler', site, 'Izinler', worker.id);
const receiptRef = (db, worker) => doc(db, 'Santiyeler', site, 'Fisler', 'meal', 'Aralik_2026', worker.id);
const mirrorRef = (db, worker) => doc(db, 'Santiyeler', site, 'BekleyenFisler', worker.id);
const leave = (actor, worker) => ({ id: worker.id, employeeId: worker.id, workerName: `${worker.name} ${worker.surname}`,
  workerEmail: '', role: 'worker', recordedByEmail: actor.email, recordedByName: actor.name,
  startDate: '2026-12-07', endDate: '2026-12-08', totalDays: 2, reason: 'Test izni', leaveType: 'Yıllık İzin',
  status: 'approved', rejectionReason: '', decidedBy: actor.name, decidedByEmail: actor.email,
  decidedByRole: 'foreman', decidedAt: 1000, createdAt: 1000 });
const receipt = (actor, worker) => ({ id: worker.id, employeeId: worker.id, employeeName: `${worker.name} ${worker.surname}`,
  category: 'meal', date: '04.12.2026', amount: 150, vendor: 'Test Lokantası', uploadedBy: actor.name,
  uploaderEmail: actor.email, uploaderRole: 'foreman', photoPath: '', paid: false, createdAt: 1000 });

before(async () => {
  env = await initializeTestEnvironment({ projectId,
    firestore: { host: '127.0.0.1', port: 8089, rules: readFileSync(new URL('../../firestore.rules', import.meta.url), 'utf8') } });
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async context => {
    const db = context.firestore();
    const batch = writeBatch(db);
    batch.set(doc(db, 'Santiyeler', site), { name: 'Test', creatorEmail: 'ik@example.invalid' });
    for (const actor of [...foremen, { email: 'ik@example.invalid', role: 'hr' }]) {
      batch.set(doc(db, 'Kullanicilar', actor.email), { email: actor.email, role: actor.role ?? 'foreman',
        isActive: true, workspaceId: site, approvedWorkspaceIds: site, workspaceIds: site, workspaceStatus: 'approved' });
    }
    for (const { id, ...worker } of workers) batch.set(doc(db, 'Personeller', id), worker);
    await batch.commit();
  });
});
after(async () => { if (env) await env.cleanup(); });

test('Test: all three foremen see ten own workers and can record and read leave and receipts for all thirty', async () => {
  for (const actor of foremen) {
    const db = dbFor(actor.email);
    const own = workers.filter(worker => worker.foremanEmail === actor.email);
    const result = await assertSucceeds(getDocs(query(collection(db, 'Personeller'),
      where('workspaceId', '==', site), where('foremanEmail', '==', actor.email))));
    assert.deepEqual(result.docs.map(d => d.id).sort(), own.map(w => w.id).sort());
    for (const worker of own) {
      await assertSucceeds(setDoc(leaveRef(db, worker), leave(actor, worker)));
      const data = receipt(actor, worker);
      const batch = writeBatch(db);
      batch.set(receiptRef(db, worker), data);
      batch.set(mirrorRef(db, worker), { ...data, monthFolder: 'Aralik_2026' });
      await assertSucceeds(batch.commit());
      assert.equal((await assertSucceeds(getDoc(leaveRef(db, worker)))).data().status, 'approved');
      assert.equal((await assertSucceeds(getDoc(receiptRef(db, worker)))).data().employeeId, worker.id);
      await assertSucceeds(updateDoc(leaveRef(db, worker), { endDate: '2026-12-09', totalDays: 3, decidedAt: 1001 }));
      const edit = writeBatch(db);
      edit.update(receiptRef(db, worker), { amount: 175 });
      edit.update(mirrorRef(db, worker), { amount: 175 });
      await assertSucceeds(edit.commit());
    }
    const visibleLeaves = await Promise.all(own.map(w => getDocs(query(collection(db, 'Santiyeler', site, 'Izinler'), where('employeeId', '==', w.id)))));
    assert.equal(new Set(visibleLeaves.flatMap(s => s.docs.map(d => d.id))).size, 10);
    const visibleReceipts = await Promise.all(own.map(w => getDocs(query(collection(db, 'Santiyeler', site, 'Fisler', 'meal', 'Aralik_2026'), where('employeeId', '==', w.id)))));
    assert.equal(new Set(visibleReceipts.flatMap(s => s.docs.map(d => d.id))).size, 10);
  }
  const management = dbFor('ik@example.invalid');
  assert.equal((await getDocs(collection(management, 'Santiyeler', site, 'Izinler'))).size, 30);
  assert.equal((await getDocs(collection(management, 'Santiyeler', site, 'Fisler', 'meal', 'Aralik_2026'))).size, 30);
});

test('Test: none of the three foremen can read or record another crew, approve personal leave, or mark receipts paid', async () => {
  for (const actor of foremen) {
    const db = dbFor(actor.email);
    for (const other of foremen.filter(f => f !== actor)) {
      const worker = workers.find(w => w.foremanEmail === other.email);
      await assertFails(getDoc(doc(db, 'Personeller', worker.id)));
      await assertFails(getDoc(leaveRef(db, worker)));
      await assertFails(getDoc(receiptRef(db, worker)));
      await assertFails(setDoc(leaveRef(db, { id: `forged-${worker.id}` }), leave(actor, worker)));
      await assertFails(setDoc(receiptRef(db, { id: `forged-${worker.id}` }), receipt(actor, worker)));
    }
    await assertFails(getDocs(collection(db, 'Personeller')));
    const own = workers.find(w => w.foremanEmail === actor.email);
    await assertFails(updateDoc(receiptRef(db, own), { paid: true }));
    await assertFails(setDoc(doc(db, 'Santiyeler', site, 'Izinler', `personal-${actor.email}`), {
      ...leave(actor, own), employeeId: '', workerEmail: actor.email, role: 'foreman', workerName: actor.name }));
  }
});

test('Test: reassigning one worker changes crew to 9/11/10 and revokes former edits while retaining uploader audit access', async () => {
  const worker = workers[0];
  await env.withSecurityRulesDisabled(ctx => updateDoc(doc(ctx.firestore(), 'Personeller', worker.id), { foremanEmail: foremen[1].email }));
  for (const [index, expected] of [9, 11, 10].entries()) {
    const db = dbFor(foremen[index].email);
    assert.equal((await getDocs(query(collection(db, 'Personeller'), where('workspaceId', '==', site), where('foremanEmail', '==', foremen[index].email)))).size, expected);
  }
  const former = dbFor(foremen[0].email);
  const next = dbFor(foremen[1].email);
  await assertFails(getDoc(leaveRef(former, worker)));
  // The original uploader retains read-only access to its financial submission.
  // Current-crew filtering is separately verified by ForemanScaleTest in the app.
  await assertSucceeds(getDoc(receiptRef(former, worker)));
  await assertFails(updateDoc(receiptRef(former, worker), { amount: 200 }));
  await assertFails(updateDoc(leaveRef(former, worker), { totalDays: 4 }));
  await assertSucceeds(getDoc(leaveRef(next, worker)));
  await assertSucceeds(getDoc(receiptRef(next, worker)));
});
