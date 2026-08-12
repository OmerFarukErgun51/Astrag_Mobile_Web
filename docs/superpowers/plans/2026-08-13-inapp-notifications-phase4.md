# Faz 4: In-App Notification Enhancements (ADIM 8) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Complete the remaining two of ADIM 8's five in-app notification behaviors — conflicting-authority removal alerts and manager-chat-message alerts — using only in-app mechanisms (no FCM, no Cloud Functions), on top of the existing `AppNotification`/`NotificationsPanel` bell and `ActivityEvent`/Canlı Akış infrastructure.

**Architecture:**
- ADIM 8 items 1 (İşe Alma Bildirimi) and 4 (Görev Sorun Bildirimi) are **already implemented** by the existing `worker_approved` and `task_blocked` notification kinds in `App.kt`'s `myNotifications` — verified by reading the code; no changes needed for these two.
- Item 2 (Çakışan Yetki Bildirimi): track which admin approved a worker into each workspace (`User.approvedByEmail: Map<workspaceId, approverEmail>`). When a *different* admin later removes that worker, write a targeted `ActivityEvent` (`targetEmail` = original approver) that the bell-notification engine turns into an `AppNotification`. This reuses the exact same "personal event" pattern already used for `manager_assigned`.
- Items 3 (Görev Mesajı Bildirimi) and 5 (Yönetici Mesaj Bildirimi) both hinge on knowing "did someone just message in this task's chat, and who": denormalize `lastMessageAt` / `lastMessageByEmail` / `lastMessageByName` / `lastMessageByRole` onto the `Task` document, written by `addProgressUpdate` alongside the message itself. Item 3 renders a small unread dot on the task card's "💬 Konuşma" button using a per-device read-timestamp (new `LocalStore` methods, same pattern as `readNotificationIds`). Item 5 adds a new `AppNotification` kind derived from those same fields when the sender is elevated-tier (manager/engineer/foreman) and the recipient is an active assignee.

**Tech Stack:** Kotlin Multiplatform (Compose Multiplatform UI, Firebase Firestore `androidMain`), same as the rest of the project.

## Global Constraints

- Repo root: `C:\Projects\Astrag_Mobile_Web` (NOT the `OneDrive\Masaüstü` copy — that is a stale junction, never touch it).
- Build/test commands (run from repo root via Bash): `./gradlew.bat :shared:compileAndroidMain` (fast compile check), `./gradlew.bat :shared:testAndroidHostTest` (unit tests), `./gradlew.bat :androidApp:assembleDebug` (full APK build, run at least once per task).
- Commit style: plain natural-English sentences, no `feat()/fix()` prefixes, no AI/Claude/Co-Authored-By trailers. Commit after each task.
- Do NOT touch `iosMain` or uncomment anything in `shared/build.gradle.kts` related to iOS — iOS targets are intentionally commented out.
- No Firestore emulator available in this environment — verification is build success + careful self-review of the logic, not live device testing. Say so explicitly in task reports; do not claim to have manually tested on a device.
- Firebase versions already in use: `firebase-firestore:25.1.1`. Use the plain Java builder/lambda style already used throughout `androidMain` repositories (this codebase does not use the Kotlin Firestore DSL).
- Every Firestore document write in this codebase writes ALL fields of the mapped object (`taskToMap`, `userToData` style full-map writes) — when adding a new field to `docToTask`/`taskToMap` or `docToUser`/`userToData`, add it to BOTH the parse side and the write side, or existing round-trips will silently drop it.
- `roleDisplayName(role, lang)` (import `com.astrag.mobile.web.domain.roleDisplayName`) is the established helper for turning a role id into a displayable label — use it instead of ad-hoc `when` blocks for role text in new UI.
- `AppNotification` and `NotificationsPanel`'s `when (n.kind) { ... }` block in `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/notifications/NotificationsPanel.kt` MUST get a case added for every NEW `kind` string introduced by this plan — an unhandled kind silently falls into the `else` branch, which renders as a red "Reddedildi" (rejected) row. This is a common mistake; check it explicitly before finishing each task that adds a new notification kind.

---

## Task 1: Conflicting-authority notification when a different admin removes a worker

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/User.kt`
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/data/UsersRepository.kt`
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/UsersRepository.android.kt`
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/ActivityRepository.android.kt`
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/App.kt`
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/notifications/NotificationsPanel.kt`

**Interfaces:**
- Consumes: existing `ActivityEvent` model (`id, kind, message, timeMillis, actorEmail, dayKey, stamp, targetEmail`), existing `logActivity(kind: String, message: String, actorEmail: String, targetEmail: String = "", workspaceIdOverride: String = "")` local function inside `App.kt`'s `App()` composable, existing `AppNotification` model, existing `activityEventsRaw: List<ActivityEvent>` state in `App.kt` (already live-listened per active workspace).
- Produces: `User.approvedByEmail: Map<String, String>` (workspaceId → approver email) — read by Task 1 only, no other task depends on it.

**IMPORTANT — pre-existing purge trap:** `App.kt` runs `activityRepo.purgeOldEvents(wsId, todayKey)` once per day, and `ActivityRepository.android.kt`'s implementation deletes EVERY `CanlıAkış` document whose `dayKey != todayKey`, with no exception for targeted (`targetEmail`-non-blank) events. If Task 1 is implemented without touching this, a `worker_removed_by_other` event that the recipient has not yet seen would be silently DELETED the next day it runs — an unread bell notification would vanish forever. Unlike every other notification kind in this app (leave/worker/task), whose backing documents are never auto-deleted, this one's backing store IS auto-deleted by design. Step 6 below fixes this by excluding targeted events from the purge — read it, do not skip it.

