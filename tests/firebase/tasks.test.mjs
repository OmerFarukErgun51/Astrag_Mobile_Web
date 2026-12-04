import { readFileSync } from 'node:fs';
import assert from 'node:assert/strict';
import { after, before, beforeEach, test } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { collection, deleteDoc, doc, getDoc, getDocs, runTransaction, serverTimestamp, setDoc, setLogLevel, updateDoc, writeBatch } from 'firebase/firestore';

setLogLevel('silent');
const projectId = 'demo-astrag-security';
let env;

function profile(email, role) {
  return {
    uid: `uid-${email}`, email, name: 'Test', surname: 'User', role,
    isAdmin: false, isPrimaryAdmin: false, primaryAdminSince: 0,
    workspaceIds: 'a', approvedWorkspaceIds: 'a', workspaceId: 'a', status: 'approved',
    bannedWorkspaces: {}, workspaceJoinedAt: {}, approvedByEmail: {}, pendingSinceMillis: {}
  };
}

const users = {
  'foreman@test.com': profile('foreman@test.com', 'foreman'),
  'foreman2@test.com': profile('foreman2@test.com', 'foreman'),
  'engineer@test.com': profile('engineer@test.com', 'engineer'),
  'hr@test.com': profile('hr@test.com', 'hr')
};

const catPath = ['Santiyeler', 'a', 'GorevKategorileri', 'p1', 'Kategoriler', 'c1'];
const taskRef = (db, bucket, id = 't1') => doc(db, ...catPath, bucket, id);
const msgRef = (db, bucket, msgId, id = 't1') => doc(db, ...catPath, bucket, id, 'Mesajlar', msgId);
const dbFor = email => env.authenticatedContext(`uid-${email}`, { email, email_verified: true }).firestore();

function task(overrides = {}) {
  return {
    id: 't1', title: 'Kablo çekimi', status: 'review',
    creatorEmail: 'foreman@test.com', assigneeEmail: 'foreman@test.com',
    activeAssigneeEmails: ['foreman@test.com'],
    assignees: [{ email: 'foreman@test.com', name: 'F', contributedValue: 0, note: '', isActive: true }],
    ...overrides
  };
}
const message = { authorEmail: 'foreman2@test.com', authorName: 'F2', text: 'Kablo geldi', photoUrl: '', timestamp: 1, stamp: '' };

async function seed(taskData, messages = {}) {
  await env.withSecurityRulesDisabled(async context => {
    const db = context.firestore();
    await setDoc(taskRef(db, 'Aktif'), taskData);
    for (const [id, data] of Object.entries(messages)) await setDoc(msgRef(db, 'Aktif', id), data);
  });
}

// Uygulamanın onay akışı: Aktif belge + mesajları silinir, Tamamlanan'a yazılır (tek batch).
function completeBatch(db, data, messages = {}) {
  const batch = writeBatch(db);
  batch.set(taskRef(db, 'Tamamlanan'), { ...data, status: 'completed' });
  batch.delete(taskRef(db, 'Aktif'));
  for (const [id, m] of Object.entries(messages)) {
    batch.set(msgRef(db, 'Tamamlanan', id), m);
    batch.delete(msgRef(db, 'Aktif', id));
  }
  return batch.commit();
}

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
    for (const [email, data] of Object.entries(users)) await setDoc(doc(db, 'Kullanicilar', email), data);
    await setDoc(doc(db, 'Santiyeler', 'a'), { creatorEmail: 'engineer@test.com', name: 'A' });
  });
});

test('foreman cannot approve a task it created and works on', async () => {
  await seed(task());
  await assertFails(completeBatch(dbFor('foreman@test.com'), task()));
});

test('foreman cannot remove itself and then approve its own task', async () => {
  await seed(task());
  await assertFails(updateDoc(taskRef(dbFor('foreman@test.com'), 'Aktif'), {
    activeAssigneeEmails: [], assigneeEmail: '', assignees: []
  }));
  await assertFails(completeBatch(dbFor('foreman@test.com'), task({ activeAssigneeEmails: [] })));
});

test('engineer can remove an assigned foreman', async () => {
  await seed(task());
  await assertSucceeds(updateDoc(taskRef(dbFor('engineer@test.com'), 'Aktif'), { activeAssigneeEmails: [] }));
});

test('foreman can remove another assignee while keeping itself assigned', async () => {
  await seed(task({ activeAssigneeEmails: ['foreman@test.com', 'foreman2@test.com'] }));
  await assertSucceeds(updateDoc(taskRef(dbFor('foreman@test.com'), 'Aktif'), {
    activeAssigneeEmails: ['foreman@test.com']
  }));
});

