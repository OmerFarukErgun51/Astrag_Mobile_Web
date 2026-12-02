"use strict";
function memoryFirestore(initial = {}) {
  const rows = new Map(Object.entries(initial));
  let serial = 0;
  const snapshot = path => ({ exists: rows.has(path), id: path.split('/').pop(), ref: reference(path), data: () => rows.get(path) });
  const reference = path => ({ path, id: path.split('/').pop(), get: async () => snapshot(path),
    collection: name => query(path + '/' + name),
    listCollections: async () => [...new Set([...rows.keys()].filter(p => p.startsWith(path + '/') && p.slice(path.length + 1).split('/').length >= 2)
      .map(p => path + '/' + p.slice(path.length + 1).split('/')[0]))].map(path => query(path)),
    set: async (data, options) => rows.set(path, options?.merge ? { ...rows.get(path), ...data } : data),
    update: async data => rows.set(path, { ...rows.get(path), ...data }), delete: async () => rows.delete(path)
  });
  const query = (path, filters = []) => ({ path, doc: id => reference(path + '/' + (id || `generated${++serial}`)),
    where: (key, op, value) => query(path, [...filters, [key, op, value]]),
    get: async () => {
      const docs = [...rows.keys()].filter(p => p.startsWith(path + '/') && p.split('/').length === path.split('/').length + 1)
        .filter(p => filters.every(([key, op, value]) => op === 'array-contains' ? rows.get(p)[key]?.includes(value) : rows.get(p)[key] === value)).map(snapshot);
      return { docs, empty: !docs.length, size: docs.length };
    },
    listDocuments: async () => [...new Set([...rows.keys()].filter(p => p.startsWith(path + '/')).map(p => p.split('/').slice(0, path.split('/').length + 1).join('/')))].map(reference)
  });
  const db = { doc: reference, collection: query,
    recursiveDelete: async ref => { for (const key of rows.keys()) if (key === ref.path || key.startsWith(ref.path + '/')) rows.delete(key); },
    runTransaction: async fn => {
      const writes = [];
      const result = await fn({ get: ref => ref.get(), set: (ref, data, options) => writes.push(() => ref.set(data, options)),
        update: (ref, data) => writes.push(() => ref.update(data)), delete: ref => writes.push(() => ref.delete()) });
      for (const write of writes) await write();
      return result;
    }
  };
  return { db, rows };
}
module.exports = { memoryFirestore };
