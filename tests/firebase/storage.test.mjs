import { readFileSync } from 'node:fs';
import { after, before, beforeEach, test } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { doc, setDoc, updateDoc, deleteDoc, serverTimestamp } from 'firebase/firestore';
import { deleteObject, getBytes, ref, uploadBytes, updateMetadata } from 'firebase/storage';
import { clearStorage } from './helpers.mjs';

const projectId = 'demo-astrag-security';
const receiptPath = 'Santiyeler/a/Fisler/meal/Aralik_2026/FIS-1.jpg';
const evidence = 'Santiyeler/a/GörevKanıtı/sorunlar/p1/c1/t1.jpg';
const chat = 'Santiyeler/a/GörevKanıtı/ilerlemeler/p1/c1/t1/123.jpg';
const legacy = 'Santiyeler/a/GörevKanıtı/c1/t1.jpg';
const bytes = new Uint8Array([1, 2, 3]);
const metadata = email => ({ contentType: 'image/jpeg', customMetadata: { uploadedBy: email } });
let env;
const ctx = email => env.authenticatedContext(`uid-${email}`, { email });
const storage = email => ctx(email).storage();
const object = (email, path = receiptPath) => ref(storage(email), path);
const upload = (email, path = receiptPath, owner = email) => uploadBytes(object(email, path), bytes, metadata(owner));
const receiptRef = db => doc(db, 'Santiyeler', 'a', 'Fisler', 'meal', 'Aralik_2026', 'FIS-1');
const admin = fn => env.withSecurityRulesDisabled(context => fn(context.firestore()));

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
    for (const role of ['boss', 'manager', 'engineer', 'foreman', 'hr', 'worker']) {
      await setDoc(doc(context.firestore(), 'Kullanicilar', `${role}@test.com`), {
        role, email: `${role}@test.com`, approvedWorkspaceIds: role === 'boss' ? '' : 'a', isActive: true
      });
    }
    await setDoc(doc(context.firestore(), 'Kullanicilar', 'foreign@test.com'), { role: 'manager', approvedWorkspaceIds: 'b' });
    await setDoc(receiptRef(context.firestore()), { uploaderEmail: 'hr@test.com', paid: false });
    for (const path of [receiptPath, evidence, chat, legacy]) {
      await uploadBytes(ref(context.storage(), path), bytes, metadata('hr@test.com'));
    }
  });
});

test('another approved member cannot replace or delete an unpaid receipt photo', async () => {
  await assertFails(upload('engineer@test.com', receiptPath, 'hr@test.com'));
  await assertFails(deleteObject(object('engineer@test.com')));
});
test('unpaid receipt uploader can retry its upload and then delete the photo before the record', async () => {
  await assertSucceeds(upload('hr@test.com'));
  await assertSucceeds(deleteObject(object('hr@test.com')));
  await assertSucceeds(deleteDoc(receiptRef(ctx('hr@test.com').firestore())));
});
test('paid receipt uploader cannot delete or replace its photo', async () => {
  await admin(db => updateDoc(receiptRef(db), { paid: true }));
  await assertFails(deleteObject(object('hr@test.com')));
  await assertFails(upload('hr@test.com'));
});
for (const role of ['boss', 'manager']) {
  test(`${role} can replace and delete a paid receipt photo`, async () => {
    await admin(db => updateDoc(receiptRef(db), { paid: true }));
    await assertSucceeds(upload(`${role}@test.com`, receiptPath, 'hr@test.com'));
    await assertSucceeds(deleteObject(object(`${role}@test.com`)));
  });
}
test('receipt owner metadata cannot be transferred by the uploader', async () => {
  await assertFails(updateMetadata(object('hr@test.com'), { customMetadata: { uploadedBy: 'engineer@test.com' } }));
});
test('receipt create requires the matching Firestore receipt and its uploader', async () => {
  await admin(db => deleteDoc(receiptRef(db)));
  await assertFails(upload('hr@test.com', receiptPath.replace('FIS-1', 'missing')));
  await assertFails(deleteObject(object('hr@test.com')));
});
test('first receipt upload works after its record is saved and rejects another uploader', async () => {
  await env.withSecurityRulesDisabled(c => deleteObject(ref(c.storage(), receiptPath)));
  await assertFails(upload('engineer@test.com'));
  await assertSucceeds(upload('hr@test.com'));
});
test('legacy receipt without owner metadata still uses the authoritative unpaid receipt owner', async () => {
  await env.withSecurityRulesDisabled(c => uploadBytes(ref(c.storage(), receiptPath), bytes, { contentType: 'image/jpeg' }));
  await assertSucceeds(upload('hr@test.com'));
});
for (const path of [evidence, chat]) {
  test(`task photo owner can retry but a non-manager cannot delete: ${path}`, async () => {
    await assertSucceeds(upload('hr@test.com', path));
    await assertFails(deleteObject(object('hr@test.com', path)));
    await assertFails(upload('hr@test.com', path, 'manager@test.com'));
  });
  for (const role of ['boss', 'manager', 'engineer', 'foreman']) {
    test(`${role} can manage task photo: ${path}`, async () => {
      await assertSucceeds(upload(`${role}@test.com`, path, 'hr@test.com'));
      await assertSucceeds(deleteObject(object(`${role}@test.com`, path)));
    });
  }
}
test('a task photo cannot be overwritten by a different ordinary member', async () => {
  await admin(db => setDoc(doc(db, 'Kullanicilar', 'hr2@test.com'), { role: 'hr', approvedWorkspaceIds: 'a' }));
  await assertFails(upload('hr2@test.com', chat, 'hr@test.com'));
  await assertFails(upload('hr2@test.com', chat));
});
test('legacy evidence remains removable only by task managers', async () => {
  await assertFails(deleteObject(object('hr@test.com', legacy)));
  await assertSucceeds(deleteObject(object('foreman@test.com', legacy)));
});
test('unrecognized workspace paths cannot bypass the narrower file rules', async () => {
  await assertFails(upload('hr@test.com', 'Santiyeler/a/arbitrary/file.jpg'));
});
test('task photo create pins upload ownership and preserves size and MIME limits', async () => {
  const path = chat.replace('123', '456');
  await assertFails(upload('hr@test.com', path, 'engineer@test.com'));
  await assertSucceeds(upload('hr@test.com', path));
  await assertFails(uploadBytes(object('hr@test.com', path), bytes, { ...metadata('hr@test.com'), contentType: 'text/html' }));
  await assertFails(uploadBytes(object('hr@test.com', path), new Uint8Array(10 * 1024 * 1024), metadata('hr@test.com')));
});
test('outsiders and legacy worker accounts cannot read or modify site photos', async () => {
  for (const email of ['foreign@test.com', 'worker@test.com']) {
    await assertFails(getBytes(object(email)));
    await assertFails(upload(email));
    await assertFails(deleteObject(object(email)));
  }
});
test('receipt relocation copies first, cleans old photo while its receipt still exists, then deletes source', async () => {
  const nextPath = receiptPath.replace('Aralik_2026', 'Ocak_2027');
  const db = ctx('hr@test.com').firestore();
  const nextReceipt = doc(db, 'Santiyeler', 'a', 'Fisler', 'meal', 'Ocak_2027', 'FIS-1');
  await assertSucceeds(setDoc(nextReceipt, { uploaderEmail: 'hr@test.com', paid: false }));
  await assertSucceeds(upload('hr@test.com', nextPath));
  await assertSucceeds(updateDoc(nextReceipt, { photoPath: nextPath }));
  await assertSucceeds(deleteObject(object('hr@test.com')));
  await assertSucceeds(deleteDoc(receiptRef(db)));
});

