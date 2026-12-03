import { readFileSync } from 'node:fs';
import { after, before, beforeEach, test } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { doc, getDoc, runTransaction, setDoc, setLogLevel, updateDoc, writeBatch } from 'firebase/firestore';

setLogLevel('silent');
const projectId = 'demo-astrag-security';
let env;

function profile(email, role = '', approved = '', active = '') {
  return {
    uid: `uid-${email}`, email, name: 'Test', surname: 'User', role,
    isAdmin: false, isPrimaryAdmin: false, primaryAdminSince: 0,
    workspaceIds: approved, approvedWorkspaceIds: approved, workspaceId: active,
    status: active ? 'approved' : 'pending', bannedWorkspaces: {},
    workspaceJoinedAt: {}, approvedByEmail: {}, pendingSinceMillis: {}
  };
}

const fixtures = {
  'member@test.com': profile('member@test.com', 'foreman', 'a', 'a'),
  'foreman@test.com': profile('foreman@test.com', 'foreman', 'a', 'a'),
  'engineer@test.com': profile('engineer@test.com', 'engineer', 'a', 'a'),
  'manager@test.com': profile('manager@test.com', 'manager', 'a', 'a'),
  'other-manager@test.com': profile('other-manager@test.com', 'manager', 'b', 'b'),
  'hr@test.com': profile('hr@test.com', 'hr', 'a', 'a'),
  'boss@test.com': profile('boss@test.com', 'boss'),
  'admin@test.com': { ...profile('admin@test.com', 'engineer'), isAdmin: true, isPrimaryAdmin: true },
  'pending@test.com': { ...profile('pending@test.com'), workspaceId: 'a', workspaceIds: 'a' },
  'foreign@test.com': { ...profile('foreign@test.com'), workspaceId: 'b', workspaceIds: 'b' }
};

const userRef = (db, email) => doc(db, 'Kullanicilar', email);
const mirrorRef = (db, ws, email) => doc(db, 'Santiyeler', ws, 'Kullanicilar', email);
const dbFor = email => env.authenticatedContext(`uid-${email}`, { email, email_verified: true }).firestore();

before(async () => {
  env = await initializeTestEnvironment({
    projectId,
    firestore: { host: '127.0.0.1', port: 8089, rules: readFileSync(new URL('../../firestore.rules', import.meta.url), 'utf8') }
  });
});
after(async () => { if (env) await env.cleanup(); });
beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async context => {
    const db = context.firestore();
    const batch = writeBatch(db);
    for (const [email, data] of Object.entries(fixtures)) batch.set(userRef(db, email), data);
    batch.set(doc(db, 'Santiyeler', 'a'), { creatorEmail: 'manager@test.com', name: 'A' });
    batch.set(doc(db, 'Santiyeler', 'b'), { creatorEmail: 'other-manager@test.com', name: 'B' });
    batch.set(doc(db, 'Santiyeler', 'new'), { creatorEmail: 'manager@test.com', name: 'New' });
    batch.set(doc(db, 'Santiyeler', 'b', 'Izinler', 'private'), { workerEmail: 'someone@test.com', status: 'pending' });
    for (const ws of ['a', 'b']) batch.set(doc(db, 'Santiyeler', ws, 'Izinler', 'ownMember'), { workerEmail: 'member@test.com', status: 'pending' });
    batch.set(mirrorRef(db, 'a', 'pending@test.com'), fixtures['pending@test.com']);
    await batch.commit();
  });
});

test('new account can register with no approved memberships', async () => {
  const email = 'new@test.com';
  await assertSucceeds(setDoc(userRef(dbFor(email), email), profile(email)));
});

