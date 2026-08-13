# Workspace Invite-Code Privacy Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Stop leaking every workspace's `inviteCode` (and, implicitly, that a workspace with that code even exists) to every signed-in user of the app, while keeping the existing "see every workspace's name in the list, but only open the ones you're approved for" feature working exactly as it does today.

**Architecture:** Firestore Security Rules can only allow/deny a *whole document* on read — they cannot hide one field of an openly-readable document. Today `inviteCode` lives inside the openly-readable `Şantiyeler/{wsId}` document, so it can't be selectively hidden in place. This plan physically moves the invite code out of that document into two new, narrowly-scoped locations: (1) `Şantiyeler/{wsId}/Gizli/kod`, readable only by `boss`/`manager` (the same role gate the workspace document's own create/update/delete already uses today — no one gains or loses access to the *code* relative to today, only casual bystanders who were never supposed to see it lose the ability to read it off the open document), and (2) a top-level `ŞantiyeKodları/{code}` → `{ id }` lookup keyed by the code itself, restricted to `get` (fetch-by-known-code) and denied for `list` (bulk enumeration) — this is what makes "join a workspace by typing its code" keep working for a brand-new user who isn't a member of anything yet, without letting anyone dump every code in the system. The app's UI already only reaches the screens that display the code (workspace detail, edit dialog) when the viewer is already authorized for that workspace, except for one spot — the top-level workspace list card — which currently prints the code for every workspace unconditionally; that gets a one-line visibility guard.