- [ ] **Step 1: Add `approvedByEmail` to the `User` model**

  In `shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/User.kt`, add a new field right after `workspaceJoinedAt`:

  ```kotlin
      // ŞantiyeID -> o şantiyeye ONAYLAYAN yetkilinin e-postası. "Çakışan Yetki Bildirimi" (ADIM 8/2)
      // için: bir yetkili bu işçiyi işe aldıktan sonra BAŞKA bir yetkili onu şantiyeden atarsa,
      // asıl onaylayana "aldığınız işçiyi X attı" bildirimi gitsin diye tutulur.
      val approvedByEmail: Map<String, String> = emptyMap()
  ```

  Add it as the last constructor parameter, before the closing `)` of the `User` data class (after `workspaceJoinedAt: Map<String, Long> = emptyMap()`), so it does not shift any positional usage (there are none in this codebase — every `User(...)` construction site uses named arguments, but keep it last to be safe).

- [ ] **Step 2: Thread `approverEmail` through `UsersRepository.approveUser`**

  In `shared/src/commonMain/kotlin/com/astrag/mobile/web/data/UsersRepository.kt`, change:

  ```kotlin
      val approveUser: (email: String, role: String, onDone: (Boolean, String?) -> Unit) -> Unit,
  ```

  to:

  ```kotlin
      // approverEmail: onaylayan yetkilinin e-postası — User.approvedByEmail[workspaceId]'e yazılır
      // (bkz. ADIM 8/2 "Çakışan Yetki Bildirimi").
      val approveUser: (email: String, role: String, approverEmail: String, onDone: (Boolean, String?) -> Unit) -> Unit,
  ```

- [ ] **Step 3: Implement the field write in `UsersRepository.android.kt`**

  In `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/UsersRepository.android.kt`, the `approveUser` lambda currently reads (around line 159):

  ```kotlin
              approveUser = { email, role, onDone ->
                  val docRef = db.collection(KULLANICILAR).document(email.lowercase())
                  docRef.get().addOnSuccessListener { doc ->
                      if (doc.exists()) {
                          val activeWorkspaceId = doc.getString("workspaceId") ?: ""
                          val currentApprovedWorkspaceIds = doc.getString("approvedWorkspaceIds") ?: ""
                          val isNewJoin = activeWorkspaceId.isNotBlank() &&
                              !currentApprovedWorkspaceIds.split(",").contains(activeWorkspaceId)

                          val newApprovedWorkspaceIds = currentApprovedWorkspaceIds.split(",").filter { it.isNotBlank() }.toMutableList()
                          if (isNewJoin) {
                              newApprovedWorkspaceIds.add(activeWorkspaceId)
                          }

                          val updates = hashMapOf<String, Any>(
                              "status" to "approved",
                              "role" to role,
                              "approvedAt" to FieldValue.serverTimestamp(),
                              "approvedWorkspaceIds" to newApprovedWorkspaceIds.distinct().joinToString(",")
                          )
                          if (isNewJoin) {
                              updates["workspaceJoinedAt.$activeWorkspaceId"] = System.currentTimeMillis()
                          }
                          db.runTransaction { txn ->
                              txn.update(docRef, updates)
                              if (activeWorkspaceId.isNotBlank()) {
                                  val profile = HashMap(doc.data ?: hashMapOf())
                                  profile["status"] = "approved"
                                  profile["role"] = role
                                  val profileRef = db.collection(SANTIYELER).document(activeWorkspaceId)
                                      .collection(KULLANICILAR).document(email.lowercase())
                                  txn.set(profileRef, profile)
                              }
                              null
                          }.addOnSuccessListener { onDone(true, null) }
                           .addOnFailureListener { e -> onDone(false, e.message) }
                      } else {
                          onDone(false, "User not found")
                      }
                  }.addOnFailureListener { e ->
                      onDone(false, e.message)
                  }
              },
  ```

  Change the lambda signature to `{ email, role, approverEmail, onDone ->` and, inside, add the workspace-scoped `approvedByEmail` write ONLY when there is an active workspace (mirroring the existing `workspaceJoinedAt.$activeWorkspaceId` conditional-field pattern — but written unconditionally on every approve call, not just `isNewJoin`, since a re-approval by a different admin should also update who "owns" the worker going forward):

  ```kotlin
              approveUser = { email, role, approverEmail, onDone ->
                  val docRef = db.collection(KULLANICILAR).document(email.lowercase())
                  docRef.get().addOnSuccessListener { doc ->
                      if (doc.exists()) {
                          val activeWorkspaceId = doc.getString("workspaceId") ?: ""
                          val currentApprovedWorkspaceIds = doc.getString("approvedWorkspaceIds") ?: ""
                          val isNewJoin = activeWorkspaceId.isNotBlank() &&
                              !currentApprovedWorkspaceIds.split(",").contains(activeWorkspaceId)

                          val newApprovedWorkspaceIds = currentApprovedWorkspaceIds.split(",").filter { it.isNotBlank() }.toMutableList()
                          if (isNewJoin) {
                              newApprovedWorkspaceIds.add(activeWorkspaceId)
                          }

                          val updates = hashMapOf<String, Any>(
                              "status" to "approved",
                              "role" to role,
                              "approvedAt" to FieldValue.serverTimestamp(),
                              "approvedWorkspaceIds" to newApprovedWorkspaceIds.distinct().joinToString(",")
                          )
                          if (isNewJoin) {
                              updates["workspaceJoinedAt.$activeWorkspaceId"] = System.currentTimeMillis()
                          }
                          if (activeWorkspaceId.isNotBlank() && approverEmail.isNotBlank()) {
                              updates["approvedByEmail.$activeWorkspaceId"] = approverEmail.lowercase()
                          }
                          db.runTransaction { txn ->
                              txn.update(docRef, updates)
                              if (activeWorkspaceId.isNotBlank()) {
                                  val profile = HashMap(doc.data ?: hashMapOf())
                                  profile["status"] = "approved"
                                  profile["role"] = role
                                  if (approverEmail.isNotBlank()) {
                                      @Suppress("UNCHECKED_CAST")
                                      val existingMap = (profile["approvedByEmail"] as? Map<String, Any>)?.toMutableMap() ?: mutableMapOf()
                                      existingMap[activeWorkspaceId] = approverEmail.lowercase()
                                      profile["approvedByEmail"] = existingMap
                                  }
                                  val profileRef = db.collection(SANTIYELER).document(activeWorkspaceId)
                                      .collection(KULLANICILAR).document(email.lowercase())
                                  txn.set(profileRef, profile)
                              }
                              null
                          }.addOnSuccessListener { onDone(true, null) }
                           .addOnFailureListener { e -> onDone(false, e.message) }
                      } else {
                          onDone(false, "User not found")
                      }
                  }.addOnFailureListener { e ->
                      onDone(false, e.message)
                  }
              },
  ```

  Then find `docToUser` (near the top of the same file, parses a `DocumentSnapshot` into a `User`) and add, alongside the existing `bannedWorkspaces` parse line:

  ```kotlin
          approvedByEmail = @Suppress("UNCHECKED_CAST") (doc.get("approvedByEmail") as? Map<String, Any>)?.mapValues { it.value.toString() } ?: emptyMap(),
  ```

  Also find `userToData` (the `User` → Firestore map function used by `saveUser`) and add:

  ```kotlin
      "approvedByEmail" to user.approvedByEmail,
  ```

  so a full `saveUser` round-trip (e.g. account migration) does not silently drop the field.