test('engineer can approve a task under review', async () => {
  await seed(task());
  await assertSucceeds(completeBatch(dbFor('engineer@test.com'), task()));
});

const otherForemansTask = task({ assigneeEmail: 'foreman2@test.com', activeAssigneeEmails: ['foreman2@test.com'] });

test('creator foreman can approve work done by another foreman', async () => {
  await seed(otherForemansTask);
  await assertSucceeds(completeBatch(dbFor('foreman@test.com'), otherForemansTask));
});

test('assigned foreman cannot approve its own work', async () => {
  await seed(otherForemansTask);
  await assertFails(completeBatch(dbFor('foreman2@test.com'), otherForemansTask));
});

test('approval cannot forge the creator to pass the check', async () => {
  await seed(task());
  await assertFails(completeBatch(dbFor('foreman2@test.com'), task({ creatorEmail: 'foreman2@test.com' })));
});

test('completed status cannot be written into the active bucket', async () => {
  await seed(task());
  await assertFails(updateDoc(taskRef(dbFor('foreman@test.com'), 'Aktif'), { status: 'completed' }));
  await assertSucceeds(updateDoc(taskRef(dbFor('foreman@test.com'), 'Aktif'), { status: 'in_progress', note: 'devam' }));
});

test('task creator cannot be rewritten', async () => {
  await seed(task());
  await assertFails(updateDoc(taskRef(dbFor('foreman2@test.com'), 'Aktif'), { creatorEmail: 'foreman2@test.com' }));
});

test('messages can only be written under the sender own name', async () => {
  await seed(task());
  await assertSucceeds(setDoc(msgRef(dbFor('foreman2@test.com'), 'Aktif', 'm1'), message));
  await assertFails(setDoc(msgRef(dbFor('foreman@test.com'), 'Aktif', 'm2'), message));
});

test('only the author can edit a message', async () => {
  await seed(task(), { m1: message });
  await assertSucceeds(updateDoc(msgRef(dbFor('foreman2@test.com'), 'Aktif', 'm1'), { photoUrl: 'https://x/y.jpg' }));
  await assertFails(updateDoc(msgRef(dbFor('foreman@test.com'), 'Aktif', 'm1'), { text: 'değiştirildi' }));
  await assertFails(updateDoc(msgRef(dbFor('foreman2@test.com'), 'Aktif', 'm1'), { authorEmail: 'engineer@test.com' }));
});

test('task managers can delete messages, other roles cannot', async () => {
  await seed(task(), { m1: message });
  await assertFails(deleteDoc(msgRef(dbFor('hr@test.com'), 'Aktif', 'm1')));
  await assertSucceeds(deleteDoc(msgRef(dbFor('foreman@test.com'), 'Aktif', 'm1')));
});

test('approval moves messages unchanged but cannot alter them', async () => {
  await seed(task(), { m1: message });
  await assertFails(completeBatch(dbFor('engineer@test.com'), task(), { m1: { ...message, text: 'sahte' } }));
  await assertSucceeds(completeBatch(dbFor('engineer@test.com'), task(), { m1: message }));
});

function summary(email, extra = {}) {
  return { lastMessageAt: 5, lastMessageByEmail: email, lastMessageByName: 'X', lastMessageByRole: 'hr',
    conversationEmails: [email], ...extra };
}

test('any member can post a message together with its own task summary', async () => {
  await seed(task());
  const db = dbFor('hr@test.com');
  const batch = writeBatch(db);
  batch.set(msgRef(db, 'Aktif', 'm1'), { ...message, authorEmail: 'hr@test.com', authorName: 'HR' });
  batch.update(taskRef(db, 'Aktif'), summary('hr@test.com'));
  await assertSucceeds(batch.commit());
});

test('task summary cannot be written in someone else name', async () => {
  await seed(task());
  await assertFails(updateDoc(taskRef(dbFor('hr@test.com'), 'Aktif'), summary('engineer@test.com')));
  await assertFails(updateDoc(taskRef(dbFor('hr@test.com'), 'Aktif'),
    summary('hr@test.com', { conversationEmails: ['hr@test.com', 'engineer@test.com'] })));
});

test('summary branch does not open other task fields', async () => {
  await seed(task());
  await assertFails(updateDoc(taskRef(dbFor('hr@test.com'), 'Aktif'), { ...summary('hr@test.com'), title: 'Değişti' }));
});

