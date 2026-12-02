"use strict";
const { test } = require('node:test');
const assert = require('node:assert/strict');
const { deleteWorkspace } = require('../src/workspace-delete');
const { memoryFirestore } = require('./helpers/firestore-fixture');
function fixture() {
  const f = memoryFirestore({
    'Kullanicilar/manager@test.com': { role: 'manager', approvedWorkspaceIds: 'a', workspaceIds: 'a,b', workspaceId: 'a', status: 'approved' },
    'Kullanicilar/worker@test.com': { role: 'foreman', approvedWorkspaceIds: 'a,b', workspaceIds: 'a,b', workspaceId: 'a', workspaceJoinedAt: { a: 1, b: 2 } },
    'Santiyeler/a': { creatorEmail: 'manager@test.com' }, 'Santiyeler/b': { name: 'Keep' },
    'Santiyeler/a/GorevKategorileri/p/Kategoriler/c/Aktif/t/Mesajlar/m': { text: 'Message' },
    'Santiyeler/a/Fisler/meal/OldMonth/r': { paid: false }, 'Santiyeler/a/Kullanicilar/worker@test.com': { role: 'foreman' },
    'Personeller/person': { workspaceId: 'a', workspaceIds: ['a'], foremanEmail: 'worker@test.com', archived: false },
    'Personeller/person/Belgeler/pdf': { title: 'Preserve' }
  });
  const deleted = [];
  const args = { db: f.db, bucket: { deleteFiles: async options => deleted.push(options.prefix) }, caller: { uid: 'manager-uid', token: { email: 'manager@test.com' } }, workspaceId: 'a' };
  return { ...f, args, deleted };
}
test('workspace deletion removes all nested site data and memberships but preserves personnel PDFs', async () => {
  const f = fixture();
  await deleteWorkspace(f.args);
  assert.equal([...f.rows.keys()].some(p => p === 'Santiyeler/a' || p.startsWith('Santiyeler/a/')), false);
  assert.equal(f.rows.get('Kullanicilar/worker@test.com').approvedWorkspaceIds, 'b');
  assert.equal(f.rows.get('Kullanicilar/worker@test.com').workspaceId, 'b');
  assert.equal(f.rows.get('Kullanicilar/worker@test.com').workspaceJoinedAt.a, undefined);
  assert.equal(f.rows.get('Personeller/person').archived, true);
  assert.ok(f.rows.has('Personeller/person/Belgeler/pdf'));
  assert.ok(f.rows.has('Santiyeler/b'));
  assert.deepEqual(f.deleted, ['Santiyeler/a/']);
});
test('storage failure keeps the parent and lets the authorized requester retry after memberships were cleared', async () => {
  const f = fixture();
  f.args.bucket.deleteFiles = async () => { throw new Error('storage offline'); };
  await assert.rejects(deleteWorkspace(f.args), /storage offline/);
  assert.ok(f.rows.has('Santiyeler/a'));
  f.args.bucket.deleteFiles = async () => {};
  await deleteWorkspace(f.args);
  assert.equal(f.rows.has('Santiyeler/a'), false);
});
test('an unrelated manager, an engineer and an unauthenticated caller cannot delete a site', async () => {
  for (const mode of ['foreign', 'engineer', 'disabled', 'missing-auth']) {
    const f = fixture();
    if (mode === 'foreign') f.rows.get('Kullanicilar/manager@test.com').approvedWorkspaceIds = 'b';
    if (mode === 'foreign') f.rows.get('Santiyeler/a').creatorEmail = 'other@test.com';
    if (mode === 'engineer') f.rows.get('Kullanicilar/manager@test.com').role = 'engineer';
    if (mode === 'disabled') f.rows.get('Kullanicilar/manager@test.com').isActive = false;
    if (mode === 'missing-auth') f.args.caller = null;
    await assert.rejects(deleteWorkspace(f.args));
    assert.ok(f.rows.has('Santiyeler/a'));
    assert.equal(f.deleted.length, 0);
  }
});
test('a workspace id cannot select a parent or sibling storage prefix', async () => {
  const f = fixture();
  for (const workspaceId of ['', 'a/../b', '.', '..']) await assert.rejects(deleteWorkspace({ ...f.args, workspaceId }));
});
test('client-editable workspace fields cannot forge deletion retry authority', async () => {
  const f = fixture();
  f.rows.get('Kullanicilar/manager@test.com').approvedWorkspaceIds = 'b';
  Object.assign(f.rows.get('Santiyeler/a'), { creatorEmail: 'other@test.com', deletionRequestedBy: 'manager-uid' });
  await assert.rejects(deleteWorkspace(f.args), error => error.code === 'permission-denied');
  assert.ok(f.rows.has('Santiyeler/a'));
});
test('legacy child collections are removed even if an old client already deleted the parent', async () => {
  const f = fixture();
  f.rows.delete('Santiyeler/a');
  await deleteWorkspace(f.args);
  assert.equal([...f.rows.keys()].some(path => path.startsWith('Santiyeler/a/')), false);
  assert.equal(f.rows.get('Kullanicilar/worker@test.com').approvedWorkspaceIds, 'b');
  assert.deepEqual(f.deleted, ['Santiyeler/a/']);
});
