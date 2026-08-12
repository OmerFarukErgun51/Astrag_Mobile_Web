# Faz 6: Senkronizasyon Durumu Simgeleri (ADIM 29) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Show a small green-cloud / yellow-clock / red-exclamation sync-status badge in the bottom-right corner of task cards, receipt cards, and task-chat message bubbles, so a user can see at a glance whether their record reached the server, is still queued locally (offline), or failed to save — tapping the red state shows the error detail.

**Architecture:** Firestore's own `PersistentCacheSettings` (already enabled in `AstragApplication.kt`, confirmed by research) means every `DocumentSnapshot` already carries `metadata.hasPendingWrites: Boolean` — true while a local write hasn't been acknowledged by the server yet (covers both "offline, queued" and "just saved, ack still in flight"). This is read directly off the same `DocumentSnapshot`/`doc` objects the three parse functions (`docToTask`, `parseReceipt`, the inline `ProgressUpdate` construction in `observeProgressUpdates`) already have in hand — no new listener, no new query, no signature change to those functions. That covers green/yellow. Red (write error) has no existing per-item signal anywhere in the codebase (confirmed by research — `saveTask`/`addProgressUpdate` have `.addOnFailureListener` today but discard the failure into a one-shot snackbar at best; `saveReceipt` has no failure listener attached at all today), so this plan adds a small in-memory `SnapshotStateMap<String, String>` (itemId → error message) per repository, populated only when a save genuinely fails, read directly by the UI layer — never written to Firestore, never persisted across process death (a fresh app launch has no memory of a stale error, which is correct: if the write is still pending, `isPending` will be true again on the next attempt; if it truly failed and was never retried, the item just shows "pending" forever until the user acts on it again, which is an acceptable, non-regressive fallback for a feature this scoped).

**Tech Stack:** Kotlin Multiplatform (Compose Multiplatform UI, Firebase Firestore `androidMain`), same as the rest of the project.

## Global Constraints

