import { readFileSync } from 'node:fs';
import { after, before, beforeEach, test } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { doc, getDoc, serverTimestamp, setDoc, setLogLevel, updateDoc, writeBatch } from 'firebase/firestore';

setLogLevel('silent');
let env;
const account = (role, patch = {}) => ({ role, isActive: true, isAdmin: false, isPrimaryAdmin: false,
  workspaceIds: '', approvedWorkspaceIds: '', workspaceId: '', ...patch });
const profiles = {
  primary: account('engineer', { isAdmin: true, isPrimaryAdmin: true }),
  secondary: account('engineer', { isAdmin: true }),
  inactive: account('engineer', { isAdmin: true, isPrimaryAdmin: true, isActive: false }),
  pending: account(''), unknown: account('unknown'), foreman: account('foreman'), worker: account('worker'),
  engineer: account('engineer'), hr: account('hr'), manager: account('manager'), boss: account('boss'),
};
const dbFor = actor => env.authenticatedContext(`uid-${actor}`, { email: `${actor}@example.invalid` }).firestore();
const userRef = (db, actor) => doc(db, 'Kullanicilar', `${actor}@example.invalid`);
const maintenanceRef = db => doc(db, 'SistemAyarlari', 'bakimModu');
before(async () => {
  env = await initializeTestEnvironment({ projectId: 'demo-astrag-security',
    firestore: { host: '127.0.0.1', port: 8089, rules: readFileSync(new URL('../../firestore.rules', import.meta.url), 'utf8') } });
});
after(async () => { if (env) await env.cleanup(); });
beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async context => {
    const db = context.firestore(), batch = writeBatch(db);
    for (const [actor, data] of Object.entries(profiles)) batch.set(userRef(db, actor), { ...data, email: `${actor}@example.invalid` });
    batch.set(maintenanceRef(db), { aktif: false, mesaj: '', bitisZamani: 0 });
    await batch.commit();
  });
});
for (const target of ['pending', 'unknown', 'foreman', 'worker']) {
  test(`primary cannot grant administrator access to ${target}`, async () => {
    const db = dbFor('primary');
    await assertFails(updateDoc(userRef(db, target), { isAdmin: true }));
  });
}
for (const target of ['engineer', 'hr', 'manager', 'boss']) {
  test(`primary can grant administrator access to ${target} but secondary cannot`, async () => {
    const db = dbFor('primary');
    await assertFails(updateDoc(userRef(dbFor('secondary'), target), { isAdmin: true }));
    await assertSucceeds(updateDoc(userRef(db, target), { isAdmin: true }));
  });
}
test('inactive administrator cannot edit profiles or grant administrator access', async () => {
  const db = dbFor('inactive');
  await assertFails(updateDoc(userRef(db, 'boss'), { name: 'Forged' }));
  await assertFails(updateDoc(userRef(db, 'engineer'), { isAdmin: true }));
});
test('global maintenance is writable only by an active primary administrator', async () => {
  const data = { aktif: true, mesaj: 'Test bakım', bitisZamani: 0, updatedAt: serverTimestamp() };
  for (const actor of ['secondary', 'inactive', 'engineer', 'foreman', 'pending']) {
    await assertFails(updateDoc(maintenanceRef(dbFor(actor)), { ...data, updatedBy: `${actor}@example.invalid` }));
  }
  await assertSucceeds(updateDoc(maintenanceRef(dbFor('primary')), { ...data, updatedBy: 'primary@example.invalid' }));
});
test('primary cannot revoke its own admin flag and secondary cannot remove primary authority', async () => {
  await assertFails(updateDoc(userRef(dbFor('primary'), 'primary'), { isAdmin: false }));
  await assertFails(updateDoc(userRef(dbFor('secondary'), 'primary'), { isPrimaryAdmin: false }));
});

for (const role of ['boss', 'manager', 'hr', 'engineer', 'foreman']) {
  test(`inactive ${role} cannot use role-based authority or read site tasks`, async () => {
    const taskPath = ['Santiyeler', 'a', 'GorevKategorileri', 'p', 'Kategoriler', 'c', 'Aktif', 't'];
    await env.withSecurityRulesDisabled(async context => {
      const db = context.firestore();
      await setDoc(userRef(db, 'inactive'), account(role, { isActive: false, isAdmin: true,
        isPrimaryAdmin: true, approvedWorkspaceIds: 'a', workspaceIds: 'a', workspaceId: 'a' }));
      await setDoc(userRef(db, 'foreman'), account('foreman', { approvedWorkspaceIds: 'a', workspaceIds: 'a', workspaceId: 'a' }));
      await setDoc(doc(db, ...taskPath), { title: 'Test task', status: 'not_started' });
    });
    const db = dbFor('inactive');
    await assertFails(updateDoc(userRef(db, 'foreman'), { name: 'Forged' }));
    await assertFails(getDoc(doc(db, ...taskPath)));
  });
}
