import { readFileSync } from 'node:fs';
import { after, before, beforeEach, test } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { doc, setDoc, updateDoc, deleteDoc, writeBatch, setLogLevel } from 'firebase/firestore';

setLogLevel('silent');
let env;
const roles = ['boss', 'manager', 'hr', 'engineer', 'foreman'];
const matrix = { boss: ['manager', 'hr', 'engineer', 'foreman'], manager: ['hr', 'engineer', 'foreman'], hr: ['engineer', 'foreman'], engineer: ['foreman'], foreman: [] };
const dbFor = role => env.authenticatedContext(`uid-${role}`, { email: `${role}@test.com` }).firestore();
const leaveRef = db => doc(db, 'Santiyeler', 'a', 'Izinler', 'leave');
const leave = (role, patch = {}) => ({ id: 'leave', workerEmail: `${role}@test.com`, workerName: role, role, employeeId: '',
  recordedByEmail: '', recordedByName: '', status: 'pending', startDate: '2026-12-02', endDate: '2026-12-03', totalDays: 2,
  reason: 'İzin', leaveType: 'Yıllık İzin', decidedBy: '', decidedByEmail: '', decidedByRole: '', decidedAt: 0,
  rejectionReason: '', createdAt: 123, ...patch });
const decision = (role, status = 'approved', patch = {}) => ({ status, decidedBy: role, decidedByEmail: `${role}@test.com`, decidedByRole: role, decidedAt: 456, ...patch });
const seed = data => env.withSecurityRulesDisabled(ctx => setDoc(leaveRef(ctx.firestore()), data));
before(async () => {
  env = await initializeTestEnvironment({ projectId: 'demo-astrag-security',
    firestore: { host: '127.0.0.1', port: 8089, rules: readFileSync(new URL('../../firestore.rules', import.meta.url), 'utf8') }
  });
});
after(async () => { if (env) await env.cleanup(); });
beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async ctx => {
    const db = ctx.firestore();
    const batch = writeBatch(db);
    for (const role of roles) batch.set(doc(db, 'Kullanicilar', `${role}@test.com`), { role, approvedWorkspaceIds: 'a', isActive: true });
    batch.set(doc(db, 'Kullanicilar', 'engineer2@test.com'), { role: 'engineer', approvedWorkspaceIds: 'a' });
    await batch.commit();
  });
});

for (const actor of roles) for (const requester of roles) {
  test(`${actor} deciding ${requester} account leave follows the role matrix`, async () => {
    await seed(leave(requester));
    const operation = updateDoc(leaveRef(dbFor(actor)), decision(actor));
    await (matrix[actor].includes(requester) ? assertSucceeds(operation) : assertFails(operation));
  });
}
for (const actor of roles) {
  test(`${actor} can request pending leave but cannot create its own approved leave`, async () => {
    await assertFails(setDoc(leaveRef(dbFor(actor)), leave(actor, decision(actor))));
    await assertSucceeds(setDoc(leaveRef(dbFor(actor)), leave(actor)));
    await assertSucceeds(updateDoc(leaveRef(dbFor(actor)), { reason: 'Updated' }));
  });
}
test('trusted requester profile prevents forged low-rank approval', async () => {
  await seed(leave('hr', { role: 'foreman' }));
  await assertFails(updateDoc(leaveRef(dbFor('engineer')), decision('engineer')));
});
test('account leave cannot be created with a forged owner role or decision metadata', async () => {
  await assertFails(setDoc(leaveRef(dbFor('hr')), leave('hr', { role: 'foreman' })));
  await assertFails(setDoc(leaveRef(dbFor('hr')), leave('hr', { decidedByEmail: 'boss@test.com' })));
});
test('pending owner edits cannot reassign ownership, identity or forge decision details', async () => {
  await seed(leave('foreman'));
  for (const patch of [{ workerEmail: 'hr@test.com' }, { role: 'hr' }, { createdAt: 999 }, { decidedByEmail: 'manager@test.com' }, { decidedAt: 123 }]) {
    await assertFails(updateDoc(leaveRef(dbFor('foreman')), patch));
  }
});
test('approval validates decider and permits decision fields only', async () => {
  await seed(leave('foreman'));
  for (const patch of [{ decidedByEmail: 'boss@test.com' }, { decidedByRole: 'boss' }, { decidedAt: 0 }, { reason: 'Rewritten' }, { workerEmail: 'engineer@test.com' }]) {
    await assertFails(updateDoc(leaveRef(dbFor('engineer')), decision('engineer', 'approved', patch)));
  }
  await assertSucceeds(updateDoc(leaveRef(dbFor('engineer')), decision('engineer', 'rejected')));
});
test('only a superior approver can revoke an existing approval', async () => {
  await seed(leave('foreman', decision('hr')));
  await assertFails(updateDoc(leaveRef(dbFor('engineer')), decision('engineer', 'rejected')));
  await assertFails(updateDoc(leaveRef(dbFor('hr')), decision('hr', 'rejected')));
  await assertSucceeds(updateDoc(leaveRef(dbFor('manager')), decision('manager', 'rejected')));
});
test('approved leave cannot be reset or edited by its owner', async () => {
  await seed(leave('foreman', decision('engineer')));
  await assertFails(updateDoc(leaveRef(dbFor('foreman')), { status: 'pending', decidedBy: '' }));
  await assertFails(updateDoc(leaveRef(dbFor('foreman')), { reason: 'Changed after approval' }));
});
test('management cannot create or delete an upper-ranked account leave', async () => {
  await assertFails(setDoc(leaveRef(dbFor('engineer')), leave('hr', decision('engineer'))));
  await seed(leave('hr'));
  await assertFails(deleteDoc(leaveRef(dbFor('engineer'))));
});
test('authorized management can create a decision for a lower-ranked account', async () => {
  await assertSucceeds(setDoc(leaveRef(dbFor('manager')), leave('hr', decision('manager'))));
});
test('system admin status cannot bypass the leave matrix', async () => {
  await env.withSecurityRulesDisabled(ctx => updateDoc(doc(ctx.firestore(), 'Kullanicilar', 'engineer@test.com'), { isAdmin: true }));
  await seed(leave('hr'));
  await assertFails(updateDoc(leaveRef(dbFor('engineer')), decision('engineer')));
});