test('new iOS account can complete its profile and atomically submit a pending site membership', async () => {
  const email = 'ios-new@test.com';
  const db = dbFor(email);
  await assertSucceeds(setDoc(userRef(db, email), { ...profile(email), shortId: 'ABC123', createdAt: 100 }));
  // Profile completion preserves the identity and registration timestamp.
  await assertSucceeds(updateDoc(userRef(db, email), { name: 'Yeni', surname: 'Kişi', phone: '05551234567', adSoyad: 'Yeni Kişi' }));
  await assertSucceeds(runTransaction(db, async tx => {
    const before = (await tx.get(userRef(db, email))).data();
    const membership = { workspaceId: 'a', workspaceIds: 'a', approvedWorkspaceIds: '', status: 'pending', pendingSinceMillis: { a: 123 } };
    tx.update(userRef(db, email), membership);
    tx.set(mirrorRef(db, 'a', email), { ...before, ...membership });
  }));
  const global = (await getDoc(userRef(db, email))).data();
  // Pending applicants may write their own consistent mirror, but cannot read site membership data yet.
  await assertFails(getDoc(mirrorRef(db, 'a', email)));
  let mirror;
  await env.withSecurityRulesDisabled(async context => {
    mirror = (await getDoc(mirrorRef(context.firestore(), 'a', email))).data();
  });
  if (global.pendingSinceMillis.a !== 123 || mirror.pendingSinceMillis.a !== 123 || global.createdAt !== 100 || global.role !== '') {
    throw new Error('Pending membership must preserve identity and match its site mirror');
  }
  await assertFails(getDoc(doc(db, 'Santiyeler', 'a', 'Izinler', 'private')));
});

test('the old iOS active-site-only update is rejected rather than granting an incomplete membership', async () => {
  const email = 'ios-new@test.com';
  const db = dbFor(email);
  await assertSucceeds(setDoc(userRef(db, email), profile(email)));
  await assertFails(updateDoc(userRef(db, email), { workspaceId: 'a', status: 'pending' }));
});

test('a rejected mirror write rolls back the new iOS site application', async () => {
  const email = 'ios-new@test.com';
  const db = dbFor(email);
  await assertSucceeds(setDoc(userRef(db, email), profile(email)));
  await assertFails(runTransaction(db, async tx => {
    const before = (await tx.get(userRef(db, email))).data();
    const membership = { workspaceId: 'a', workspaceIds: 'a', status: 'pending', pendingSinceMillis: { a: 123 } };
    tx.update(userRef(db, email), membership);
    tx.set(mirrorRef(db, 'a', email), { ...before, ...membership, role: 'boss' });
  }));
  if ((await getDoc(userRef(db, email))).data().workspaceId !== '') throw new Error('Failed application was partially saved');
});

for (const patch of [
  { approvedWorkspaceIds: 'b' }, { workspaceIds: 'b', workspaceId: 'b', status: 'approved' },
  { isAdmin: true }, { isPrimaryAdmin: true }, { primaryAdminSince: 123 },
  { role: 'boss' }, { bannedWorkspaces: { a: 'forged' } }, { previousEmails: ['other@test.com'] },
  { approvedByEmail: { a: 'manager@test.com' } }, { workspaceJoinedAt: { a: 1 } }
]) {
  test(`registration rejects protected fields ${JSON.stringify(patch)}`, async () => {
    const email = 'new@test.com';
    await assertFails(setDoc(userRef(dbFor(email), email), { ...profile(email), ...patch }));
  });
}

test('verified previous emails are server-only and survive ordinary merged profile edits', async () => {
  const db = dbFor('member@test.com');
  await env.withSecurityRulesDisabled(ctx => updateDoc(userRef(ctx.firestore(), 'member@test.com'), { previousEmails: ['old@test.com'] }));
  await assertSucceeds(setDoc(userRef(db, 'member@test.com'), { name: 'Updated' }, { merge: true }));
  await assertFails(updateDoc(userRef(db, 'member@test.com'), { previousEmails: ['victim@test.com'] }));
  await assertFails(updateDoc(userRef(dbFor('admin@test.com'), 'member@test.com'), { previousEmails: ['victim@test.com'] }));
});

for (const email of ['member@test.com', 'foreman@test.com', 'hr@test.com', 'manager@test.com']) {
  test(`${email} cannot approve itself in another manager's workspace`, async () => {
    const db = dbFor(email);
    await assertFails(updateDoc(userRef(db, email), {
      approvedWorkspaceIds: 'a,b', workspaceIds: 'a,b', workspaceId: 'b', status: 'approved'
    }));
    await assertFails(getDoc(doc(db, 'Santiyeler', 'b', 'Izinler', 'private')));
  });
}