- [ ] **Step 4: Update both `approveUser` call sites in `App.kt`**

  In `shared/src/commonMain/kotlin/com/astrag/mobile/web/App.kt`, there are exactly two call sites (verify with `grep -n "\.approveUser(" shared/src/commonMain/kotlin/com/astrag/mobile/web/App.kt` — there must be exactly 2; if there are more, update all of them):

  1. Inside `onAddUserToWorkspace = { person, workspaceId, role -> ... }`:
     ```kotlin
     usersRepo.approveUser(person.email, role) { _, _ -> }
     ```
     becomes:
     ```kotlin
     usersRepo.approveUser(person.email, role, currentUser!!.email) { _, _ -> }
     ```

  2. Inside `onApproveUser = { person, role -> ... }`:
     ```kotlin
     usersRepo.approveUser(person.email, role) { ok, _ ->
     ```
     becomes:
     ```kotlin
     usersRepo.approveUser(person.email, role, currentUser!!.email) { ok, _ ->
     ```

- [ ] **Step 5: Fire the targeted `ActivityEvent` on conflicting removal**

  In `App.kt`, find `onRemoveUserFromWorkspace = { person, workspaceId, reason -> ... }`. It currently reads:

  ```kotlin
                      onRemoveUserFromWorkspace = { person, workspaceId, reason ->
                          // Önce bu şantiyedeki aktif görevlerinden çıkar (kimse kalmazsa görev
                          // "bekliyor"a düşer, sahipsiz kalmaz) — sonra şantiye üyeliğini sil.
                          tasksRepo.unassignUserFromActiveTasks(workspaceId, person.email) { unassignedCount, _ ->
                              usersRepo.removeUserFromWorkspace(person.email, workspaceId, reason) { ok, _ ->
                                  if (ok) {
                                      val taskNote = if (unassignedCount > 0) " ($unassignedCount aktif görevi atanmamış duruma düştü)" else ""
                                      val msg = if (reason.isNotBlank())
                                          "${person.name} ${person.surname} şantiyeden çıkarıldı (Sebep: $reason)$taskNote"
                                      else
                                          "${person.name} ${person.surname} şantiyeden çıkarıldı$taskNote"
                                      logActivity("worker_removed", msg, currentUser!!.email)
                                  }
                              }
                          }
                      },
  ```

  `person` here is the `User` object as currently held in memory (from the live `registeredUsers`/`registeredUsersFiltered` listener), so `person.approvedByEmail` is populated and reflects Firestore's latest state — read it BEFORE the removal call (the removal does not need to complete first; both operations are independent writes). Add, right after the `tasksRepo.unassignUserFromActiveTasks` callback opens (before or after the `usersRepo.removeUserFromWorkspace` call, order does not matter since they touch unrelated documents):

  ```kotlin
                      onRemoveUserFromWorkspace = { person, workspaceId, reason ->
                          // Çakışan Yetki Bildirimi (ADIM 8/2): bu işçiyi bu şantiyeye onaylayan yetkili
                          // BAŞKA biriyse (şimdi çıkaran kişi değilse), asıl onaylayana bildirim git sin.
                          val approverEmail = person.approvedByEmail[workspaceId]
                          if (!approverEmail.isNullOrBlank() && !approverEmail.equals(currentUser!!.email, ignoreCase = true)) {
                              val removerLabel = "${currentUser!!.name} ${currentUser!!.surname} (${roleDisplayName(currentUser!!.role, "tr")})"
                              logActivity(
                                  "worker_removed_by_other",
                                  "$removerLabel aldığınız işçiyi (${person.name} ${person.surname}) şantiyeden attı",
                                  currentUser!!.email,
                                  targetEmail = approverEmail
                              )
                          }
                          // Önce bu şantiyedeki aktif görevlerinden çıkar (kimse kalmazsa görev
                          // "bekliyor"a düşer, sahipsiz kalmaz) — sonra şantiye üyeliğini sil.
                          tasksRepo.unassignUserFromActiveTasks(workspaceId, person.email) { unassignedCount, _ ->
                              usersRepo.removeUserFromWorkspace(person.email, workspaceId, reason) { ok, _ ->
                                  if (ok) {
                                      val taskNote = if (unassignedCount > 0) " ($unassignedCount aktif görevi atanmamış duruma düştü)" else ""
                                      val msg = if (reason.isNotBlank())
                                          "${person.name} ${person.surname} şantiyeden çıkarıldı (Sebep: $reason)$taskNote"
                                      else
                                          "${person.name} ${person.surname} şantiyeden çıkarıldı$taskNote"
                                      logActivity("worker_removed", msg, currentUser!!.email)
                                  }
                              }
                          }
                      },
  ```

  `roleDisplayName` is already imported in `App.kt` (used elsewhere in the same file) — verify with `grep -n "import com.astrag.mobile.web.domain.roleDisplayName" shared/src/commonMain/kotlin/com/astrag/mobile/web/App.kt` before assuming; add the import if it is missing.

