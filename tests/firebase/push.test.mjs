import { readFileSync } from 'node:fs';
import { before, beforeEach, after, test } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { collection, doc, getDoc, getDocs, setDoc, updateDoc, deleteDoc, serverTimestamp, setLogLevel } from 'firebase/firestore';
setLogLevel('silent');
let env;
const installation = '12345678-1234-1234-1234-123456789abc';
const context = (email, uid = `uid-${email}`) => env.authenticatedContext(uid, { email, email_verified: true });
const device = db => doc(db, 'PushCihazlari', installation);
const payload = (email, patch = {}) => ({ email, uid: `uid-${email}`, token: 'private-device-token', enabled: true, platform: 'android', updatedAt: serverTimestamp(), ...patch });
before(async () => { env = await initializeTestEnvironment({ projectId: 'demo-astrag-security', firestore: { host: '127.0.0.1', port: 8089, rules: readFileSync(new URL('../../firestore.rules', import.meta.url), 'utf8') } }); });
after(async () => { await env?.cleanup(); });
beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async ctx => {
    for (const [email, role, active] of [['first@test.com', 'foreman', true], ['second@test.com', 'engineer', true], ['worker@test.com', 'worker', true], ['inactive@test.com', 'manager', false]]) {
      await setDoc(doc(ctx.firestore(), 'Kullanicilar', email), { email, role, isActive: active, approvedWorkspaceIds: 'a' });
    }
  });
});
test('device tokens are private to the signed-in installation owner', async () => {
  const first = context('first@test.com').firestore();
  await assertSucceeds(setDoc(device(first), payload('first@test.com')));
  await assertSucceeds(getDoc(device(first)));
  await assertFails(getDoc(device(context('second@test.com').firestore())));
  await assertFails(getDocs(collection(context('second@test.com').firestore(), 'PushCihazlari')));
  await assertFails(getDoc(device(env.unauthenticatedContext().firestore())));
  await assertSucceeds(deleteDoc(device(first)));
});
test('device binding cannot impersonate another account or use client timestamps', async () => {
  const first = context('first@test.com').firestore();
  for (const patch of [{ email: 'second@test.com' }, { uid: 'uid-second@test.com' }, { updatedAt: 123 }, { platform: 'web' }, { enabled: 'yes' }, { token: '' }, { role: 'boss' }]) await assertFails(setDoc(device(first), payload('first@test.com', patch)));
});

test('iOS installations can register and refresh their FCM token', async () => {
  const first = context('first@test.com').firestore();
  await assertSucceeds(setDoc(device(first), payload('first@test.com', { platform: 'ios' })));
  await assertSucceeds(updateDoc(device(first), { token: 'refreshed-ios-fcm-token', updatedAt: serverTimestamp() }));
  await assertSucceeds(updateDoc(device(first), { enabled: false, updatedAt: serverTimestamp() }));
  await assertFails(getDoc(device(context('second@test.com').firestore())));
  await assertSucceeds(deleteDoc(device(first)));
});

test('iOS registrations preserve account, timestamp, token and active-role checks', async () => {
  const first = context('first@test.com').firestore();
  for (const patch of [{ email: 'second@test.com' }, { uid: 'uid-second@test.com' }, { updatedAt: 123 }, { token: '' }, { token: 'x'.repeat(4097) }]) {
    await assertFails(setDoc(device(first), payload('first@test.com', { platform: 'ios', ...patch })));
  }
  for (const email of ['worker@test.com', 'inactive@test.com', 'missing@test.com']) {
    await assertFails(setDoc(device(context(email).firestore()), payload(email, { platform: 'ios' })));
  }
});
for (const email of ['worker@test.com', 'inactive@test.com', 'missing@test.com']) test(`${email} cannot register push devices`, async () => {
  await assertFails(setDoc(device(context(email).firestore()), payload(email)));
});
test('switching an installation to another authenticated user removes the old binding', async () => {
  const first = context('first@test.com').firestore();
  const second = context('second@test.com').firestore();
  await assertSucceeds(setDoc(device(first), payload('first@test.com')));
  await assertSucceeds(setDoc(device(second), payload('second@test.com')));
  await assertFails(getDoc(device(first)));
  await assertFails(deleteDoc(device(first)));
  await assertSucceeds(getDoc(device(second)));
  await assertSucceeds(updateDoc(device(second), { enabled: false, updatedAt: serverTimestamp() }));
});
test('delivery ledger is server-only', async () => {
  const db = context('first@test.com').firestore();
  await assertFails(setDoc(doc(db, 'PushDeliveryLog', 'forged'), { state: 'sent' }));
  await assertFails(getDoc(doc(db, 'PushDeliveryLog', 'forged')));
  await assertFails(setDoc(doc(db, 'PushPending', 'forged'), { recipient: 'first@test.com' }));
  await assertFails(getDoc(doc(db, 'PushPending', 'forged')));
});
