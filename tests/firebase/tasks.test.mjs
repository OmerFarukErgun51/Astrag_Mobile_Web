import { readFileSync } from 'node:fs';
import { after, before, beforeEach, test } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { deleteDoc, doc, setDoc, setLogLevel, updateDoc, writeBatch } from 'firebase/firestore';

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