- [ ] **Step 6: Stop the daily purge from deleting unread targeted events**

  In `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/ActivityRepository.android.kt`, `purgeOldEvents` currently reads:

  ```kotlin
              purgeOldEvents = { workspaceId, todayKey ->
                  // Gün bitince: bugüne ait OLMAYAN olayları sil (dün ve öncesi tamamen temizlenir).
                  db.collection(SANTIYELER).document(workspaceId).collection(CANLI_AKIS)
                      .whereNotEqualTo("dayKey", todayKey)
                      .get()
                      .addOnSuccessListener { snap ->
                          snap.documents.forEach { it.reference.delete() }
                      }
              }
  ```

  This deletes EVERY non-today event, including targeted (`targetEmail`-non-blank) ones like the `worker_removed_by_other` event Step 5 just introduced — a personal bell notification the recipient has not necessarily opened the app to see yet. Every OTHER notification kind in this app (leave/worker/task) is derived from a document that is never auto-deleted; a targeted `ActivityEvent` needs the same durability once it is also used as a bell-notification source. Restrict the purge to untargeted (public feed) events only:

  ```kotlin
              purgeOldEvents = { workspaceId, todayKey ->
                  // Gün bitince: bugüne ait OLMAYAN, HEDEFSİZ (genel akış) olayları sil. Hedefli
                  // (targetEmail dolu) olaylar silinmez — bunlar artık bildirim zili kaynağı da
                  // olabiliyor (ör. worker_removed_by_other); okunmadan sessizce kaybolmamalı.
                  db.collection(SANTIYELER).document(workspaceId).collection(CANLI_AKIS)
                      .whereNotEqualTo("dayKey", todayKey)
                      .whereEqualTo("targetEmail", "")
                      .get()
                      .addOnSuccessListener { snap ->
                          snap.documents.forEach { it.reference.delete() }
                      }
              }
  ```

  This may require a new Firestore composite index the first time it runs against a populated `CanlıAkış` collection (a query combining `whereNotEqualTo` on one field and `whereEqualTo` on another); if a device/emulator were available it would show as a console error with a direct link to create the index, but there is none in this environment — note this in the task report as a follow-up the user needs to watch for in the Firebase Console the first time this query runs in production, not something to guess-fix here.

- [ ] **Step 7: Surface the event as a bell notification in `myNotifications`**

  Still in `App.kt`, find the `myNotifications` `remember` block:

  ```kotlin
                  val myNotifications = remember(leaveRequestsFiltered, registeredUsersFiltered, tasks, currentUser, readNotificationIds, deletedNotificationIds) {
  ```

  Add `activityEventsRaw` to the dependency list (it is not currently a key, so changes to it would not trigger recomputation):

  ```kotlin
                  val myNotifications = remember(leaveRequestsFiltered, registeredUsersFiltered, tasks, currentUser, readNotificationIds, deletedNotificationIds, activityEventsRaw) {
  ```

  Then, inside the same block, after the `// 2. Approved Workers -> "worker_approved"` section and before `// 3. Leaves -> ...` (or anywhere else inside the block after `cu` is bound — exact position among the numbered sections does not matter), add a new numbered section:

  ```kotlin
                      // 2b. Conflicting-authority removal -> "worker_removed_by_other" (ADIM 8/2)
                      activityEventsRaw.forEach { ev ->
                          if (ev.kind == "worker_removed_by_other" && ev.targetEmail.equals(cu.email, ignoreCase = true)) {
                              list.add(
                                  AppNotification(
                                      id = "worker_removed_by_other_${ev.id}",
                                      leaveId = ev.id,
                                      kind = "worker_removed_by_other",
                                      recipientName = "",
                                      workerName = "",
                                      dateRange = ev.stamp,
                                      message = ev.message,
                                      category = "worker",
                                      actorEmail = ev.actorEmail,
                                      read = "worker_removed_by_other_${ev.id}" in readNotificationIds
                                  )
                              )
                          }
                      }
  ```

  `ev.message` is already the fully-formatted Turkish sentence built in Step 5 — do not re-derive it here.

