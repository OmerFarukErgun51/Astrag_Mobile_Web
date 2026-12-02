"use strict";

function pushFixture(platform = "ios", errorCode) {
  const registration = { email: "user@test.com", token: "fcm-token", enabled: true, platform };
  const rows = new Map([
    ["Kullanicilar/user@test.com", { role: "foreman", approvedWorkspaceIds: "a", isActive: true }],
    ["PushCihazlari/device", registration]
  ]);
  const ref = path => ({ path,
    get: async () => ({ exists: rows.has(path), data: () => rows.get(path) }),
    set: async (data, options) => rows.set(path, options?.merge ? { ...rows.get(path), ...data } : data)
  });
  const db = { doc: ref,
    collection: collection => ({ where: (field, _, value) => ({ get: async () => ({ docs: [...rows.entries()]
      .filter(([path, data]) => path.startsWith(collection + "/") && data[field] === value)
      .map(([path]) => ({ id: path.split("/").pop(), ref: ref(path), data: () => rows.get(path) })) }) }) }),
    runTransaction: fn => fn({ get: r => r.get(), set: (r, data) => rows.set(r.path, data),
      update: (r, data) => rows.set(r.path, { ...rows.get(r.path), ...data }) })
  };
  const sent = [];
  const messaging = { send: async message => {
    if (errorCode) throw Object.assign(new Error("FCM send failed"), { code: errorCode });
    sent.push(message);
  } };
  const args = { db, messaging,
    event: { id: "event", siteId: "a", projectId: "p", categoryId: "c", occurredAt: 1796200000000 },
    plans: [{ kind: "task_assigned", recipients: [registration.email], referenceId: "task", title: "Yeni görev", body: "Panoyu kontrol edin.", urgent: false }]
  };
  return { rows, registration, sent, args };
}

module.exports = { pushFixture };