test('pending user cannot approve its own pending application', async () => {
  const db = dbFor('pending@test.com');
  await assertFails(updateDoc(userRef(db, 'pending@test.com'), { approvedWorkspaceIds: 'a', status: 'approved' }));
});

test('allowed profile edit and FCM token sync preserve memberships', async () => {
  const db = dbFor('member@test.com');
  await assertSucceeds(updateDoc(userRef(db, 'member@test.com'), { name: 'Updated', phone: '123', fcmToken: 'token', fcmUpdatedAt: 123 }));
});

for (const patch of [
  { role: 'manager' }, { isAdmin: true }, { isPrimaryAdmin: true },
  { primaryAdminSince: 999 }, { uid: 'other-uid' }, { email: 'boss@test.com' },
  { bannedWorkspaces: {} }, { approvedByEmail: { a: 'forged@test.com' } },
  { workspaceJoinedAt: { a: 1 } }, { unknownFuturePrivilege: true }
]) {
  test(`self edit rejects protected fields ${JSON.stringify(patch)}`, async () => {
    await env.withSecurityRulesDisabled(context => updateDoc(userRef(context.firestore(), 'member@test.com'), { bannedWorkspaces: { b: 'removed' } }));
    await assertFails(updateDoc(userRef(dbFor('member@test.com'), 'member@test.com'), patch));
  });
}

test('pending join writes global and mirror atomically without granting access', async () => {
  const email = 'member@test.com';
  const db = dbFor(email);
  const data = { ...fixtures[email], workspaceIds: 'a,b', workspaceId: 'b', status: 'pending', pendingSinceMillis: { b: 123 } };
  const batch = writeBatch(db);
  batch.update(userRef(db, email), { workspaceIds: 'a,b', workspaceId: 'b', status: 'pending', pendingSinceMillis: { b: 123 } });
  batch.set(mirrorRef(db, 'b', email), data);
  await assertSucceeds(batch.commit());
  await assertFails(getDoc(doc(db, 'Santiyeler', 'b', 'Izinler', 'private')));
});

test('switching to an already approved workspace remains allowed', async () => {
  const email = 'member@test.com';
  const data = { ...fixtures[email], approvedWorkspaceIds: 'a,b', workspaceIds: 'a,b' };
  await env.withSecurityRulesDisabled(context => setDoc(userRef(context.firestore(), email), data));
  const db = dbFor(email);
  const batch = writeBatch(db);
  batch.update(userRef(db, email), { workspaceId: 'b', status: 'approved' });
  batch.set(mirrorRef(db, 'b', email), { ...data, workspaceId: 'b' });
  await assertSucceeds(batch.commit());
  await assertSucceeds(getDoc(doc(db, 'Santiyeler', 'b', 'Izinler', 'ownMember')));
  await assertFails(getDoc(doc(db, 'Santiyeler', 'b', 'Izinler', 'private')));
});

test('self mirror cannot grant a membership or a different role', async () => {
  const email = 'member@test.com';
  const db = dbFor(email);
  await assertFails(setDoc(mirrorRef(db, 'b', email), { ...fixtures[email], workspaceId: 'b', status: 'approved', approvedWorkspaceIds: 'a,b' }));
  await assertFails(setDoc(mirrorRef(db, 'a', email), { ...fixtures[email], role: 'boss' }));
});

test('global and mirror self-approval fails as one atomic operation', async () => {
  const email = 'pending@test.com';
  const db = dbFor(email);
  const batch = writeBatch(db);
  batch.update(userRef(db, email), { approvedWorkspaceIds: 'a', status: 'approved' });
  batch.set(mirrorRef(db, 'a', email), { ...fixtures[email], approvedWorkspaceIds: 'a', status: 'approved' });
  await assertFails(batch.commit());
});