- [ ] **Step 8: Render the new kind in `NotificationsPanel`**

  In `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/notifications/NotificationsPanel.kt`, find the `when (n.kind) { ... }` block inside `NotificationRow`. Add a case (placement among the existing cases does not matter, but keep it before the final `else ->` fallback):

  ```kotlin
          "worker_removed_by_other" -> Triple(
              Color(0xFFC62828),
              Localization.t("Çakışan Yetki", lang),
              n.message
          )
  ```

- [ ] **Step 9: Build and self-review**

  Run: `./gradlew.bat :shared:compileAndroidMain` — expect BUILD SUCCESSFUL, no new warnings beyond the pre-existing baseline ones (deprecated icons, unchecked casts already present before this plan).

  Run: `./gradlew.bat :shared:testAndroidHostTest` — expect BUILD SUCCESSFUL.

  Self-review checklist:
  - Both `approveUser(...)` call sites updated (grep confirms exactly 2, both now pass `currentUser!!.email`).
  - `docToUser`/`userToData` both touch `approvedByEmail` (no one-sided round-trip).
  - The new `worker_removed_by_other` event is NEVER fired when the remover IS the original approver (self-removal should stay silent — this is the `!approverEmail.equals(currentUser!!.email, ...)` guard).
  - `purgeOldEvents` now excludes targeted events from deletion (Step 6) — confirm the untargeted (public feed) purge behavior is otherwise unchanged.
  - `NotificationsPanel`'s `when` block has a case for `worker_removed_by_other` (falling into `else` would mislabel it "Reddedildi").

- [ ] **Step 10: Commit**

  ```bash
  git add shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/User.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/data/UsersRepository.kt shared/src/androidMain/kotlin/com/astrag/mobile/web/data/UsersRepository.android.kt shared/src/androidMain/kotlin/com/astrag/mobile/web/data/ActivityRepository.android.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/App.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/notifications/NotificationsPanel.kt
  git commit -m "Notify the original approver when a different admin removes their worker from a workspace"
  ```

---

## Task 2: Denormalize last-message fields on Task and show an unread indicator on the task card

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/Task.kt`
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/data/TasksRepository.kt`
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt`
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/data/LocalStore.kt`
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/LocalStore.android.kt`
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/tasks/TasksScreen.kt`

**Interfaces:**
- Consumes: existing `TasksRepository.addProgressUpdate(workspaceId, categoryId, taskId, taskStatus, update, onDone)`, existing `Task` model, existing `LocalStore` interface (pattern: `loadReadNotifications(email): Set<String>` / `saveReadNotifications(email, ids)`).
- Produces: `Task.lastMessageAt: Long`, `Task.lastMessageByEmail: String`, `Task.lastMessageByName: String`, `Task.lastMessageByRole: String` — consumed by Task 3. `LocalStore.loadTaskMessageReadAt(email, taskId): Long` / `saveTaskMessageReadAt(email, taskId, timestamp)` — consumed only within this task's own UI code, but keep the exact names since Task 3 does not touch this file again.
- New `TasksRepository.addProgressUpdate` signature: `(workspaceId: String, categoryId: String, taskId: String, taskStatus: String, update: ProgressUpdate, senderRole: String, onDone: (Boolean, String?) -> Unit) -> Unit` — the added `senderRole` parameter sits between `update` and `onDone`.

- [ ] **Step 1: Add the four fields to `Task`**

  In `shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/Task.kt`, add after the `revisionNote` field (the last field before the closing `)`):

  ```kotlin

      // Görev sohbetindeki SON mesajın ay-bağımsız özeti (ADIM 8/3 ve 8/5 — okunmamış nokta göstergesi
      // ve "yönetici mesaj gönderdi" bildirimi için). addProgressUpdate her mesaj eklerken bu alanları
      // günceller; mesajların kendisi hâlâ Mesajlar alt-koleksiyonunda tutulur, bunlar yalnız bir özet.
      val lastMessageAt: Long = 0L,
      val lastMessageByEmail: String = "",
      val lastMessageByName: String = "",
      val lastMessageByRole: String = ""
  ```

- [ ] **Step 2: Wire the fields into `docToTask` / `taskToMap`**

  In `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt`, in `docToTask`, add after the `revisionNote` line:

  ```kotlin
          lastMessageAt      = doc.getLong("lastMessageAt")        ?: 0L,
          lastMessageByEmail = doc.getString("lastMessageByEmail") ?: "",
          lastMessageByName  = doc.getString("lastMessageByName")  ?: "",
          lastMessageByRole  = doc.getString("lastMessageByRole")  ?: "",
  ```

  In `taskToMap`, add after the `"revisionNote" to task.revisionNote,` line:

  ```kotlin
          "lastMessageAt"      to task.lastMessageAt,
          "lastMessageByEmail" to task.lastMessageByEmail,
          "lastMessageByName"  to task.lastMessageByName,
          "lastMessageByRole"  to task.lastMessageByRole,
  ```