const registerIphone = async () => {
  const email = 'hr@test.com';
  await assertSucceeds(setDoc(doc(ctx(email).firestore(), 'PushCihazlari', '12345678-1234-1234-1234-123456789abc'), {
    email, uid: `uid-${email}`, token: 'ios-fcm-token', enabled: true, platform: 'ios', updatedAt: serverTimestamp()
  }));
};

test('iOS photo uploads use the same site, ownership and image MIME rules', async () => {
  await registerIphone();
  for (const contentType of ['image/jpeg', 'image/heic']) {
    const path = chat.replace('123.jpg', `${contentType.split('/')[1]}.jpg`);
    await assertSucceeds(uploadBytes(object('hr@test.com', path), bytes, { ...metadata('hr@test.com'), contentType }));
    await assertFails(uploadBytes(object('hr@test.com', path), bytes, { ...metadata('engineer@test.com'), contentType }));
  }
  await assertFails(uploadBytes(object('hr@test.com', chat.replace('/a/', '/b/')), bytes, metadata('hr@test.com')));
  await assertFails(uploadBytes(object('hr@test.com', chat), bytes, { ...metadata('hr@test.com'), contentType: 'application/octet-stream' }));
});

test('an iOS registration does not allow images in immutable personnel PDF storage', async () => {
  await registerIphone();
  await admin(db => setDoc(doc(db, 'Personeller', 'iosEmployee'), { workspaceId: 'a', archived: false }));
  const path = 'Personeller/iosEmployee/Belgeler/document.pdf';
  await assertFails(uploadBytes(object('hr@test.com', path), bytes, { contentType: 'image/heic' }));
  await assertSucceeds(uploadBytes(object('hr@test.com', path), bytes, { contentType: 'application/pdf' }));
  await assertFails(uploadBytes(object('hr@test.com', path), bytes, { contentType: 'application/pdf' }));
  await assertFails(deleteObject(object('hr@test.com', path)));
});

test('a verified account migration preserves access to its old upload ownership without letting another member claim it', async () => {
  await admin(db => updateDoc(doc(db, 'Kullanicilar', 'hr@test.com'), { previousEmails: ['old@test.com'] }));
  await admin(db => setDoc(doc(db, 'UploadIdentities', 'uid-hr@test.com'), { email: 'hr@test.com', previousEmails: ['old@test.com'] }));
  await env.withSecurityRulesDisabled(c => uploadBytes(ref(c.storage(), chat), bytes, metadata('old@test.com')));
  await assertFails(upload('engineer@test.com', chat));
  await assertSucceeds(upload('hr@test.com', chat));
  await assertFails(upload('hr@test.com', chat, 'unrelated@test.com'));
  await assertFails(upload('old@test.com', chat));
});

test('old public profile fields cannot confer ownership over another users task photo', async () => {
  await admin(db => updateDoc(doc(db, 'Kullanicilar', 'hr@test.com'), { previousEmails: ['victim@test.com'] }));
  await env.withSecurityRulesDisabled(c => uploadBytes(ref(c.storage(), chat), bytes, metadata('victim@test.com')));
  await assertFails(upload('hr@test.com', chat));
  await assertFails(setDoc(doc(ctx('hr@test.com').firestore(), 'UploadIdentities', 'uid-hr@test.com'), { email: 'hr@test.com', previousEmails: ['victim@test.com'] }));
});
