# Faz 5: Performans ve Kararlılık (ADIM 10, 11, 14, 26 kapsam dahilinde; 17/18 zaten tamam) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix four concrete, verified performance/stability defects: an OOM-risk RAM buffering pattern in Storage folder migration, orphaned Storage files left behind on task deletion, a main-thread-blocking Excel export path, and the highest-churn Firestore SnapshotListener leaks in the Tasks screen.

**Architecture:** Each task is an independent, surgical fix to a single already-identified defect — no new abstractions, no restructuring beyond what each defect requires. A prior research pass (this session) confirmed the current, exact state of all 7 items in the source spec (ADIM 10, 11, 14, 17, 18, 26, 27):

- **ADIM 17** (SAF/MediaStore for Excel export on Android 10+) — **already correctly implemented** in both `TaskExport.android.kt` and `ReceiptExport.android.kt` (`saveToDownloads` branches on `Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q` and uses `MediaStore.Downloads`). No task in this plan touches this.
- **ADIM 18** (Android 13+ camera runtime permissions) — **not applicable**: the app launches the camera via the permission-less `ActivityResultContracts.TakePicture()` implicit-intent pattern (delegates to the system Camera app), declares no `CAMERA`/`READ_MEDIA_IMAGES`/`READ_EXTERNAL_STORAGE` permission in the manifest, and needs none (photos live in `context.cacheDir`, app-private). No task in this plan touches this.
- **ADIM 26** (image compression before upload) — **already correctly implemented** on both real upload paths (`TaskPhotoSyncWorker.compressPhotoBytes`, `ReceiptSyncWorker.compressImageToBytes`, both already do `inJustDecodeBounds` + `inSampleSize` + EXIF-rotate + JPEG quality 70). Two dead, zero-call-site duplicate copies exist (`TasksRepository.android.kt`'s and `ReceiptsRepository.android.kt`'s own `compressImageToBytes`) — out of scope for this plan (functional requirement is already met; removing unreferenced dead code is a separate cleanup, not a defect fix, and is not included here to avoid unrequested scope).
- **ADIM 10** (Storage migration OOM risk) → **Task 1** of this plan.
- **ADIM 14** (Storage orphan files on task delete) → **Task 2** of this plan.
- **ADIM 27** (background threading for exports) → **Task 3** of this plan (only `TaskExport.android.kt` needs it — `ReceiptExport.android.kt` already wraps its work in `Thread { ... }.start()` + a `Handler(Looper.getMainLooper())` callback, with a comment explaining it was already patched once for exactly this ANR reason; `TaskExport.android.kt`'s `open`/`download` currently run their entire body — including `writeTasksXlsx`, which is CPU/disk-bound string-building and zip writing — synchronously on whatever thread calls them, which in practice is the Compose button-click (main) thread).
- **ADIM 11** (SnapshotListener leaks) → **Task 4** of this plan, **deliberately scoped** (confirmed with the user) to the three listener sites inside `TasksScreen.kt`/`TasksRepository` that churn fastest during normal use — every category switch and every task-chat open currently registers a brand-new Firestore listener that is never torn down. A full sweep of every `observe*` function across every repository in the codebase (10+ files: `WorkspaceRepository`, `UsersRepository`, `LeavesRepository`, `ActivityRepository`, `ReceiptsRepository`, plus `TasksRepository.observeAllTasks`) is explicitly OUT OF SCOPE for this plan — the user chose the targeted fix over the full architectural sweep. Do not expand scope to other repositories' listeners.

**Tech Stack:** Kotlin Multiplatform (Compose Multiplatform UI, Firebase Firestore/Storage `androidMain`), same as the rest of the project.

## Global Constraints

- Repo root: `C:\Projects\Astrag_Mobile_Web` (NOT the `OneDrive\Masaüstü` copy — that is a stale junction, never touch it).
- Build/test commands (run from repo root via Bash): `./gradlew.bat :shared:compileAndroidMain` (fast compile check), `./gradlew.bat :shared:testAndroidHostTest` (unit tests), `./gradlew.bat :androidApp:assembleDebug` (full APK build, run at least once per task).
- Commit style: plain natural-English sentences, no `feat()/fix()` prefixes, no AI/Claude/Co-Authored-By trailers. Commit after each task.
- Do NOT touch `iosMain` or uncomment anything in `shared/build.gradle.kts` related to iOS.
- No Firestore/Storage emulator or physical device available in this environment — verification is build success + careful self-review of the logic, not live device testing. Say so explicitly in task reports; do not claim to have manually tested on a device.
- This codebase's established "best-effort cleanup" idiom (used already in `WorkspaceRepository.android.kt`'s `deleteStorageRef`, and in this session's own `ReceiptsRepository.android.kt` pending-mirror sync): a Storage delete/write that is secondary to a Firestore operation should not block or fail that operation — attach `addOnFailureListener` handlers that swallow/ignore the error (or at most fall through), never propagate a Storage failure as the primary `onDone(false, ...)` result unless Storage IS the primary operation.
- `FirebaseStorage.getInstance().getReferenceFromUrl(url)` is the established pattern (already used in `ReceiptsRepository.android.kt` and `ReceiptSyncWorker.kt`) for turning a stored download-URL string back into a deletable `StorageReference` — use it in Task 2 rather than reconstructing a path from convention.
- Every Firestore document write in this codebase writes ALL fields of the mapped object — this plan does not add or remove any `Task`/`User`/other model fields, so this constraint is inherited but not directly exercised by any task here.

---

## Task 1: Stream Storage folder migration through a temp file instead of RAM

**Files:**
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/WorkspaceRepository.android.kt`

**Interfaces:**
- Consumes: nothing new — this is a self-contained fix to two existing private functions (`migrateStorageFolder`, `migrateStorageRef`) and the `Composable` that owns `rememberWorkspaceRepository()`.
- Produces: nothing consumed by later tasks in this plan.

- [ ] **Step 1: Give `rememberWorkspaceRepository` access to a cache directory**

  In `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/WorkspaceRepository.android.kt`, `rememberWorkspaceRepository()` currently reads:

  ```kotlin
  actual fun rememberWorkspaceRepository(): WorkspaceRepository {
      val db = remember { FirebaseFirestore.getInstance() }

      return remember {
          WorkspaceRepository(
  ```

  Change to add a `context`, matching the pattern already used in `TasksRepository.android.kt`'s `rememberTasksRepository()` (which does `val context = androidx.compose.ui.platform.LocalContext.current.applicationContext`):

  ```kotlin
  actual fun rememberWorkspaceRepository(): WorkspaceRepository {
      val db = remember { FirebaseFirestore.getInstance() }
      val context = androidx.compose.ui.platform.LocalContext.current.applicationContext

      return remember(db, context) {
          WorkspaceRepository(
  ```

- [ ] **Step 2: Thread `context` through `updateWorkspace`'s call to `migrateStorageFolder`**

  Find the call site inside `updateWorkspace = { id, name, inviteCode, onDone -> ... }` that currently reads (search for `migrateStorageFolder(oldStorageName, newName)`):

  ```kotlin
                              migrateStorageFolder(oldStorageName, newName) {
                                  onComplete()
                              }
  ```

  Change to pass `context` (now in scope via the enclosing `remember(db, context) { ... }` closure from Step 1):

  ```kotlin
                              migrateStorageFolder(oldStorageName, newName, context) {
                                  onComplete()
                              }
  ```

- [ ] **Step 3: Add `context` parameters to `migrateStorageFolder` and `migrateStorageRef`, and rewrite `migrateStorageRef`'s file-copy to stream through a temp file**

  Currently:

  ```kotlin
  /** Şantiye isim değişince Storage klasörünü eski → yeni isime taşır ve eskiyi siler. */
  private fun migrateStorageFolder(oldName: String, newName: String, onComplete: () -> Unit) {
      val storage = FirebaseStorage.getInstance()
      val oldRef = storage.reference.child("Şantiyeler/$oldName")
      migrateStorageRef(storage, oldRef, "Şantiyeler/$oldName", "Şantiyeler/$newName") {
          onComplete()
      }
  }

  private fun migrateStorageRef(
      storage: com.google.firebase.storage.FirebaseStorage,
      ref: StorageReference,
      oldBase: String,
      newBase: String,
      onComplete: () -> Unit
  ) {
      ref.listAll()
          .addOnSuccessListener { result ->
              val total = result.items.size + result.prefixes.size
              if (total == 0) {
                  // Klasör boş veya yok — eski referansı silmeye gerek yok
                  onComplete()
                  return@addOnSuccessListener
              }
              val counter = AtomicInteger(0)
              fun checkDone() { if (counter.incrementAndGet() >= total) onComplete() }

              // Dosyaları kopyala → sonra eski dosyayı sil
              result.items.forEach { item ->
                  val limit: Long = 30 * 1024 * 1024
                  item.getBytes(limit).addOnSuccessListener { bytes ->
                      val newPath = item.path.replaceFirst(oldBase, newBase)
                      val newRef = storage.reference.child(newPath)
                      newRef.putBytes(bytes)
                          .addOnSuccessListener { item.delete().addOnCompleteListener { checkDone() } }
                          .addOnFailureListener { checkDone() }
                  }.addOnFailureListener { checkDone() }
              }
              // Alt klasörleri özyinelemeli aktar
              result.prefixes.forEach { prefix ->
                  migrateStorageRef(storage, prefix, oldBase, newBase) { checkDone() }
              }
          }
          .addOnFailureListener { onComplete() }
  }
  ```

  Replace both functions with (note: `limit`/`getBytes` are gone entirely — `getFile` has no size cap to reason about):

  ```kotlin
  /** Şantiye isim değişince Storage klasörünü eski → yeni isime taşır ve eskiyi siler. */
  private fun migrateStorageFolder(oldName: String, newName: String, context: android.content.Context, onComplete: () -> Unit) {
      val storage = FirebaseStorage.getInstance()
      val oldRef = storage.reference.child("Şantiyeler/$oldName")
      migrateStorageRef(storage, oldRef, "Şantiyeler/$oldName", "Şantiyeler/$newName", context) {
          onComplete()
      }
  }

  private fun migrateStorageRef(
      storage: com.google.firebase.storage.FirebaseStorage,
      ref: StorageReference,
      oldBase: String,
      newBase: String,
      context: android.content.Context,
      onComplete: () -> Unit
  ) {
      ref.listAll()
          .addOnSuccessListener { result ->
              val total = result.items.size + result.prefixes.size
              if (total == 0) {
                  // Klasör boş veya yok — eski referansı silmeye gerek yok
                  onComplete()
                  return@addOnSuccessListener
              }
              val counter = AtomicInteger(0)
              fun checkDone() { if (counter.incrementAndGet() >= total) onComplete() }

              // Dosyaları kopyala → sonra eski dosyayı sil. RAM'e tüm dosyayı çekmek yerine
              // (OOM riski) cihazın geçici klasörüne indirilip oradan yüklenir, sonra temizlenir.
              result.items.forEach { item ->
                  val tempFile = java.io.File.createTempFile("wsmigrate_", ".tmp", context.cacheDir)
                  item.getFile(tempFile).addOnSuccessListener {
                      val newPath = item.path.replaceFirst(oldBase, newBase)
                      val newRef = storage.reference.child(newPath)
                      newRef.putFile(android.net.Uri.fromFile(tempFile))
                          .addOnSuccessListener {
                              tempFile.delete()
                              item.delete().addOnCompleteListener { checkDone() }
                          }
                          .addOnFailureListener {
                              tempFile.delete()
                              checkDone()
                          }
                  }.addOnFailureListener {
                      tempFile.delete()
                      checkDone()
                  }
              }
              // Alt klasörleri özyinelemeli aktar
              result.prefixes.forEach { prefix ->
                  migrateStorageRef(storage, prefix, oldBase, newBase, context) { checkDone() }
              }
          }
          .addOnFailureListener { onComplete() }
  }
  ```

- [ ] **Step 4: Build and self-review**

  Run: `./gradlew.bat :shared:compileAndroidMain` — expect BUILD SUCCESSFUL.
  Run: `./gradlew.bat :shared:testAndroidHostTest` — expect BUILD SUCCESSFUL.
  Run: `./gradlew.bat :androidApp:assembleDebug` — expect BUILD SUCCESSFUL.

  Self-review checklist:
  - `migrateStorageFolder`'s only call site (inside `updateWorkspace`) passes `context`.
  - The recursive `migrateStorageRef(storage, prefix, oldBase, newBase, context) { checkDone() }` call for subfolders passes `context` through (this is easy to miss since it's a self-call).
  - Every code path that creates `tempFile` also deletes it — success path (`tempFile.delete()` right after `putFile` succeeds, before the `item.delete()` chain) AND both failure paths (`getFile` failure, `putFile` failure). A leaked temp file per failed migration attempt would itself become a small but real disk-accumulation bug — do not skip this.
  - `checkDone()` is still called exactly once per item/prefix on every path (same as before) — the counter-based `onComplete()` triggering logic must not regress.

- [ ] **Step 5: Commit**

  ```bash
  git add shared/src/androidMain/kotlin/com/astrag/mobile/web/data/WorkspaceRepository.android.kt
  git commit -m "Stream workspace Storage folder migration through a temp file instead of buffering whole files in RAM"
  ```

---

## Task 2: Delete orphaned Storage photos when a task is deleted

**Files:**
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt`

**Interfaces:**
- Consumes: `FirebaseStorage.getInstance().getReferenceFromUrl(url)` (established pattern, see Global Constraints).
- Produces: nothing consumed by later tasks.

- [ ] **Step 1: Rewrite `deleteTask` to collect and delete Storage photo URLs before/alongside the Firestore delete**

  Currently (`deleteTask`, inside the `TasksRepository(...)` constructor call):

  ```kotlin
              // ── Görev sil (Hem Aktif hem Tamamlanan koleksiyonundan siler) ────────
              deleteTask = { workspaceId, categoryId, taskId, onDone ->
                  val refCat = db.collection(SANTIYELER).document(workspaceId)
                      .collection(GOREV_KATEGORILERI).document(categoryId)
                  val batch = db.batch()
                  batch.delete(refCat.collection(AKTIF_GOVERLER).document(taskId))
                  batch.delete(refCat.collection(TAMAMLANAN_GOVERLER).document(taskId))
                  batch.commit()
                      .addOnSuccessListener {
                          // Görev silinince altındaki Mesajlar alt-koleksiyonu otomatik silinmez
                          // (Firestore üst dokümanı silmek alt-koleksiyonu silmez) — her iki olası
                          // konumdan (Aktif ve Tamamlanan) elle temizlenir.
                          deleteTaskMessages(db, refCat, AKTIF_GOVERLER, taskId)
                          deleteTaskMessages(db, refCat, TAMAMLANAN_GOVERLER, taskId)
                          onDone(true, null)
                      }
                      .addOnFailureListener { e -> onDone(false, e.message) }
              },
  ```

  Replace with:

  ```kotlin
              // ── Görev sil (Hem Aktif hem Tamamlanan koleksiyonundan siler) ────────
              deleteTask = { workspaceId, categoryId, taskId, onDone ->
                  val refCat = db.collection(SANTIYELER).document(workspaceId)
                      .collection(GOREV_KATEGORILERI).document(categoryId)
                  val storage = FirebaseStorage.getInstance()

                  // Kayıtlı bir download-URL'sini Storage'dan sil — geçersiz/zaten silinmiş bir
                  // URL, görev silme işlemini ASLA engellemesin (best-effort, sessizce yutulur).
                  fun deleteStorageUrl(url: String) {
                      if (url.isBlank()) return
                      try {
                          storage.getReferenceFromUrl(url).delete()
                      } catch (e: Exception) {
                          // Görmezden gel — url biçimi bozuksa bile silme akışı devam etsin
                      }
                  }

                  // Storage'daki kanıt fotoğrafını ve sohbetteki tüm fotoğrafları topla ve sil.
                  // Firestore silme işlemini BEKLETMEZ — paralel, en-iyi-çaba (best-effort) temizlik.
                  listOf(AKTIF_GOVERLER, TAMAMLANAN_GOVERLER).forEach { coll ->
                      val taskDocRef = refCat.collection(coll).document(taskId)
                      taskDocRef.get().addOnSuccessListener { doc ->
                          if (doc.exists()) {
                              deleteStorageUrl(doc.getString("evidencePhotoUrl") ?: "")
                          }
                      }
                      taskDocRef.collection(MESAJLAR).get().addOnSuccessListener { snap ->
                          snap.documents.forEach { msgDoc ->
                              deleteStorageUrl(msgDoc.getString("photoUrl") ?: "")
                          }
                      }
                  }

                  val batch = db.batch()
                  batch.delete(refCat.collection(AKTIF_GOVERLER).document(taskId))
                  batch.delete(refCat.collection(TAMAMLANAN_GOVERLER).document(taskId))
                  batch.commit()
                      .addOnSuccessListener {
                          // Görev silinince altındaki Mesajlar alt-koleksiyonu otomatik silinmez
                          // (Firestore üst dokümanı silmek alt-koleksiyonu silmez) — her iki olası
                          // konumdan (Aktif ve Tamamlanan) elle temizlenir.
                          deleteTaskMessages(db, refCat, AKTIF_GOVERLER, taskId)
                          deleteTaskMessages(db, refCat, TAMAMLANAN_GOVERLER, taskId)
                          onDone(true, null)
                      }
                      .addOnFailureListener { e -> onDone(false, e.message) }
              },
  ```

  Note: `MESAJLAR` is already a `private const val` at the top of this file (used by `taskMessagesRef`) — reuse it, do not redefine it. `FirebaseStorage` is already imported in this file (used elsewhere for `uploadEvidencePhoto`/`deleteEvidencePhoto`) — no new import needed for the class itself, but confirm `getReferenceFromUrl` doesn't need an additional import (it's a member function on the already-imported `FirebaseStorage` class, so it does not).

- [ ] **Step 2: Build and self-review**

  Run: `./gradlew.bat :shared:compileAndroidMain`, `./gradlew.bat :shared:testAndroidHostTest`, `./gradlew.bat :androidApp:assembleDebug` — all BUILD SUCCESSFUL.

  Self-review checklist:
  - `onDone(true, null)` / `onDone(false, ...)` are still driven ONLY by `batch.commit()`'s outcome — the new Storage-cleanup `.get()`/`.delete()` calls must never call `onDone` themselves (matches the Global Constraints' best-effort idiom: Storage cleanup is secondary, must not gate or fail the primary task-delete operation).
  - The `.get()` reads for both `AKTIF_GOVERLER`/`TAMAMLANAN_GOVERLER` task docs and both messages subcollections are issued BEFORE `batch.commit()` is called (i.e., appear earlier in the function body) — this matters because after the batch delete succeeds, those documents no longer exist to read `evidencePhotoUrl`/`photoUrl` from.
  - A task with NO evidence photo and NO chat photos (the common case) must not error or behave differently — `deleteStorageUrl("")` short-circuits on the `if (url.isBlank()) return` guard.

- [ ] **Step 3: Commit**

  ```bash
  git add shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt
  git commit -m "Delete a task's evidence and chat photos from Storage when the task itself is deleted"
  ```

---

## Task 3: Move TaskExport's Excel/PDF generation off the main thread

**Files:**
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/presentation/tasks/TaskExport.android.kt`

**Interfaces:**
- Consumes: nothing new — mirrors an existing pattern already proven in `ReceiptExport.android.kt` in the same module (not imported from it, just replicated — these two files do not share code today and this plan does not introduce a shared helper, matching the existing duplication convention between the two exporters).
- Produces: nothing consumed by later tasks.

- [ ] **Step 1: Add a `Handler`/`Looper` import and wrap `open`/`download` bodies in a background `Thread`**

  Currently, `rememberTaskExporter` reads:

  ```kotlin
  @Composable
  actual fun rememberTaskExporter(
      onResult: (Boolean, String) -> Unit
  ): TaskExporter {
      val context = LocalContext.current

      return remember {
          object : TaskExporter {
              override fun open(tasks: List<Task>) {
                  val completedTasks = tasks.filter { it.status == "completed" }.sortedByCompletionOrder()
                  if (completedTasks.isEmpty()) {
                      onResult(false, "Dışa aktarılacak tamamlanmış görev bulunmuyor.")
                      return
                  }
                  try {
                      val dir = File(context.cacheDir, "export").apply { mkdirs() }
                      val today = SimpleDateFormat("dd.MM.yyyy", Locale.US).format(Date())
                      val categoryName = completedTasks.firstOrNull { it.category.isNotBlank() }?.category?.replace(" ", "_") ?: "Astrag_Gorevler"
                      val file = File(dir, "${today}_$categoryName.xlsx")
                      writeTasksXlsx(file, completedTasks)

                      val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                      context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                          setDataAndType(uri, XLSX_MIME)
                          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                      })
                      onResult(true, "")
                  } catch (e: ActivityNotFoundException) {
                      onResult(false, "Excel (.xlsx) açacak bir uygulama bulunamadı. Google E-Tablolar gibi bir uygulama yükleyin.")
                  } catch (e: Exception) {
                      onResult(false, e.message ?: "Dosya açılamadı.")
                  }
              }

              override fun download(tasks: List<Task>) {
                  val completedTasks = tasks.filter { it.status == "completed" }.sortedByCompletionOrder()
                  if (completedTasks.isEmpty()) {
                      onResult(false, "Dışa aktarılacak tamamlanmış görev bulunmuyor.")
                      return
                  }
                  try {
                      val dir = File(context.cacheDir, "export").apply { mkdirs() }
                      val today = SimpleDateFormat("dd.MM.yyyy", Locale.US).format(Date())
                      val categoryName = completedTasks.firstOrNull { it.category.isNotBlank() }?.category?.replace(" ", "_") ?: "Astrag_Gorevler"
                      val displayName = "${today}_$categoryName.xlsx"
                      val tmp = File(dir, displayName)
                      writeTasksXlsx(tmp, completedTasks)

                      val saved = saveToDownloads(context, tmp, displayName)
                      tmp.delete()

                      onResult(true, "Excel İndirilenler klasörüne indirildi → $saved")
                  } catch (e: Exception) {
                      onResult(false, e.message ?: "İndirme sırasında hata oluştu.")
                  }
              }
          }
      }
  }
  ```

  Replace with (background `Thread` + main-thread `Handler` callback, exactly mirroring `ReceiptExport.android.kt`'s already-proven `open`/`download` structure — the empty-check stays synchronous/immediate since it's cheap and lets the UI react without a thread hop for the trivial "nothing to export" case):

  ```kotlin
  @Composable
  actual fun rememberTaskExporter(
      onResult: (Boolean, String) -> Unit
  ): TaskExporter {
      val context = LocalContext.current
      // UI'a (startActivity + onResult) ana iş parçacığından dokunmak için
      val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

      return remember {
          object : TaskExporter {
              override fun open(tasks: List<Task>) {
                  val completedTasks = tasks.filter { it.status == "completed" }.sortedByCompletionOrder()
                  if (completedTasks.isEmpty()) {
                      onResult(false, "Dışa aktarılacak tamamlanmış görev bulunmuyor.")
                      return
                  }
                  // AÇ: dosyayı ARKA PLANDA üretir (büyük görev listesi ana iş parçacığını dondurup
                  // ANR yaratabiliyordu), sonra ana iş parçacığında görüntüleyicide açar.
                  Thread {
                      try {
                          val dir = File(context.cacheDir, "export").apply { mkdirs() }
                          val today = SimpleDateFormat("dd.MM.yyyy", Locale.US).format(Date())
                          val categoryName = completedTasks.firstOrNull { it.category.isNotBlank() }?.category?.replace(" ", "_") ?: "Astrag_Gorevler"
                          val file = File(dir, "${today}_$categoryName.xlsx")
                          writeTasksXlsx(file, completedTasks)

                          val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                          mainHandler.post {
                              try {
                                  context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                                      setDataAndType(uri, XLSX_MIME)
                                      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                  })
                                  onResult(true, "")
                              } catch (e: ActivityNotFoundException) {
                                  onResult(false, "Excel (.xlsx) açacak bir uygulama bulunamadı. Google E-Tablolar gibi bir uygulama yükleyin.")
                              } catch (e: Exception) {
                                  onResult(false, e.message ?: "Dosya açılamadı.")
                              }
                          }
                      } catch (e: Exception) {
                          mainHandler.post { onResult(false, e.message ?: "Dosya oluşturulamadı.") }
                      }
                  }.start()
              }

              override fun download(tasks: List<Task>) {
                  val completedTasks = tasks.filter { it.status == "completed" }.sortedByCompletionOrder()
                  if (completedTasks.isEmpty()) {
                      onResult(false, "Dışa aktarılacak tamamlanmış görev bulunmuyor.")
                      return
                  }
                  // İNDİR: dosyayı ARKA PLANDA üretir ve İndirilenler klasörüne kaydeder.
                  Thread {
                      try {
                          val dir = File(context.cacheDir, "export").apply { mkdirs() }
                          val today = SimpleDateFormat("dd.MM.yyyy", Locale.US).format(Date())
                          val categoryName = completedTasks.firstOrNull { it.category.isNotBlank() }?.category?.replace(" ", "_") ?: "Astrag_Gorevler"
                          val displayName = "${today}_$categoryName.xlsx"
                          val tmp = File(dir, displayName)
                          writeTasksXlsx(tmp, completedTasks)

                          val saved = saveToDownloads(context, tmp, displayName)
                          tmp.delete()

                          mainHandler.post {
                              onResult(true, "Excel İndirilenler klasörüne indirildi → $saved")
                          }
                      } catch (e: Exception) {
                          mainHandler.post { onResult(false, e.message ?: "İndirme sırasında hata oluştu.") }
                      }
                  }.start()
              }
          }
      }
  }
  ```

  Note: use the fully-qualified `android.os.Handler`/`android.os.Looper` inline (as shown above) rather than adding new top-level imports, since this file does not currently import `android.os.Handler`/`android.os.Looper` and this keeps the diff minimal and unambiguous — this matches how the plan writes fully-qualified references elsewhere in this codebase's `androidMain` files when a one-off platform type is needed without polluting the import block. (If you prefer, adding `import android.os.Handler` and `import android.os.Looper` at the top of the file and using the short names is equally acceptable — either is fine, just be consistent within the file.)

- [ ] **Step 2: Build and self-review**

  Run: `./gradlew.bat :shared:compileAndroidMain`, `./gradlew.bat :shared:testAndroidHostTest`, `./gradlew.bat :androidApp:assembleDebug` — all BUILD SUCCESSFUL.

  Self-review checklist:
  - Every `onResult(...)` call inside the `Thread { ... }` block is routed through `mainHandler.post { ... }` — `onResult` is a UI callback (drives Compose state in the caller), so calling it directly from the background thread would be the same class of bug this task is fixing, just relocated.
  - The empty-list early-return (`if (completedTasks.isEmpty()) { onResult(...); return }`) stays OUTSIDE the `Thread { ... }` block and calls `onResult` directly (not via `mainHandler.post`) — this exactly matches `ReceiptExport.android.kt`'s existing precedent (its empty-check is also outside the `Thread` and calls `onResult` directly), since it's already running on the caller's thread (the UI thread, since this exporter's `open`/`download` are called from a Compose click handler) and there's nothing to hop off of yet.
  - `writeTasksXlsx`, `saveToDownloads`, `sortedByCompletionOrder`, `FileProvider.getUriForFile`, and all other referenced functions/values are unchanged and still resolve — this task only adds threading around existing logic, it does not alter what that logic does.

- [ ] **Step 3: Commit**

  ```bash
  git add shared/src/androidMain/kotlin/com/astrag/mobile/web/presentation/tasks/TaskExport.android.kt
  git commit -m "Move task Excel export file generation off the main thread to prevent ANRs on large lists"
  ```

---

## Task 4: Stop leaking Firestore listeners on task-category switches and task-chat opens

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/data/TasksRepository.kt`
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt`
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/tasks/TasksScreen.kt`

**Interfaces:**
- Consumes: nothing from earlier tasks in this plan.
- Produces: nothing consumed by later tasks (this is the last task in the plan).
- **Scope reminder:** only `observeCategories`, `observeTasks`, and `observeProgressUpdates` change. `observeAllTasks` (also in `TasksRepository`, also called from `TasksScreen.kt`) is explicitly OUT OF SCOPE — the user chose the targeted fix over a full sweep; do not touch `observeAllTasks` or any other repository's `observe*` function in this task.

- [ ] **Step 1: Change the three functions' return type in the `TasksRepository` interface**

  In `shared/src/commonMain/kotlin/com/astrag/mobile/web/data/TasksRepository.kt`, this is a `commonMain` (platform-agnostic) file — it cannot reference the Android-only `ListenerRegistration` Firebase type. The disposal handle must be a plain `() -> Unit` (a "call this to stop listening" function), which is what the Android implementation will return by wrapping its `ListenerRegistration.remove()` call.

  Change:

  ```kotlin
      // Kategori işlemleri
      val observeCategories: (workspaceId: String, onUpdate: (List<TaskCategory>) -> Unit) -> Unit,
  ```

  to:

  ```kotlin
      // Kategori işlemleri
      // Dönüş değeri: dinleyiciyi durdurmak için çağrılacak fonksiyon (DisposableEffect'in
      // onDispose'unda kullanılır) — aksi halde her kategori/görev değişiminde eski dinleyici
      // asla kapanmayan bir Firestore bağlantısı olarak birikir (ADIM 11).
      val observeCategories: (workspaceId: String, onUpdate: (List<TaskCategory>) -> Unit) -> () -> Unit,
  ```

  Change:

  ```kotlin
      // Görev işlemleri — kategori kapsamlı
      val observeTasks: (workspaceId: String, categoryId: String, onUpdate: (List<Task>) -> Unit) -> Unit,
  ```

  to:

  ```kotlin
      // Görev işlemleri — kategori kapsamlı
      val observeTasks: (workspaceId: String, categoryId: String, onUpdate: (List<Task>) -> Unit) -> () -> Unit,
  ```

  Change:

  ```kotlin
      val observeProgressUpdates: (
          workspaceId: String,
          categoryId: String,
          taskId: String,
          taskStatus: String,
          onUpdate: (List<ProgressUpdate>) -> Unit
      ) -> Unit,
  ```

  to:

  ```kotlin
      val observeProgressUpdates: (
          workspaceId: String,
          categoryId: String,
          taskId: String,
          taskStatus: String,
          onUpdate: (List<ProgressUpdate>) -> Unit
      ) -> () -> Unit,
  ```

  Leave `observeAllTasks` (a few lines above `observeTasks`) completely untouched — it is explicitly out of scope for this task.

- [ ] **Step 2: Return disposal handles from the three Android implementations**

  In `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt`:

  `observeCategories` currently:

  ```kotlin
              // ── Kategorileri dinle ──────────────────────────────────────────
              observeCategories = { workspaceId, onUpdate ->
                  db.collection(SANTIYELER).document(workspaceId)
                      .collection(GOREV_KATEGORILERI)
                      .addSnapshotListener { snap, err ->
                          if (err != null || snap == null) { onUpdate(emptyList()); return@addSnapshotListener }
                          val cats = snap.documents.mapNotNull { doc ->
                              val catId = doc.getString("id") ?: return@mapNotNull null
                              TaskCategory(
                                  id        = catId,
                                  name      = doc.getString("name") ?: "",
                                  order     = doc.getLong("order")?.toInt() ?: 0,
                                  createdAt = doc.getLong("createdAt") ?: 0L
                              )
                          }.sortedBy { it.order }
                          onUpdate(cats)
                      }
              },
  ```

  becomes (capture the `ListenerRegistration` and return a lambda that removes it):

  ```kotlin
              // ── Kategorileri dinle ──────────────────────────────────────────
              observeCategories = { workspaceId, onUpdate ->
                  val reg = db.collection(SANTIYELER).document(workspaceId)
                      .collection(GOREV_KATEGORILERI)
                      .addSnapshotListener { snap, err ->
                          if (err != null || snap == null) { onUpdate(emptyList()); return@addSnapshotListener }
                          val cats = snap.documents.mapNotNull { doc ->
                              val catId = doc.getString("id") ?: return@mapNotNull null
                              TaskCategory(
                                  id        = catId,
                                  name      = doc.getString("name") ?: "",
                                  order     = doc.getLong("order")?.toInt() ?: 0,
                                  createdAt = doc.getLong("createdAt") ?: 0L
                              )
                          }.sortedBy { it.order }
                          onUpdate(cats)
                      }
                  ({ reg.remove() })
              },
  ```

  `observeTasks` currently registers TWO listeners (Aktif + Tamamlanan) — both must be captured and both removed by the single returned handle:

  ```kotlin
              // ── Seçili kategorinin görevlerini dinle (Aktif + Tamamlanan) ───────
              observeTasks = { workspaceId, categoryId, onUpdate ->
                  val refCat = db.collection(SANTIYELER).document(workspaceId)
                      .collection(GOREV_KATEGORILERI).document(categoryId)

                  var activeList = emptyList<Task>()
                  var completedList = emptyList<Task>()

                  fun triggerCombinedUpdate() {
                      val combined = (activeList + completedList).sortedByDescending { it.createdAt }
                      onUpdate(combined)
                  }

                  refCat.collection(AKTIF_GOVERLER)
                      .addSnapshotListener { snap, err ->
                          if (err == null && snap != null) {
                              activeList = snap.documents.mapNotNull { docToTask(it) }
                          }
                          triggerCombinedUpdate()
                      }

                  refCat.collection(TAMAMLANAN_GOVERLER)
                      .addSnapshotListener { snap, err ->
                          if (err == null && snap != null) {
                              completedList = snap.documents.mapNotNull { docToTask(it) }
                          }
                          triggerCombinedUpdate()
                      }
              },
  ```

  becomes:

  ```kotlin
              // ── Seçili kategorinin görevlerini dinle (Aktif + Tamamlanan) ───────
              observeTasks = { workspaceId, categoryId, onUpdate ->
                  val refCat = db.collection(SANTIYELER).document(workspaceId)
                      .collection(GOREV_KATEGORILERI).document(categoryId)

                  var activeList = emptyList<Task>()
                  var completedList = emptyList<Task>()

                  fun triggerCombinedUpdate() {
                      val combined = (activeList + completedList).sortedByDescending { it.createdAt }
                      onUpdate(combined)
                  }

                  val activeReg = refCat.collection(AKTIF_GOVERLER)
                      .addSnapshotListener { snap, err ->
                          if (err == null && snap != null) {
                              activeList = snap.documents.mapNotNull { docToTask(it) }
                          }
                          triggerCombinedUpdate()
                      }

                  val completedReg = refCat.collection(TAMAMLANAN_GOVERLER)
                      .addSnapshotListener { snap, err ->
                          if (err == null && snap != null) {
                              completedList = snap.documents.mapNotNull { docToTask(it) }
                          }
                          triggerCombinedUpdate()
                      }

                  ({ activeReg.remove(); completedReg.remove() })
              },
  ```

  `observeProgressUpdates` currently:

  ```kotlin
              observeProgressUpdates = { workspaceId, categoryId, taskId, taskStatus, onUpdate ->
                  taskMessagesRef(db, workspaceId, categoryId, taskId, taskStatus)
                      .addSnapshotListener { snap, err ->
                          if (err != null || snap == null) {
                              onUpdate(emptyList())
                              return@addSnapshotListener
                          }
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
                          onUpdate(updates)
                      }
              },
  ```

  becomes:

  ```kotlin
              observeProgressUpdates = { workspaceId, categoryId, taskId, taskStatus, onUpdate ->
                  val reg = taskMessagesRef(db, workspaceId, categoryId, taskId, taskStatus)
                      .addSnapshotListener { snap, err ->
                          if (err != null || snap == null) {
                              onUpdate(emptyList())
                              return@addSnapshotListener
                          }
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
                          onUpdate(updates)
                      }
                  ({ reg.remove() })
              },
  ```

  Leave `observeAllTasks`'s implementation (elsewhere in this same file) completely untouched.

- [ ] **Step 3: Wrap the three call sites in `TasksScreen.kt` with `DisposableEffect`**

  `androidx.compose.runtime.*` is already wildcard-imported in this file — `DisposableEffect` needs no new import.

  In `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/tasks/TasksScreen.kt`, the main `TasksScreen` composable currently has:

  ```kotlin
      // ── Kategori dinleyicisi ──────────────────────────────────────────────────
      LaunchedEffect(workspaceId, refreshKey) {
          repo.observeCategories(workspaceId) { cats: List<TaskCategory> ->
              categories = cats
              
              // Otomatik Uyuşmazlık Düzeltme: ID'si ismiyle eşleşmeyen kategorileri arka planda otomatik olarak yeni ID'ye göç ettir
              cats.forEach { cat ->
                  val expectedId = cat.name.trim().replace("/", "-")
                  if (cat.id != expectedId && expectedId.isNotBlank()) {
                      repo.renameCategory(workspaceId, cat.id, cat.name) { _, _ -> }
                  }
              }

              // İlk yüklemede seçili kategori yoksa ilkini otomatik seç
              if (selectedCategoryId == "all" && cats.isNotEmpty()) {
                  selectedCategoryId = cats.first().id
              }
          }
      }

      // ── Seçili kategorinin görev dinleyicisi ──────────────────────────────────
      LaunchedEffect(workspaceId, selectedCategoryId, refreshKey) {
          if (selectedCategoryId.isNotBlank() && selectedCategoryId != "all") {
              repo.observeTasks(workspaceId, selectedCategoryId) { list: List<Task> -> tasks = list }
          } else {
              tasks = emptyList()
          }
      }
  ```

  Change both to `DisposableEffect` (same keys, same bodies — `addSnapshotListener` registration is NOT a suspend call, so there is no coroutine-scope reason these needed to be `LaunchedEffect` in the first place; `DisposableEffect`'s block runs synchronously exactly like `LaunchedEffect`'s did here):

  ```kotlin
      // ── Kategori dinleyicisi ──────────────────────────────────────────────────
      DisposableEffect(workspaceId, refreshKey) {
          val dispose = repo.observeCategories(workspaceId) { cats: List<TaskCategory> ->
              categories = cats

              // Otomatik Uyuşmazlık Düzeltme: ID'si ismiyle eşleşmeyen kategorileri arka planda otomatik olarak yeni ID'ye göç ettir
              cats.forEach { cat ->
                  val expectedId = cat.name.trim().replace("/", "-")
                  if (cat.id != expectedId && expectedId.isNotBlank()) {
                      repo.renameCategory(workspaceId, cat.id, cat.name) { _, _ -> }
                  }
              }

              // İlk yüklemede seçili kategori yoksa ilkini otomatik seç
              if (selectedCategoryId == "all" && cats.isNotEmpty()) {
                  selectedCategoryId = cats.first().id
              }
          }
          onDispose { dispose() }
      }

      // ── Seçili kategorinin görev dinleyicisi ──────────────────────────────────
      DisposableEffect(workspaceId, selectedCategoryId, refreshKey) {
          if (selectedCategoryId.isNotBlank() && selectedCategoryId != "all") {
              val dispose = repo.observeTasks(workspaceId, selectedCategoryId) { list: List<Task> -> tasks = list }
              onDispose { dispose() }
          } else {
              tasks = emptyList()
              onDispose { }
          }
      }
  ```

  Note the `else` branch of the second effect: `DisposableEffect`'s block MUST call `onDispose { ... }` on every code path (unlike `LaunchedEffect`, which has no such requirement) — the `else { tasks = emptyList() }` branch needs its own `onDispose { }` (a no-op is correct here, since there is no listener to dispose when `selectedCategoryId` is blank/`"all"`).

  Leave the THIRD `LaunchedEffect` in this composable — `LaunchedEffect(workspaceId, refreshKey) { repo.observeAllTasks(workspaceId) { ... } }` — completely untouched; `observeAllTasks` is out of scope per this task's Interfaces note.

  Separately, inside `ProgressFeedDialog` (further down in the same file), currently:

  ```kotlin
      // Gerçek zamanlı güncellemeleri dinle. task.status da anahtar: görev Aktif↔Tamamlanan
      // arası taşınınca konuşma yeni konumdan (doğru koleksiyon) yeniden dinlenir.
      LaunchedEffect(task.id, task.status) {
          repo.observeProgressUpdates(workspaceId, categoryId, task.id, task.status) { list ->
              updates = list
          }
      }
  ```

  becomes:

  ```kotlin
      // Gerçek zamanlı güncellemeleri dinle. task.status da anahtar: görev Aktif↔Tamamlanan
      // arası taşınınca konuşma yeni konumdan (doğru koleksiyon) yeniden dinlenir.
      DisposableEffect(task.id, task.status) {
          val dispose = repo.observeProgressUpdates(workspaceId, categoryId, task.id, task.status) { list ->
              updates = list
          }
          onDispose { dispose() }
      }
  ```

- [ ] **Step 4: Build and self-review**

  Run: `./gradlew.bat :shared:compileAndroidMain`, `./gradlew.bat :shared:testAndroidHostTest`, `./gradlew.bat :androidApp:assembleDebug` — all BUILD SUCCESSFUL.

  Self-review checklist:
  - `observeCategories`, `observeTasks`, `observeProgressUpdates` are the ONLY three functions whose signature changed — confirm via `grep -n "repo.observeCategories\|repo.observeTasks(\|repo.observeProgressUpdates\|\.observeAllTasks("` in `TasksScreen.kt` that `observeAllTasks`'s call site is untouched (still `LaunchedEffect`, still no captured return value) and the other three are now `DisposableEffect` with a captured `dispose`/`onDispose { dispose() }`.
  - `observeTasks`'s Android implementation returns a SINGLE `() -> Unit` that removes BOTH the `activeReg` and `completedReg` listeners — a partial fix that only disposes one of the two would leave half the leak in place.
  - Every `DisposableEffect` block calls `onDispose { ... }` on every branch, including the `observeTasks` `else` branch (Compose will throw/crash at runtime if a `DisposableEffect` block exits without calling `onDispose` — this is not just a style preference, it's a hard runtime requirement).
  - The `TasksRepository` interface change (`-> Unit` to `-> () -> Unit`) is a breaking signature change to a `class TasksRepository(...)` constructor parameter — confirm (e.g. via `grep -rn "TasksRepository(" shared/src`) there is exactly one construction site (`rememberTasksRepository()`'s `androidMain` actual) and no other fake/test implementation of `TasksRepository` exists elsewhere in the repo that would also need updating (a compile failure would surface this regardless, but confirm explicitly and report what you found).

- [ ] **Step 5: Commit**

  ```bash
  git add shared/src/commonMain/kotlin/com/astrag/mobile/web/data/TasksRepository.kt shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/tasks/TasksScreen.kt
  git commit -m "Dispose task category, task-list, and chat Firestore listeners when their screen leaves composition"
  ```

---

## Final Review

After all 4 tasks are committed, do a whole-branch review of the full diff range (first commit of this plan through the last), covering:
- Task 1: every `tempFile` creation path also deletes it (success and both failure branches); the recursive subfolder call passes `context` through.
- Task 2: the Storage-cleanup reads happen before the Firestore batch delete, and none of the new code can call `onDone` (only `batch.commit()`'s listeners may).
- Task 3: every `onResult` call inside the background `Thread` routes through `mainHandler.post`.
- Task 4: `TasksRepository`'s breaking signature change (`-> Unit` to `-> () -> Unit`) has exactly one implementation site and no other callers were missed; every `DisposableEffect` introduced calls `onDispose` on every branch.
- Confirm no task expanded scope into the explicitly-out-of-scope items noted throughout this plan (ADIM 17/18/26 already-done items were not touched; `observeAllTasks` and other repositories' listeners were not touched).
