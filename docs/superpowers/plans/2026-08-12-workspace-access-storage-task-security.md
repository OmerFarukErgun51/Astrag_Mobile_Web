# Şantiye Erişim Kontrolü, Storage ve Görev Güvenlik Kuralları — Faz 2 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Close the three remaining security/structure gaps from the original 31-item request that Faz 1 didn't cover: unauthorized workspace access (client-side block), Firebase Storage security rules (currently nonexistent), and role/field-scoped Firestore rules for tasks.

**Architecture:** (1) A client-side authorization gate in the Şantiyeler list — everyone sees every workspace's name, but tapping one you're not an approved member of shows a blocking dialog instead of opening it. (2) A small Firestore "name → id" index collection, kept in sync by the existing create/rename/delete code, so Storage Rules (which can only do direct path lookups, not queries) can resolve the mutable `Şantiyeler/{name}/...` Storage path back to the stable workspace ID and check real membership. (3) Firestore rules for `GörevKategorileri` split by operation: create/delete restricted to the app's own existing `canAssign` roles (manager/engineer/foreman/boss), update open to those roles plus the task's own assignee — but the assignee's write is restricted to the exact field set the app's UI actually lets an assignee change.

**Tech Stack:** Kotlin Multiplatform (Compose Multiplatform, Android target only per this project's iOS policy), Firebase Firestore + Storage, Firestore/Storage Security Rules (declarative, hand-verified via Console Rules Playground — no local emulator in this repo).

## Global Constraints

- Repo root for all commands: `C:\Projects\Astrag_Mobile_Web` (not the OneDrive path — that's a stale junction).
- Test command: `./gradlew :shared:testAndroidHostTest`. Build command: `./gradlew :shared:compileAndroidMain`. Installable APK: `./gradlew :androidApp:assembleDebug`, then `adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk` (use `MSYS_NO_PATHCONV=1` prefix on this repo's Windows/git-bash shell so adb's `/sdcard/...`-style paths aren't mangled — device-side paths only, not needed for this local path).
- Commit style: natural English sentences, no `feat()/fix()` prefixes, no AI/Claude co-author trailers — the user commits by hand as a normal person.
- Do not touch anything under `shared/src/iosMain/` — iOS work only happens when the user explicitly asks for it. iOS targets are commented out in `shared/build.gradle.kts`, so widening a `commonMain` interface here is safe (no iOS actual to keep in sync).
- Neither `firestore.rules` nor the new `storage.rules` can be deployed by the agent — there is no Firebase CLI/`firebase.json`/`functions/` in this repo. Every task touching a rules file ends with a manual hand-off: paste into Firebase Console → Firestore/Storage → Rules → Rules Playground → test the listed scenarios → Publish.
- Firebase-actual Kotlin code (Android SDK calls) has no automated test harness in this repo (no emulator). Verification for those tasks is: build succeeds + careful self-review of the async/batch logic + (where practical) manual device check. This matches the established convention from Faz 1.
- This project's role hierarchy (already defined in `shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/RolePermissions.kt`): `roleLevel` boss=6, manager=5, hr=4, engineer=3, foreman=2, worker=1, unassigned=0. Task assignment authority (`canAssign` in `TasksScreen.kt:141`) is `manager`, `engineer`, `foreman` — **not** the same set as `RolePermissions.canManageWorkers` (which is boss/manager/hr/engineer). Do not conflate the two when writing rules — this plan's task-permission rule must match `canAssign`, not `canManageWorkers`.

---

### Task 1: Show every workspace's name, block unauthorized access with a dialog

**Context:** Today, `WorkspacesViewModel.computeDerivedState` (in `WorkspacesViewModel.kt`) filters the list down to only the workspaces the current user is already an approved member of (unless they're `boss`) — an unauthorized workspace's name doesn't appear at all. ADIM 4 of the original spec wants the opposite: the name stays visible in the list for everyone who can see the Şantiyeler tab, but tapping into one you're not approved for shows "Bu şantiyeye erişim yetkiniz bulunmamaktadır" instead of opening it. Separately, `AddUserToWorkspaceDialog` (in `WorkspacesScreen.kt`) currently excludes anyone with `role == "manager"` from the "Çalışan Ekle" candidate list unconditionally — which means a `boss` can never use that dialog to add an already-registered manager to a second workspace, even though `RolePermissions.assignableRolesFor("boss")` already includes `"manager"` as a role boss is allowed to grant. This task fixes both.

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/workspace/WorkspacesViewModel.kt`
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/workspace/WorkspacesScreen.kt`

**Interfaces:**
- No public function signatures change. `WorkspacesUiState.visibleWorkspaces` changes *meaning* (was "workspaces I'm approved for", becomes "every workspace, for list display only") — nothing outside this file reads that field.

- [ ] **Step 1: Stop filtering the list by membership**

In `WorkspacesViewModel.kt`, replace `computeDerivedState`'s `visible` computation:

```kotlin
    private fun computeDerivedState(state: WorkspacesUiState): WorkspacesUiState {
        val visible = if (currentUser.role == "boss") {
            state.workspaces
        } else {
            val ids = currentUser.approvedWorkspaceIds.split(",").filter { it.isNotBlank() }
            state.workspaces.filter { ids.contains(it.id) }
        }
```

with:

```kotlin
    private fun computeDerivedState(state: WorkspacesUiState): WorkspacesUiState {
        // ADIM 4: herkes TÜM şantiyelerin adını görür (liste seviyesinde artık üyelik filtresi yok).
        // Erişim kontrolü artık tıklama anında yapılır — bkz. WorkspacesScreen.kt'deki onSelect gate'i.
        // Böylece bir şantiyeye üye olmayan biri o şantiyenin detayını (WorkspaceDetailCatalog) hiçbir
        // zaman açamaz; adı görünür ama içeriği açılmaz.
        val visible = state.workspaces
```

The rest of the function (the `active` computation and `state.copy(...)`) is unchanged.

- [ ] **Step 2: Gate the click in `WorkspacesList`**

In `WorkspacesScreen.kt`, find the `WorkspacesList` composable's card rendering (the `items(filtered, key = { it.id }) { ws -> ... AppCard(modifier = Modifier.fillMaxWidth().clickable { onSelect(ws) }) ...}` block). Add authorization state and a blocking dialog, and change the `clickable` to check authorization first:

```kotlin
    var unauthorizedWorkspace by remember { mutableStateOf<Workspace?>(null) }

    if (unauthorizedWorkspace != null) {
        AlertDialog(
            onDismissRequest = { unauthorizedWorkspace = null },
            title = { Text(Localization.t("Erişim Yok", lang), fontWeight = FontWeight.Bold) },
            text = { Text(Localization.t("Bu şantiyeye erişim yetkiniz bulunmamaktadır. Lütfen müdürünüzle iletişime geçin.", lang)) },
            confirmButton = {
                Button(onClick = { unauthorizedWorkspace = null }) { Text(Localization.t("Tamam", lang)) }
            }
        )
    }
```

Then change the card's click handler. The current code is:

```kotlin
                    AppCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(ws) }
                    ) {
```

Replace with:

```kotlin
                    val isAuthorized = user.role == "boss" ||
                        user.approvedWorkspaceIds.split(",").contains(ws.id)
                    AppCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (isAuthorized) onSelect(ws) else unauthorizedWorkspace = ws
                            }
                    ) {
```

`user: User` is already a parameter of `WorkspacesList` — no signature change needed. Place the `var unauthorizedWorkspace` declaration and the `if (unauthorizedWorkspace != null)` dialog block near the top of `WorkspacesList`, alongside its other `var show...` state (`showCreateDialog`, `workspaceToDelete`, etc.), not inside the `items {}` lambda (it must be scoped to the whole list, not per-item).

- [ ] **Step 3: Let boss add an existing manager to another workspace**

In `WorkspacesScreen.kt`'s `AddUserToWorkspaceDialog`, the current filter is:

```kotlin
    val assignableUsers = remember(allUsers, workspaceId) {
        allUsers.filter { !it.workspaceIds.split(",").contains(workspaceId) && it.role != "manager" && it.role != "boss" }
    }
```

Replace with:

```kotlin
    // Yönetici (manager) rolü genel olarak listeden hariç tutulur — ama Müdür (boss) başka bir
    // şantiyeye zaten var olan bir yöneticiyi ekleyebilmeli (RolePermissions.assignableRolesFor("boss")
    // zaten "manager" rolünü Müdür'ün atayabileceği roller arasında sayıyor).
    val assignableUsers = remember(allUsers, workspaceId, currentUser.role) {
        allUsers.filter {
            !it.workspaceIds.split(",").contains(workspaceId) &&
                it.role != "boss" &&
                (it.role != "manager" || currentUser.role == "boss")
        }
    }
```

- [ ] **Step 4: Build**

Run: `./gradlew :shared:compileAndroidMain`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 5: Manual device verification**

Install to device. As a `manager` who is only approved for workspace A (not workspace B): open the Şantiyeler tab, confirm workspace B's name is now visible in the list; tap it; confirm the "Erişim Yok" dialog appears and the list does *not* navigate into B's detail view. As `boss`: open workspace B's detail, use "Çalışan Ekle", confirm a user whose role is already `"manager"` (and who isn't already a member of B) now appears in the candidate list and can be added.

- [ ] **Step 6: Commit**

```bash
git add shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/workspace/WorkspacesViewModel.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/workspace/WorkspacesScreen.kt
git commit -m "Show every workspace's name in the list but block opening ones you're not approved for, and let the boss add an existing manager to another workspace"
```

---

### Task 2: Maintain a Firestore name→id index for workspaces

**Context:** Firebase Storage paths in this app are `Şantiyeler/{workspaceName}/...` — keyed by the workspace's mutable *display name*, not its stable Firestore document ID (this was a deliberate earlier decision; renaming a workspace already migrates its Storage folder, per `migrateStorageFolder` in `WorkspaceRepository.android.kt`). Storage Security Rules need to verify "is the caller an approved member of the workspace this Storage path belongs to" — but a Storage rule's `firestore.get()` function can only fetch a document at a known path, it cannot run a `whereEqualTo` query. Since the workspace's Firestore document ID is fixed at creation (a slug of the *original* name) and no longer matches the *current* name after a rename, Storage rules can't reliably go from "current name" back to "the doc ID whose `approvedWorkspaceIds` list to check" without a dedicated index. This task adds that index: `ŞantiyeAdIndeksi/{currentName}` → `{ id: <workspace's real Firestore doc ID> }`, kept in sync wherever the workspace's name is set.

**Files:**
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/WorkspaceRepository.android.kt`

**Interfaces:**
- No public interface (`WorkspaceRepository` class in `commonMain`) changes — this task only adds internal bookkeeping inside the Android actual's existing `createWorkspace`, `updateWorkspace`, and `deleteWorkspace` lambdas.
- Produces (for Task 3 to consume, as a Firestore path convention, not a Kotlin symbol): the collection name `"ŞantiyeAdIndeksi"`, with documents shaped `{ id: string }` keyed by the workspace's current display name.

- [ ] **Step 1: Add the index constant and a write helper**

Near the top of `WorkspaceRepository.android.kt`, alongside the existing `private const val WORKSPACES = "Şantiyeler"`, add:

```kotlin
private const val AD_INDEKSI = "ŞantiyeAdIndeksi"
```

Then add this private helper function (place it near `migrateStorageFolder`, since it's called from the same code paths):

```kotlin
/** Şantiyenin GÜNCEL adını, gerçek Firestore doküman ID'sine eşleyen indeks kaydını yazar/günceller.
 *  Storage Rules bu indeksi kullanarak "Şantiyeler/{ad}/..." yolundaki AD'den gerçek ID'ye ulaşır
 *  (Storage kuralları sorgu çalıştıramaz, yalnız doğrudan yol okuyabilir). */
private fun writeNameIndex(db: FirebaseFirestore, name: String, workspaceId: String, onComplete: () -> Unit) {
    db.collection(AD_INDEKSI).document(name)
        .set(mapOf("id" to workspaceId))
        .addOnCompleteListener { onComplete() }
}

/** Eski ad indeks kaydını siler (isim değişince veya şantiye silinince çağrılır). */
private fun deleteNameIndex(db: FirebaseFirestore, name: String, onComplete: () -> Unit) {
    db.collection(AD_INDEKSI).document(name)
        .delete()
        .addOnCompleteListener { onComplete() }
}
```

- [ ] **Step 2: Write the index on workspace creation**

In `createWorkspace`'s lambda, the current success path is:

```kotlin
                db.collection(WORKSPACES).document(docId)
                    .set(data)
                    .addOnSuccessListener {
                        onDone(Workspace(docId, displayName, inviteCode, creatorEmail, System.currentTimeMillis()), null)
                    }
                    .addOnFailureListener { e ->
                        onDone(null, e.message)
                    }
```

Change it to write the index entry before calling `onDone`:

```kotlin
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
```

- [ ] **Step 3: Keep the index in sync on rename**

In `updateWorkspace`'s lambda (already restructured in Faz 1 to set/clear `isMigrating` around the Storage folder move), the `migrateStorage` branch currently is:

```kotlin
                        if (migrateStorage) {
                            wsRef.update("isMigrating", true).addOnCompleteListener {
                                migrateStorageFolder(oldStorageName, newName) {
                                    wsRef.update(updateFields)
                                        .addOnSuccessListener { finish(true, null) }
                                        .addOnFailureListener { e -> finish(false, e.message) }
                                }
                            }
                        } else {
```

Add the index swap right after the Storage folder migration completes and before the Firestore field update, so the index always reflects a name that's either the OLD (pre-migration) or NEW (post-migration) location, never a mid-migration gap where a genuinely valid Storage path resolves to nothing:

```kotlin
                        if (migrateStorage) {
                            wsRef.update("isMigrating", true).addOnCompleteListener {
                                migrateStorageFolder(oldStorageName, newName) {
                                    writeNameIndex(db, newName, id) {
                                        deleteNameIndex(db, oldStorageName) {
                                            wsRef.update(updateFields)
                                                .addOnSuccessListener { finish(true, null) }
                                                .addOnFailureListener { e -> finish(false, e.message) }
                                        }
                                    }
                                }
                            }
                        } else {
```

(This task's brief text may show the surrounding `updateWorkspace` function with slightly different line numbers than what's currently in the file, since Faz 1 tasks touched this function too — locate the `if (migrateStorage) { ... } else { ... }` block by content, not by a specific line number.)

- [ ] **Step 4: Delete the index entry when a workspace is deleted**

In `deleteWorkspace`'s lambda, the current body is:

```kotlin
            deleteWorkspace = { id, name, onDone ->
                deleteWorkspaceStorage(name) {
                    deleteWorkspaceFirestore(db, id) {
                        clearWorkspaceReferencesFromAllUsers(db, id) {
                            db.collection(WORKSPACES).document(id)
                                .delete()
                                .addOnSuccessListener { onDone(true, "") }
                                .addOnFailureListener { e -> onDone(false, e.message ?: "Bilinmeyen hata") }
                        }
                    }
                }
            },
```

Add the index cleanup right before the final document delete:

```kotlin
            deleteWorkspace = { id, name, onDone ->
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

- [ ] **Step 5: Build**

Run: `./gradlew :shared:compileAndroidMain`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 6: Manual device + Console verification**

Install to device. Create a new workspace named e.g. "İndeksTest" — in Firebase Console, confirm a document now exists at `ŞantiyeAdIndeksi/İndeksTest` with field `id` equal to the workspace's actual Firestore document ID (visible on the `Şantiyeler/{id}` document itself, or the `id` field inside it). Rename the workspace to "İndeksTest2" — confirm `ŞantiyeAdIndeksi/İndeksTest2` now exists with the same `id`, and `ŞantiyeAdIndeksi/İndeksTest` is gone. Delete the workspace — confirm `ŞantiyeAdIndeksi/İndeksTest2` is gone too.

- [ ] **Step 7: Commit**

```bash
git add shared/src/androidMain/kotlin/com/astrag/mobile/web/data/WorkspaceRepository.android.kt
git commit -m "Maintain a name-to-id index for workspaces so Storage rules can resolve a mutable display name back to a stable id"
```

---

### Task 3: Write Firebase Storage security rules

**Context:** This repo has no `storage.rules` file at all today — Storage access currently depends entirely on whatever default rules exist in the Firebase Console (unknown from this repo; the user must check). This task adds a `storage.rules` file scoping access to `Şantiyeler/{name}/**` down to signed-in users who are an approved member (via the Task 2 index) of the workspace that name currently belongs to, plus an unconditional allow for `boss`.

**Files:**
- Create: `storage.rules` (repo root, alongside the existing `firestore.rules`)

**Interfaces:**
- Consumes: the `ŞantiyeAdIndeksi/{name}` → `{ id }` documents written by Task 2, and the existing `Kullanıcılar/{email}` → `{ role, approvedWorkspaceIds }` documents.

- [ ] **Step 1: Write the rules file**

```javascript
rules_version = '2';
service firebase.storage {
  match /b/{bucket}/o {

    // =========================================================================
    //  ASTRAG — Storage erişimi: yalnız o şantiyenin ONAYLI üyesi (+ Müdür)
    //
    //  Şantiyeler/{workspaceName}/... yolu, şantiyenin GÜNCEL (değişebilen) görünen
    //  adını kullanır — Firestore doküman ID'si değil. Bu kural, Firestore'daki
    //  ŞantiyeAdIndeksi/{workspaceName} indeksini okuyarak adı gerçek (sabit) ID'ye
    //  çevirir, sonra o ID'nin çağıran kullanıcının approvedWorkspaceIds listesinde
    //  olup olmadığına bakar.
    //
    //  ⚠️ YAYINLAMADAN ÖNCE Firebase Console → Storage → Rules → Rules Playground'da TEST ET.
    // =========================================================================

    function signedIn() {
      return request.auth != null && request.auth.token.email != null;
    }

    function myEmail() {
      return request.auth.token.email.lower();
    }

    function myUserDoc() {
      return firestore.get(/databases/(default)/documents/Kullanıcılar/$(myEmail())).data;
    }

    function isBoss() {
      return signedIn() && myUserDoc().get('role', '') == 'boss';
    }

    // workspaceName -> gerçek şantiye ID'si (indeks yoksa null döner, aşağıda kontrol edilir).
    function workspaceIdFor(workspaceName) {
      return firestore.get(/databases/(default)/documents/ŞantiyeAdIndeksi/$(workspaceName)).data.get('id', '');
    }

    function isApprovedMember(workspaceName) {
      return signedIn() &&
        exists(/databases/(default)/documents/ŞantiyeAdIndeksi/$(workspaceName)) &&
        workspaceIdFor(workspaceName) in myUserDoc().get('approvedWorkspaceIds', '').split(',');
    }

    match /Şantiyeler/{workspaceName}/{allPaths=**} {
      allow read, write: if isBoss() || isApprovedMember(workspaceName);
    }
  }
}
```

- [ ] **Step 2: Write out the manual Rules Playground test scenarios**

This repo has no Storage emulator, so verification is manual, in the Firebase Console → Storage → Rules → Playground:

1. **Approved member reads their own workspace's file:** Simulate `get` on `Şantiyeler/İndeksTest/GörevKanıtı/sorunlar/kategori1/gorev1.jpg`, authenticated as a user whose `Kullanıcılar/{email}` doc has `approvedWorkspaceIds` containing the ID that `ŞantiyeAdIndeksi/İndeksTest` points to. Expected: **allowed**.
2. **Non-member denied:** Same path, authenticated as a user whose `approvedWorkspaceIds` does *not* contain that workspace's ID. Expected: **denied**.
3. **Boss always allowed:** Same path, authenticated as a user whose role is `boss` (regardless of `approvedWorkspaceIds`). Expected: **allowed**.
4. **Renamed workspace still resolves:** After renaming "İndeksTest" to "İndeksTest2" in the app (which Task 2 keeps the index in sync for), simulate `get` on `Şantiyeler/İndeksTest2/...` for the same approved member. Expected: **allowed**. Simulate the *old* path `Şantiyeler/İndeksTest/...`. Expected: **denied** (no index entry left for the old name — this is correct, since Task 2 also migrates the actual files, so nothing should legitimately be read from the old path anymore).

- [ ] **Step 3: Hand off to the user for publishing**

Tell the user (do not attempt this yourself — no Firebase CLI/project exists in this repo): "Firebase Console → Storage → Rules → paste the contents of `storage.rules` → run the 4 Playground scenarios above → Publish."

- [ ] **Step 4: Commit**

```bash
git add storage.rules
git commit -m "Add Firebase Storage security rules scoped to approved workspace members"
```

---

### Task 4: Scope Firestore task rules by role and, for assignees, by field

**Context:** The current `firestore.rules` grants blanket `read, write` on `GörevKategorileri/{document=**}` to any approved workspace member — a `worker` can currently delete any task, change its assignee, or edit fields the app's own UI never lets them touch (e.g. `creatorEmail`, `title`, `priority`). The app's own client-side rules already only show the "Görev Ver" (create) and delete controls to `canAssign` roles (`manager`, `engineer`, `foreman` — confirmed at `TasksScreen.kt:141` and the delete button's `if (canAssign)` guard), and only let the task's own assignee edit a fixed set of fields while the task is in an editable state (confirmed by reading every `task.copy(...)` call reachable from the `canEdit` branch of `TaskCard` in `TasksScreen.kt`: `status`, `note`, `currentValue`, `assignees`, `startedAt`, `evidencePhotoUrl`, `resolvedByName`, `resolvedByEmail`, `resolvedAt`, `blockedReason`, `completedAt`). This task makes the server-side rule match what the client already enforces, so a modified/malicious client can't bypass those checks by calling the Firestore SDK directly.

**Files:**
- Modify: `firestore.rules`

**Interfaces:** None (declarative rules file).

- [ ] **Step 1: Add a `canAssignRole` helper and split the `GörevKategorileri` rule**

In `firestore.rules`, add this helper function near the existing `rank`/`memberOf` functions (inside the `match /databases/{database}/documents {` block, before the `match /Kullanıcılar/{email}` block):

```javascript
    // Görev oluşturma/silme yetkisi olan roller — uygulamanın kendi TasksScreen.kt:141
    // canAssign tanımıyla birebir aynı olmalı (Yönetici, Mühendis, Formen, Müdür).
    function canAssignRole(role) {
      return role == 'boss' || role == 'manager' || role == 'engineer' || role == 'foreman';
    }
```

Then replace the current single-line rule:

```javascript
      match /GörevKategorileri/{document=**}{ allow read, write: if signedIn() && memberOf(wsId); }
```

with a scoped version. `GörevKategorileri` has three shapes of document under it: the category document itself (`GörevKategorileri/{catId}`), a task document (`GörevKategorileri/{catId}/Aktif|Tamamlanan/{taskId}`), and a task's conversation message (`GörevKategorileri/{catId}/Aktif|Tamamlanan/{taskId}/Mesajlar/{msgId}`). Category documents and conversation messages keep the existing blanket membership rule (anyone approved can create a category or send/read a task message); only the **task document** itself gets the tighter split:

```javascript
      // Kategori belgeleri: onaylı üye herkes okuyup yazabilir (kategori oluşturma/silme/rename).
      match /GörevKategorileri/{catId} {
        allow read, write: if signedIn() && memberOf(wsId);
      }

      // Görev dokümanları (Aktif ve Tamamlanan, aynı kural):
      //  - Oluşturma/silme: yalnız canAssignRole (Yönetici/Mühendis/Formen/Müdür) — uygulamanın
      //    kendi "Görev Ver" ve silme butonlarıyla aynı yetki seviyesi.
      //  - Güncelleme: canAssignRole HER ALANI değiştirebilir; görevin kendi ATANANI (assigneeEmail
      //    kendi e-postasıysa) yalnız şu alanları değiştirebilir: status, note, currentValue,
      //    assignees, startedAt, evidencePhotoUrl, resolvedByName, resolvedByEmail, resolvedAt,
      //    blockedReason, completedAt.
      match /{status}/{taskId} {
        allow read: if signedIn() && memberOf(wsId) && (status == 'Aktif' || status == 'Tamamlanan');
        allow create, delete: if signedIn() && memberOf(wsId) && canAssignRole(myRole())
          && (status == 'Aktif' || status == 'Tamamlanan');
        allow update: if signedIn() && memberOf(wsId) && (status == 'Aktif' || status == 'Tamamlanan') && (
          canAssignRole(myRole())
          ||
          (resource.data.get('assigneeEmail', '') == myEmail()
            && request.resource.data.diff(resource.data).affectedKeys().hasOnly([
                 'status', 'note', 'currentValue', 'assignees', 'startedAt',
                 'evidencePhotoUrl', 'resolvedByName', 'resolvedByEmail', 'resolvedAt',
                 'blockedReason', 'completedAt'
               ]))
        );
      }

      // Görev konuşması (Aktif|Tamamlanan/{taskId}/Mesajlar/{msgId}): onaylı üye herkes
      // okuyup mesaj yazabilir/silebilir (tamamlanan görev konuşmasını temizleme dahil —
      // uygulama tarafında bu zaten yalnız yönetici/mühendise gösteriliyor).
      match /{status}/{taskId}/Mesajlar/{msgId} {
        allow read, write: if signedIn() && memberOf(wsId) && (status == 'Aktif' || status == 'Tamamlanan');
      }
```

Place this whole block where the old single-line `GörevKategorileri` rule was, still nested inside `match /Şantiyeler/{wsId} { ... }` alongside `İzinler`/`Fişler`/`CanlıAkış`/`Görevler`.

- [ ] **Step 2: Write out the manual Rules Playground test scenarios**

1. **Manager creates a task:** Simulate `create` on `Şantiyeler/{ws}/GörevKategorileri/{cat}/Aktif/{taskId}`, authenticated as a `manager` who is an approved member of `{ws}`. Expected: **allowed**.
2. **Worker cannot create a task:** Same simulation, authenticated as a `worker` approved member. Expected: **denied**.
3. **Worker cannot delete a task:** Simulate `delete` on the same path as a `worker`. Expected: **denied**. Same simulation as a `foreman`. Expected: **allowed**.
4. **Assignee can update their allowed fields:** Simulate `update` on an existing task document where `resource.data.assigneeEmail` is the simulated user's own email, `request.resource.data` differing only in `status` (e.g. `"pending"` → `"in_progress"`). Expected: **allowed**.
5. **Assignee cannot smuggle in a disallowed field:** Same simulation, but `request.resource.data` also changes `priority` or `title` alongside `status`. Expected: **denied**.
6. **Non-assignee worker cannot update at all:** Simulate `update` on a task where `resource.data.assigneeEmail` is a *different* email than the simulated user's, changing only `status`. Expected: **denied**.
7. **Category and message operations unaffected:** Simulate `create` on `Şantiyeler/{ws}/GörevKategorileri/{newCat}` (a category document, not a task) as a `worker`. Expected: **allowed** (categories keep the original blanket membership rule — this task doesn't restrict them, and the app's own "Kategori Ekle" button already has no client-side role check to match, so don't over-tighten this).

- [ ] **Step 3: Hand off to the user for publishing**

Tell the user: "Firebase Console → Firestore Database → Rules → paste the updated `firestore.rules` → run the 7 Playground scenarios above → Publish."

- [ ] **Step 4: Commit**

```bash
git add firestore.rules
git commit -m "Restrict task create/delete to assign-capable roles, and scope an assignee's own task edits to the fields the app actually lets them change"
```

---

## Faz 2 Özeti

Bu plan ADIM 4, 24, 25'i tam olarak uyguluyor. ADIM 4'ün "Müdür şantiyelere yönetici atayabilmeli" kısmı, mevcut onay akışındaki rol seçici (`assignableRolesFor`) üzerinden zaten mümkündü (yalnız Müdür "manager" rolünü ATAYABİLİYORDU) — bu planda eksik olan, zaten KAYITLI bir yöneticinin "Çalışan Ekle" ile başka bir şantiyeye DOĞRUDAN eklenebilmesiydi, o kapatıldı.

**Bilinen sınırlama (ADIM 24):** Storage kuralları, Task 2'nin indeksine bağımlı — indeks yazımı best-effort (`addOnCompleteListener`, başarısızlık durumunda akışı durdurmuyor). Şantiye adı değişikliği sırasında indeks yazımı/silme adımlarından biri ağ hatasıyla başarısız olursa (nadir), o şantiyenin Storage erişimi indeks düzelene kadar geçici olarak reddedilebilir. Bunu otomatik onaran bir mekanizma (Faz 1'deki `.set(merge)` self-healing deseni gibi) ayrı bir iyileştirme olarak bırakıldı — şimdilik kapsam dışı.