for (const actor of ['engineer@test.com', 'manager@test.com', 'admin@test.com']) {
  test(`${actor} can approve a lower-ranked pending member in its scope`, async () => {
    const email = 'pending@test.com';
    const db = dbFor(actor);
    const batch = writeBatch(db);
    batch.update(userRef(db, email), { role: 'foreman', status: 'approved', approvedWorkspaceIds: 'a', approvedByEmail: { a: actor } });
    // Android approveUser copies the pre-transaction profile into the mirror.
    batch.set(mirrorRef(db, 'a', email), { ...fixtures[email], role: 'foreman', status: 'approved', approvedByEmail: { a: actor } });
    await assertSucceeds(batch.commit());
  });
}

test('foreman cannot approve another user through the global identity', async () => {
  const db = dbFor('foreman@test.com');
  await assertFails(updateDoc(userRef(db, 'pending@test.com'), { role: 'foreman', status: 'approved', approvedWorkspaceIds: 'a' }));
});

test('manager cannot approve a pending member in a foreign workspace', async () => {
  const db = dbFor('manager@test.com');
  await assertFails(updateDoc(userRef(db, 'foreign@test.com'), { role: 'foreman', status: 'approved', approvedWorkspaceIds: 'b' }));
  await assertFails(setDoc(mirrorRef(db, 'b', 'foreign@test.com'), { ...fixtures['foreign@test.com'], role: 'foreman', status: 'approved' }));
});

test('creator can join its new workspace and write its own approved mirror', async () => {
  const email = 'manager@test.com';
  const db = dbFor(email);
  const data = { ...fixtures[email], workspaceId: 'new', workspaceIds: 'a,new', approvedWorkspaceIds: 'a,new', workspaceJoinedAt: { new: 123 } };
  const batch = writeBatch(db);
  batch.update(userRef(db, email), data);
  batch.set(mirrorRef(db, 'new', email), data);
  await assertSucceeds(batch.commit());
});

test('workspace ownership cannot be rewritten to bypass approval', async () => {
  const db = dbFor('manager@test.com');
  await assertFails(updateDoc(doc(db, 'Santiyeler', 'b'), { creatorEmail: 'manager@test.com' }));
  await assertFails(setDoc(doc(db, 'Santiyeler', 'forged-owner'), { creatorEmail: 'boss@test.com', name: 'Forged' }));
});

test('new workspace creation with the actual creator remains allowed', async () => {
  const db = dbFor('manager@test.com');
  await assertSucceeds(setDoc(doc(db, 'Santiyeler', 'brand-new'), { creatorEmail: 'manager@test.com', name: 'New' }));
});

test('manager can assign HR membership to the workspace it created', async () => {
  const email = 'hr@test.com';
  const db = dbFor('manager@test.com');
  const data = { ...fixtures[email], workspaceId: 'new', workspaceIds: 'a,new', approvedWorkspaceIds: 'a,new' };
  const batch = writeBatch(db);
  batch.update(userRef(db, email), data);
  batch.set(mirrorRef(db, 'new', email), data);
  await assertSucceeds(batch.commit());
});

test('signed-out clients cannot register or join', async () => {
  const db = env.unauthenticatedContext().firestore();
  await assertFails(setDoc(userRef(db, 'new@test.com'), profile('new@test.com')));
});

for (const patch of [
  { isAdmin: true }, { isPrimaryAdmin: true }, { uid: 'forged' },
  { primaryAdminSince: 123 }, { bannedWorkspaces: { b: 'forged' } },
  { approvedByEmail: { a: 'forged' } }, { workspaceJoinedAt: { a: 1 } },
  { pendingSinceMillis: { a: 1 } }, { email: 'boss@test.com' }
]) {
  test(`self mirror rejects forged identity or membership metadata ${JSON.stringify(patch)}`, async () => {
    const email = 'member@test.com';
    await assertFails(setDoc(mirrorRef(dbFor(email), 'a', email), { ...fixtures[email], ...patch }));
  });
}