- [ ] **Step 3: Add a `taskDocRef` helper**

  In the same file, right after the existing `taskMessagesRef` helper (near the top, around line 33-45):

  ```kotlin
  private fun taskMessagesRef(
      db: FirebaseFirestore,
      workspaceId: String,
      categoryId: String,
      taskId: String,
      taskStatus: String
  ): com.google.firebase.firestore.CollectionReference {
      val coll = if (taskStatus == "completed") TAMAMLANAN_GOVERLER else AKTIF_GOVERLER
      return db.collection(SANTIYELER).document(workspaceId)
          .collection(GOREV_KATEGORILERI).document(categoryId)
          .collection(coll).document(taskId)
          .collection(MESAJLAR)
  }
  ```

  add a sibling function right after it:

  ```kotlin
  /** Görevin durumuna göre doğru koleksiyondaki (Aktif/Tamamlanan) görev dokümanına referans verir. */
  private fun taskDocRef(
      db: FirebaseFirestore,
      workspaceId: String,
      categoryId: String,
      taskId: String,
      taskStatus: String
  ): com.google.firebase.firestore.DocumentReference {
      val coll = if (taskStatus == "completed") TAMAMLANAN_GOVERLER else AKTIF_GOVERLER
      return db.collection(SANTIYELER).document(workspaceId)
          .collection(GOREV_KATEGORILERI).document(categoryId)
          .collection(coll).document(taskId)
  }
  ```

- [ ] **Step 4: Update `addProgressUpdate`'s signature and implementation**

  In `shared/src/commonMain/kotlin/com/astrag/mobile/web/data/TasksRepository.kt`, change:

  ```kotlin
      val addProgressUpdate: (
          workspaceId: String,
          categoryId: String,
          taskId: String,
          taskStatus: String,
          update: ProgressUpdate,
          onDone: (Boolean, String?) -> Unit
      ) -> Unit,
  ```

  to:

  ```kotlin
      val addProgressUpdate: (
          workspaceId: String,
          categoryId: String,
          taskId: String,
          taskStatus: String,
          update: ProgressUpdate,
          senderRole: String, // gönderenin o anki rolü — Task.lastMessageByRole'e denormalize edilir (ADIM 8/5)
          onDone: (Boolean, String?) -> Unit
      ) -> Unit,
  ```

  In `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt`, the current implementation reads:

  ```kotlin
              addProgressUpdate = { workspaceId, categoryId, taskId, taskStatus, update, onDone ->
                  val data = mapOf(
                      "authorEmail" to update.authorEmail,
                      "authorName"  to update.authorName,
                      "text"        to update.text,
                      "photoUrl"    to update.photoUrl,
                      "timestamp"   to update.timestamp,
                      "stamp"       to update.stamp
                  )
                  taskMessagesRef(db, workspaceId, categoryId, taskId, taskStatus).document(update.id)
                      .set(data)
                      .addOnSuccessListener {
                          onDone(true, null)
                      }
                      .addOnFailureListener { e ->
                          onDone(false, e.message)
                      }
              },
  ```

  Change to:

  ```kotlin
              addProgressUpdate = { workspaceId, categoryId, taskId, taskStatus, update, senderRole, onDone ->
                  val data = mapOf(
                      "authorEmail" to update.authorEmail,
                      "authorName"  to update.authorName,
                      "text"        to update.text,
                      "photoUrl"    to update.photoUrl,
                      "timestamp"   to update.timestamp,
                      "stamp"       to update.stamp
                  )
                  taskMessagesRef(db, workspaceId, categoryId, taskId, taskStatus).document(update.id)
                      .set(data)
                      .addOnSuccessListener {
                          onDone(true, null)
                      }
                      .addOnFailureListener { e ->
                          onDone(false, e.message)
                      }
                  // Görev dokümanına son-mesaj özetini de yaz (best-effort, ana onDone'u bloke etmez —
                  // aynı denormalize-index deseni Faz 2/3'te de kullanıldı).
                  taskDocRef(db, workspaceId, categoryId, taskId, taskStatus).update(
                      mapOf(
                          "lastMessageAt" to update.timestamp,
                          "lastMessageByEmail" to update.authorEmail,
                          "lastMessageByName" to update.authorName,
                          "lastMessageByRole" to senderRole
                      )
                  )
              },
  ```

- [ ] **Step 5: Update both `addProgressUpdate` call sites in `TasksScreen.kt`**

  In `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/tasks/TasksScreen.kt`, there are exactly two call sites inside `ProgressFeedDialog` (verify with `grep -n "repo.addProgressUpdate(" shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/tasks/TasksScreen.kt` — must be exactly 2). Both currently end with:

  ```kotlin
                      repo.addProgressUpdate(workspaceId, categoryId, task.id, task.status, newMsg) { ok, _ ->
  ```

  Change both to insert `currentUser.role` before the trailing lambda:

  ```kotlin
                      repo.addProgressUpdate(workspaceId, categoryId, task.id, task.status, newMsg, currentUser.role) { ok, _ ->
  ```

  (`currentUser` is already a parameter of `ProgressFeedDialog` and in scope at both call sites — no new plumbing needed.)