- Repo root: `C:\Projects\Astrag_Mobile_Web` (NOT the `OneDrive\Masaüstü` copy — stale junction, never touch it).
- Build/test commands (run from repo root via Bash): `./gradlew.bat :shared:compileAndroidMain`, `./gradlew.bat :shared:testAndroidHostTest`, `./gradlew.bat :androidApp:assembleDebug` (run all three per task).
- Commit style: plain natural-English sentences, no `feat()/fix()` prefixes, no AI/Claude/Co-Authored-By trailers. Commit after each task.
- Do NOT touch `iosMain` or anything iOS-related.
- No Firestore emulator/device available — verification is build success + careful self-review, not live testing. A `hasPendingWrites` transition (pending → synced) and a genuine write failure both require live network conditions to observe — say explicitly in task reports that this cannot be manually verified in this environment.
- **Scope boundary:** this plan implements ONLY ADIM 29 (sync badges). ADIM 30 (56dp touch targets + "Şantiye Modu" high-contrast theme) and ADIM 31 (camera framing guide + photo contrast enhancement) are explicitly OUT OF SCOPE — the user chose to defer them after seeing research showing they are substantially larger/riskier than the spec implies (ADIM 30's font-size requirement has no central typography system to hook into — 82 scattered `.sp` literals; ADIM 31's framing-guide requirement is architecturally blocked by the app's use of the system camera app via an implicit intent, with zero in-process camera UI). Do not start any part of those two items.
- `Task`, `Receipt`, `ProgressUpdate` (in `shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/`) are pure Kotlin `data class`es updated pervasively via `.copy(...)` — any new field must have a default value so no existing construction site breaks.
- Every Firestore document write in this codebase writes ALL fields of a `docToX`/`xToMap`-style mapped object — this plan's new `isPending` field is the one exception: it is a CLIENT-ONLY derived field (from `doc.metadata`, not `doc.getX(...)` data), so it must NOT be added to `taskToMap`/`saveReceipt`'s `data` map/`addProgressUpdate`'s `data` map. Adding it there would be meaningless (there is no `"isPending"` field in Firestore to write) and is a mistake to watch for explicitly.

---

## Task 1: Add `isPending` to Task/Receipt/ProgressUpdate, populated from Firestore's own pending-write metadata

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/Task.kt`
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/Receipt.kt`
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/ProgressUpdate.kt`
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt`
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/ReceiptsRepository.android.kt`

**Interfaces:**
- Consumes: `DocumentSnapshot.metadata.hasPendingWrites` (Firestore SDK, already available on every `doc`/`snap.documents` element these parse functions already receive).
- Produces: `Task.isPending: Boolean`, `Receipt.isPending: Boolean`, `ProgressUpdate.isPending: Boolean` — consumed by Task 3 and Task 4.

- [ ] **Step 1: Add the field to all three models**

  In `Task.kt`, add after the `lastMessageByRole` field (the last field before the closing `)`):

  ```kotlin
      // Bu belgenin en son yazımı sunucuya ULAŞTI MI, yoksa hâlâ cihazda kuyrukta mı (offline ya
      // da ağ bekleniyor) — Firestore'un kendi DocumentSnapshot.metadata.hasPendingWrites'ından
      // türetilir, Firestore'a YAZILMAZ (ADIM 29 — senkron durumu rozeti için).
      val isPending: Boolean = false
  ```

  In `Receipt.kt`, add the same field (same comment) after `createdAt`.

  In `ProgressUpdate.kt`, add the same field (same comment) after `stamp`.

- [ ] **Step 2: Populate it in `docToTask`**

  In `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt`, `docToTask(doc: DocumentSnapshot)` currently ends its `Task(...)` construction with:

  ```kotlin
          } ?: emptyList()
      )
  }
  ```

  Add `isPending` as a new field in that `Task(...)` call, anywhere among the other fields (placement doesn't matter, named args) — e.g. right after `lastMessageByRole`:

  ```kotlin
          lastMessageByRole  = doc.getString("lastMessageByRole")  ?: "",
          isPending        = doc.metadata.hasPendingWrites,
  ```

- [ ] **Step 3: Populate it in `parseReceipt`**

  In `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/ReceiptsRepository.android.kt`, `parseReceipt(doc: DocumentSnapshot)` currently ends with:

  ```kotlin
          paid = doc.getBoolean("paid") ?: false,
          createdAt = doc.getLong("createdAt") ?: 0L
      )
  }
  ```

  Change to:

  ```kotlin
          paid = doc.getBoolean("paid") ?: false,
          createdAt = doc.getLong("createdAt") ?: 0L,
          isPending = doc.metadata.hasPendingWrites
      )
  }
  ```

- [ ] **Step 4: Populate it in `observeProgressUpdates`'s inline `ProgressUpdate` construction**

  In `TasksRepository.android.kt`, `observeProgressUpdates` currently builds each message as:

  ```kotlin
                          val updates = snap.documents.mapNotNull { doc ->
                              ProgressUpdate(
                                  id          = doc.id,
                                  authorEmail = doc.getString("authorEmail") ?: "",
                                  authorName  = doc.getString("authorName")  ?: "",
                                  text        = doc.getString("text")        ?: "",
                                  photoUrl    = doc.getString("photoUrl")    ?: "",
                                  timestamp   = doc.getLong("timestamp")     ?: 0L,
                                  stamp       = doc.getString("stamp")       ?: ""
                              )
                          }.sortedBy { it.timestamp } // Composite index gereksinimini önlemek için yerelde sırala
  ```

  Change to:

  ```kotlin
                          val updates = snap.documents.mapNotNull { doc ->
                              ProgressUpdate(
                                  id          = doc.id,
                                  authorEmail = doc.getString("authorEmail") ?: "",
                                  authorName  = doc.getString("authorName")  ?: "",
                                  text        = doc.getString("text")        ?: "",
                                  photoUrl    = doc.getString("photoUrl")    ?: "",
                                  timestamp   = doc.getLong("timestamp")     ?: 0L,
                                  stamp       = doc.getString("stamp")       ?: "",
                                  isPending   = doc.metadata.hasPendingWrites
                              )
                          }.sortedBy { it.timestamp } // Composite index gereksinimini önlemek için yerelde sırala
  ```

- [ ] **Step 5: Build and self-review**

  Run: `./gradlew.bat :shared:compileAndroidMain`, `./gradlew.bat :shared:testAndroidHostTest`, `./gradlew.bat :androidApp:assembleDebug` — all BUILD SUCCESSFUL.

  Self-review checklist:
  - `isPending` was NOT added to `taskToMap` (in `TasksRepository.android.kt`), to `saveReceipt`'s `data`/`hashMapOf(...)` map (in `ReceiptsRepository.android.kt`), or to `addProgressUpdate`'s `data` map — grep for `"isPending"` (the STRING literal, as it would appear in a Firestore field-name map) across both files and confirm zero matches. This field is derived from `doc.metadata`, not stored data — writing it to Firestore would be meaningless and is the single easiest mistake to make on this task.
  - All three `data class` fields have a `= false` default (confirmed by re-reading Step 1's additions) — no existing `Task(...)`/`Receipt(...)`/`ProgressUpdate(...)` construction site anywhere in the codebase needed updating, and the build passing confirms this.

- [ ] **Step 6: Commit**

  ```bash
  git add shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/Task.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/Receipt.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/ProgressUpdate.kt shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt shared/src/androidMain/kotlin/com/astrag/mobile/web/data/ReceiptsRepository.android.kt
  git commit -m "Track whether a task, receipt, or chat message's last write has synced, using Firestore's own pending-write metadata"
  ```

---

## Task 2: Track per-item write errors in each repository

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/data/TasksRepository.kt`
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt`
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/data/ReceiptsRepository.kt`
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/ReceiptsRepository.android.kt`

**Interfaces:**
- Consumes: nothing from Task 1.
- Produces: `TasksRepository.taskErrors: Map<String, String>` (taskId → error message), `TasksRepository.messageErrors: Map<String, String>` (progress-update/message id → error message), `ReceiptsRepository.receiptErrors: Map<String, String>` (receipt id → error message) — all three consumed by Task 3/Task 4's UI wiring.

- [ ] **Step 1: Add the three new properties to the `TasksRepository`/`ReceiptsRepository` `commonMain` interfaces**

  In `shared/src/commonMain/kotlin/com/astrag/mobile/web/data/TasksRepository.kt`, add two new properties to the `class TasksRepository(...)` constructor (placement anywhere in the parameter list is fine; put them right after `unassignUserFromActiveTasks`, the last current parameter, remembering to add a trailing comma after it since it's currently the last param):

  ```kotlin
      // Kayıt anında bir yazma BAŞARISIZ olursa buraya (id -> hata mesajı) yazılır; başarılı bir
      // sonraki yazımda temizlenir. Firestore'a YAZILMAZ — yalnız bu cihazın son deneme sonucu
      // (ADIM 29 — kırmızı ünlem/senkron hatası rozeti için).
      val taskErrors: Map<String, String>,
      val messageErrors: Map<String, String>
  ```

  In `shared/src/commonMain/kotlin/com/astrag/mobile/web/data/ReceiptsRepository.kt`, add one new property to the `class ReceiptsRepository(...)` constructor, same placement convention (last param, after `observePendingReceipts`):

  ```kotlin
      // Kayıt anında bir yazma BAŞARISIZ olursa buraya (fiş id -> hata mesajı) yazılır; başarılı
      // bir sonraki yazımda temizlenir. Firestore'a YAZILMAZ (ADIM 29).
      val receiptErrors: Map<String, String>
  ```

- [ ] **Step 2: Create the backing `SnapshotStateMap`s and wire them into `saveTask`/`addProgressUpdate`**

  In `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt`, `rememberTasksRepository()` currently reads:

  ```kotlin
      return remember(db, context) {
          // ── Geriye Dönük Otomatik Veri Göçü (Görevler -> Aktif / Tamamlanan) ──
          db.collection(SANTIYELER).get().addOnSuccessListener { workspacesSnap ->
  ```

  Add two `SnapshotStateMap`s right before the migration block, inside the same `remember(db, context) { ... }` block (so they're created once and memoized alongside the repository):

  ```kotlin
      return remember(db, context) {
          val taskErrorsMap = androidx.compose.runtime.mutableStateMapOf<String, String>()
          val messageErrorsMap = androidx.compose.runtime.mutableStateMapOf<String, String>()

          // ── Geriye Dönük Otomatik Veri Göçü (Görevler -> Aktif / Tamamlanan) ──
          db.collection(SANTIYELER).get().addOnSuccessListener { workspacesSnap ->
  ```

  Then find the `TasksRepository(` constructor call further down and add the two new arguments (any position, named or trailing — add them as the last two arguments, right before the closing `)` of the constructor call):

  ```kotlin
              unassignUserFromActiveTasks = { ... },   // (existing — do not touch its body, just note it's the previous last param)
              taskErrors = taskErrorsMap,
              messageErrors = messageErrorsMap
          )
  ```

  (Locate the real end of the `TasksRepository(` call — do not blindly paste over `unassignUserFromActiveTasks`'s body, which is unrelated to this task; just add the two new named arguments as the final two entries in that constructor call, after whatever the current last argument is.)

  Now wire `taskErrorsMap` into `saveTask`. Currently:

  ```kotlin
                  batch.commit()
                      .addOnSuccessListener {
                          // Görev Aktif↔Tamamlanan arası taşındıysa, konuşma mesajlarını da yeni yere taşı.
                          // (Firestore üst dokümanı taşımak alt-koleksiyonu taşımaz; elle kopyalanır.)
                          // Kaynak boşsa (durum aynı koleksiyonda kaldıysa) no-op olur.
                          migrateTaskMessages(db, refCat, sourceColl, targetColl, docId)
                          onDone(true, null)
                      }
                      .addOnFailureListener { e -> onDone(false, e.message) }
  ```

  Change to:

  ```kotlin
                  batch.commit()
                      .addOnSuccessListener {
                          // Görev Aktif↔Tamamlanan arası taşındıysa, konuşma mesajlarını da yeni yere taşı.
                          // (Firestore üst dokümanı taşımak alt-koleksiyonu taşımaz; elle kopyalanır.)
                          // Kaynak boşsa (durum aynı koleksiyonda kaldıysa) no-op olur.
                          migrateTaskMessages(db, refCat, sourceColl, targetColl, docId)
                          taskErrorsMap.remove(docId)
                          onDone(true, null)
                      }
                      .addOnFailureListener { e ->
                          taskErrorsMap[docId] = e.message ?: "Kaydedilemedi"
                          onDone(false, e.message)
                      }
  ```

  Now wire `messageErrorsMap` into `addProgressUpdate`. Currently:

  ```kotlin
                  taskMessagesRef(db, workspaceId, categoryId, taskId, taskStatus).document(update.id)
                      .set(data)
                      .addOnSuccessListener {
                          onDone(true, null)
                      }
                      .addOnFailureListener { e ->
                          onDone(false, e.message)
  ```

  (the rest of that function is unchanged below this — do not touch the best-effort denormalized `taskDocRef(...).update(...)` call that follows). Change the shown part to:

  ```kotlin
                  taskMessagesRef(db, workspaceId, categoryId, taskId, taskStatus).document(update.id)
                      .set(data)
                      .addOnSuccessListener {
                          messageErrorsMap.remove(update.id)
                          onDone(true, null)
                      }
                      .addOnFailureListener { e ->
                          messageErrorsMap[update.id] = e.message ?: "Gönderilemedi"
                          onDone(false, e.message)
  ```

- [ ] **Step 3: Create the backing `SnapshotStateMap` and wire it into `saveReceipt`**

  In `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/ReceiptsRepository.android.kt`, `rememberReceiptsRepository()` currently reads:

  ```kotlin
      return remember(db, context) {
          // Seçili aya ait 4 kategori dinleyicisi; ay değişince eskiler kaldırılır.
          val activeRegs = mutableListOf<ListenerRegistration>()
          val perCat = HashMap<String, List<Receipt>>()

          ReceiptsRepository(
  ```

  Add a `SnapshotStateMap` alongside the existing local state:

  ```kotlin
      return remember(db, context) {
          // Seçili aya ait 4 kategori dinleyicisi; ay değişince eskiler kaldırılır.
          val activeRegs = mutableListOf<ListenerRegistration>()
          val perCat = HashMap<String, List<Receipt>>()
          val receiptErrorsMap = androidx.compose.runtime.mutableStateMapOf<String, String>()

          ReceiptsRepository(
  ```

  `saveReceipt` currently has NO failure listener attached at all — it fires `onDone(true, null)` optimistically right after `docRef.set(data)`, with no `.addOnSuccessListener`/`.addOnFailureListener` chained onto the `.set(data)` call itself:

  ```kotlin
                  val docRef = receiptDoc(db, workspaceId, receipt.category, monthFolder, receipt.id)
                  docRef.set(data)
                  syncPendingReceiptMirror(db, workspaceId, receipt, createdAtVal)

                  // Arayüze anında yanıt vermek için onDone callback'ini hemen tetikliyoruz (offline-safe)
                  onDone(true, null)
  ```

  Add a failure listener that only feeds the error map — it must NOT change the existing optimistic `onDone(true, null)` contract (the UI already expects an immediate success callback; this plan only ADDS a background failure detector on top of that, it does not make the save "wait"):

  ```kotlin
                  val docRef = receiptDoc(db, workspaceId, receipt.category, monthFolder, receipt.id)
                  docRef.set(data)
                      .addOnSuccessListener { receiptErrorsMap.remove(receipt.id) }
                      .addOnFailureListener { e -> receiptErrorsMap[receipt.id] = e.message ?: "Kaydedilemedi" }
                  syncPendingReceiptMirror(db, workspaceId, receipt, createdAtVal)

                  // Arayüze anında yanıt vermek için onDone callback'ini hemen tetikliyoruz (offline-safe)
                  onDone(true, null)
  ```

  Then find the `ReceiptsRepository(` constructor call and add the new argument as the last entry (after `observePendingReceipts`, currently the last parameter):

  ```kotlin
              observePendingReceipts = { ... },   // (existing — do not touch its body)
              receiptErrors = receiptErrorsMap
          )
  ```

- [ ] **Step 4: Build and self-review**

  Run: `./gradlew.bat :shared:compileAndroidMain`, `./gradlew.bat :shared:testAndroidHostTest`, `./gradlew.bat :androidApp:assembleDebug` — all BUILD SUCCESSFUL.

  Self-review checklist:
  - Every success path that follows a previous failure ALSO clears that item's entry from the error map (`taskErrorsMap.remove(docId)`, `messageErrorsMap.remove(update.id)`, `receiptErrorsMap.remove(receipt.id)`) — a stale red badge that never clears after a successful retry would be a real, visible regression a user would notice immediately.
  - `saveReceipt`'s existing `onDone(true, null)` call is UNCHANGED in position and behavior — it still fires immediately, before the new `.addOnFailureListener` could possibly have run. The new failure listener is purely additive background monitoring, not a gate on `onDone`.
  - `TasksRepository`/`ReceiptsRepository`'s constructor parameter lists in the `commonMain` interface files match the Android implementation's constructor call argument order/names exactly (a `class` with all-named-constructor-usage in Kotlin doesn't strictly require matching order, but confirm there's exactly one implementation site for each — this is the only implementation site in the codebase for both, per Faz 4/5's precedent, but re-confirm here since scope drift is easy on a multi-file interface change).

- [ ] **Step 5: Commit**

  ```bash
  git add shared/src/commonMain/kotlin/com/astrag/mobile/web/data/TasksRepository.kt shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/data/ReceiptsRepository.kt shared/src/androidMain/kotlin/com/astrag/mobile/web/data/ReceiptsRepository.android.kt
  git commit -m "Track per-item write failures for tasks, chat messages, and receipts so a sync-error badge can be shown"
  ```

---

## Task 3: Sync badge component, wired into task cards and chat bubbles

**Files:**
- Create: `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/components/SyncBadge.kt`
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/tasks/TasksScreen.kt`

**Interfaces:**
- Consumes: `Task.isPending`, `TasksRepository.taskErrors`, `ProgressUpdate.isPending`, `TasksRepository.messageErrors` (all from Tasks 1-2).
- Produces: `SyncBadge` composable — also consumed by Task 4.

- [ ] **Step 1: Create the shared `SyncBadge` composable**

  Create `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/components/SyncBadge.kt`:

  ```kotlin
  package com.astrag.mobile.web.presentation.components

  import androidx.compose.foundation.background
  import androidx.compose.foundation.clickable
  import androidx.compose.foundation.layout.size
  import androidx.compose.foundation.shape.CircleShape
  import androidx.compose.material3.Text
  import androidx.compose.runtime.Composable
  import androidx.compose.ui.Alignment
  import androidx.compose.ui.Modifier
  import androidx.compose.ui.draw.clip
  import androidx.compose.ui.graphics.Color
  import androidx.compose.ui.unit.dp
  import androidx.compose.ui.unit.sp
  import androidx.compose.foundation.layout.Box

  /**
   * Senkronizasyon durumu rozeti (ADIM 29): yeşil bulut = sunucuya yazıldı, sarı saat = cihazda
   * kuyrukta (internet bekleniyor), kırmızı ünlem = son yazım başarısız (dokununca [onTapError]).
   * Kartların/balonların sağ alt köşesine küçük bir dairesel simge olarak yerleştirilir.
   */
  @Composable
  fun SyncBadge(
      isPending: Boolean,
      errorMessage: String?,
      onTapError: () -> Unit,
      modifier: Modifier = Modifier
  ) {
      val (icon, color) = when {
          errorMessage != null -> "❗" to Color(0xFFC62828)
          isPending -> "🕐" to Color(0xFFFFA726)
          else -> "☁️" to Color(0xFF2E7D32)
      }
      Box(
          modifier = modifier
              .size(18.dp)
              .clip(CircleShape)
              .background(color.copy(alpha = 0.18f))
              .then(
                  if (errorMessage != null) Modifier.clickable { onTapError() } else Modifier
              ),
          contentAlignment = Alignment.Center
      ) {
          Text(text = icon, fontSize = 10.sp)
      }
  }
  ```

- [ ] **Step 2: Overlay `SyncBadge` on the task card**

  In `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/tasks/TasksScreen.kt`, add the import near the other `presentation.components` imports (search for `import com.astrag.mobile.web.presentation.components.AppCard` — if that import exists, add the new one right after it; if not, add both near the top with the other `presentation.*` imports):

  ```kotlin
  import com.astrag.mobile.web.presentation.components.SyncBadge
  ```

  `TaskCard`'s root UI element is:

  ```kotlin
      Card(
          modifier = Modifier.fillMaxWidth(),
          shape    = RoundedCornerShape(12.dp),
          elevation = CardDefaults.cardElevation(defaultElevation = if (isCompleted) 0.dp else 2.dp),
          border   = when {
              isCompleted            -> BorderStroke(1.5.dp, Color(0xFF4CAF50))
              task.status == "blocked" -> BorderStroke(1.5.dp, Color(0xFFD32F2F))
              else                   -> null
          },
          colors   = CardDefaults.cardColors(
              containerColor = when {
                  isCompleted            -> Color(0xFFE8F5E9)
                  task.status == "blocked" -> Color(0xFFFFF3E0)
                  else                   -> MaterialTheme.colorScheme.surface
              }
          )
      ) {
          Column(modifier = Modifier.padding(14.dp)) {
  ```

  Wrap it in a `Box` so the badge can sit in the bottom-right corner, overlapping the card slightly:

  ```kotlin
      Box(modifier = Modifier.fillMaxWidth()) {
      Card(
          modifier = Modifier.fillMaxWidth(),
          shape    = RoundedCornerShape(12.dp),
          elevation = CardDefaults.cardElevation(defaultElevation = if (isCompleted) 0.dp else 2.dp),
          border   = when {
              isCompleted            -> BorderStroke(1.5.dp, Color(0xFF4CAF50))
              task.status == "blocked" -> BorderStroke(1.5.dp, Color(0xFFD32F2F))
              else                   -> null
          },
          colors   = CardDefaults.cardColors(
              containerColor = when {
                  isCompleted            -> Color(0xFFE8F5E9)
                  task.status == "blocked" -> Color(0xFFFFF3E0)
                  else                   -> MaterialTheme.colorScheme.surface
              }
          )
      ) {
          Column(modifier = Modifier.padding(14.dp)) {
  ```

  Then find the matching closing of this `Card { ... }` block (the `}` that closes the `Column(modifier = Modifier.padding(14.dp)) { ... }` immediately followed by the `}` that closes `Card(...) { ... }` — this is the LAST content inside `TaskCard`'s returned UI, right before the function's dialogs-block/closing brace; locate it by matching indentation back to the `Card(` opened above, do not guess a line number) and add the badge overlay right after that `Card`'s closing `}`, then close the new outer `Box`:

  ```kotlin
          }
      }
      SyncBadge(
          isPending = task.isPending,
          errorMessage = repo.taskErrors[task.id],
          onTapError = { onSnack("Hata: ${repo.taskErrors[task.id]}") },
          modifier = Modifier.align(Alignment.BottomEnd).offset(x = (-6).dp, y = (-6).dp)
      )
      }
  ```

  `repo` and `onSnack` are already parameters of `TaskCard` — no new plumbing needed. `Modifier.offset` needs `androidx.compose.foundation.layout.offset`, already covered by this file's existing `import androidx.compose.foundation.layout.*` wildcard import — confirm this wildcard import is present (it was used earlier this session for other `TasksScreen.kt` work) rather than assuming.

  **Do not touch anything else inside `TaskCard`** — this task only adds the `Box` wrapper around the existing `Card` and the `SyncBadge` call after it; every existing line inside the `Card { ... }` block stays byte-for-byte identical.

- [ ] **Step 3: Overlay `SyncBadge` on chat bubbles inside `ProgressFeedDialog`**

  Still in `TasksScreen.kt`, inside `ProgressFeedDialog`, find the message-bubble rendering (the `items(updates, key = { it.id }) { msg -> ... }` block that renders each `ProgressUpdate` as a chat bubble `Card`). Its structure (from earlier work this session) is a `Column(horizontalAlignment = alignment) { Card(...) { Column(modifier = Modifier.padding(8.dp)) { ...author text, photo, message text, timestamp... } } }`.

  Wrap just the bubble `Card(...)` in a `Box` the same way as Step 2, and add a badge after it, aligned to the bubble's bottom-end corner:

  ```kotlin
                              Box {
                                  Card(
                                      shape = RoundedCornerShape(
                                          topStart = 8.dp,
                                          topEnd = 8.dp,
                                          bottomStart = if (isMe) 8.dp else 0.dp,
                                          bottomEnd = if (isMe) 0.dp else 8.dp
                                      ),
                                      colors = CardDefaults.cardColors(containerColor = bubbleColor),
                                      elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                      modifier = Modifier.widthIn(max = 280.dp)
                                  ) {
                                      Column(modifier = Modifier.padding(8.dp)) {
                                          // ...existing bubble content, UNCHANGED...
                                      }
                                  }
                                  if (isMe) {
                                      SyncBadge(
                                          isPending = msg.isPending,
                                          errorMessage = repo.messageErrors[msg.id],
                                          onTapError = { /* see note below */ },
                                          modifier = Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 4.dp)
                                      )
                                  }
                              }
  ```

  Two things to get right here:
  1. Only show the badge when `isMe` is true (the sync/error state of a message is only meaningful to its OWN sender — showing "pending"/"error" on a message someone ELSE sent, which synced fine on ITS sender's device the moment it appeared on yours via the same listener, would be confusing and wrong). `isMe` already exists in this exact scope (used a few lines above for `bubbleColor`/`alignment`).
  2. `ProgressFeedDialog` does not currently have an `onSnack`-style callback. Add one: change `ProgressFeedDialog`'s signature to accept `onSnack: (String) -> Unit`, and at its ONE call site (inside `TaskCard`, where `ProgressFeedDialog(...)` is invoked when `showProgressFeed` is true) pass the same `onSnack` that `TaskCard` itself already receives as a parameter. Then wire the chat bubble's `onTapError` to `{ onSnack("Hata: ${repo.messageErrors[msg.id]}") }`, matching Step 2's task-card pattern exactly.

  **Do not touch anything else inside the message-bubble rendering** — the `Column(modifier = Modifier.padding(8.dp)) { ... }` content (author line, photo, text, timestamp) stays byte-for-byte identical; only the `Card` gets wrapped in a `Box` and gets a badge sibling.

- [ ] **Step 4: Build and self-review**

  Run: `./gradlew.bat :shared:compileAndroidMain`, `./gradlew.bat :shared:testAndroidHostTest`, `./gradlew.bat :androidApp:assembleDebug` — all BUILD SUCCESSFUL.

  Self-review checklist:
  - `TaskCard`'s `Card { ... }` inner content is byte-for-byte unchanged — only a `Box` wrapper and a `SyncBadge` sibling were added around it.
  - The chat-bubble badge only renders for `isMe == true` messages — confirm this guard is present, not accidentally showing on every message.
  - `ProgressFeedDialog`'s new `onSnack` parameter has exactly one call site update (inside `TaskCard`) — grep for `ProgressFeedDialog(` to confirm there is only the one invocation in the whole file.
  - The badge never blocks or intercepts taps meant for the underlying card/bubble (e.g. opening the task dashboard, zooming a chat photo) — since the badge is a small, separately-positioned `Box` in the corner (not an overlay covering the whole card), this should hold structurally, but visually confirm via the self-review that its `size(18.dp)` + corner offset keeps it clear of the card's own interactive elements (buttons, photo thumbnails).

- [ ] **Step 5: Commit**

  ```bash
  git add shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/components/SyncBadge.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/tasks/TasksScreen.kt
  git commit -m "Show a sync status badge on task cards and your own chat messages"
  ```

---

## Task 4: Wire the sync badge into receipt cards

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/receipts/ReceiptCard.kt`
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/receipts/ReceiptsScreen.kt`

**Interfaces:**
- Consumes: `Receipt.isPending`, `ReceiptsRepository.receiptErrors` (from Tasks 1-2), `SyncBadge` (from Task 3).
- Produces: nothing consumed by later tasks (this is the last task in the plan).

- [ ] **Step 1: Wrap `ReceiptCard` in a `Box` and add the badge**

  `ReceiptCard.kt`'s current full body:

  ```kotlin
  @Composable
  fun ReceiptCard(receipt: Receipt, lang: String, onClick: () -> Unit = {}) {
      Card(
          modifier = Modifier.fillMaxWidth().clickable { onClick() },
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
      ) {
          Column(modifier = Modifier.padding(16.dp)) {
              // ...existing content...
          }
      }
  }
  ```

  `ReceiptCard` does not currently receive the repository (it only takes `receipt`, `lang`, `onClick`) — add two new parameters (`errorMessage: String?` and `onTapError: () -> Unit`, both defaulted so this is non-breaking for any other call site) rather than threading the whole `ReceiptsRepository` into a presentation-layer card composable (matches this codebase's existing convention of passing only what a card needs, not a whole repository, into small presentational composables — `TaskCard` is an exception because it already needed the repository for many other interactive actions; `ReceiptCard` today is purely presentational and should stay that way):

  ```kotlin
  import com.astrag.mobile.web.presentation.components.SyncBadge
  import androidx.compose.ui.Alignment
  import androidx.compose.foundation.layout.offset

  @Composable
  fun ReceiptCard(
      receipt: Receipt,
      lang: String,
      onClick: () -> Unit = {},
      errorMessage: String? = null,
      onTapError: () -> Unit = {}
  ) {
      Box(modifier = Modifier.fillMaxWidth()) {
      Card(
          modifier = Modifier.fillMaxWidth().clickable { onClick() },
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
      ) {
          Column(modifier = Modifier.padding(16.dp)) {
              // ...existing content, UNCHANGED...
          }
      }
      }
      SyncBadge(
          isPending = receipt.isPending,
          errorMessage = errorMessage,
          onTapError = onTapError,
          modifier = Modifier.align(Alignment.BottomEnd).offset(x = (-6).dp, y = (-6).dp)
      )
  }
  ```

  Note the `SyncBadge` call sits OUTSIDE the `Box` that wraps just the `Card` — it needs to be a sibling positioned relative to the OUTER composable's bounds, not nested inside the inner `Box`. Re-read this structure carefully: there are two nested `Box`-like scopes here (the function's implicit root, which `SyncBadge` aligns within via `Modifier.align`, requires the outer container itself to be a `Box`) — the simplest correct structure is a SINGLE outer `Box(modifier = Modifier.fillMaxWidth())` containing both the `Card` and the `SyncBadge` as two siblings, not two nested `Box`es. Adjust the shown code accordingly if needed: one `Box`, two children (`Card` then `SyncBadge`), `SyncBadge` uses `Modifier.align(Alignment.BottomEnd)` which requires `BoxScope` — confirm this compiles (if `align` is unresolved, it means the `Box` nesting is wrong and needs flattening to exactly one `Box` wrapping both).

- [ ] **Step 2: Wire the error state through `ReceiptsScreen.kt`, with a tap-to-see-error dialog**

  `ReceiptsScreen.kt` has no existing snackbar/toast mechanism (confirmed by research) and this task does not add a full `Scaffold`/`SnackbarHost` restructuring — instead, add a small local dialog state for the tap-to-see-error interaction, matching this codebase's frequent "small local `AlertDialog` keyed by a nullable state var" pattern (seen elsewhere in `WorkspacesScreen.kt`, `TasksScreen.kt`).

  `ReceiptsScreen` needs access to the repository's `receiptErrors` map — check its current parameter list; it receives `onAddReceipt`, `onUpdateReceipt`, etc. (plain callbacks) but not the repository itself. Add a new parameter `receiptErrors: Map<String, String> = emptyMap()` to `ReceiptsScreen`'s signature, and at its call site in `MainLayout.kt` (search for `ReceiptsScreen(` — there is exactly one call site) pass `receiptErrors = receiptsRepo.receiptErrors` — but `MainLayout.kt` receives data via plain callback/state props from `App.kt`, not the repository directly (confirm this by checking whether `MainLayout.kt` has a `ReceiptsRepository` instance in scope at all). If `MainLayout.kt` does NOT have direct repository access (likely — it's typically threaded plain state/callbacks from `App.kt`), thread `receiptErrors: Map<String, String>` as a new plain prop through `MainLayout.kt` too (from `App.kt`, which DOES construct `receiptsRepo` via `rememberReceiptsRepository()` and can read `receiptsRepo.receiptErrors` directly) — same shape as how `pendingReceiptsAllTime` or other repository-derived state already flows from `App.kt` through `MainLayout.kt` down to individual screens today. Trace one such existing prop (e.g. `receiptsFiltered`) through `App.kt` → `MainLayout.kt` → its screen call site to confirm the exact plumbing shape before adding this new one, and follow that same shape exactly.

  In `ReceiptsScreen.kt`, add local state and a dialog:

  ```kotlin
      var errorDetailFor by remember { mutableStateOf<String?>(null) }
  ```

  (near the other `var ... by remember` declarations at the top of `ReceiptsScreen`), and render a simple dialog when it's non-null (anywhere among the other dialog blocks near the bottom of the composable):

  ```kotlin
      errorDetailFor?.let { msg ->
          AlertDialog(
              onDismissRequest = { errorDetailFor = null },
              title = { Text(Localization.t("Senkron Hatası", lang), fontWeight = FontWeight.Bold) },
              text = { Text(msg) },
              confirmButton = {
                  TextButton(onClick = { errorDetailFor = null }) { Text(Localization.t("Tamam", lang)) }
              }
          )
      }
  ```

  Then update the `ReceiptCard(...)` call site to pass the new params:

  ```kotlin
                      ReceiptCard(
                          receipt = receipt,
                          lang = lang,
                          onClick = { viewModel.setSelectedReceipt(receipt) },
                          errorMessage = receiptErrors[receipt.id],
                          onTapError = { errorDetailFor = receiptErrors[receipt.id] }
                      )
  ```

- [ ] **Step 3: Build and self-review**

  Run: `./gradlew.bat :shared:compileAndroidMain`, `./gradlew.bat :shared:testAndroidHostTest`, `./gradlew.bat :androidApp:assembleDebug` — all BUILD SUCCESSFUL.

  Self-review checklist:
  - `ReceiptCard`'s existing content (everything inside its `Card { Column { ... } }`) is byte-for-byte unchanged.
  - `receiptErrors` reaches `ReceiptsScreen` through the SAME plumbing shape as an existing repository-derived prop already used by this screen (verify by naming which existing prop you traced and matched, in your report).
  - The new `errorMessage`/`onTapError` params on `ReceiptCard` are both defaulted, so this is a non-breaking addition even if some other, currently-unknown call site of `ReceiptCard` exists elsewhere (grep `ReceiptCard(` to confirm how many call sites actually exist — expected: one, inside `ReceiptsScreen.kt`).

- [ ] **Step 4: Commit**

  ```bash
  git add shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/receipts/ReceiptCard.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/receipts/ReceiptsScreen.kt
  git commit -m "Show a sync status badge on receipt cards, with a tap-to-see-error dialog"
  ```

(If Step 2's repository-to-screen plumbing requires touching `App.kt`/`MainLayout.kt` to thread the new `receiptErrors` prop, as it likely will, add those files to this commit's `git add` list too — do not leave a partially-wired prop uncommitted.)

---

## Final Review

After all 4 tasks are committed, do a whole-branch review of the full diff range (first commit of this plan through the last), covering:
- `isPending` was never accidentally added to any Firestore write path (`taskToMap`, `saveReceipt`'s data map, `addProgressUpdate`'s data map) — this is the single most likely mistake across the whole plan, re-check it at the final level too, not just within Task 1.
- Every success path in Task 2's three wired save functions clears its item's error-map entry — a badge that gets stuck red forever after a successful retry would be a visible, confusing regression.
- The chat-bubble badge (Task 3) only shows for the current user's own messages.
- No part of ADIM 30 or ADIM 31 was touched (scope boundary check).