test('a locked task blocks new messages and stale progress while allowing its owner to unlock', async () => {
  await seed(task());
  const mover = dbFor('engineer@test.com');
  await assertSucceeds(updateDoc(taskRef(mover, 'Aktif'), {
    moveTarget: 'Tamamlanan', moveOwner: 'engineer@test.com', moveStartedAt: serverTimestamp()
  }));
  await assertFails(setDoc(msgRef(dbFor('foreman@test.com'), 'Aktif', 'late'), { ...message, authorEmail: 'foreman@test.com' }));
  await assertFails(updateDoc(taskRef(dbFor('foreman@test.com'), 'Aktif'), { currentValue: 99 }));
  await assertFails(updateDoc(taskRef(dbFor('foreman2@test.com'), 'Aktif'), { moveTarget: '', moveOwner: '' }));
  await assertSucceeds(updateDoc(taskRef(mover, 'Aktif'), { moveTarget: '', moveOwner: '' }));
});

test('24 messages can be copied in retryable batches before moving the parent task', async () => {
  const messages = Object.fromEntries(Array.from({ length: 24 }, (_, i) => [`m${i}`, message]));
  await seed(task(), messages);
  const db = dbFor('engineer@test.com');
  await assertSucceeds(updateDoc(taskRef(db, 'Aktif'), {
    moveTarget: 'Tamamlanan', moveOwner: 'engineer@test.com', moveStartedAt: serverTimestamp()
  }));
  for (const offset of [0, 0, 8, 16]) {
    const batch = writeBatch(db);
    Object.entries(messages).slice(offset, offset + 8).forEach(([id, data]) =>
      batch.set(msgRef(db, 'Tamamlanan', id), { ...data, _movedFrom: 'Aktif' }));
    await assertSucceeds(batch.commit());
  }
  await assertSucceeds(getDoc(taskRef(db, 'Aktif')));
  const finish = writeBatch(db);
  finish.set(taskRef(db, 'Tamamlanan'), task({ status: 'completed' }));
  finish.delete(taskRef(db, 'Aktif'));
  await assertSucceeds(finish.commit());
  for (const offset of [0, 8, 16]) {
    const cleanup = writeBatch(db);
    Object.keys(messages).slice(offset, offset + 8).forEach(id => cleanup.delete(msgRef(db, 'Aktif', id)));
    await assertSucceeds(cleanup.commit());
  }
  const destination = await assertSucceeds(getDocs(collection(db, ...catPath, 'Tamamlanan', 't1', 'Mesajlar')));
  assert.equal(destination.size, 24);
  await assertFails(setDoc(msgRef(db, 'Aktif', 'late'), { ...message, authorEmail: 'engineer@test.com' }));
});

test('move metadata cannot suppress a new message or change a copied author or text', async () => {
  await seed(task(), { m1: message });
  const db = dbFor('engineer@test.com');
  await assertFails(setDoc(msgRef(db, 'Aktif', 'forged'), { ...message, authorEmail: 'engineer@test.com', _movedFrom: 'Tamamlanan' }));
  await assertFails(setDoc(msgRef(db, 'Tamamlanan', 'm1'), { ...message, text: 'Forged', _movedFrom: 'Aktif' }));
});

test('a delayed photo transaction publishes to a moved conversation without recreating its old message', async () => {
  const original = '/device/queued.jpg';
  const photo = { ...message, photoUrl: original };
  await seed(task(), { photo });
  await assertSucceeds(completeBatch(dbFor('engineer@test.com'), task(), { photo }));
  const db = dbFor(message.authorEmail);
  const active = msgRef(db, 'Aktif', 'photo');
  const completed = msgRef(db, 'Tamamlanan', 'photo');
  await assertSucceeds(runTransaction(db, async transaction => {
    const old = await transaction.get(active);
    const moved = await transaction.get(completed);
    const oldParent = await transaction.get(taskRef(db, 'Aktif'));
    const newParent = await transaction.get(taskRef(db, 'Tamamlanan'));
    const saved = old.exists() && oldParent.exists() && !oldParent.data().moveTarget ? old :
      moved.exists() && newParent.exists() && !newParent.data().moveTarget ? moved : null;
    if (saved?.data().photoUrl === original) transaction.update(saved.ref, { photoUrl: 'https://example.invalid/photo.jpg' });
  }));
  assert.equal((await getDoc(active)).exists(), false);
  assert.equal((await getDoc(completed)).data().photoUrl, 'https://example.invalid/photo.jpg');
});