- [ ] **Step 6: Add per-device read-tracking to `LocalStore`**

  In `shared/src/commonMain/kotlin/com/astrag/mobile/web/data/LocalStore.kt`, add after the existing `saveReadNotifications` line:

  ```kotlin
      /** Görev sohbetinde bu cihazda EN SON okunan mesaj anı (epoch ms) — okunmamış nokta göstergesi için. */
      fun loadTaskMessageReadAt(email: String, taskId: String): Long
      fun saveTaskMessageReadAt(email: String, taskId: String, timestamp: Long)
  ```

  In `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/LocalStore.android.kt`, add after the existing `saveReadNotifications` implementation:

  ```kotlin
      override fun loadTaskMessageReadAt(email: String, taskId: String): Long {
          return prefs.getLong("taskmsgread_${email.lowercase()}_$taskId", 0L)
      }

      override fun saveTaskMessageReadAt(email: String, taskId: String, timestamp: Long) {
          prefs.edit().putLong("taskmsgread_${email.lowercase()}_$taskId", timestamp).apply()
      }
  ```

- [ ] **Step 7: Render the unread dot on the task card and mark-as-read on open**

  In `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/tasks/TasksScreen.kt`, inside `private fun TaskCard(...)`, find the three-button row:

  ```kotlin
                  Button(
                      onClick        = { showProgressFeed = true },
                      modifier       = Modifier.weight(2.5f),
                      shape          = RoundedCornerShape(8.dp),
                      contentPadding = PaddingValues(vertical = 6.dp),
                      colors         = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                  ) {
                      Text("💬 Konuşma", fontSize = 12.sp, color = Color.White)
                  }
  ```

  Add local state near the top of `TaskCard` (alongside the existing `var showDashboard by remember { ... }` block):

  ```kotlin
      val localStore = rememberLocalStore()
      var lastReadAt by remember(task.id) { mutableStateOf(localStore.loadTaskMessageReadAt(currentUser.email, task.id)) }
      val hasUnreadMessage = task.lastMessageAt > 0L &&
          !task.lastMessageByEmail.equals(currentUser.email, ignoreCase = true) &&
          task.lastMessageAt > lastReadAt
  ```

  (`rememberLocalStore` is declared in `com.astrag.mobile.web.data` — confirm the import is present or add `import com.astrag.mobile.web.data.rememberLocalStore`.)

  Replace the `Button(onClick = { showProgressFeed = true }, ...)` block with a `Box` wrapper that overlays a small red dot when `hasUnreadMessage` is true, and marks the message read (both the local `mutableStateOf` for immediate UI feedback, and the persisted `LocalStore` write) when tapped:

  ```kotlin
                  Box(modifier = Modifier.weight(2.5f)) {
                      Button(
                          onClick        = {
                              showProgressFeed = true
                              if (hasUnreadMessage) {
                                  lastReadAt = task.lastMessageAt
                                  localStore.saveTaskMessageReadAt(currentUser.email, task.id, task.lastMessageAt)
                              }
                          },
                          modifier       = Modifier.fillMaxWidth(),
                          shape          = RoundedCornerShape(8.dp),
                          contentPadding = PaddingValues(vertical = 6.dp),
                          colors         = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                      ) {
                          Text("💬 Konuşma", fontSize = 12.sp, color = Color.White)
                      }
                      if (hasUnreadMessage) {
                          Box(
                              modifier = Modifier
                                  .align(Alignment.TopEnd)
                                  .offset(x = 4.dp, y = (-4).dp)
                                  .size(10.dp)
                                  .background(Color(0xFFD32F2F), CircleShape)
                          )
                      }
                  }
  ```

  `CircleShape` is already imported in `TasksScreen.kt` (used for avatars elsewhere in `TaskCard`) — confirm with `grep -n "import androidx.compose.foundation.shape.CircleShape" shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/tasks/TasksScreen.kt`; if it is not present, add it. `androidx.compose.ui.unit.offset`/`Modifier.offset` needs `import androidx.compose.foundation.layout.offset` (part of the existing `androidx.compose.foundation.layout.*` wildcard import already in this file — no new import needed for `offset`).

- [ ] **Step 8: Build and self-review**

  Run: `./gradlew.bat :shared:compileAndroidMain` and `./gradlew.bat :shared:testAndroidHostTest` — both BUILD SUCCESSFUL.

  Self-review checklist:
  - Both `addProgressUpdate` call sites updated (grep confirms exactly 2).
  - `docToTask`/`taskToMap` both touch all four new fields (no one-sided round-trip — a `saveTask` call from an unrelated edit, e.g. changing priority, must not wipe out `lastMessageAt` etc., which it will not as long as the in-memory `Task` object being saved still carries the fields it was loaded with).
  - The unread dot never shows for the task's OWN last sender (the `!task.lastMessageByEmail.equals(currentUser.email, ...)` guard) — sending your own message must not show you your own unread dot.
  - Tapping "💬 Konuşma" always opens the dialog regardless of `hasUnreadMessage` (the mark-as-read logic is additive, not gating).

- [ ] **Step 9: Commit**

  ```bash
  git add shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/Task.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/data/TasksRepository.kt shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/data/LocalStore.kt shared/src/androidMain/kotlin/com/astrag/mobile/web/data/LocalStore.android.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/tasks/TasksScreen.kt
  git commit -m "Show an unread dot on the task chat button when the other party has sent a new message"
  ```

---