**Tech Stack:** Kotlin Multiplatform (commonMain interfaces / androidMain Firebase implementation), Jetpack Compose, Firebase Firestore + Security Rules (no Cloud Functions, no Firebase CLI in this repo — rules changes are hand-verified in the Firebase Console Rules Playground and published manually, per this project's established pattern).

**Spec:** No separate spec doc — the design was worked out inline during a security review conversation on 2026-08-13 (see conversation history / commit that adds this plan file). The relevant prior art this plan builds on top of is `docs/superpowers/plans/2026-08-12-workspace-access-storage-task-security.md` (Task 2 of that plan established the `ŞantiyeAdIndeksi` name→id index pattern this plan's `ŞantiyeKodları` collection mirrors).

## Global Constraints

- Firestore/Storage rules files cannot be deployed by the implementer — every task touching `firestore.rules` ends with a manual hand-off: paste into Firebase Console → Firestore Database → Rules → Rules Playground → run the listed scenarios → Publish.
- No Firestore/Storage emulator and no real device/Firebase project are available in this dev environment (Windows, no Android emulator configured) — verification for Kotlin changes is a Gradle compile check (`gradlew.bat :shared:compileDebugKotlinAndroid`), not a live run. The user must smoke-test the join/create/rename/delete-workspace flows on a real device before this ships.
- Do not change `Şantiyeler/{wsId}`'s existing `name`/`id`/`creatorEmail`/`createdAt`/`isMigrating` read-openness — that is intentionally open (established in the prior plan's Task 1, "show every workspace's name in the list"). Only `inviteCode` moves.
- Do not touch `Kullanıcılar` collection rules or `App.kt`'s `observeGlobalUsers` — that is a separate, larger, deliberately out-of-scope item (tracked verbally in the review conversation, not in this plan).
- Preserve `applyWorkspaceRename` (`shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/workspace/WorkspaceRenameState.kt`) and its existing tests (`shared/src/commonTest/kotlin/com/astrag/mobile/web/WorkspaceRenameTest.kt`) unchanged — it's a pure function that just copies whatever code string it's given into local state; it doesn't care where that string was fetched from.

---

### Task 1: Firestore rules — move the invite code behind two narrow rules

**Context:** `firestore.rules` currently has no rule at all for a `ŞantiyeKodları` collection (doesn't exist yet) and no rule for a `Gizli` subcollection under `Şantiyeler/{wsId}` (doesn't exist yet). This task adds both, alongside the existing `ŞantiyeAdIndeksi` rule this repo already has (added earlier in this same review session) as a template for the pattern.

**Files:**
- Modify: `firestore.rules`

**Interfaces:** None (declarative rules file). Downstream tasks (2, 3) write to and read from exactly the two paths this task authorizes: `ŞantiyeKodları/{code}` (fields: `{ id: string }`) and `Şantiyeler/{wsId}/Gizli/kod` (fields: `{ code: string }`).

- [ ] **Step 1: Add the two rule blocks**

In `firestore.rules`, the file currently has (added earlier this session, right before the `Şantiyeler/{wsId}` match block):

```javascript
    // ---- Ad -> ID indeksi (Storage kurallarının workspaceName'den gerçek ID'ye ulaşması için) ----
    // Yalnız WorkspaceRepository.android.kt'nin writeNameIndex/deleteNameIndex çağrıları buraya
    // yazar (şantiye oluşturma/yeniden adlandırma/silme sırasında) — bu yüzden yazma yetkisi,
    // şantiye dokümanının kendisiyle (create/update/delete) aynı role kısıtlanır. Storage kuralları
    // bu koleksiyonu firestore.get()/exists() ile okur; bu çağrılar Firestore kurallarını atlar,
    // yani buraya ayrı bir "allow read" eklemeye gerek yok.
    match /ŞantiyeAdIndeksi/{name} {
      allow write: if signedIn() && (myRole() == 'boss' || myRole() == 'manager');
    }

    // ---- Şantiye dokümanı: /Şantiyeler/{ws} ----
    match /Şantiyeler/{wsId} {
```

Insert a new block between the `ŞantiyeAdIndeksi` block and the `Şantiyeler/{wsId}` block:

```javascript
    // ---- Kod -> ID indeksi (davet koduyla katılma) ----
    // "get" (tek doküman, kodu ZATEN BİLEN biri) serbest; "list" KAPALI — aksi halde herhangi bir
    // oturum açmış kullanıcı tüm şirketlerin davet kodlarını topluca çekebilirdi. Yalnız
    // WorkspaceRepository.android.kt'nin writeInviteCodeIndex/deleteInviteCodeIndex çağrıları yazar.
    match /ŞantiyeKodları/{code} {
      allow get: if signedIn();
      allow list: if false;
      allow write: if signedIn() && (myRole() == 'boss' || myRole() == 'manager');
    }

    // ---- Şantiye dokümanı: /Şantiyeler/{ws} ----
    match /Şantiyeler/{wsId} {
```

Then, inside the existing `match /Şantiyeler/{wsId} { ... }` block, find the member subcollection rule:

```javascript
      match /Kullanıcılar/{memberEmail} {
        allow read: if signedIn() && memberOf(wsId);
        allow write: if signedIn() && (memberEmail == myEmail() || memberOf(wsId));
      }
```

Add a new sibling block right after it:

```javascript
      // ---- Davet kodu (gerçek değer burada saklanır, ana dokümanda DEĞİL) ----
      // Ana Şantiyeler/{wsId} dokümanı herkese açık okunur (şantiye listesi için); kod bu yüzden
      // oraya YAZILMAZ. Yalnız kod yönetebilecek roller (workspace doc'unun kendi create/update/
      // delete yetkisiyle birebir aynı — boss/manager) okuyup yazabilir.
      match /Gizli/{docId} {
        allow read, write: if signedIn() && (myRole() == 'boss' || myRole() == 'manager');
      }
```

- [ ] **Step 2: Write out the manual Rules Playground test scenarios**

1. **Anyone can resolve a known code:** Simulate `get` on `Şantiyeler/anyId/Gizli/kod` as a `boss`. Expected: **allowed**. As a `worker` who is an approved member of that workspace. Expected: **denied** (worker is not boss/manager).
2. **Code index get succeeds:** Simulate `get` on `ŞantiyeKodları/CNST-1234A` as any signed-in user (any role, not a member of anything). Expected: **allowed**.
3. **Code index list is blocked:** Simulate `list` (a `.get()`/`.where()` on the whole `ŞantiyeKodları` collection) as any signed-in user, including `boss`. Expected: **denied**.
4. **Gizli/kod write is boss/manager only:** Simulate `set` on `Şantiyeler/anyId/Gizli/kod` as a `manager`. Expected: **allowed**. As an `engineer`. Expected: **denied**.
5. **Main workspace doc is unaffected:** Simulate `get` on `Şantiyeler/anyId` (the parent doc, no `inviteCode` field on it anymore) as any signed-in user. Expected: **allowed** (unchanged from before this plan).

- [ ] **Step 3: Hand off to the user for publishing**

Tell the user: "Firebase Console → Firestore Database → Rules → paste the updated `firestore.rules` → run the 5 Playground scenarios above → Publish." Do not proceed to rely on these rules being live; Tasks 2-5 change client code that assumes they're published, but the actual Firebase project only reflects them once the user publishes.

- [ ] **Step 4: Commit**

```bash
git add firestore.rules
git commit -m "Move workspace invite codes off the openly-readable Santiyeler document into two narrowly-scoped locations"
```

---

### Task 2: Add `getInviteCode` to the `WorkspaceRepository` interface

**Context:** The commonMain `WorkspaceRepository` class currently has no way to fetch a single workspace's current invite code — that value used to just ride along inside every `Workspace` object returned by `observeWorkspaces`/`getWorkspaceById`. After Task 1 and Task 3, `Workspace.inviteCode` will only be populated by callers who explicitly fetch it for a workspace they're authorized to see. This task adds the fetch function's signature; Task 3 implements it.

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/data/WorkspaceRepository.kt`

**Interfaces:**
- Produces: `getInviteCode: (workspaceId: String, onResult: (String) -> Unit) -> Unit` on the `WorkspaceRepository` class — Task 3 implements this in the Android `actual`, Task 4 (App.kt) calls it.

- [ ] **Step 1: Add the field to the data class constructor**

Current file:

```kotlin
class WorkspaceRepository(
    val createWorkspace: (name: String, creatorEmail: String, onDone: (Workspace?, String?) -> Unit) -> Unit,
    val getWorkspaceByInviteCode: (code: String, onResult: (Workspace?, String?) -> Unit) -> Unit,
    val getWorkspaceById: (id: String, onResult: (Workspace?, String?) -> Unit) -> Unit,
    val observeWorkspaces: (onUpdate: (List<Workspace>) -> Unit) -> Unit,
    val deleteWorkspace: (id: String, name: String, onDone: (Boolean, String) -> Unit) -> Unit,
    // Şantiye adı ve/veya davet kodunu günceller. Storage klasörü de yeni isimle taşınır.
    val updateWorkspace: (id: String, name: String, inviteCode: String, onDone: (Boolean, String?) -> Unit) -> Unit
)
```

Change to:

```kotlin
class WorkspaceRepository(
    val createWorkspace: (name: String, creatorEmail: String, onDone: (Workspace?, String?) -> Unit) -> Unit,
    val getWorkspaceByInviteCode: (code: String, onResult: (Workspace?, String?) -> Unit) -> Unit,
    val getWorkspaceById: (id: String, onResult: (Workspace?, String?) -> Unit) -> Unit,
    val observeWorkspaces: (onUpdate: (List<Workspace>) -> Unit) -> Unit,
    val deleteWorkspace: (id: String, name: String, onDone: (Boolean, String) -> Unit) -> Unit,
    // Şantiye adı ve/veya davet kodunu günceller. Storage klasörü de yeni isimle taşınır.
    val updateWorkspace: (id: String, name: String, inviteCode: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    // Bir şantiyenin GÜNCEL davet kodunu okur (Gizli/kod alt dokümanından — bkz. firestore.rules,
    // yalnız boss/manager okuyabilir). Yetkisiz/okunamayan durumda "" döner.
    val getInviteCode: (workspaceId: String, onResult: (String) -> Unit) -> Unit
)
```

- [ ] **Step 2: Compile-check (will fail until Task 3 supplies the Android `actual`)**

Run: `.\gradlew.bat :shared:compileDebugKotlinAndroid`
Expected: FAIL — `rememberWorkspaceRepository()`'s Android `actual` no longer matches the `WorkspaceRepository` constructor (missing `getInviteCode` argument). This confirms the interface change is wired to the one place that must supply it next.

- [ ] **Step 3: Commit**

```bash
git add shared/src/commonMain/kotlin/com/astrag/mobile/web/data/WorkspaceRepository.kt
git commit -m "Add getInviteCode to the WorkspaceRepository interface"
```

---

### Task 3: Move invite-code storage in the Android `WorkspaceRepository` implementation

**Context:** This is the core data-layer change. `WorkspaceRepository.android.kt` currently reads/writes `inviteCode` as a plain field on the `Şantiyeler/{id}` document (`docToWorkspace`, `createWorkspace`'s `data` map, `updateWorkspace`'s `updateFields` map) and resolves "join by code" with a `.whereEqualTo("inviteCode", code)` query — all of which stop working correctly once Task 1's rules are live (the field won't exist on that document, and the query is a `list` op that Task 1 doesn't authorize on `Şantiyeler`). This task moves all of that to the new `Gizli/kod` subdocument and `ŞantiyeKodları` index collection from Task 1, and adds cleanup on delete.

**Files:**
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/WorkspaceRepository.android.kt`

**Interfaces:**
- Consumes: `ŞantiyeKodları/{code}` → `{ id: string }` and `Şantiyeler/{wsId}/Gizli/kod` → `{ code: string }`, both authorized by Task 1's rules.
- Produces: implements `getInviteCode` from Task 2. `createWorkspace`'s returned `Workspace.inviteCode` and `getWorkspaceByInviteCode`'s returned `Workspace.inviteCode` behavior stays the same as observed by callers (Task 4 doesn't need to change how it reads those two specific callback results).

- [ ] **Step 1: Add new constants and index/subdocument helpers**

Near the existing constants:

```kotlin
private const val WORKSPACES = "Şantiyeler"
private const val AD_INDEKSI = "ŞantiyeAdIndeksi"
```

add:

```kotlin
private const val KOD_INDEKSI = "ŞantiyeKodları"
private const val GIZLI = "Gizli"
private const val KOD_DOC = "kod"
private const val KOD_ALANI = "code"
```

Near the existing `writeNameIndex`/`deleteNameIndex` helpers, add:

```kotlin
/** Şantiyenin GÜNCEL davet kodunu, gerçek Firestore doküman ID'sine eşleyen indeks kaydını
 *  yazar/günceller. "Davet koduyla katıl" akışı bunu bir get() ile (list DEĞİL) çözer. */
private fun writeInviteCodeIndex(db: FirebaseFirestore, code: String, workspaceId: String, onComplete: () -> Unit) {
    db.collection(KOD_INDEKSI).document(code)
        .set(mapOf("id" to workspaceId))
        .addOnCompleteListener { onComplete() }
}

/** Eski kod indeks kaydını siler (kod değişince veya şantiye silinince çağrılır). */
private fun deleteInviteCodeIndex(db: FirebaseFirestore, code: String, onComplete: () -> Unit) {
    if (code.isBlank()) { onComplete(); return }
    db.collection(KOD_INDEKSI).document(code)
        .delete()
        .addOnCompleteListener { onComplete() }
}

/** Şantiyenin gerçek davet kodunu ana dokümanın DIŞINDA, kısıtlı bir alt dokümanda saklar
 *  (bkz. firestore.rules: yalnız boss/manager okuyup yazabilir). */
private fun writeInviteCode(db: FirebaseFirestore, workspaceId: String, code: String, onComplete: () -> Unit) {
    db.collection(WORKSPACES).document(workspaceId).collection(GIZLI).document(KOD_DOC)
        .set(mapOf(KOD_ALANI to code))
        .addOnCompleteListener { onComplete() }
}

/** Şantiyenin güncel davet kodunu okur. Yetkisiz/okunamaz/hiç yazılmamışsa "" döner. */
private fun readInviteCode(db: FirebaseFirestore, workspaceId: String, onResult: (String) -> Unit) {
    db.collection(WORKSPACES).document(workspaceId).collection(GIZLI).document(KOD_DOC)
        .get()
        .addOnSuccessListener { doc -> onResult(doc.getString(KOD_ALANI) ?: "") }
        .addOnFailureListener { onResult("") }
}
```

- [ ] **Step 2: Stop reading/writing `inviteCode` on the main document**

In `docToWorkspace`, remove the line that reads it from the main doc:

```kotlin
private fun docToWorkspace(doc: DocumentSnapshot): Workspace? {
    if (!doc.exists()) return null
    val ts = try {
        doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    } catch (e: Exception) {
        null
    }
    val createdAtMillis = ts?.toDate()?.time ?: 0L
    return Workspace(
        id = doc.getString("id") ?: doc.id,  // 'id' alanı sabit kalır, path değişmez
        name = doc.getString("name") ?: "",
        inviteCode = doc.getString("inviteCode") ?: "",
        creatorEmail = doc.getString("creatorEmail") ?: "",
        createdAt = createdAtMillis,
        isMigrating = doc.getBoolean("isMigrating") ?: false
    )
}
```

becomes (drop the `inviteCode` line — the `Workspace` model's own default `""` takes over; callers that need the real code call `getInviteCode` explicitly):

```kotlin
private fun docToWorkspace(doc: DocumentSnapshot): Workspace? {
    if (!doc.exists()) return null
    val ts = try {
        doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    } catch (e: Exception) {
        null
    }
    val createdAtMillis = ts?.toDate()?.time ?: 0L
    return Workspace(
        id = doc.getString("id") ?: doc.id,  // 'id' alanı sabit kalır, path değişmez
        name = doc.getString("name") ?: "",
        creatorEmail = doc.getString("creatorEmail") ?: "",
        createdAt = createdAtMillis,
        isMigrating = doc.getBoolean("isMigrating") ?: false
    )
}
```

- [ ] **Step 3: `createWorkspace` — write the code to its new locations, stop writing it to the main doc**

Current:

```kotlin
            createWorkspace = { name, creatorEmail, onDone ->
                // Doküman kimliği = şantiyenin adı (ilk oluşturmada sabitlenir, sonradan değişmez).
                val displayName = name.trim()
                val docId = displayName.replace("/", "-").replace("\\", "-")
                val randomDigits = (1000..9999).random().toString()
                val randomChar = ('A'..'Z').random().toString()
                val inviteCode = "CNST-$randomDigits$randomChar"
                val data = hashMapOf(
                    "id" to docId,
                    "name" to displayName,
                    "inviteCode" to inviteCode,
                    "creatorEmail" to creatorEmail,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                db.collection(WORKSPACES).document(docId)
                    .set(data)
                    .addOnSuccessListener {
                        writeNameIndex(db, displayName, docId) {
                            onDone(Workspace(docId, displayName, inviteCode, creatorEmail, System.currentTimeMillis()), null)
                        }
                    }
                    .addOnFailureListener { e ->
                        onDone(null, e.message)
                    }
            },
```

Change to (drop `"inviteCode" to inviteCode` from `data`, chain the two new writes after `writeNameIndex`):

```kotlin
            createWorkspace = { name, creatorEmail, onDone ->
                // Doküman kimliği = şantiyenin adı (ilk oluşturmada sabitlenir, sonradan değişmez).
                val displayName = name.trim()
                val docId = displayName.replace("/", "-").replace("\\", "-")
                val randomDigits = (1000..9999).random().toString()
                val randomChar = ('A'..'Z').random().toString()
                val inviteCode = "CNST-$randomDigits$randomChar"
                val data = hashMapOf(
                    "id" to docId,
                    "name" to displayName,
                    "creatorEmail" to creatorEmail,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                db.collection(WORKSPACES).document(docId)
                    .set(data)
                    .addOnSuccessListener {
                        writeNameIndex(db, displayName, docId) {
                            writeInviteCode(db, docId, inviteCode) {
                                writeInviteCodeIndex(db, inviteCode, docId) {
                                    onDone(Workspace(docId, displayName, inviteCode, creatorEmail, System.currentTimeMillis()), null)
                                }
                            }
                        }
                    }
                    .addOnFailureListener { e ->
                        onDone(null, e.message)
                    }
            },
```

(The `Workspace(...)` object handed to `onDone` still carries the real `inviteCode` in memory — it was just generated locally, no read-back needed. Callers like `App.kt`'s `onWorkspaceCreated` that do `createdWorkspaceCode = ws.inviteCode` keep working unchanged.)

- [ ] **Step 4: `getWorkspaceByInviteCode` — resolve through the new index instead of a `whereEqualTo` query**

Current:

```kotlin
            getWorkspaceByInviteCode = { code, onResult ->
                db.collection(WORKSPACES)
                    .whereEqualTo("inviteCode", code.trim().uppercase())
                    .get()
                    .addOnSuccessListener { querySnapshot ->
                        val doc = querySnapshot.documents.firstOrNull()
                        if (doc != null) {
                            onResult(docToWorkspace(doc), null)
                        } else {
                            onResult(null, null)
                        }
                    }
                    .addOnFailureListener { e ->
                        onResult(null, e.message)
                    }
            },
```

Change to:

```kotlin
            getWorkspaceByInviteCode = { code, onResult ->
                val normalizedCode = code.trim().uppercase()
                db.collection(KOD_INDEKSI).document(normalizedCode).get()
                    .addOnSuccessListener { indexDoc ->
                        val workspaceId = indexDoc.getString("id")
                        if (workspaceId.isNullOrBlank()) {
                            onResult(null, null)
                            return@addOnSuccessListener
                        }
                        db.collection(WORKSPACES).document(workspaceId).get()
                            .addOnSuccessListener { wsDoc -> onResult(docToWorkspace(wsDoc), null) }
                            .addOnFailureListener { e -> onResult(null, e.message) }
                    }
                    .addOnFailureListener { e ->
                        onResult(null, e.message)
                    }
            },
```

(This preserves existing behavior for every caller: `App.kt`'s `onJoinRequest` only ever reads `ws.id` and `ws != null` off the result — never `.inviteCode` — so leaving the returned `Workspace.inviteCode` at its default `""` here is correct and matches current usage.)

- [ ] **Step 5: `updateWorkspace` — swap the index entries when the code changes, stop writing `inviteCode` to the main doc**

Current:

```kotlin
            updateWorkspace = { id, name, inviteCode, onDone ->
                val newName = name.trim()
                val wsRef = db.collection(WORKSPACES).document(id)
                wsRef.get()
                    .addOnSuccessListener { doc ->
                        val oldStorageName = doc.getString("name")?.trim() ?: id
                        val migrateStorage = oldStorageName != newName
                        val updateFields = mapOf("name" to newName, "inviteCode" to inviteCode.trim())

                        if (migrateStorage) {
                            wsRef.update("isMigrating", true).addOnCompleteListener {
                                migrateStorageFolder(oldStorageName, newName, context) {
                                    writeNameIndex(db, newName, id) {
                                        deleteNameIndex(db, oldStorageName) {
                                            wsRef.update(updateFields)
                                                .addOnSuccessListener {
                                                    clearMigratingFlag(wsRef)
                                                    onDone(true, null)
                                                }
                                                .addOnFailureListener { e ->
                                                    clearMigratingFlag(wsRef)
                                                    onDone(false, e.message)
                                                }
                                        }
                                    }
                                }
                            }
                        } else {
                            wsRef.update(updateFields)
                                .addOnSuccessListener { onDone(true, null) }
                                .addOnFailureListener { e -> onDone(false, e.message) }
                        }
                    }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            }
```

Change to (fetch the current code alongside the current name, drop `inviteCode` from `updateFields`, swap the code index/subdocument once — after storage migration if there is one, otherwise immediately — right before the final `onDone(true, null)`):

```kotlin
            updateWorkspace = { id, name, inviteCode, onDone ->
                val newName = name.trim()
                val newCode = inviteCode.trim()
                val wsRef = db.collection(WORKSPACES).document(id)
                wsRef.get()
                    .addOnSuccessListener { doc ->
                        val oldStorageName = doc.getString("name")?.trim() ?: id
                        val migrateStorage = oldStorageName != newName
                        val updateFields = mapOf("name" to newName)

                        fun swapCodeThenFinish(onFinished: () -> Unit) {
                            readInviteCode(db, id) { oldCode ->
                                if (oldCode == newCode) { onFinished(); return@readInviteCode }
                                writeInviteCode(db, id, newCode) {
                                    writeInviteCodeIndex(db, newCode, id) {
                                        deleteInviteCodeIndex(db, oldCode, onFinished)
                                    }
                                }
                            }
                        }

                        if (migrateStorage) {
                            wsRef.update("isMigrating", true).addOnCompleteListener {
                                migrateStorageFolder(oldStorageName, newName, context) {
                                    writeNameIndex(db, newName, id) {
                                        deleteNameIndex(db, oldStorageName) {
                                            swapCodeThenFinish {
                                                wsRef.update(updateFields)
                                                    .addOnSuccessListener {
                                                        clearMigratingFlag(wsRef)
                                                        onDone(true, null)
                                                    }
                                                    .addOnFailureListener { e ->
                                                        clearMigratingFlag(wsRef)
                                                        onDone(false, e.message)
                                                    }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            swapCodeThenFinish {
                                wsRef.update(updateFields)
                                    .addOnSuccessListener { onDone(true, null) }
                                    .addOnFailureListener { e -> onDone(false, e.message) }
                            }
                        }
                    }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },
```

- [ ] **Step 6: `deleteWorkspace` — clean up both new locations**

Current:

```kotlin
            deleteWorkspace = { id, name, onDone ->
                // Storage klasörü isim tabanlı (Şantiyeler/{name}/), belge ID'si değil.
                deleteWorkspaceStorage(name) {
                    deleteWorkspaceFirestore(db, id) {
                        clearWorkspaceReferencesFromAllUsers(db, id) {
                            deleteNameIndex(db, name) {
                                db.collection(WORKSPACES).document(id)
                                    .delete()
                                    .addOnSuccessListener { onDone(true, "") }
                                    .addOnFailureListener { e -> onDone(false, e.message ?: "Bilinmeyen hata") }
                            }
                        }
                    }
                }
            },
```

Change to (fetch the current code first so it can be removed from the top-level index; the `Gizli/kod` subdocument itself is cleaned up by adding `"Gizli"` to `deleteWorkspaceFirestore`'s `flatCollections` list in the next step, so it doesn't need a separate call here):

```kotlin
            deleteWorkspace = { id, name, onDone ->
                // Storage klasörü isim tabanlı (Şantiyeler/{name}/), belge ID'si değil.
                deleteWorkspaceStorage(name) {
                    readInviteCode(db, id) { code ->
                        deleteWorkspaceFirestore(db, id) {
                            clearWorkspaceReferencesFromAllUsers(db, id) {
                                deleteNameIndex(db, name) {
                                    deleteInviteCodeIndex(db, code) {
                                        db.collection(WORKSPACES).document(id)
                                            .delete()
                                            .addOnSuccessListener { onDone(true, "") }
                                            .addOnFailureListener { e -> onDone(false, e.message ?: "Bilinmeyen hata") }
                                    }
                                }
                            }
                        }
                    }
                }
            },
```

- [ ] **Step 7: Add `"Gizli"` to the subcollections `deleteWorkspaceFirestore` cleans up**

Find:

```kotlin
    // 1) Düz koleksiyonlar
    val flatCollections = listOf("ilerlemeler", "CanlıAkış", "İzinler", "Kullanıcılar")
```

Change to:

```kotlin
    // 1) Düz koleksiyonlar
    val flatCollections = listOf("ilerlemeler", "CanlıAkış", "İzinler", "Kullanıcılar", "Gizli")
```

- [ ] **Step 8: Implement `getInviteCode` on the `WorkspaceRepository` constructor call**

Find the end of the `WorkspaceRepository(...)` constructor call (currently ends after `updateWorkspace`'s closing `}`  — see Step 5's changed version above, which now ends `},` instead of the original's bare `}`), and add the new parameter as the last one:

```kotlin
            getInviteCode = { workspaceId, onResult ->
                readInviteCode(db, workspaceId, onResult)
            }
        )
    }
}
```

- [ ] **Step 9: Compile-check**

Run: `.\gradlew.bat :shared:compileDebugKotlinAndroid`
Expected: still FAIL, but now only in `App.kt` (missing the `getInviteCode` argument at the `rememberWorkspaceRepository()` call is no longer the issue — the Android `actual` now supplies it; any remaining failures should point at `App.kt`/`WorkspacesScreen.kt`, which Tasks 4-5 fix). If it fails anywhere inside `WorkspaceRepository.android.kt` itself, re-check brace matching in Steps 3-8 before moving on.

- [ ] **Step 10: Commit**

```bash
git add shared/src/androidMain/kotlin/com/astrag/mobile/web/data/WorkspaceRepository.android.kt
git commit -m "Store workspace invite codes in a restricted subdocument and code-to-id index instead of the openly-readable workspace document"
```

---

### Task 4: Wire invite-code enrichment into `App.kt`

**Context:** `App.kt` holds the root `workspaces` state (populated by `observeWorkspaces`, which after Task 3 no longer carries real `inviteCode` values) and passes it straight into `MainLayout(...)`. This task adds a derived, per-user-authorized enrichment step so the `Workspace` objects that actually reach the UI have their real `inviteCode` filled in only for workspaces the current user is allowed to see it for (boss, or an approved member) — everyone else keeps seeing `inviteCode = ""` for workspaces they're not authorized for, which Task 5 turns into "don't show the line at all."

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/App.kt`

**Interfaces:**
- Consumes: `workspaceRepo.getInviteCode` from Task 2/3.
- Produces: nothing new for other files — this task only changes what value flows into the existing `workspaces = workspaces` argument at the `MainLayout(...)` call site.

- [ ] **Step 1: Add enrichment state and effect near the existing `workspaces` state**

Find (around line 93-94):

```kotlin
    var currentWorkspace by remember { mutableStateOf<Workspace?>(null) }
    var workspaces by remember { mutableStateOf<List<Workspace>>(emptyList()) }
```

Change to:

```kotlin
    var currentWorkspace by remember { mutableStateOf<Workspace?>(null) }
    var workspaces by remember { mutableStateOf<List<Workspace>>(emptyList()) }
    // wsId -> gerçek davet kodu. Yalnız CARİ KULLANICININ yetkili olduğu (boss ya da onaylı üyesi
    // olduğu) şantiyeler için doldurulur — bkz. WorkspacesScreen'in davet kodunu yalnız bu haritada
    // karşılığı varsa (boş değilse) göstermesi.
    var inviteCodesByWorkspaceId by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
```

- [ ] **Step 2: Fetch codes for workspaces the current user is authorized for**

Find the existing global-listeners effect (around line 115-119):

```kotlin
    // Global dinleyiciler: giriş / kurucu tespiti / şantiye listesi.
    LaunchedEffect(refreshTrigger) {
        usersRepo.observeGlobalUsers { registeredUsers = it; usersLoaded = true }
        workspaceRepo.observeWorkspaces { workspaces = it }
    }
```

Add a new effect right after it:

```kotlin
    // Yetkili olunan şantiyelerin GERÇEK davet kodunu ayrıca çeker (bkz. WorkspaceRepository.
    // getInviteCode — ana Şantiyeler dokümanında artık kod YOK, kısıtlı bir alt dokümanda).
    LaunchedEffect(workspaces, currentUser?.email, currentUser?.role) {
        val cu = currentUser ?: return@LaunchedEffect
        workspaces.forEach { ws ->
            val authorized = cu.role == "boss" || cu.approvedWorkspaceIds.split(",").contains(ws.id)
            if (authorized) {
                workspaceRepo.getInviteCode(ws.id) { code ->
                    inviteCodesByWorkspaceId = inviteCodesByWorkspaceId + (ws.id to code)
                }
            }
        }
    }
```

- [ ] **Step 3: Derive the enriched list and use it at the `MainLayout` call site**

Find (around line 662, inside the `MainLayout(...)` call):

```kotlin
                    workspaces = workspaces,
```

First, just above the `MainLayout(...)` call (find it via `com.astrag.mobile.web.presentation.navigation.MainLayout(` around line 659), add the derived value:

```kotlin
                val workspacesWithInviteCodes = remember(workspaces, inviteCodesByWorkspaceId) {
                    workspaces.map { it.copy(inviteCode = inviteCodesByWorkspaceId[it.id] ?: "") }
                }
                com.astrag.mobile.web.presentation.navigation.MainLayout(
```

Then change the argument itself:

```kotlin
                    workspaces = workspacesWithInviteCodes,
```

(Match indentation to the surrounding call — copy it from the existing `workspaces = workspaces,` line before replacing.)

- [ ] **Step 4: Keep the enrichment map in sync on create/update/delete**

Find `onWorkspaceCreated` (around line 364-371):

```kotlin
                    onWorkspaceCreated = { name ->
                        workspaceRepo.createWorkspace(name, currentUser!!.email) { ws, error ->
                            if (ws != null) {
                                createdWorkspaceName = ws.name
                                createdWorkspaceCode = ws.inviteCode
                                currentWorkspace = ws
                            }
                        }
                    },
```

Add one line so the newly-created workspace's code is immediately available to the enriched list too (not just the separate `createdWorkspaceCode` used by the setup screen):

```kotlin
                    onWorkspaceCreated = { name ->
                        workspaceRepo.createWorkspace(name, currentUser!!.email) { ws, error ->
                            if (ws != null) {
                                createdWorkspaceName = ws.name
                                createdWorkspaceCode = ws.inviteCode
                                currentWorkspace = ws
                                inviteCodesByWorkspaceId = inviteCodesByWorkspaceId + (ws.id to ws.inviteCode)
                            }
                        }
                    },
```

Find `onUpdateWorkspace` (around line 866-884):

```kotlin
                    onUpdateWorkspace = { id, name, inviteCode ->
                        workspaceRepo.updateWorkspace(id, name, inviteCode) { ok, _ ->
                            if (ok) {
                                // Firestore doküman ID'si asla değişmez; currentUser.workspaceId'ye
                                // dokunulmaz. Yalnız görünen ad/davet kodu güncellenir.
                                currentWorkspace = currentWorkspace?.let { applyWorkspaceRename(it, id, name, inviteCode) }
```

Add one line right after the `currentWorkspace` update:

```kotlin
                    onUpdateWorkspace = { id, name, inviteCode ->
                        workspaceRepo.updateWorkspace(id, name, inviteCode) { ok, _ ->
                            if (ok) {
                                // Firestore doküman ID'si asla değişmez; currentUser.workspaceId'ye
                                // dokunulmaz. Yalnız görünen ad/davet kodu güncellenir.
                                currentWorkspace = currentWorkspace?.let { applyWorkspaceRename(it, id, name, inviteCode) }
                                inviteCodesByWorkspaceId = inviteCodesByWorkspaceId + (id to inviteCode.trim())
```

Find the `deleteWorkspace` success branch (around line 853-864):

```kotlin
                    onDeleteWorkspace = { id ->
                        workspaceRepo.deleteWorkspace(id, workspaces.firstOrNull { it.id == id }?.name ?: id) { ok, _ ->
                            if (ok) {
                                // Şantiye tamamen siliniyor; olayı YAZACAK geçerli bir akış (kendi akışı
                                // artık yok) kalmıyor. Aktif şantiyenin akışına yazmak yanlış olurdu
                                // (o şantiyenin üyelerini ilgilendirmeyen, alakasız bir bildirim) —
                                // bu yüzden silme olayı hiçbir Canlı Akış'a yazılmaz.
                                if (currentUser?.workspaceId == id) {
                                    currentUser = currentUser!!.copy(workspaceId = "", workspaceStatus = "")
                                }
                            }
                        }
                    },
```

Add the map cleanup as the first line inside `if (ok) { ... }`:

```kotlin
                    onDeleteWorkspace = { id ->
                        workspaceRepo.deleteWorkspace(id, workspaces.firstOrNull { it.id == id }?.name ?: id) { ok, _ ->
                            if (ok) {
                                inviteCodesByWorkspaceId = inviteCodesByWorkspaceId - id
                                // Şantiye tamamen siliniyor; olayı YAZACAK geçerli bir akış (kendi akışı
                                // artık yok) kalmıyor. Aktif şantiyenin akışına yazmak yanlış olurdu
                                // (o şantiyenin üyelerini ilgilendirmeyen, alakasız bir bildirim) —
                                // bu yüzden silme olayı hiçbir Canlı Akış'a yazılmaz.
                                if (currentUser?.workspaceId == id) {
                                    currentUser = currentUser!!.copy(workspaceId = "", workspaceStatus = "")
                                }
                            }
                        }
                    },
```

- [ ] **Step 5: Compile-check**

Run: `.\gradlew.bat :shared:compileDebugKotlinAndroid`
Expected: still FAIL only in `WorkspacesScreen.kt` region if Task 5 isn't done yet — actually `App.kt`'s own changes should compile cleanly on their own (no signature changes to anything `WorkspacesScreen.kt` consumes yet). Expected: BUILD SUCCESSFUL for `:shared:compileDebugKotlinAndroid` after this task, since `WorkspacesScreen`'s existing `Workspace.inviteCode` field access already compiles fine (it's just going to be `""` at runtime for unauthorized workspaces until Task 5 hides it).

- [ ] **Step 6: Commit**

```bash
git add shared/src/commonMain/kotlin/com/astrag/mobile/web/App.kt
git commit -m "Fetch and merge real invite codes only for workspaces the current user is authorized to see them for"
```

---

### Task 5: Hide the invite-code line in the workspace list for unauthorized viewers

**Context:** After Task 4, `Workspace.inviteCode` reaching `WorkspacesScreen` is already `""` for any workspace the viewer isn't authorized for — but the top-level list card currently prints it unconditionally, which would show a bare "Davet Kodu: " label with nothing after the colon. This task hides the line entirely when there's no code to show, closing the last piece of the leak surface (the detail screen and edit dialog are only reachable for authorized workspaces already, per `isAuthorized` gating `onSelect` — they don't need a change).

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/workspace/WorkspacesScreen.kt:356-362`

**Interfaces:** None — purely a display condition on data already flowing in from Task 4.

- [ ] **Step 1: Gate the list-card invite-code text**

Find:

```kotlin
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ws.name,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "${Localization.t("Davet Kodu", lang)}: ${ws.inviteCode}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
```

Change to:

```kotlin
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ws.name,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    // Davet kodu yalnız CARİ KULLANICININ yetkili olduğu şantiyeler için
                                    // dolu gelir (bkz. App.kt inviteCodesByWorkspaceId) — boşsa hiç
                                    // gösterme (aksi halde herkese "Davet Kodu: " boş etiketi görünür).
                                    if (ws.inviteCode.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "${Localization.t("Davet Kodu", lang)}: ${ws.inviteCode}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
```

- [ ] **Step 2: Compile-check**

Run: `.\gradlew.bat :shared:compileDebugKotlinAndroid`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/workspace/WorkspacesScreen.kt
git commit -m "Hide the invite-code line on workspace list cards the current user isn't authorized to see the code for"
```

---

### Task 6: Full-app compile check and manual device verification hand-off

**Context:** Tasks 1-5 change five files across rules, data, and UI layers. This task is the final integration check plus a written hand-off of what the user needs to manually verify on a real device (this dev environment has no emulator/device).

**Files:** None (verification only).

**Interfaces:** None.

- [ ] **Step 1: Full Android debug compile**

Run: `.\gradlew.bat :androidApp:assembleDebug`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 2: Run existing unit tests**

Run: `.\gradlew.bat :shared:testDebugUnitTest`
Expected: BUILD SUCCESSFUL, including `WorkspaceRenameTest` (untouched by this plan, should still pass unchanged) and `WorkspaceMembershipTest`.

- [ ] **Step 3: Write the manual verification checklist for the user**

Tell the user, after Task 1's rules are published, to verify on a real device (or the Firebase Console data directly) before considering this shipped:
1. Create a new workspace as `boss`/`manager` — confirm a `ŞantiyeKodları/{code}` document and a `Şantiyeler/{id}/Gizli/kod` document both appear in the Firebase Console, and the `Şantiyeler/{id}` document itself has **no** `inviteCode` field.
2. As a second, unrelated account with no workspace, open the workspace list — confirm the new workspace's name is visible but its card shows **no** "Davet Kodu" line.
3. Join using the invite code on that second account (via the join-by-code screen) — confirm it still resolves and moves the account to "pending".
4. As the `boss`/`manager` who created it, open the workspace's edit dialog — confirm the current code pre-fills correctly, change it, save, and confirm the old code no longer resolves via join-by-code while the new one does (check that the old `ŞantiyeKodları/{oldCode}` doc is gone in the Console).
5. Delete the workspace — confirm both `ŞantiyeKodları/{code}` and `Şantiyeler/{id}/Gizli/kod` are gone from the Console afterward.

- [ ] **Step 4: Final summary commit (if any stray changes remain)**

```bash
git status
```

If everything was already committed per-task in Tasks 1-5, nothing further to commit here — this step is just a final `git status` sanity check that the working tree is clean.