test('a revoked creator cannot bootstrap its membership a second time', async () => {
  const email = 'manager@test.com';
  const old = { ...fixtures[email], workspaceJoinedAt: { new: 100 } };
  await env.withSecurityRulesDisabled(context => setDoc(userRef(context.firestore(), email), old));
  await assertFails(updateDoc(userRef(dbFor(email), email), {
    workspaceId: 'new', workspaceIds: 'a,new', approvedWorkspaceIds: 'a,new', status: 'approved'
  }));
});

test('a banned creator cannot bootstrap itself or grant someone else access', async () => {
  const email = 'manager@test.com';
  await env.withSecurityRulesDisabled(context => updateDoc(userRef(context.firestore(), email), { bannedWorkspaces: { new: 'removed' } }));
  const db = dbFor(email);
  await assertFails(updateDoc(userRef(db, email), {
    workspaceId: 'new', workspaceIds: 'a,new', approvedWorkspaceIds: 'a,new', status: 'approved'
  }));
  await assertFails(updateDoc(userRef(db, 'pending@test.com'), {
    workspaceId: 'new', workspaceIds: 'a,new', approvedWorkspaceIds: 'new', status: 'approved'
  }));
});

test('director can switch into any workspace without a separate approval', async () => {
  const email = 'boss@test.com';
  const db = dbFor(email);
  const data = { ...fixtures[email], workspaceId: 'b', workspaceIds: 'b', approvedWorkspaceIds: 'b', status: 'approved', workspaceJoinedAt: { b: 123 } };
  const batch = writeBatch(db);
  batch.update(userRef(db, email), data);
  batch.set(mirrorRef(db, 'b', email), data);
  await assertSucceeds(batch.commit());
});

test('self can drop a membership without granting a replacement', async () => {
  const email = 'member@test.com';
  await assertSucceeds(updateDoc(userRef(dbFor(email), email), { workspaceIds: '', approvedWorkspaceIds: '', workspaceId: '', status: '' }));
});

test('approved workspace access is available before and after a profile-only edit', async () => {
  const email = 'member@test.com';
  const db = dbFor(email);
  await assertSucceeds(getDoc(doc(db, 'Santiyeler', 'a', 'Izinler', 'ownMember')));
  await assertSucceeds(updateDoc(userRef(db, email), { phone: '456' }));
  await assertSucceeds(getDoc(doc(db, 'Santiyeler', 'a', 'Izinler', 'ownMember')));
});

test('changing only the active workspace cannot bypass approval', async () => {
  const email = 'member@test.com';
  await assertFails(updateDoc(userRef(dbFor(email), email), { workspaceId: 'b', workspaceIds: 'a,b', status: 'approved' }));
});

test('existing pending mirror cannot be promoted without the global approval', async () => {
  const email = 'pending@test.com';
  await assertFails(updateDoc(mirrorRef(dbFor(email), 'a', email), { status: 'approved', approvedWorkspaceIds: 'a' }));
});

test('creator cannot rewrite ownership even in a workspace it already manages', async () => {
  const db = dbFor('manager@test.com');
  await assertFails(updateDoc(doc(db, 'Santiyeler', 'a'), { creatorEmail: 'someone-else@test.com' }));
  await assertSucceeds(updateDoc(doc(db, 'Santiyeler', 'a'), { name: 'Renamed' }));
});

test('a scoped manager can revoke a lower-ranked member', async () => {
  const db = dbFor('manager@test.com');
  await assertSucceeds(updateDoc(userRef(db, 'member@test.com'), {
    workspaceId: '', workspaceIds: '', approvedWorkspaceIds: '', status: '', bannedWorkspaces: { a: 'removed' }
  }));
});

test('a foreign manager cannot revoke another workspace membership', async () => {
  const db = dbFor('other-manager@test.com');
  await assertFails(updateDoc(userRef(db, 'member@test.com'), {
    workspaceId: '', workspaceIds: '', approvedWorkspaceIds: '', status: ''
  }));
});

test('a scoped authority cannot add a second foreign workspace in the same write', async () => {
  const db = dbFor('manager@test.com');
  await assertFails(updateDoc(userRef(db, 'pending@test.com'), {
    role: 'foreman', status: 'approved', workspaceIds: 'a,b', approvedWorkspaceIds: 'a,b'
  }));
});