## Task 3: Bell notification when an elevated-tier sender messages in a task's chat

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/App.kt`
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/notifications/NotificationsPanel.kt`

**Interfaces:**
- Consumes: `Task.lastMessageAt` / `lastMessageByEmail` / `lastMessageByName` / `lastMessageByRole` (produced by Task 2), existing `tasks: List<Task>` state in `App.kt` (already live-listened, already a dependency of `myNotifications`), existing `AppNotification` model.
- Produces: nothing consumed by later tasks — this is the last task in the plan.

- [ ] **Step 1: Add the "task_message" case to `myNotifications`'s task loop**

  In `App.kt`, inside the `myNotifications` `remember` block, find the `// 4. Tasks -> "task_new", "task_review", "task_blocked"` section's `tasks.forEach { task -> ... }` loop. Add a new `if` block inside that same `forEach`, after the existing three `if` blocks (task_new / status-change / task_resolved) and before the loop's closing `}`:

  ```kotlin
                          // 5. Task chat message from an elevated-tier sender -> "task_message" (ADIM 8/5)
                          if (task.lastMessageAt > 0L &&
                              !task.lastMessageByEmail.equals(cu.email, ignoreCase = true) &&
                              (task.lastMessageByRole == "manager" || task.lastMessageByRole == "engineer" || task.lastMessageByRole == "foreman")
                          ) {
                              val isActiveAssignee = task.assignees.any { it.isActive && it.email.equals(cu.email, ignoreCase = true) } ||
                                  (task.assignees.none { it.isActive } && task.assigneeEmail.equals(cu.email, ignoreCase = true))
                              if (isActiveAssignee) {
                                  val notifId = "task_message_${task.id}_${task.lastMessageAt}"
                                  list.add(
                                      AppNotification(
                                          id = notifId,
                                          leaveId = task.id,
                                          kind = "task_message",
                                          recipientName = task.assigneeName,
                                          recipientEmail = cu.email,
                                          workerName = task.lastMessageByName,
                                          workerRole = task.lastMessageByRole,
                                          dateRange = task.deadline,
                                          message = "💬 '${task.title}' görevinde yeni mesaj var",
                                          category = "task",
                                          read = notifId in readNotificationIds
                                      )
                                  )
                              }
                          }
  ```

  The `isActiveAssignee` check mirrors the exact same logic already used in `TaskCard` inside `TasksScreen.kt` (`isAssignee`) and in the `activeAssigneeEmails` Firestore rule from Faz 2 — keep it consistent, do not simplify it to just `task.assigneeEmail`.

- [ ] **Step 2: Render the new kind in `NotificationsPanel`**

  In `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/notifications/NotificationsPanel.kt`, add a case to the same `when (n.kind) { ... }` block touched in Task 1 Step 7:

  ```kotlin
          "task_message" -> Triple(
              Color(0xFF2196F3),
              n.message,
              "${Localization.t("Gönderen", lang)}: ${n.workerName}" +
                  (if (n.workerRole.isNotBlank()) " • ${roleNameTr(n.workerRole, lang)}" else "")
          )
  ```

  `roleNameTr` is a private helper already defined at the top of this same file — reuse it, do not duplicate it.

- [ ] **Step 3: Build and self-review**

  Run: `./gradlew.bat :shared:compileAndroidMain`, `./gradlew.bat :shared:testAndroidHostTest`, and `./gradlew.bat :androidApp:assembleDebug` (full APK build — run this once at the end of this task since it is the last task in the plan).

  Self-review checklist:
  - A worker sending a message to themselves-as-assignee never happens (workers cannot message a task they are not assigned to see), but double-check: does a WORKER-tier sender (not manager/engineer/foreman) ever produce a `task_message` notification? It must not — the `task.lastMessageByRole == "manager" || ... "engineer" || ... "foreman"` guard excludes `"worker"` and `"hr"` and `"boss"` and blank.
  - `NotificationsPanel`'s `when` block has a case for `task_message`.
  - The notification id includes `task.lastMessageAt`, so a second message from the same sender on the same task produces a NEW, distinct, unread notification (does not get silently suppressed by a stale `readNotificationIds`/`deletedNotificationIds` entry from an earlier message on the same task) — this mirrors the fix already applied to leave-decision notifications earlier in this project.

- [ ] **Step 4: Commit**

  ```bash
  git add shared/src/commonMain/kotlin/com/astrag/mobile/web/App.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/notifications/NotificationsPanel.kt
  git commit -m "Notify task assignees when a manager, engineer, or foreman messages in their task's chat"
  ```

---

## Final Review

After all 3 tasks are committed, do a whole-branch review of the full diff range (first commit of this plan through the last), covering:
- Every new `AppNotification.kind` string introduced (`worker_removed_by_other`, `task_message`) has a corresponding case in `NotificationsPanel.kt`'s `when` block.
- No existing `addProgressUpdate` or `approveUser` call site was missed (both signature changes are breaking — a missed call site is a compile error, so the build passing is strong evidence, but grep to be sure no call site was silently routed around via a different repository instance).
- `Task.lastMessage*` fields round-trip correctly through every `saveTask` path that was NOT touched by this plan (status changes, assignee changes, revision flow) — spot-check that none of those paths construct a fresh `Task(...)` from scratch instead of `.copy()`-ing the loaded task (which would reset the new fields to their defaults and erase a real unread indicator). This is a read-only check of existing code, not a new task.
