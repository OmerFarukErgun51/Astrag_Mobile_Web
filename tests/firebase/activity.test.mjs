import { readFileSync } from 'node:fs';
import { after, before, beforeEach, test } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { doc, setDoc, setLogLevel } from 'firebase/firestore';

setLogLevel('silent');
let env;
before(async () => {
  env = await initializeTestEnvironment({ projectId: 'demo-astrag-security',
    firestore: { host: '127.0.0.1', port: 8089, rules: readFileSync(new URL('../../firestore.rules', import.meta.url), 'utf8') }
  });
});
after(async () => { if (env) await env.cleanup(); });
beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async ctx => {
    await setDoc(doc(ctx.firestore(), 'Kullanicilar', 'foreman@test.com'), {
      email: 'foreman@test.com', role: 'foreman', approvedWorkspaceIds: 'a'
    });
  });
});
const create = (actorEmail, tokenEmail = 'foreman@test.com') => setDoc(
  doc(env.authenticatedContext('foreman', { email: tokenEmail }).firestore(), 'Santiyeler', 'a', 'CanliAkis', 'event'),
  { id: 'event', actorEmail, kind: 'task', message: 'Görev açıldı', timeMillis: 1, dayKey: '2026-12-02', stamp: '', targetEmail: '' }
);
test('activity cannot impersonate another member', async () => { await assertFails(create('engineer@test.com')); });
test('activity accepts the authenticated actor including normalized token email', async () => {
  await assertSucceeds(create('foreman@test.com', 'FOREMAN@test.com'));
});
test('activity rejects a missing actor', async () => {
  const db = env.authenticatedContext('foreman', { email: 'foreman@test.com' }).firestore();
  await assertFails(setDoc(doc(db, 'Santiyeler', 'a', 'CanliAkis', 'event'), { title: 'No actor' }));
});
