# Görev Özellikleri ve Offline Kuyruk — Faz 3 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Implement ADIM 7, 9, 22, and 28 from the original 31-step instruction — explicit Firestore offline persistence configuration, a task "location" field, collision-safe chat message IDs, and an offline-safe background upload queue for task evidence/progress photos.

**Architecture:** (1) A new `Application` subclass configures Firestore's persistent disk cache once, at process start, before any repository touches Firestore. (2) `Task` gains a plain `location: String` field threaded through the model, Firestore mapping, creation UI, and detail display — explicitly excluded from Excel export. (3) Chat messages switch from a timestamp+random-number ID scheme (collision-prone across devices/rapid sends) to a repository-exposed Firestore auto-ID, generated up front so the UI can reference the ID before the write completes. (4) Task evidence/progress photo uploads switch from a synchronous, no-retry `FirebaseStorage.putBytes` call to the same offline-safe pattern this project already uses for receipts: write the local file path into Firestore immediately (the SDK's own offline queue makes this safe with no network), enqueue a `WorkManager` job constrained to `NetworkType.CONNECTED` with exponential backoff, and let that job upload the real file and patch the Firestore field with the real download URL once connectivity returns.

**Tech Stack:** Kotlin Multiplatform (Compose Multiplatform, Android target only — this project's iOS targets are commented out and untouched), Firebase Firestore + Storage, WorkManager (`androidx.work:work-runtime-ktx:2.9.0`, already a dependency).

## Global Constraints

- Repo root for all commands: `C:\Projects\Astrag_Mobile_Web` (not the OneDrive path — that's a stale junction).
- Test command: `./gradlew :shared:testAndroidHostTest`. Build command: `./gradlew :shared:compileAndroidMain`. Full APK build (do this at least once, on the last task): `./gradlew :androidApp:assembleDebug`.
- Commit style: natural English sentences, no `feat()/fix()` prefixes, no AI/Claude co-author trailers — the user commits by hand as a normal person, so match that voice.
- Do not touch anything under `shared/src/iosMain/` — iOS work only happens when the user explicitly asks. iOS targets are commented out in `shared/build.gradle.kts`.
- This project has no Firestore emulator and no Firebase CLI setup — there is no automated test harness for Firebase-actual Android SDK code (no way to run a real Firestore/Storage/WorkManager integration test in CI here). Verification for tasks touching `androidMain` Firebase code is: build success, careful self-review of the async/callback chains, and (where explicitly noted) manual device verification — this matches the established convention from Faz 1 and Faz 2 of this same project.
- `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/tasks/TasksScreen.kt` is a very large, established file (2900+ lines). Locate every insertion point in this plan by searching for the exact quoted surrounding code, not by trusting line numbers verbatim — the file may have shifted slightly since this plan was written.
- Firebase artifact versions in this project (`gradle/libs.versions.toml`): `firebase-firestore:25.1.1`, `firebase-storage:21.0.1`. These versions have Firestore's Kotlin DSL builders (`firestoreSettings { }`, `persistentCacheSettings { }`) available directly (KTX was merged into the main artifacts industry-wide by this version), but this plan uses the plain Java builder API (`FirebaseFirestoreSettings.Builder()`, `PersistentCacheSettings.newBuilder()`) throughout for maximum compatibility and to avoid any doubt about which DSL extension is/isn't imported — do not substitute the DSL form unless a task explicitly asks for it.

---

### Task 1: Explicit Firestore offline persistence configuration (ADIM 7, part 1)

**Context:** The Android Firestore SDK enables local disk persistence by default, but nothing in this codebase explicitly configures it (no `firestoreSettings`/`persistentCacheSettings` call anywhere — confirmed by repo-wide search). There is also no custom `Application` class today; `MainActivity.onCreate()` goes straight to `setContent { App() }`. Every repository (`TasksRepository.android.kt`, `ReceiptsRepository.android.kt`, etc.) independently calls `FirebaseFirestore.getInstance()`. Firestore settings must be applied before the instance is first used anywhere — the only reliable place to guarantee that ordering is the earliest possible point in the process lifecycle, i.e. a custom `Application.onCreate()`, which runs before any `Activity` (including `MainActivity`) is created.

Receipts already write with deterministic, client-generated IDs via `.set()` (confirmed: `ReceiptsRepository.android.kt`'s `saveReceipt` builds the doc reference from `receipt.id`, a sequential `"FIS-00001"`-style ID computed locally, and always calls `.set(data)` — never `.add()`). This means offline-queued receipt writes are already naturally idempotent/overwrite-safe on sync, satisfying ADIM 7's second requirement with no code change needed — this task only needs to add the explicit persistence configuration itself.

**Files:**
- Create: `androidApp/src/main/kotlin/com/astrag/mobile/web/AstragApplication.kt`
- Modify: `androidApp/src/main/AndroidManifest.xml`

**Interfaces:** None — this task adds a process-lifecycle hook, no new function signatures consumed by other tasks.

- [ ] **Step 1: Create the Application subclass**

```kotlin
package com.astrag.mobile.web

import android.app.Application
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

class AstragApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        // ADIM 7: Firestore'un yerel disk önbelleğini açıkça yapılandırıyoruz. Android SDK'sı
        // varsayılan olarak zaten kalıcılığı etkin tutar, ama boyut/GC stratejisini elle
        // belirtmezsek ileride sürüm değişikliklerinde davranış sessizce değişebilir. Bu ayar,
        // herhangi bir repository FirebaseFirestore.getInstance() çağırmadan ÖNCE (Application
        // başlangıcında) uygulanmalı — aksi halde "already started" hatası fırlatır.
        val settings = FirebaseFirestoreSettings.Builder()
            .setLocalCacheSettings(
                PersistentCacheSettings.newBuilder()
                    .setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                    .build()
            )
            .build()
        FirebaseFirestore.getInstance().firestoreSettings = settings
    }
}
```

- [ ] **Step 2: Register the Application class in the manifest**

In `androidApp/src/main/AndroidManifest.xml`, the `<application>` tag currently starts:

```xml
    <application
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:supportsRtl="true"
        android:theme="@android:style/Theme.Material.Light.NoActionBar">
```

Add `android:name=".AstragApplication"`:

```xml
    <application
        android:name=".AstragApplication"
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:supportsRtl="true"
        android:theme="@android:style/Theme.Material.Light.NoActionBar">
```

- [ ] **Step 3: Build**

Run: `./gradlew :androidApp:assembleDebug` (use the full app build, not just `:shared:compileAndroidMain`, since this task's change lives in `androidApp` and a manifest/Application-class error would only surface there).
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Manual device verification**

Install the APK, launch the app, confirm it opens normally to the login/dashboard (no crash on startup — a bad `firestoreSettings` call or a manifest typo would crash immediately on launch, before any UI renders). If a device is unavailable in the execution environment, note this in the report as skipped, matching Faz 1/Faz 2 convention for this project.

- [ ] **Step 5: Commit**

```bash
git add androidApp/src/main/kotlin/com/astrag/mobile/web/AstragApplication.kt androidApp/src/main/AndroidManifest.xml
git commit -m "Explicitly configure Firestore's persistent offline cache at app startup"
```

---

### Task 2: Task "location" field (ADIM 9)

**Context:** `Task.kt` has no concept of a location/site field today. The single task creation form, `CreateTaskDialog` in `TasksScreen.kt`, collects `title, description, catId, selectedUsers, priority, deadline, isNumerical, targetStr, unit, assigneeSearch` as local state and builds a `Task(...)` at save time. The Excel exporter (`TaskExport.android.kt`'s `writeTasksXlsx`) has a fixed 9-column header list (`Sıra No, [kategori], Birim, Miktar, Kim Tarafından Yapıldı, Kim Görevlendirdi, Görev Başlangıç Tarihi, Görev Bitiş Tarihi, Son Teslim Tarihi`) with no location column — so satisfying "Excel'e dahil olmayacak" requires no exclusion code, only that this task never adds a location column there.

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/Task.kt`
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt` (`docToTask`, `taskToMap`)
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/tasks/TasksScreen.kt` (`CreateTaskDialog` form + task detail display)

**Interfaces:**
- `Task` gains `val location: String = ""` (default empty string keeps every existing `Task(...)` call site in the codebase — including test fixtures, if any — source-compatible with no changes required).

- [ ] **Step 1: Add the field to the domain model**

In `Task.kt`, add `location` after `description` (both are free-text task detail fields, natural to group together):

```kotlin
    val description: String, // Görev Detayları / Talimatlar
    val location: String = "", // Görevin yapılacağı yer/konum (ADIM 9 — Excel'e dahil edilmez)
```

- [ ] **Step 2: Map the field in Firestore read/write**

In `TasksRepository.android.kt`'s `docToTask` (search for `description      = doc.getString("description")      ?: "",`), add immediately after:

```kotlin
        description      = doc.getString("description")      ?: "",
        location         = doc.getString("location")          ?: "",
```

In `taskToMap` (search for `"description"      to task.description,`), add immediately after:

```kotlin
        "description"      to task.description,
        "location"         to task.location,
```

- [ ] **Step 3: Add the field to the creation form**

In `TasksScreen.kt`'s `CreateTaskDialog`, add a new state variable alongside the existing ones (search for `var description    by remember { mutableStateOf("") }`):

```kotlin
    var description    by remember { mutableStateOf("") }
    var location        by remember { mutableStateOf("") }
```

Add the input field right after the "Açıklama" `OutlinedTextField` block and before the "Öncelik" section (search for the block ending `label         = { Text(Localization.t("Açıklama / Talimatlar", lang)) },` — insert after that whole field's closing `)`):

```kotlin
                // Açıklama
                OutlinedTextField(
                    value         = description,
                    onValueChange = { description = it },
                    label         = { Text(Localization.t("Açıklama / Talimatlar", lang)) },
                    minLines      = 2,
                    modifier      = Modifier.fillMaxWidth()
                )

                // Konum
                OutlinedTextField(
                    value         = location,
                    onValueChange = { location = it },
                    label         = { Text(Localization.t("Görev nerede yapılacak?", lang)) },
                    singleLine    = true,
                    modifier      = Modifier.fillMaxWidth()
                )
```

Wire it into the `Task(...)` constructor call inside the save `Button`'s `onClick` (search for `description   = description.trim(),` inside the `val task = Task(...)` block — it's the same local variable name as the new state, so be precise about which occurrence this is: the one inside `Task(...)`, not the `OutlinedTextField`'s `value = description`):

```kotlin
                            description   = description.trim(),
                            location      = location.trim(),
```

- [ ] **Step 4: Display the field in the task detail view**

In `TasksScreen.kt`, find the task card's description display block (search for `if (task.description.isNotBlank()) {` inside the main task card composable — there is exactly one such block that renders the description as a `Text` with `maxLines = 2`). Add a location line immediately after that block's closing `}`, before the following `Spacer(Modifier.height(8.dp))`:

```kotlin
            // ── Açıklama ──────────────────────────────────────────────────
            if (task.description.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text     = task.description,
                    fontSize = 12.sp,
                    color    = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // ── Konum ─────────────────────────────────────────────────────
            if (task.location.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text     = "📍 ${task.location}",
                    fontSize = 12.sp,
                    color    = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(8.dp))
```

(The trailing `Spacer(Modifier.height(8.dp))` already exists in the file right after the description block — do not duplicate it; the inserted location block goes *between* the existing description block and that existing spacer.)

- [ ] **Step 5: Confirm Excel export is unaffected**

Read `shared/src/androidMain/kotlin/com/astrag/mobile/web/presentation/tasks/TaskExport.android.kt`'s `writeTasksXlsx` function (search for `val headers = listOf(`) and confirm the header list and the corresponding row-value mapping still only reference the original 9 fields with no `location` entry added. No code change here — this step is a verification-only check to catch an accidental addition.

- [ ] **Step 6: Build**

Run: `./gradlew :shared:compileAndroidMain`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 7: Commit**

```bash
git add shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/Task.kt shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/tasks/TasksScreen.kt
git commit -m "Add a task location field, shown in the task card and excluded from Excel export"
```

---

### Task 3: Collision-safe chat message IDs (ADIM 22)

**Context:** Task chat messages (`ProgressUpdate`) currently get their `id` from `newTaskId()` — `"${System.currentTimeMillis()}_${(100000..999999).random()}"` — the same helper originally meant for task IDs, reused at two message-send call sites in `TasksScreen.kt`. This has a real (if small) collision window: two rapid sends in the same millisecond have a 1-in-900,000 chance of an identical suffix, which compounds under offline-queued multi-device sends (several messages queued locally on different devices, all flushing near-simultaneously once connectivity returns). The fix: expose a repository function that returns a genuine Firestore auto-generated ID (via `.document()` with no argument — a client-side, collision-free UUID-like ID that works fully offline, no network round-trip required), and use it at both call sites instead of `newTaskId()`.

This task's new `newMessageId` function is also a **dependency for Task 4** (progress-photo offline queue): Task 4 needs the message ID generated *before* the photo upload starts, so the background worker knows which message document to patch once the real Storage URL is ready.

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/data/TasksRepository.kt` (interface)
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt` (implementation)
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/tasks/TasksScreen.kt` (both message-send call sites)

**Interfaces:**
- Produces: `TasksRepository.newMessageId: (workspaceId: String, categoryId: String, taskId: String, taskStatus: String) -> String` — synchronous, no network call, safe to call fully offline.

- [ ] **Step 1: Add the function to the repository interface**

In `TasksRepository.kt`, add this new member (place it near `addProgressUpdate`, since it's used immediately before that call):

```kotlin
    /** Firestore'un kendi kriptografik otomatik ID üreticisini kullanarak yeni bir sohbet
     *  mesajı için çakışmasız bir ID döndürür. Ağ bağlantısı gerekmez (yerelde üretilir) —
     *  offline kuyruklamada da güvenle kullanılabilir. Mesaj gönderilmeden ÖNCE çağrılır,
     *  böylece UI ve (fotoğraflı mesajlarda) arka plan yükleme kuyruğu aynı ID'yi paylaşır. */
    val newMessageId: (workspaceId: String, categoryId: String, taskId: String, taskStatus: String) -> String,
```

Add it as a constructor parameter in the `TasksRepository` class declaration, in the same relative position (right before or after `addProgressUpdate` in the parameter list — Kotlin named-parameter construction elsewhere in the codebase means exact position doesn't matter for call sites that already use named arguments, but keep it visually grouped with `addProgressUpdate` for readability).

- [ ] **Step 2: Implement it in the Android actual**

In `TasksRepository.android.kt`, inside the `TasksRepository(...)` construction inside `rememberTasksRepository()`, add the implementation near `addProgressUpdate` (search for `addProgressUpdate = { workspaceId, categoryId, taskId, taskStatus, update, onDone ->` and add this new entry right before or after it in the same constructor-argument block):

```kotlin
            newMessageId = { workspaceId, categoryId, taskId, taskStatus ->
                taskMessagesRef(db, workspaceId, categoryId, taskId, taskStatus).document().id
            },
```

- [ ] **Step 3: Use it at both message-send call sites in TasksScreen.kt**

First call site — search for `val newMsg = ProgressUpdate(` inside the `progressScanner = rememberCameraLauncher { imagePath -> ... }` block (the photo-message send path). Current code:

```kotlin
                if (url != null) {
                    val nowTs = nowMillis()
                    val newMsg = ProgressUpdate(
                        id = newTaskId(),
                        authorEmail = currentUser.email,
```

Change `id = newTaskId(),` to `id = repo.newMessageId(workspaceId, categoryId, task.id, task.status),`.

Second call site — search for the other `val newMsg = ProgressUpdate(` (inside the text-message send `TextButton`'s `onClick`). Current code:

```kotlin
                            isSending = true
                            val nowTs = nowMillis()
                            val newMsg = ProgressUpdate(
                                id = newTaskId(),
                                authorEmail = currentUser.email,
```

Change `id = newTaskId(),` to `id = repo.newMessageId(workspaceId, categoryId, task.id, task.status),`.

Do not touch `newTaskId()` itself or its other use for actual task IDs (search confirms `newTaskId()` has exactly one more call site, for a *task's* `id`, which stays exactly as-is — this task only changes the two *message*-ID call sites).

- [ ] **Step 4: Build**

Run: `./gradlew :shared:compileAndroidMain`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 5: Commit**

```bash
git add shared/src/commonMain/kotlin/com/astrag/mobile/web/data/TasksRepository.kt shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/tasks/TasksScreen.kt
git commit -m "Generate chat message IDs with Firestore's own auto-ID instead of a collision-prone timestamp scheme"
```

---

### Task 4: Offline-safe photo upload queue for task evidence and progress photos (ADIM 28)

**Context:** This project already has a proven offline-safe photo upload pattern for receipts: `ReceiptSyncWorker` (a `CoroutineWorker`) compresses and uploads a locally-saved photo to Storage once connectivity returns (`NetworkType.CONNECTED` constraint, exponential backoff, uniquely-keyed `WorkManager` job so a resubmit replaces rather than duplicates the pending job), then patches the real download URL into the Firestore document. `ReceiptsRepository.android.kt`'s `saveReceipt` enqueues it right after writing the Firestore document (which itself goes through the SDK's own offline queue) — so the UI is never blocked on network for either the data write or the photo.

Task evidence photos (`uploadEvidencePhoto`) and progress-log photos (`uploadProgressPhoto`) in `TasksRepository.android.kt` have none of this: both call `FirebaseStorage.putBytes(...)` directly and synchronously; with no network, `addOnFailureListener` fires immediately and the caller gets `onDone(null, errorMessage)` — the photo attach simply fails, with no retry and no offline queue. This task generalizes the receipt pattern into a new `TaskPhotoSyncWorker` and rewires both upload functions to use it.

Also: the image preview component `TaskNetworkImage` (Android actual, in `TaskExport.android.kt`) only knows how to load `http(s)://` URLs via `java.net.URL(url).openConnection()` — if this task's new immediate-callback behavior returns a bare local file path (before the background worker has replaced it with a real URL), that component would silently fail to render anything until the swap happens. `ReceiptExport.android.kt` already solves this exact problem for receipts (`decodeUprightBitmap` checks `path.startsWith("http")` and branches to a local-file decode otherwise) — this task applies the same fix to `TaskNetworkImage` so the local-path placeholder actually displays while the upload is pending.

**Depends on Task 3:** `uploadProgressPhoto`'s new signature needs a `messageId`, generated via Task 3's `repo.newMessageId(...)` *before* the upload call, so the background worker can address the correct message document.

**Files:**
- Create: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TaskPhotoSyncWorker.kt`
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/data/TasksRepository.kt` (interface: widen `uploadEvidencePhoto` and `uploadProgressPhoto` signatures)
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt` (implementation of both functions)
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/tasks/TasksScreen.kt` (3 call sites for `uploadEvidencePhoto`, 1 call site for `uploadProgressPhoto`)
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/presentation/tasks/TaskExport.android.kt` (`TaskNetworkImage` — local-path fallback)

**Interfaces:**
- Changes: `TasksRepository.uploadEvidencePhoto` signature widens from `(workspaceId, workspaceName, categoryId, taskId, localPath, subfolder, onDone)` to `(workspaceId, workspaceName, categoryId, taskId, taskStatus, localPath, subfolder, onDone)`.
- Changes: `TasksRepository.uploadProgressPhoto` signature widens from `(workspaceId, workspaceName, categoryId, taskId, localPath, onDone)` to `(workspaceId, workspaceName, categoryId, taskId, taskStatus, messageId, localPath, onDone)`.
- Consumes: `TasksRepository.newMessageId` from Task 3.
- Both functions' `onDone(url, error)` callback now fires almost immediately with the **local file path** as `url` (not a real Storage download URL) — the real URL arrives later via the existing Firestore snapshot listeners (`observeTasks`/`observeProgressUpdates`) once `TaskPhotoSyncWorker` patches it in. Callers that persist whatever `url` they receive (all current callers do — `task.copy(evidencePhotoUrl = url)` or building a `ProgressUpdate(photoUrl = url)`) need no logic change; they already just store what they're given.

- [ ] **Step 1: Create the shared photo-sync worker**

```kotlin
package com.astrag.mobile.web.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.tasks.await

/**
 * ADIM 28: Görev kanıt/ilerleme fotoğrafları için offline-güvenli yükleme kuyruğu.
 * ReceiptSyncWorker ile aynı desen: yerel dosya varsa sıkıştır, Storage'a yükle, gerçek
 * indirme URL'sini hedef Firestore alanına yaz, yerel geçici dosyayı sil. `docPath` ve
 * `targetField` parametreleştirildiği için hem görev belgesinin `evidencePhotoUrl` alanını
 * hem de bir mesaj belgesinin `photoUrl` alanını aynı worker ile hedefleyebilir.
 */
class TaskPhotoSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (com.google.firebase.FirebaseApp.getApps(applicationContext).isEmpty()) {
            com.google.firebase.FirebaseApp.initializeApp(applicationContext)
        }
        val localPath   = inputData.getString("localPath")   ?: return Result.failure()
        val storagePath = inputData.getString("storagePath") ?: return Result.failure()
        val docPath      = inputData.getString("docPath")      ?: return Result.failure()
        val targetField  = inputData.getString("targetField")  ?: return Result.failure()

        val file = File(localPath)
        if (!file.exists()) {
            // Yerel dosya artık yok (kullanıcı fotoğrafı değiştirmiş/silmiş olabilir) — sessizce
            // başarı say, tekrar denemenin bir anlamı yok.
            return Result.success()
        }

        return try {
            val compressedBytes = compressPhotoBytes(localPath) ?: file.readBytes()
            val storageRef = FirebaseStorage.getInstance().reference.child(storagePath)
            storageRef.putBytes(compressedBytes).await()
            val downloadUrl = storageRef.downloadUrl.await().toString()

            FirebaseFirestore.getInstance().document(docPath)
                .set(mapOf(targetField to downloadUrl), SetOptions.merge())
                .await()

            file.delete()
            Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            Result.retry()
        }
    }

    private fun compressPhotoBytes(filePath: String): ByteArray? {
        return try {
            val file = File(filePath)
            if (!file.exists()) return null

            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(filePath, options)

            val maxDim = 1200
            var sampleSize = 1
            if (options.outHeight > maxDim || options.outWidth > maxDim) {
                val halfHeight = options.outHeight / 2
                val halfWidth = options.outWidth / 2
                while ((halfHeight / sampleSize) >= maxDim && (halfWidth / sampleSize) >= maxDim) {
                    sampleSize *= 2
                }
            }

            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = BitmapFactory.decodeFile(filePath, decodeOptions) ?: return null

            val rotatedBitmap = try {
                val exif = ExifInterface(filePath)
                val orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                val matrix = Matrix()
                var rotated = false
                when (orientation) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> { matrix.postRotate(90f); rotated = true }
                    ExifInterface.ORIENTATION_ROTATE_180 -> { matrix.postRotate(180f); rotated = true }
                    ExifInterface.ORIENTATION_ROTATE_270 -> { matrix.postRotate(270f); rotated = true }
                }
                if (rotated) {
                    val rBmp = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                    bitmap.recycle()
                    rBmp
                } else {
                    bitmap
                }
            } catch (e: Exception) {
                bitmap
            }

            val out = ByteArrayOutputStream()
            rotatedBitmap.compress(Bitmap.CompressFormat.JPEG, 70, out)
            rotatedBitmap.recycle()
            out.toByteArray()
        } catch (e: Exception) {
            null
        }
    }
}
```

- [ ] **Step 2: Widen the interface signatures**

In `TasksRepository.kt`, change:

```kotlin
    val uploadEvidencePhoto: (
        workspaceId: String,
        workspaceName: String,   // Storage klasörü için görünür isim (rename’dan etkilenir)
        categoryId: String,
        taskId: String,
        localPath: String,
        subfolder: String, // "sorunlar" veya "tamamlanan_görevler"
        onDone: (url: String?, error: String?) -> Unit
    ) -> Unit,
```

to:

```kotlin
    val uploadEvidencePhoto: (
        workspaceId: String,
        workspaceName: String,   // Storage klasörü için görünür isim (rename’dan etkilenir)
        categoryId: String,
        taskId: String,
        taskStatus: String,      // görev belgesinin Aktif mi Tamamlanan altında mı olduğunu bulmak için
        localPath: String,
        subfolder: String, // "sorunlar" veya "tamamlanan_görevler"
        onDone: (url: String?, error: String?) -> Unit
    ) -> Unit,
```

and change:

```kotlin
    val uploadProgressPhoto: (
        workspaceId: String,
        workspaceName: String,   // Storage klasörü için görünür isim
        categoryId: String,
        taskId: String,
        localPath: String,
        onDone: (url: String?, error: String?) -> Unit
    ) -> Unit,
```

to:

```kotlin
    val uploadProgressPhoto: (
        workspaceId: String,
        workspaceName: String,   // Storage klasörü için görünür isim
        categoryId: String,
        taskId: String,
        taskStatus: String,      // mesaj belgesinin Aktif mi Tamamlanan altında mı olduğunu bulmak için
        messageId: String,       // repo.newMessageId(...) ile önceden üretilmiş mesaj ID'si
        localPath: String,
        onDone: (url: String?, error: String?) -> Unit
    ) -> Unit,
```

- [ ] **Step 3: Rewrite the Android implementations to enqueue the worker**

In `TasksRepository.android.kt`, `rememberTasksRepository()` needs the app context (same pattern already used in `ReceiptsRepository.android.kt`). Search for `actual fun rememberTasksRepository(): TasksRepository {` — its current body starts:

```kotlin
actual fun rememberTasksRepository(): TasksRepository {
    val db = remember { FirebaseFirestore.getInstance() }

    return remember(db) {
```

Change to:

```kotlin
actual fun rememberTasksRepository(): TasksRepository {
    val db = remember { FirebaseFirestore.getInstance() }
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext

    return remember(db, context) {
```

Replace `uploadEvidencePhoto` (search for `uploadEvidencePhoto = { workspaceId, workspaceName, categoryId, taskId, localPath, subfolder, onDone ->`):

```kotlin
            // ── Kanıt fotoğrafı yükle (offline-güvenli kuyruk) ─────────────────
            uploadEvidencePhoto = { workspaceId, workspaceName, categoryId, taskId, taskStatus, localPath, subfolder, onDone ->
                val file = File(localPath)
                if (!file.exists()) {
                    onDone(null, "Fotoğraf dosyası bulunamadı: $localPath")
                    return@TasksRepository
                }

                // UI'yı hemen bilgilendir — gerçek Storage URL'si arka planda gelecek ve
                // Firestore dinleyicisi (observeTasks) üzerinden otomatik güncellenecek.
                onDone(localPath, null)

                val coll = if (taskStatus == "completed") TAMAMLANAN_GOVERLER else AKTIF_GOVERLER
                val docPath = "$SANTIYELER/$workspaceId/$GOREV_KATEGORILERI/$categoryId/$coll/$taskId"
                val storagePath = "$SANTIYELER/$workspaceName/$GOREV_KANITI/$subfolder/$categoryId/$taskId.jpg"

                val syncData = androidx.work.workDataOf(
                    "localPath" to localPath,
                    "storagePath" to storagePath,
                    "docPath" to docPath,
                    "targetField" to "evidencePhotoUrl"
                )
                val constraints = androidx.work.Constraints.Builder()
                    .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                    .build()
                val workRequest = androidx.work.OneTimeWorkRequestBuilder<TaskPhotoSyncWorker>()
                    .setInputData(syncData)
                    .setConstraints(constraints)
                    .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 10, java.util.concurrent.TimeUnit.SECONDS)
                    .build()
                androidx.work.WorkManager.getInstance(context)
                    .enqueueUniqueWork("task_photo_${categoryId}_${taskId}_$subfolder", androidx.work.ExistingWorkPolicy.REPLACE, workRequest)
            },
```

Replace `uploadProgressPhoto` (search for `uploadProgressPhoto = { workspaceId, workspaceName, categoryId, taskId, localPath, onDone ->`):

```kotlin
            // ── İlerleme fotoğrafı yükle (offline-güvenli kuyruk) ────────────────
            uploadProgressPhoto = { workspaceId, workspaceName, categoryId, taskId, taskStatus, messageId, localPath, onDone ->
                val file = File(localPath)
                if (!file.exists()) { onDone(null, "Dosya bulunamadı"); return@TasksRepository }

                onDone(localPath, null)

                val coll = if (taskStatus == "completed") TAMAMLANAN_GOVERLER else AKTIF_GOVERLER
                val docPath = "$SANTIYELER/$workspaceId/$GOREV_KATEGORILERI/$categoryId/$coll/$taskId/$MESAJLAR/$messageId"
                val fileName = "${System.currentTimeMillis()}.jpg"
                val storagePath = "$SANTIYELER/$workspaceName/$GOREV_KANITI/ilerlemeler/$categoryId/$taskId/$fileName"

                val syncData = androidx.work.workDataOf(
                    "localPath" to localPath,
                    "storagePath" to storagePath,
                    "docPath" to docPath,
                    "targetField" to "photoUrl"
                )
                val constraints = androidx.work.Constraints.Builder()
                    .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                    .build()
                val workRequest = androidx.work.OneTimeWorkRequestBuilder<TaskPhotoSyncWorker>()
                    .setInputData(syncData)
                    .setConstraints(constraints)
                    .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 10, java.util.concurrent.TimeUnit.SECONDS)
                    .build()
                androidx.work.WorkManager.getInstance(context)
                    .enqueueUniqueWork("task_photo_msg_$messageId", androidx.work.ExistingWorkPolicy.REPLACE, workRequest)
            },
```

Note: the old synchronous `putBytes`/`downloadUrl` chains are fully replaced, not layered — do not leave the old `FirebaseStorage.getInstance()...` code path in place alongside the new worker enqueue.

- [ ] **Step 4: Update all call sites in TasksScreen.kt**

Three `uploadEvidencePhoto` call sites all need `task.status` inserted as the 5th argument (after `taskId`, before `localPath`/`imagePath`):

Site 1 (search for `repo.uploadEvidencePhoto(workspaceId, workspaceName, categoryId, task.id, imagePath, "tamamlanan_görevler")` — appears twice, both change identically):
```kotlin
repo.uploadEvidencePhoto(workspaceId, workspaceName, categoryId, task.id, task.status, imagePath, "tamamlanan_görevler") { url, err ->
```

Site 2 (search for `repo.uploadEvidencePhoto(workspaceId, workspaceName, categoryId, task.id, imagePath, "sorunlar")`):
```kotlin
repo.uploadEvidencePhoto(workspaceId, workspaceName, categoryId, task.id, task.status, imagePath, "sorunlar") { url, err ->
```

The one `uploadProgressPhoto` call site needs both `task.status` and a pre-generated `messageId` (via Task 3's `repo.newMessageId`) inserted, and the later `ProgressUpdate(id = ...)` must reuse that same `messageId` instead of generating a fresh one. Search for:

```kotlin
    val progressScanner = rememberCameraLauncher { imagePath ->
        if (imagePath != null) {
            isSending = true
            isUploadingPhoto = true
            repo.uploadProgressPhoto(workspaceId, workspaceName, categoryId, task.id, imagePath) { url, err ->
                isUploadingPhoto = false
                if (url != null) {
                    val nowTs = nowMillis()
                    val newMsg = ProgressUpdate(
                        id = repo.newMessageId(workspaceId, categoryId, task.id, task.status),
                        authorEmail = currentUser.email,
```

(the `id` line already reflects Task 3's change — this task changes the lines around it). Replace this whole block with:

```kotlin
    val progressScanner = rememberCameraLauncher { imagePath ->
        if (imagePath != null) {
            isSending = true
            isUploadingPhoto = true
            val pendingMessageId = repo.newMessageId(workspaceId, categoryId, task.id, task.status)
            repo.uploadProgressPhoto(workspaceId, workspaceName, categoryId, task.id, task.status, pendingMessageId, imagePath) { url, err ->
                isUploadingPhoto = false
                if (url != null) {
                    val nowTs = nowMillis()
                    val newMsg = ProgressUpdate(
                        id = pendingMessageId,
                        authorEmail = currentUser.email,
```

(Leave the rest of that block — `authorName`, `text`, `photoUrl = url`, `timestamp`, `stamp`, and the trailing `repo.addProgressUpdate(...)` call — exactly as-is; only the `id` source and the `uploadProgressPhoto` call's arguments change.)

- [ ] **Step 5: Make `TaskNetworkImage` display local file paths, not just http(s) URLs**

In `TaskExport.android.kt`, find `actual fun TaskNetworkImage(url: String, modifier: androidx.compose.ui.Modifier)`. Its current `LaunchedEffect(url)` body always does `java.net.URL(url).openConnection()`, which throws for a bare local file path. Change the byte-loading branch to check for `http`/`https` first, matching the same pattern already used in `ReceiptExport.android.kt`'s `decodeUprightBitmap`:

```kotlin
    LaunchedEffect(url) {
        if (url.isBlank()) {
            isLoading = false
            return@LaunchedEffect
        }
        isLoading = true
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val isHttp = url.startsWith("http://") || url.startsWith("https://")
                val bmp = if (isHttp) {
                    val conn = java.net.URL(url).openConnection()
                    conn.connectTimeout = 10000
                    conn.readTimeout = 10000
                    val bytes = conn.getInputStream().use { it.readBytes() }
                    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                } else {
                    android.graphics.BitmapFactory.decodeFile(url)
                }
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    imageBitmap = bmp?.asImageBitmap()
                    isLoading = false
                }
            } catch (e: Exception) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    isLoading = false
                }
                e.printStackTrace()
            }
        }
    }
```

(This replaces the body of the existing `LaunchedEffect(url) { ... }` block only — the rest of the composable, the `Box`/`Image`/loading-indicator rendering below it, is unchanged.)

- [ ] **Step 6: Build**

Run: `./gradlew :shared:compileAndroidMain`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 7: Full app build**

Run: `./gradlew :androidApp:assembleDebug`
Expected: BUILD SUCCESSFUL. This is the last task in this phase, so also confirm `./gradlew :shared:testAndroidHostTest` still passes (no unit tests target this Firebase-actual code directly, but this catches any accidental breakage elsewhere in `commonMain`/`androidMain` from the signature widening).

- [ ] **Step 8: Manual device verification (if a device is available)**

With the device online: attach an evidence photo to a task and confirm it uploads and displays normally (no visible regression from the previous synchronous behavior). With the device in airplane mode: attach an evidence photo, confirm the UI doesn't hang or show an error (it should show the local-path placeholder via `TaskNetworkImage`'s new fallback), then re-enable connectivity and confirm the photo appears with a real Storage URL shortly after (check Firestore Console for the field value if convenient). If no device is available in the execution environment, note this as skipped in the report, matching this project's established convention for un-device-testable Firebase-actual changes.

- [ ] **Step 9: Commit**

```bash
git add shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TaskPhotoSyncWorker.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/data/TasksRepository.kt shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/tasks/TasksScreen.kt shared/src/androidMain/kotlin/com/astrag/mobile/web/presentation/tasks/TaskExport.android.kt
git commit -m "Queue task evidence and progress photo uploads through WorkManager so they survive being offline, mirroring the existing receipt photo sync"
```

---

## Faz 3 Özeti

Bu plan ADIM 7, 9, 22 ve 28'i tam olarak uyguluyor. ADIM 7'nin ikinci gereksinimi (deterministic ID / `.set()` ile çakışmasız offline kuyruklama) fişlerde zaten mevcuttu, bu yüzden Task 1 yalnız açık `persistentCacheSettings` yapılandırmasını ekliyor. Task 4, mevcut `ReceiptSyncWorker` desenini görev fotoğrafları için genelleştiriyor ve bu süreçte `TaskNetworkImage`'ın yerel dosya yollarını da gösterebilmesini sağlıyor — bu son parça olmasaydı, offline kuyruğa alınan bir fotoğraf gerçek URL'e dönüşene kadar arayüzde görünmez kalırdı.

**Bilinen sınırlama:** `TaskPhotoSyncWorker`, `ReceiptSyncWorker`'ın aksine "klasör kayması" (workspace rename sonrası eski Storage yolunun yeni yola taşınması) onarım yolunu içermiyor — bu, görev fotoğrafları için ayrı bir konu ve bu planın kapsamı dışında bırakıldı. Şantiye adı değiştirildiğinde görev fotoğrafları zaten `WorkspaceRepository.android.kt`'nin mevcut `migrateStorageFolder` fonksiyonu tarafından toplu taşınıyor (Faz 1'de doğrulandı) — bu worker yalnız YENİ fotoğraf yüklemelerini offline-güvenli hale getiriyor, mevcut taşıma mekanizmasıyla çakışmıyor.
