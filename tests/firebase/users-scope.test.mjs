import { readFileSync } from 'node:fs';
import { after, before, beforeEach, test } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { doc, setDoc, updateDoc, deleteDoc, writeBatch, setLogLevel } from 'firebase/firestore';

setLogLevel('silent');
let env;
const profile = (role, sites, extra = {}) => ({ role, workspaceIds: sites, approvedWorkspaceIds: sites,
  workspaceId: sites.split(',')[0], isAdmin: false, isPrimaryAdmin: false, ...extra });
const user = (db, email) => doc(db, 'Kullanicilar', email);
const dbFor = email => env.authenticatedContext(`uid-${email}`, { email }).firestore();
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
    for (const role of ['manager', 'hr', 'engineer']) batch.set(user(db, `${role}@test.com`), profile(role, 'a'));
    batch.set(user(db, 'boss@test.com'), profile('boss', ''));
    batch.set(user(db, 'admin@test.com'), profile('engineer', '', { isAdmin: true }));
    batch.set(user(db, 'local@test.com'), profile('foreman', 'a'));
    batch.set(user(db, 'foreign@test.com'), profile('foreman', 'b'));
    batch.set(user(db, 'shared@test.com'), profile('foreman', 'a,b'));
    batch.set(user(db, 'pending@test.com'), profile('', '', { workspaceId: 'b', workspaceIds: 'b' }));
    await batch.commit();
  });
});

for (const actor of ['manager', 'hr', 'engineer']) {
  test(`${actor} cannot edit or delete a global profile from another site`, async () => {
    const db = dbFor(`${actor}@test.com`);
    await assertFails(updateDoc(user(db, 'foreign@test.com'), { name: 'Forged' }));
    await assertFails(updateDoc(user(db, 'foreign@test.com'), { role: '' }));
    await assertFails(deleteDoc(user(db, 'foreign@test.com')));
  });
  test(`${actor} can edit and delete a lower-ranked profile entirely within its sites`, async () => {
    const db = dbFor(`${actor}@test.com`);
    await assertSucceeds(updateDoc(user(db, 'local@test.com'), { name: 'Updated' }));
    await assertSucceeds(deleteDoc(user(db, 'local@test.com')));
  });
}
test('sharing just one site does not grant authority over a multi-site global identity', async () => {
  const db = dbFor('manager@test.com');
  await assertFails(updateDoc(user(db, 'shared@test.com'), { role: 'engineer' }));
  await assertFails(deleteDoc(user(db, 'shared@test.com')));
});

test('site managers can revoke just their own membership without editing another site', async () => {
  const db = dbFor('manager@test.com');
  await assertSucceeds(updateDoc(user(db, 'shared@test.com'), {
    workspaceIds: 'b', approvedWorkspaceIds: 'b', workspaceId: 'b', status: 'approved', 'bannedWorkspaces.a': 'Removed'
  }));
});

test('a site revocation cannot change another site ban, role or unrelated profile fields', async () => {
  const db = dbFor('manager@test.com');
  const revoke = { workspaceIds: 'b', approvedWorkspaceIds: 'b', workspaceId: 'b', status: 'approved' };
  for (const extra of [{ 'bannedWorkspaces.b': 'Forged' }, { role: '' }, { name: 'Forged' }]) {
    await assertFails(updateDoc(user(db, 'shared@test.com'), { ...revoke, ...extra }));
  }
});
test('a manager authorized in every target site can manage shared identities', async () => {
  await env.withSecurityRulesDisabled(ctx => updateDoc(user(ctx.firestore(), 'manager@test.com'), profile('manager', 'a,b')));
  const db = dbFor('manager@test.com');
  await assertSucceeds(updateDoc(user(db, 'shared@test.com'), { name: 'Shared' }));
  await assertSucceeds(deleteDoc(user(db, 'shared@test.com')));
});
test('pending foreign applicants cannot be edited without approval list changes', async () => {
  await assertFails(updateDoc(user(dbFor('manager@test.com'), 'pending@test.com'), { role: 'foreman' }));
});
test('an update cannot relocate a global identity into an unmanaged site', async () => {
  await assertFails(updateDoc(user(dbFor('manager@test.com'), 'local@test.com'), { workspaceId: 'b', workspaceIds: 'a,b' }));
});
for (const actor of ['boss', 'admin']) {
  test(`${actor} retains explicit global identity management`, async () => {
    const db = dbFor(`${actor}@test.com`);
    await assertSucceeds(updateDoc(user(db, 'foreign@test.com'), { name: 'Updated' }));
    await assertSucceeds(deleteDoc(user(db, 'foreign@test.com')));
  });
}
