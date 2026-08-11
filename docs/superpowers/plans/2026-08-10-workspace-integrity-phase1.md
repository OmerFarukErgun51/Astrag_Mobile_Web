# Şantiye Veri Bütünlüğü ve Güvenliği — Faz 1 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix the workspace lifecycle's data-integrity and security gaps (delete cascade, rename-ID bug, ban list, race conditions, batch limits, self-escalation) without touching notifications, offline queueing, or UX polish — those are separate later-phase plans.

**Architecture:** Extract the pure CSV-membership math (`workspaceId`/`workspaceIds`/`approvedWorkspaceIds`) that today lives duplicated inline inside three different Firebase callbacks into one tested `commonMain` file, then wire that single source of truth into the Android Firestore actuals for delete-cascade, ban, and atomic-join. Firestore/Storage glue code (Android-actual) is verified by build + manual device/Console check, matching this codebase's existing convention (only pure logic gets `commonTest` coverage; Firebase actuals never did).

**Tech Stack:** Kotlin Multiplatform (Compose Multiplatform), Firebase Firestore + Storage (Android SDK), `kotlin.test` for `commonTest`.

## Global Constraints

- Repo root for all commands: `C:\Projects\Astrag_Mobile_Web` (NOT the OneDrive path — that's a stale junction per project memory).
- Test command: `./gradlew :shared:testAndroidHostTest` (NOT `testDebugUnitTest`).
- Build command: `./gradlew :androidApp:assembleDebug`.
- Commit style: natural English sentences, no `feat()/fix()` prefixes, no AI/Claude co-author trailers (user commits by hand as "a normal person").
- Do NOT touch `iosMain` in this plan (iOS work only happens when the user explicitly asks for it).
- Do NOT deploy `firestore.rules` yourself — no Firebase CLI/`firebase.json`/`functions/` exists in this repo. Task 7 ends with a manual paste-into-Console step for the user.
- Every task that touches `WorkspaceRepository.android.kt`, `UsersRepository.android.kt`, or `TasksRepository.android.kt` ends with "build + install to device (R68T304HG4E if connected) + manually verify in the Firebase Console" instead of an automated test — this repo has no Firestore emulator/rules-testing harness, and standing one up is out of scope for this plan.
- Out of scope for this plan (explicitly descoped, see summary at the end): ADIM 5 and ADIM 6 from the user's spec are resolved as a side effect of Task 2 / already satisfied by existing architecture — see the note after Task 2 and after Task 7. ADIM 15 (full per-field offline conflict resolution for tasks) needs a much larger redesign of ~15 `TasksScreen.kt` call sites and is deliberately NOT attempted here — see the closing summary.

---

### Task 1: Pure workspace-membership helpers (`WorkspaceMembership.kt`)

**Files:**
- Create: `shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/WorkspaceMembership.kt`
- Create: `shared/src/commonTest/kotlin/com/astrag/mobile/web/WorkspaceMembershipTest.kt`

**Interfaces:**
- Produces: `data class WorkspaceMembershipUpdate(val workspaceId: String, val workspaceIds: String, val approvedWorkspaceIds: String)`, `fun addWorkspaceReference(user: User, workspaceId: String, status: String): WorkspaceMembershipUpdate`, `fun removeWorkspaceReference(user: User, workspaceId: String): WorkspaceMembershipUpdate`, `fun applyWorkspaceBan(user: User, workspaceId: String, reason: String): User`, `fun banReasonFor(user: User, workspaceId: String): String?` — all consumed by Task 3 (delete cascade), Task 5 (ban), Task 6 (transaction).

- [ ] **Step 1: Write the failing tests**

```kotlin
package com.astrag.mobile.web

import com.astrag.mobile.web.domain.addWorkspaceReference
import com.astrag.mobile.web.domain.applyWorkspaceBan
import com.astrag.mobile.web.domain.banReasonFor
import com.astrag.mobile.web.domain.removeWorkspaceReference
import com.astrag.mobile.web.domain.model.User
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WorkspaceMembershipTest {

    private fun u(
        workspaceId: String = "",
        workspaceIds: String = "",
        approvedWorkspaceIds: String = ""
    ): User = User(
        username = "u", email = "u@test.com", name = "U", role = "worker", hireDate = "",
        workspaceId = workspaceId, workspaceIds = workspaceIds, approvedWorkspaceIds = approvedWorkspaceIds
    )

    @Test
    fun addWorkspaceReference_pendingJoin_addsToWorkspaceIdsOnly() {
        val result = addWorkspaceReference(u(), "ws1", "pending")
        assertEquals("ws1", result.workspaceId)
        assertEquals("ws1", result.workspaceIds)
        assertEquals("", result.approvedWorkspaceIds)
    }

    @Test
    fun addWorkspaceReference_approved_addsToBothLists() {
        val result = addWorkspaceReference(u(workspaceIds = "ws0", approvedWorkspaceIds = "ws0"), "ws1", "approved")
        assertEquals("ws1", result.workspaceId)
        assertEquals("ws0,ws1", result.workspaceIds)
        assertEquals("ws0,ws1", result.approvedWorkspaceIds)
    }

    @Test
    fun addWorkspaceReference_isIdempotent() {
        val existing = u(workspaceId = "ws1", workspaceIds = "ws1", approvedWorkspaceIds = "ws1")
        val result = addWorkspaceReference(existing, "ws1", "approved")
        assertEquals("ws1", result.workspaceIds)
        assertEquals("ws1", result.approvedWorkspaceIds)
    }

    @Test
    fun removeWorkspaceReference_notActiveWorkspace_keepsActiveIdUnchanged() {
        val existing = u(workspaceId = "ws1", workspaceIds = "ws1,ws2", approvedWorkspaceIds = "ws1,ws2")
        val result = removeWorkspaceReference(existing, "ws2")
        assertEquals("ws1", result.workspaceId)
        assertEquals("ws1", result.workspaceIds)
        assertEquals("ws1", result.approvedWorkspaceIds)
    }

    @Test
    fun removeWorkspaceReference_activeWorkspace_fallsBackToNextApproved() {
        val existing = u(workspaceId = "ws1", workspaceIds = "ws1,ws2", approvedWorkspaceIds = "ws1,ws2")
        val result = removeWorkspaceReference(existing, "ws1")
        assertEquals("ws2", result.workspaceId)
        assertEquals("ws2", result.workspaceIds)
        assertEquals("ws2", result.approvedWorkspaceIds)
    }

    @Test
    fun removeWorkspaceReference_lastWorkspace_activeIdBecomesBlank() {
        val existing = u(workspaceId = "ws1", workspaceIds = "ws1", approvedWorkspaceIds = "ws1")
        val result = removeWorkspaceReference(existing, "ws1")
        assertEquals("", result.workspaceId)
        assertEquals("", result.workspaceIds)
        assertEquals("", result.approvedWorkspaceIds)
    }

    @Test
    fun applyWorkspaceBan_addsReasonForWorkspace() {
        val result = applyWorkspaceBan(u(), "ws1", "Devamsızlık")
        assertEquals("Devamsızlık", banReasonFor(result, "ws1"))
    }

    @Test
    fun applyWorkspaceBan_overwritesPreviousReasonForSameWorkspace() {
        val banned = applyWorkspaceBan(u(), "ws1", "İlk sebep")
        val rebanned = applyWorkspaceBan(banned, "ws1", "İkinci sebep")
        assertEquals("İkinci sebep", banReasonFor(rebanned, "ws1"))
    }

    @Test
    fun banReasonFor_notBanned_returnsNull() {
        assertNull(banReasonFor(u(), "ws1"))
    }
}
```

- [ ] **Step 2: Run tests to verify they fail (compile error — module doesn't exist yet)**

Run: `./gradlew :shared:testAndroidHostTest --tests "com.astrag.mobile.web.WorkspaceMembershipTest"`
Expected: FAIL — unresolved reference `com.astrag.mobile.web.domain.addWorkspaceReference` (and siblings).

- [ ] **Step 3: Add `bannedWorkspaces` to the `User` model**

Modify `shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/User.kt` — add one field after `approvedAt`:

```kotlin
    val approvedAt: String = "",
    // ŞantiyeID -> Atılma Nedeni. Bir yetkili çalışanı bir şantiyeden çıkarırken sebep girerse burada tutulur;
    // aynı kişi tekrar aynı şantiyeye katılım isteği gönderdiğinde onay ekranında uyarı olarak gösterilir.
    val bannedWorkspaces: Map<String, String> = emptyMap()
) {
```

(This replaces the existing closing `) {` line of the `User` data class — the `remainingLeaveDays` computed property block stays unchanged below it.)

- [ ] **Step 4: Write the minimal implementation**

```kotlin
package com.astrag.mobile.web.domain

import com.astrag.mobile.web.domain.model.User

/** workspaceId/workspaceIds/approvedWorkspaceIds alanlarının yeni değerleri (CSV alanlar, Firestore şemasıyla birebir). */
data class WorkspaceMembershipUpdate(
    val workspaceId: String,
    val workspaceIds: String,
    val approvedWorkspaceIds: String
)

private fun csvList(csv: String): List<String> = csv.split(",").filter { it.isNotBlank() }

/**
 * Kullanıcı bir şantiyeye katılım isteği gönderdiğinde ya da bir yetkili onu onayladığında
 * workspaceId/workspaceIds/approvedWorkspaceIds alanlarının alacağı yeni değerleri hesaplar.
 * status == "approved" ise approvedWorkspaceIds'e de eklenir; "pending" ise yalnız workspaceIds'e
 * eklenir ve approved listesinden çıkarılır (yeniden onay bekliyor demektir).
 */
fun addWorkspaceReference(user: User, workspaceId: String, status: String): WorkspaceMembershipUpdate {
    val ids = csvList(user.workspaceIds).toMutableList()
    if (!ids.contains(workspaceId)) ids.add(workspaceId)

    val approved = csvList(user.approvedWorkspaceIds).toMutableList()
    if (status == "approved") {
        if (!approved.contains(workspaceId)) approved.add(workspaceId)
    } else if (status == "pending") {
        approved.remove(workspaceId)
    }

    return WorkspaceMembershipUpdate(
        workspaceId = workspaceId,
        workspaceIds = ids.distinct().joinToString(","),
        approvedWorkspaceIds = approved.distinct().joinToString(",")
    )
}

/**
 * Bir kullanıcı şantiyeden çıkarıldığında (kick) ya da şantiye tamamen silindiğinde
 * workspaceId/workspaceIds/approvedWorkspaceIds alanlarının alacağı yeni değerleri hesaplar.
 * Çıkarılan şantiye o an aktif şantiyesiyse, kalan onaylı şantiyelerden ilkine geçilir;
 * hiç kalmadıysa aktif şantiye boşa düşer (çağıran taraf status alanını ayrıca "" yapmalı).
 */
fun removeWorkspaceReference(user: User, workspaceId: String): WorkspaceMembershipUpdate {
    val ids = csvList(user.workspaceIds).filter { it != workspaceId }
    val approved = csvList(user.approvedWorkspaceIds).filter { it != workspaceId }
    val newActiveId = if (user.workspaceId == workspaceId) approved.firstOrNull() ?: "" else user.workspaceId
    return WorkspaceMembershipUpdate(
        workspaceId = newActiveId,
        workspaceIds = ids.joinToString(","),
        approvedWorkspaceIds = approved.joinToString(",")
    )
}

/** Kullanıcıyı bir şantiyeden "atılma nedeni"yle işaretler (kara liste). Aynı şantiye için tekrar çağrılırsa sebep güncellenir. */
fun applyWorkspaceBan(user: User, workspaceId: String, reason: String): User =
    user.copy(bannedWorkspaces = user.bannedWorkspaces + (workspaceId to reason))

/** Kullanıcının belirli bir şantiyeden daha önce atılıp atılmadığını ve varsa sebebini döner. */
fun banReasonFor(user: User, workspaceId: String): String? = user.bannedWorkspaces[workspaceId]
```

- [ ] **Step 5: Run tests to verify they pass**

Run: `./gradlew :shared:testAndroidHostTest --tests "com.astrag.mobile.web.WorkspaceMembershipTest"`
Expected: PASS (9 tests).

- [ ] **Step 6: Commit**

```bash
git add shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/WorkspaceMembership.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/User.kt shared/src/commonTest/kotlin/com/astrag/mobile/web/WorkspaceMembershipTest.kt
git commit -m "Add pure workspace-membership helpers and a ban-reason field on User"
```

---

### Task 2: Şantiye adı değişince Firestore ID sabit kalsın (rename bug fix)

**Context:** `WorkspaceRepository.android.kt`'s `updateWorkspace` already never changes the Firestore document ID (only `name`/`inviteCode` fields via `.update()`). But `App.kt`'s `onUpdateWorkspace` success handler currently does `val newId = name.trim()` and overwrites `currentUser.workspaceId` and `currentWorkspace.id` with the new **name** — treating the display name as if it were the new document ID. It never was; the doc ID stays whatever `createWorkspace` slugified from the *original* name. After a rename, the app then tries to read/write a workspace at a path that doesn't exist, which is also why Görevler stop appearing after a rename (ADIM 5 in the original spec) — this task's fix resolves that as a side effect, no separate task needed.

**Files:**
- Create: `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/workspace/WorkspaceRenameState.kt`
- Create: `shared/src/commonTest/kotlin/com/astrag/mobile/web/WorkspaceRenameTest.kt`
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/App.kt:717-735`

**Interfaces:**
- Consumes: `Workspace` (id, name, inviteCode, creatorEmail, createdAt) from Task 1's unchanged model.
- Produces: `fun applyWorkspaceRename(currentWorkspace: Workspace, renamedWorkspaceId: String, newName: String, newInviteCode: String): Workspace`, consumed by `App.kt`.

- [ ] **Step 1: Write the failing tests**

```kotlin
package com.astrag.mobile.web

import com.astrag.mobile.web.domain.model.Workspace
import com.astrag.mobile.web.presentation.workspace.applyWorkspaceRename
import kotlin.test.Test
import kotlin.test.assertEquals

class WorkspaceRenameTest {

    private val ws = Workspace(
        id = "atlas-santiye", name = "Atlas Şantiye", inviteCode = "CNST-1111A",
        creatorEmail = "a@a.com", createdAt = 100L
    )

    @Test
    fun rename_keepsIdUnchanged_updatesNameAndCode() {
        val result = applyWorkspaceRename(ws, "atlas-santiye", "Yeni İsim", "CNST-2222B")
        assertEquals("atlas-santiye", result.id)
        assertEquals("Yeni İsim", result.name)
        assertEquals("CNST-2222B", result.inviteCode)
        assertEquals(100L, result.createdAt)
    }

    @Test
    fun rename_differentWorkspaceId_returnsUnchanged() {
        val result = applyWorkspaceRename(ws, "other-id", "Yeni İsim", "CNST-2222B")
        assertEquals(ws, result)
    }

    @Test
    fun rename_trimsWhitespace() {
        val result = applyWorkspaceRename(ws, "atlas-santiye", "  Boşluklu İsim  ", "  CNST-3333C  ")
        assertEquals("Boşluklu İsim", result.name)
        assertEquals("CNST-3333C", result.inviteCode)
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :shared:testAndroidHostTest --tests "com.astrag.mobile.web.WorkspaceRenameTest"`
Expected: FAIL — unresolved reference `applyWorkspaceRename`.

- [ ] **Step 3: Write the minimal implementation**

```kotlin
package com.astrag.mobile.web.presentation.workspace

import com.astrag.mobile.web.domain.model.Workspace

/**
 * Şantiye adı/davet kodu güncellemesi başarılı olduğunda oturumdaki currentWorkspace state'ine
 * uygulanacak değişikliği hesaplar. Firestore doküman ID'si HİÇBİR ZAMAN değişmez
 * (WorkspaceRepository.updateWorkspace de aynı ilkeyle çalışır — yalnız name/inviteCode alanlarını
 * .update() eder) — bu yüzden dönen Workspace'in id'si her zaman girdiyle birebir aynıdır.
 */
fun applyWorkspaceRename(
    currentWorkspace: Workspace,
    renamedWorkspaceId: String,
    newName: String,
    newInviteCode: String
): Workspace {
    if (currentWorkspace.id != renamedWorkspaceId) return currentWorkspace
    return currentWorkspace.copy(name = newName.trim(), inviteCode = newInviteCode.trim())
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew :shared:testAndroidHostTest --tests "com.astrag.mobile.web.WorkspaceRenameTest"`
Expected: PASS (3 tests).

- [ ] **Step 5: Fix the bug at the call site**

In `shared/src/commonMain/kotlin/com/astrag/mobile/web/App.kt`, add the import near the other `presentation.workspace` import (top of file, alongside line 66's `WorkspaceSetupScreen` import):

```kotlin
import com.astrag.mobile.web.presentation.workspace.applyWorkspaceRename
```

Then replace the `onUpdateWorkspace` block (currently `App.kt:717-735`):

```kotlin
                    onUpdateWorkspace = { id, name, inviteCode ->
                        workspaceRepo.updateWorkspace(id, name, inviteCode) { ok, _ ->
                            if (ok) {
                                val newId = name.trim()
                                // Belge yeni path'e taşındı; in-memory state'i hemen güncelle.
                                if (currentUser?.workspaceId == id) {
                                    currentUser = currentUser!!.copy(workspaceId = newId)
                                }
                                if (currentWorkspace?.id == id) {
                                    currentWorkspace = currentWorkspace!!.copy(
                                        id = newId,
                                        name = name.trim(),
                                        inviteCode = inviteCode.trim()
                                    )
                                }
                                logActivity("workspace_updated", "Yönetici şantiye adını değiştirdi: ${name.trim()}", currentUser?.email ?: "")
                            }
                        }
                    },
```

with:

```kotlin
                    onUpdateWorkspace = { id, name, inviteCode ->
                        workspaceRepo.updateWorkspace(id, name, inviteCode) { ok, _ ->
                            if (ok) {
                                // Firestore doküman ID'si asla değişmez; currentUser.workspaceId'ye
                                // dokunulmaz. Yalnız görünen ad/davet kodu güncellenir.
                                currentWorkspace = currentWorkspace?.let { applyWorkspaceRename(it, id, name, inviteCode) }
                                logActivity("workspace_updated", "Yönetici şantiye adını değiştirdi: ${name.trim()}", currentUser?.email ?: "")
                            }
                        }
                    },
```

- [ ] **Step 6: Build**

Run: `./gradlew :shared:compileAndroidMain`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 7: Manual device verification**

Install to device (`./gradlew :androidApp:assembleDebug`, then `adb install -r` the APK). As a manager: rename the active workspace, then open the Görevler (Tasks) tab and confirm existing tasks still show and a newly-created task appears immediately (this is the ADIM 5 symptom from the original spec — confirm it's gone). Also confirm Fişler (Receipts) still load after the rename.

- [ ] **Step 8: Commit**

```bash
git add shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/workspace/WorkspaceRenameState.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/App.kt shared/src/commonTest/kotlin/com/astrag/mobile/web/WorkspaceRenameTest.kt
git commit -m "Stop workspace rename from corrupting the user's workspaceId"
```

---

### Task 3: Şantiye silme — tam kapsamlı temizlik, 500-batch limiti, ölü kod temizliği

**Context:** Current `deleteWorkspaceFirestore`'s `flatCollections` list is `["ilerlemeler", "CanlıAkış", "İzinler"]` — it's missing `"Kullanıcılar"`, so a deleted workspace's member subcollection (`/Şantiyeler/{id}/Kullanıcılar/*`) survives the delete. Nothing clears the deleted workspace's ID out of the *global* `/Kullanıcılar/{email}` docs' `workspaceId`/`workspaceIds`/`approvedWorkspaceIds` fields either, so ex-members keep a dangling reference to a workspace that no longer exists. Separately, every batch-delete loop in this file builds one `db.batch()` per collection with no chunking, which silently fails once a workspace accumulates 500+ documents in any single collection (Firestore's hard batch limit). Finally, five functions (`copyWorkspaceSubcollections`, `copyFlatCollection`, `copyGorevKategorileri`, `copyFisler`, `updateUserWorkspaceReferences`) were added in an uncommitted, abandoned "recreate the document under a new ID" approach that Task 2 confirms is wrong (the ID never changes) — they're dead code, never called from anywhere in the file.

**Files:**
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/WorkspaceRepository.android.kt`

**Interfaces:**
- Consumes: `removeWorkspaceReference(user: User, workspaceId: String): WorkspaceMembershipUpdate` from Task 1.
- Produces: `deleteWorkspace` keeps its existing signature `(id: String, name: String, onDone: (Boolean, String) -> Unit) -> Unit` (unchanged from the pending working-tree diff — this task only changes the *implementation*, not the interface).

- [ ] **Step 1: Delete the dead code**

Remove these five private functions entirely from `WorkspaceRepository.android.kt` (currently lines 193-367): `copyWorkspaceSubcollections`, `copyFlatCollection`, `copyGorevKategorileri`, `copyFisler`, `updateUserWorkspaceReferences`. Also remove the now-unused `import java.util.concurrent.atomic.AtomicInteger` only if nothing else in the file uses `AtomicInteger` after this task's changes — `migrateStorageRef` (kept) still uses it, so leave that import in place.

- [ ] **Step 2: Add a chunked-batch-delete helper**

Add this private function near `deleteStorageRef` (bottom of the file, before `deleteWorkspaceFirestore`):

```kotlin
/** Firestore tek bir batch'te en fazla 500 yazma/silme kabul eder; büyük listeleri güvenle parçalar. */
private fun commitChunkedDeletes(
    db: FirebaseFirestore,
    refs: List<com.google.firebase.firestore.DocumentReference>,
    onComplete: () -> Unit
) {
    if (refs.isEmpty()) { onComplete(); return }
    val chunks = refs.chunked(500)
    val remaining = AtomicInteger(chunks.size)
    for (chunk in chunks) {
        val batch = db.batch()
        chunk.forEach { batch.delete(it) }
        batch.commit().addOnCompleteListener {
            if (remaining.decrementAndGet() <= 0) onComplete()
        }
    }
}
```

- [ ] **Step 3: Add global user-reference cleanup**

Add this private function right after `commitChunkedDeletes`:

```kotlin
/** Silinen şantiyenin ID'sini TÜM kullanıcıların workspaceId/workspaceIds/approvedWorkspaceIds alanlarından temizler. */
private fun clearWorkspaceReferencesFromAllUsers(db: FirebaseFirestore, workspaceId: String, onComplete: () -> Unit) {
    db.collection("Kullanıcılar").get()
        .addOnSuccessListener { snap ->
            val affected = snap.documents.filter { doc ->
                val wsId = doc.getString("workspaceId") ?: ""
                val wsIds = doc.getString("workspaceIds") ?: ""
                val approved = doc.getString("approvedWorkspaceIds") ?: ""
                wsId == workspaceId ||
                    wsIds.split(",").contains(workspaceId) ||
                    approved.split(",").contains(workspaceId)
            }
            if (affected.isEmpty()) { onComplete(); return@addOnSuccessListener }

            val chunks = affected.chunked(500)
            val remaining = AtomicInteger(chunks.size)
            for (chunk in chunks) {
                val batch = db.batch()
                chunk.forEach { doc ->
                    val user = com.astrag.mobile.web.domain.model.User(
                        username = "", email = doc.getString("email") ?: "", name = "", role = "", hireDate = "",
                        workspaceId = doc.getString("workspaceId") ?: "",
                        workspaceIds = doc.getString("workspaceIds") ?: "",
                        approvedWorkspaceIds = doc.getString("approvedWorkspaceIds") ?: ""
                    )
                    val cleared = com.astrag.mobile.web.domain.removeWorkspaceReference(user, workspaceId)
                    val newStatus = if (cleared.workspaceId.isBlank()) "" else "approved"
                    batch.update(doc.reference, mapOf(
                        "workspaceId" to cleared.workspaceId,
                        "workspaceIds" to cleared.workspaceIds,
                        "approvedWorkspaceIds" to cleared.approvedWorkspaceIds,
                        "status" to newStatus
                    ))
                }
                batch.commit().addOnCompleteListener {
                    if (remaining.decrementAndGet() <= 0) onComplete()
                }
            }
        }
        .addOnFailureListener { onComplete() }
}
```

- [ ] **Step 4: Add "Kullanıcılar" to the deleted flat collections and chunk every delete loop**

Replace `deleteWorkspaceFirestore`'s flat-collection list (currently `val flatCollections = listOf("ilerlemeler", "CanlıAkış", "İzinler")`) with:

```kotlin
    val flatCollections = listOf("ilerlemeler", "CanlıAkış", "İzinler", "Kullanıcılar")
```

Replace `deleteFlatCollection`'s body:

```kotlin
private fun deleteFlatCollection(
    db: FirebaseFirestore,
    workspaceId: String,
    collectionName: String,
    onComplete: () -> Unit
) {
    db.collection(WORKSPACES).document(workspaceId).collection(collectionName)
        .get()
        .addOnSuccessListener { snap ->
            commitChunkedDeletes(db, snap.documents.map { it.reference }, onComplete)
        }
        .addOnFailureListener { onComplete() }
}
```

In `deleteGorevKategorileri`, replace both inner `subSnap`/`catSnap` batch-delete blocks (the "Alt koleksiyonları... sil" batch and the final "kategori dokümanlarını sil" batch) to route through `commitChunkedDeletes` instead of a single unchunked `db.batch()`:

```kotlin
private fun deleteGorevKategorileri(
    db: FirebaseFirestore,
    workspaceId: String,
    onComplete: () -> Unit
) {
    val catCol = db.collection(WORKSPACES).document(workspaceId).collection("GörevKategorileri")
    catCol.get()
        .addOnSuccessListener { catSnap ->
            if (catSnap.isEmpty) { onComplete(); return@addOnSuccessListener }

            val subNames = listOf("Aktif", "Tamamlanan")
            val totalJobs = catSnap.documents.size * subNames.size
            val done = AtomicInteger(0)

            fun subDone() {
                if (done.incrementAndGet() >= totalJobs) {
                    commitChunkedDeletes(db, catSnap.documents.map { it.reference }, onComplete)
                }
            }

            for (catDoc in catSnap.documents) {
                for (sub in subNames) {
                    catDoc.reference.collection(sub).get()
                        .addOnSuccessListener { subSnap ->
                            if (subSnap.isEmpty) { subDone(); return@addOnSuccessListener }
                            commitChunkedDeletes(db, subSnap.documents.map { it.reference }) { subDone() }
                        }
                        .addOnFailureListener { subDone() }
                }
            }
        }
        .addOnFailureListener { onComplete() }
}
```

In `deleteFisler`, replace the per-month batch-delete block to route through `commitChunkedDeletes`, and the final category-doc delete similarly:

```kotlin
private fun deleteFisler(
    db: FirebaseFirestore,
    workspaceId: String,
    onComplete: () -> Unit
) {
    val categories = listOf("fuel", "meal", "transport", "material")

    val months = mutableListOf<String>()
    val cal = java.util.Calendar.getInstance()
    cal.add(java.util.Calendar.MONTH, -36)
    for (i in 0..48) {
        val y = cal.get(java.util.Calendar.YEAR)
        val m = cal.get(java.util.Calendar.MONTH) + 1
        months.add("$y-${if (m < 10) "0$m" else "$m"}")
        cal.add(java.util.Calendar.MONTH, 1)
    }

    val totalJobs = categories.size * months.size
    val done = AtomicInteger(0)

    fun jobDone() {
        if (done.incrementAndGet() >= totalJobs) {
            val catRefs = categories.map {
                db.collection(WORKSPACES).document(workspaceId).collection("Fişler").document(it)
            }
            commitChunkedDeletes(db, catRefs, onComplete)
        }
    }

    for (cat in categories) {
        for (month in months) {
            db.collection(WORKSPACES).document(workspaceId)
                .collection("Fişler").document(cat).collection(month)
                .get()
                .addOnSuccessListener { snap ->
                    if (snap.isEmpty) { jobDone(); return@addOnSuccessListener }
                    commitChunkedDeletes(db, snap.documents.map { it.reference }) { jobDone() }
                }
                .addOnFailureListener { jobDone() }
        }
    }
}
```

- [ ] **Step 5: Wire the global cleanup into `deleteWorkspace`**

Replace the `deleteWorkspace` lambda inside `rememberWorkspaceRepository()`:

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

- [ ] **Step 6: Build**

Run: `./gradlew :shared:compileAndroidMain`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 7: Manual device + Console verification**

Build and install (`./gradlew :androidApp:assembleDebug`, `adb install -r`). As a manager: create a throwaway workspace, add a worker to it, upload one receipt, create one task, then delete the workspace. In the Firebase Console confirm: (a) `Şantiyeler/{id}` document is gone, (b) `Şantiyeler/{id}/Kullanıcılar` subcollection is gone (this is the bug this task fixes — check it specifically), (c) the Storage folder `Şantiyeler/{name}/` is gone, (d) the worker's global `Kullanıcılar/{email}` doc no longer lists the deleted workspace ID in `workspaceId`/`workspaceIds`/`approvedWorkspaceIds`. Then create a brand-new workspace with the exact same name and confirm the worker does NOT automatically appear in it (fresh start, per ADIM 1's requirement).

- [ ] **Step 8: Commit**

```bash
git add shared/src/androidMain/kotlin/com/astrag/mobile/web/data/WorkspaceRepository.android.kt
git commit -m "Fully clean up workspace deletion: member subcollection, user references, and 500-doc batch chunking"
```

---

### Task 4: İsim değişikliği sırasında race condition kilidi (`isMigrating`)

**Context:** While `updateWorkspace` is moving Storage files from the old name-folder to the new one (can take several seconds for a workspace with many receipt/task photos), other devices can keep saving receipts/tasks against the old folder name, and those uploads will land in a folder that's mid-migration or about to be deleted. Task 6 gives concurrent writers a visible signal to back off.

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/Workspace.kt`
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/WorkspaceRepository.android.kt`
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/navigation/MainLayout.kt`

**Interfaces:**
- Produces: `Workspace.isMigrating: Boolean` (new field, default `false`), read by `MainLayout.kt`'s new banner.

- [ ] **Step 1: Add the field**

Modify `Workspace.kt`:

```kotlin
package com.astrag.mobile.web.domain.model

data class Workspace(
    val id: String = "",
    val name: String = "",
    val inviteCode: String = "",
    val creatorEmail: String = "",
    val createdAt: Long = 0L,
    // İsim değişikliği sırasında Storage klasörü taşınırken true olur; diğer cihazlar bu süre
    // boyunca yazma işlemlerini banner üzerinden görüp bekletebilir (bkz. MainLayout MigratingBanner).
    val isMigrating: Boolean = false
)
```

- [ ] **Step 2: Read the field in `docToWorkspace` and set/clear it around the migration**

In `WorkspaceRepository.android.kt`, add to `docToWorkspace`'s returned `Workspace(...)`:

```kotlin
        isMigrating = doc.getBoolean("isMigrating") ?: false
```

(as an added trailing parameter, after `createdAt = createdAtMillis`).

Replace the `updateWorkspace` lambda body:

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
                                migrateStorageFolder(oldStorageName, newName) {
                                    wsRef.update(updateFields)
                                        .addOnSuccessListener {
                                            wsRef.update("isMigrating", false)
                                            onDone(true, null)
                                        }
                                        .addOnFailureListener { e ->
                                            wsRef.update("isMigrating", false)
                                            onDone(false, e.message)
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

- [ ] **Step 3: Show a banner while migrating**

In `MainLayout.kt`, add a new composable near the existing `OfflineBanner` (bottom of the file, ~line 479):

```kotlin
@Composable
fun MigratingBanner(lang: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFE3F2FD))
            .padding(vertical = 8.dp, horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color(0xFF1565C0))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (lang == "en") "Workspace is updating, please wait a moment before saving"
                       else "Şantiye güncelleniyor, kaydetmeden önce birkaç saniye bekleyin",
                color = Color(0xFF1565C0),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
```

Then, right after the existing `OfflineBanner` `AnimatedVisibility` block (`MainLayout.kt:347-353`), add:

```kotlin
                    AnimatedVisibility(
                        visible = currentWorkspace?.isMigrating == true,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        MigratingBanner(lang)
                    }
```

- [ ] **Step 4: Build**

Run: `./gradlew :shared:compileAndroidMain`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 5: Manual device verification**

Install to a device with an existing workspace that already has a few receipt photos (so the Storage migration takes a visible moment). Rename the workspace and confirm the blue "Şantiye güncelleniyor" banner appears briefly, then disappears once the rename completes. Confirm the app doesn't crash or hang if you background/foreground the app mid-migration.

- [ ] **Step 6: Commit**

```bash
git add shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/Workspace.kt shared/src/androidMain/kotlin/com/astrag/mobile/web/data/WorkspaceRepository.android.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/navigation/MainLayout.kt
git commit -m "Show a banner and flag while a workspace rename is migrating Storage files"
```

**Note on scope:** the original ADIM 21 spec also asked to disable individual save buttons app-wide during migration. Given no offline/write-queue infrastructure exists yet (that's Phase 3), a global banner is the safe, bounded version of this fix for Phase 1 — it makes the race condition visible instead of silent, without needing to touch every save call site in the app. Revisit once Phase 3's offline queue lands.

---

### Task 5: Çalışan atılma nedeni + kara liste (ban)

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/data/UsersRepository.kt`
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/UsersRepository.android.kt`
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/App.kt:669-675`
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/navigation/MainLayout.kt:68,415`
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/workspace/WorkspacesScreen.kt`

**Interfaces:**
- Consumes: `applyWorkspaceBan`, `banReasonFor`, `removeWorkspaceReference` from Task 1.
- Produces: `UsersRepository.removeUserFromWorkspace: (email: String, workspaceId: String, reason: String, onDone: (Boolean, String?) -> Unit) -> Unit` (adds a `reason` parameter — was `(email, workspaceId, onDone)`), `WorkspacesScreen.onRemoveUserFromWorkspace: (User, String, String) -> Unit` (person, workspaceId, reason).

- [ ] **Step 1: Widen the repository interface**

In `UsersRepository.kt`, change:

```kotlin
    val removeUserFromWorkspace: (email: String, workspaceId: String, onDone: (Boolean, String?) -> Unit) -> Unit,
```

to:

```kotlin
    // reason boşsa yalnız çıkarma yapılır; doluysa kişi ayrıca bu şantiyeden "kara listeye" alınır
    // (bannedWorkspaces[workspaceId] = reason) → tekrar başvurunca onaylayana uyarı gösterilir.
    val removeUserFromWorkspace: (email: String, workspaceId: String, reason: String, onDone: (Boolean, String?) -> Unit) -> Unit,
```

- [ ] **Step 2: Read `bannedWorkspaces` in `docToUser` and write it in `userToData`**

In `UsersRepository.android.kt`'s `docToUser`, add to the returned `User(...)`:

```kotlin
        @Suppress("UNCHECKED_CAST")
        bannedWorkspaces = (doc.get("bannedWorkspaces") as? Map<String, Any>)?.mapValues { it.value.toString() } ?: emptyMap()
```

(trailing parameter after `approvedAt = approvedStr`).

In `userToData`, add one entry to the returned map (so brand-new user docs get an explicit empty map rather than a missing field):

```kotlin
    "bannedWorkspaces" to user.bannedWorkspaces,
```

(add this line right after `"createdAt" to createdAt`).

- [ ] **Step 3: Implement the widened `removeUserFromWorkspace`**

Replace the `removeUserFromWorkspace` lambda in `UsersRepository.android.kt`:

```kotlin
            removeUserFromWorkspace = { email, workspaceId, reason, onDone ->
                val docRef = db.collection(KULLANICILAR).document(email.lowercase())
                docRef.get().addOnSuccessListener { doc ->
                    if (doc.exists()) {
                        val user = docToUser(doc)
                        if (user == null) {
                            onDone(false, "Kullanıcı okunamadı")
                            return@addOnSuccessListener
                        }
                        val cleared = com.astrag.mobile.web.domain.removeWorkspaceReference(user, workspaceId)
                        val newStatus = if (cleared.workspaceId.isBlank()) "" else "approved"
                        val updates = mutableMapOf<String, Any>(
                            "workspaceId" to cleared.workspaceId,
                            "status" to newStatus,
                            "workspaceIds" to cleared.workspaceIds,
                            "approvedWorkspaceIds" to cleared.approvedWorkspaceIds
                        )
                        if (reason.isNotBlank()) {
                            // Nokta-yollu alan güncellemesi: haritanın geri kalanını ezmeden tek anahtar yazar.
                            updates["bannedWorkspaces.$workspaceId"] = reason
                        }
                        docRef.update(updates)
                            .addOnSuccessListener {
                                db.collection(SANTIYELER).document(workspaceId)
                                    .collection(KULLANICILAR).document(email.lowercase())
                                    .delete()
                                onDone(true, null)
                            }
                            .addOnFailureListener { e -> onDone(false, e.message) }
                    } else {
                        onDone(false, "User not found")
                    }
                }.addOnFailureListener { e ->
                    onDone(false, e.message)
                }
            },
```

- [ ] **Step 4: Update `App.kt`'s call site**

Replace `App.kt:669-675`:

```kotlin
                    onRemoveUserFromWorkspace = { person, workspaceId ->
                        usersRepo.removeUserFromWorkspace(person.email, workspaceId) { ok, _ ->
                            if (ok) {
                                logActivity("worker_removed", "${person.name} ${person.surname} şantiyeden çıkarıldı", currentUser!!.email)
                            }
                        }
                    },
```

with:

```kotlin
                    onRemoveUserFromWorkspace = { person, workspaceId, reason ->
                        usersRepo.removeUserFromWorkspace(person.email, workspaceId, reason) { ok, _ ->
                            if (ok) {
                                val msg = if (reason.isNotBlank())
                                    "${person.name} ${person.surname} şantiyeden çıkarıldı (Sebep: $reason)"
                                else
                                    "${person.name} ${person.surname} şantiyeden çıkarıldı"
                                logActivity("worker_removed", msg, currentUser!!.email)
                            }
                        }
                    },
```

- [ ] **Step 5: Update `MainLayout.kt`'s passthrough signature**

Change `MainLayout.kt:68` from:

```kotlin
    onRemoveUserFromWorkspace: (User, String) -> Unit,
```

to:

```kotlin
    onRemoveUserFromWorkspace: (User, String, String) -> Unit,
```

`MainLayout.kt:415` (`onRemoveUserFromWorkspace = onRemoveUserFromWorkspace,`) needs no change — it's a direct passthrough and the type just widened.

- [ ] **Step 6: Update `WorkspacesScreen.kt` — signature, confirm dialog, and the pending-approval warning card**

Change the two signature declarations (`WorkspacesScreen.kt:84` and `WorkspacesScreen.kt:406`) from `(User, String) -> Unit` to `(User, String, String) -> Unit`.

Replace the `PersonCard` composable's confirm dialog and remove-button plumbing (`WorkspacesScreen.kt:682-723`) — add a `workspaceId` parameter and a reason field:

```kotlin
@Composable
private fun PersonCard(
    person: User,
    currentUser: User,
    workspaceId: String,
    lang: String,
    onApprove: (User, String) -> Unit,
    onRemove: (User, String) -> Unit
) {
    val isPending = person.workspaceStatus == "pending"
    var showConfirm by remember { mutableStateOf(false) }
    var selectedRole by remember { mutableStateOf<String?>(null) }
    var removeReason by remember { mutableStateOf("") }

    val assignable = remember(currentUser.role) {
        listOf("manager", "hr", "engineer", "foreman", "worker")
            .filter { roleRank(it) < roleRank(currentUser.role) }
            .map { it to roleName(it) }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false; removeReason = "" },
            title = { Text(Localization.t("Şantiyeden Çıkar", lang), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("${fullName(person)} ${Localization.t("isimli çalışanı şantiyeden çıkarmak istediğinize emin misiniz?", lang)}")
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = removeReason,
                        onValueChange = { removeReason = it },
                        label = { Text(Localization.t("Atılma Nedeni (opsiyonel)", lang)) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showConfirm = false
                        onRemove(person, removeReason.trim())
                        removeReason = ""
                    }
                ) {
                    Text(Localization.t("Kaldır", lang))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false; removeReason = "" }) {
                    Text(Localization.t("İptal", lang))
                }
            }
        )
    }
```

(The rest of `PersonCard`'s body is unchanged down to the `isPending && assignable.isNotEmpty()` block — insert the warning card right before that block, i.e. right after the existing `InfoRow` block that ends around `WorkspacesScreen.kt:795`):

```kotlin
            val banReason = remember(person, workspaceId) {
                com.astrag.mobile.web.domain.banReasonFor(person, workspaceId)
            }
            if (isPending && banReason != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFFFEBEE), RoundedCornerShape(8.dp))
                        .border(1.dp, Color(0xFFEF5350), RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Column {
                        Text(
                            text = "⚠️ ${Localization.t("Bu kişi bu şantiyeden daha önce çıkarıldı", lang)}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFC62828)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${Localization.t("Sebep", lang)}: $banReason",
                            fontSize = 12.sp,
                            color = Color(0xFFC62828)
                        )
                    }
                }
            }
```

Finally update the `PersonCard(...)` call site inside `WorkspaceDetailCatalog` (`WorkspacesScreen.kt:648-655`):

```kotlin
                items(shown, key = { it.email }) { person ->
                    PersonCard(
                        person = person,
                        currentUser = user,
                        workspaceId = workspace.id,
                        lang = lang,
                        onApprove = onApproveUser,
                        onRemove = { u, reason -> onRemoveUserFromWorkspace(u, workspace.id, reason) }
                    )
                }
```

- [ ] **Step 7: Build**

Run: `./gradlew :shared:compileAndroidMain`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 8: Manual device verification**

Install to device. As a manager: add a test worker to a workspace, then remove them with a reason (e.g. "Devamsızlık"). Have that worker request to join the same workspace again with the invite code (still lands in "pending", same as before). Open the workspace's pending-approval list as the manager and confirm the red warning card with the reason shows on that person's card.

- [ ] **Step 9: Commit**

```bash
git add shared/src/commonMain/kotlin/com/astrag/mobile/web/data/UsersRepository.kt shared/src/androidMain/kotlin/com/astrag/mobile/web/data/UsersRepository.android.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/App.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/navigation/MainLayout.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/workspace/WorkspacesScreen.kt
git commit -m "Let a manager record a reason when removing a worker, and warn approvers on re-join"
```

---

### Task 6: Şantiye katılım/onay işlemini atomic transaction'a taşı

**Files:**
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/UsersRepository.android.kt`

**Interfaces:**
- Consumes: `addWorkspaceReference` from Task 1.
- Produces: `updateUserWorkspace` keeps its existing signature `(email: String, workspaceId: String, status: String, onDone: (Boolean, String?) -> Unit) -> Unit` — only the implementation changes (get+update+set becomes a single `runTransaction`).

- [ ] **Step 1: Replace `updateUserWorkspace` with a transactional version**

```kotlin
            updateUserWorkspace = { email, workspaceId, status, onDone ->
                val userRef = db.collection(KULLANICILAR).document(email.lowercase())
                db.runTransaction { txn ->
                    val doc = txn.get(userRef)
                    if (!doc.exists()) {
                        throw com.google.firebase.firestore.FirebaseFirestoreException(
                            "Kullanıcı bulunamadı",
                            com.google.firebase.firestore.FirebaseFirestoreException.Code.NOT_FOUND
                        )
                    }
                    val user = docToUser(doc) ?: throw com.google.firebase.firestore.FirebaseFirestoreException(
                        "Kullanıcı okunamadı",
                        com.google.firebase.firestore.FirebaseFirestoreException.Code.DATA_LOSS
                    )
                    val update = com.astrag.mobile.web.domain.addWorkspaceReference(user, workspaceId, status)
                    val updates = mapOf(
                        "workspaceId" to update.workspaceId,
                        "status" to status,
                        "workspaceIds" to update.workspaceIds,
                        "approvedWorkspaceIds" to update.approvedWorkspaceIds
                    )
                    txn.update(userRef, updates)
                    if (workspaceId.isNotBlank()) {
                        val profile = HashMap(doc.data ?: hashMapOf())
                        profile["workspaceId"] = update.workspaceId
                        profile["status"] = status
                        profile["workspaceIds"] = update.workspaceIds
                        profile["approvedWorkspaceIds"] = update.approvedWorkspaceIds
                        val profileRef = db.collection(SANTIYELER).document(workspaceId)
                            .collection(KULLANICILAR).document(email.lowercase())
                        txn.set(profileRef, profile)
                    }
                    null
                }.addOnSuccessListener { onDone(true, null) }
                 .addOnFailureListener { e -> onDone(false, e.message) }
            },
```

- [ ] **Step 2: Build**

Run: `./gradlew :shared:compileAndroidMain`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Manual device verification**

Install to device. As a worker: join a workspace with an invite code (still lands "pending" as before). As a manager: approve them with a role. Confirm both the global `Kullanıcılar/{email}` doc and the `Şantiyeler/{id}/Kullanıcılar/{email}` profile doc update consistently in the Firebase Console (no case where one updates and the other doesn't — that's what the transaction now guarantees even if the app is killed or loses connectivity mid-write).

- [ ] **Step 4: Commit**

```bash
git add shared/src/androidMain/kotlin/com/astrag/mobile/web/data/UsersRepository.android.kt
git commit -m "Make workspace join/approval an atomic Firestore transaction"
```

---

### Task 7: Firestore güvenlik kuralları — kendi yetkisini yükseltme koruması

**Context:** `firestore.rules`' self-update branch already locks the `role` field (a user can't promote themselves), but it does NOT lock `approvedWorkspaceIds` — a signed-in user can currently write directly to their own `Kullanıcılar/{email}` document via the Firestore SDK and set `approvedWorkspaceIds` to any workspace ID they want, bypassing manager approval entirely (the client-side `approveUser`/`updateUserWorkspace` code paths are not the only way to reach Firestore — a modified or custom client could call the SDK directly). Separately, this task **verifies** (not rewrites) ADIM 13's workspace-membership requirement: `memberOf(wsId)` already gates all of `İzinler`/`Fişler`/`CanlıAkış`/`Görevler`/`GörevKategorileri` on `approvedWorkspaceIds` membership, which is exactly what ADIM 13 asked for — no changes needed there, just confirmed correct during this review.

**Files:**
- Modify: `firestore.rules`

**Interfaces:** None (declarative rules file, no Kotlin interface).

- [ ] **Step 1: Tighten the self-update branch**

In `firestore.rules`, replace the `Kullanıcılar/{email}` match block's `allow update` rule:

```javascript
      // Güncelleme:
      //  - KENDİ dokümanın: rol SABİT kalmalı (profil/şantiye alanları serbest).
      //  - BAŞKASI: yalnız kendinden DÜŞÜK rütbeliyi ve yalnız kendi rütbenin ALTINDAKİ role.
      allow update: if signedIn() && (
        (email == myEmail()
          && request.resource.data.get('role', '') == resource.data.get('role', ''))
        ||
        (rank(myRole()) > rank(resource.data.get('role', ''))
          && rank(request.resource.data.get('role', '')) < rank(myRole()))
      );
```

with:

```javascript
      // Güncelleme:
      //  - KENDİ dokümanın: rol SABİT kalmalı, approvedWorkspaceIds SABİT kalmalı (yalnız yetkili
      //    onaylayabilir — kendi kendini onaylayamazsın). workspaceId/workspaceIds/status serbest
      //    (katılım isteği göndermek için gerekli).
      //  - BAŞKASI: yalnız kendinden DÜŞÜK rütbeliyi ve yalnız kendi rütbenin ALTINDAKİ role.
      allow update: if signedIn() && (
        (email == myEmail()
          && request.resource.data.get('role', '') == resource.data.get('role', '')
          && request.resource.data.get('approvedWorkspaceIds', '') == resource.data.get('approvedWorkspaceIds', ''))
        ||
        (rank(myRole()) > rank(resource.data.get('role', ''))
          && rank(request.resource.data.get('role', '')) < rank(myRole()))
      );
```

- [ ] **Step 2: Write out the manual Rules Playground test scenarios**

This repo has no Firestore emulator/rules-testing harness, so this task's "test" step is a checklist for the user to run in Firebase Console → Firestore → Rules → Playground (the rules file's own header already says to do this before publishing):

1. **Self-escalation blocked:** Simulate `update` on `/databases/(default)/documents/Kullanıcılar/worker@test.com`, authenticated as `worker@test.com` (role `worker` in the existing doc), with `request.resource.data` setting `approvedWorkspaceIds` to a workspace ID not currently in the field. Expected: **denied**.
2. **Legit self-update still works:** Same simulation, but only changing `phone` or `workspaceId` (a join request), `approvedWorkspaceIds` unchanged. Expected: **allowed**.
3. **Legit approval still works:** Simulate `update` on a worker's doc, authenticated as a `manager`/`hr` doc, `request.resource.data` changing `role` from `""` to `"worker"` and `approvedWorkspaceIds` from `""` to a workspace ID. Expected: **allowed** (goes through the rank-gated branch, untouched by this task).
4. **Peer role change blocked:** Simulate `update` authenticated as one `engineer` trying to change another `engineer`'s `role`. Expected: **denied** (existing `rank(myRole()) > rank(resource.data.role)` check — engineer's rank is not greater than another engineer's rank).

- [ ] **Step 3: Hand off to the user for publishing**

Tell the user (do not attempt this yourself — no `firebase.json`/CLI project exists in this repo): "Firebase Console → Firestore Database → Rules → paste the updated `firestore.rules` content → run the 4 Playground scenarios above → Publish."

- [ ] **Step 4: Commit**

```bash
git add firestore.rules
git commit -m "Block users from approving their own workspace membership via direct Firestore writes"
```

---

## Faz 1 Özeti / Kapsam Dışı Bırakılanlar

Bu plan ADIM 1, 2, 3, 12, 13, 20, 21, 23'ü tam olarak uyguluyor. ADIM 5 ve ADIM 6, mevcut mimarinin zaten doğru olması ya da Task 2'nin bir yan etkisi olarak çözülüyor (ayrı bir task gerekmedi — gerekçe her ikisinin de ilgili task'ının altında yazılı). ADIM 15 (çevrimdışı çakışma çözümü — sunucu zaman damgası + kısmi `update()`) bilinçli olarak bu plana **alınmadı**: `TasksScreen.kt`'deki ~15 farklı çağrı noktası şu an hep "tüm görevi oku → `.copy()` ile değiştir → tüm görevi tekrar yaz" deseniyle çalışıyor; bunu gerçek alan-bazlı `update()`'e çevirmek, çalışan Görevler özelliğini kırma riski taşıyan ayrı, kendi başına bir plan gerektiriyor. Faz 2'den itibaren (erişim/yetki + storage kuralları → görev özellikleri/offline kuyruk → bildirimler → performans → UX) devam edilecek; her faz kendi planını bu şekilde alacak.
