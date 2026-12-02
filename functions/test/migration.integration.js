"use strict";
const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const { initializeApp, deleteApp } = require('firebase-admin/app');
const { getFirestore } = require('firebase-admin/firestore');
const { createRequire } = require('node:module');
const { resolve } = require('node:path');
const client = createRequire(resolve(__dirname, '../../tests/firebase/package.json'));
const { initializeTestEnvironment, assertSucceeds, assertFails } = client('@firebase/rules-unit-testing');
const { doc, getDoc } = client('firebase/firestore');
const { ref, uploadBytes } = client('firebase/storage');
const { migrateAccount } = require('../src/migrate');
let app, db, env;
before(async () => {
  assert.equal(process.env.FIRESTORE_EMULATOR_HOST, '127.0.0.1:8089', 'Run with the local demo emulators, never production.');
  env = await initializeTestEnvironment({ projectId: 'demo-astrag-security', firestore: { host: '127.0.0.1', port: 8089 }, storage: { host: '127.0.0.1', port: 9199 } });
  await env.clearFirestore();
  app = initializeApp({ projectId: 'demo-astrag-security' }, 'migration-integration');
  db = getFirestore(app);
});
after(async () => { await env?.cleanup(); if (app) await deleteApp(app); });

test('a real transaction migrates nested links and preserves file ownership under the deployed rule contract', async () => {
  const old = 'old-integration@test.com', next = 'new-integration@test.com';
  await db.doc(`Kullanicilar/${old}`).set({ email: old, uid: 'old-uid', role: 'foreman', workspaceId: 'a', workspaceIds: 'a', approvedWorkspaceIds: 'a', isActive: true });
  await db.doc('Santiyeler/a').set({ creatorEmail: old });
  await db.doc(`Santiyeler/a/Kullanicilar/${old}`).set({ email: old, role: 'foreman' });
  await db.doc('Personeller/employee').set({ name: 'Ali', surname: 'Test', foremanEmail: old, workspaceId: 'a', workspaceIds: ['a'] });
  const task = 'Santiyeler/a/GorevKategorileri/p/Kategoriler/c/Aktif/task';
  await db.doc(task).set({ creatorEmail: old, assigneeEmail: old, status: 'pending', activeAssigneeEmails: [old] });
  await db.doc(task + '/Mesajlar/message').set({ authorEmail: old, text: 'Preserve history', timestamp: 1 });
  const receipt = 'Santiyeler/a/Fisler/meal/TestMonth/receipt';
  await db.doc(receipt).set({ uploaderEmail: old, paid: false });
  await env.withSecurityRulesDisabled(ctx => uploadBytes(ref(ctx.storage(), receipt + '.jpg'), new Uint8Array([1]), { contentType: 'image/jpeg', customMetadata: { uploadedBy: old } }));
  await migrateAccount({ db, auth: { verifyIdToken: async () => ({ email: old, uid: 'old-uid' }) },
    caller: { uid: 'new-uid', token: { email: next, email_verified: true } }, oldIdToken: 'verified-old-session' });
  assert.equal((await db.doc('Personeller/employee').get()).get('foremanEmail'), next);
  assert.equal((await db.doc(task).get()).get('assigneeEmail'), next);
  assert.equal((await db.doc(task + '/Mesajlar/message').get()).get('authorEmail'), next);
  assert.equal((await db.doc(receipt).get()).get('uploaderEmail'), next);
  const current = env.authenticatedContext('new-uid', { email: next });
  await assertSucceeds(getDoc(doc(current.firestore(), 'Personeller/employee')));
  await assertFails(getDoc(doc(env.authenticatedContext('old-uid', { email: old }).firestore(), task)));
  await assertSucceeds(uploadBytes(ref(current.storage(), receipt + '.jpg'), new Uint8Array([2]), { contentType: 'image/jpeg', customMetadata: { uploadedBy: next } }));
});
