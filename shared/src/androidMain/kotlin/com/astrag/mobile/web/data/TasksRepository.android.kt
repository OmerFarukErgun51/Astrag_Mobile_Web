package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.domain.model.TaskAssignee
import com.astrag.mobile.web.domain.model.TaskCategory
import com.astrag.mobile.web.domain.model.Project
import com.astrag.mobile.web.domain.model.ChecklistItem
import com.astrag.mobile.web.domain.model.ProgressUpdate
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.storage.FirebaseStorage
import java.io.File
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger

// Firestore koleksiyon sabitleri — gerçek iç içe klasör yapısı:
//   /Şantiyeler/{workspaceId}/GörevKategorileri/{projectId}                                   ← PROJE belgesi
//   /Şantiyeler/{workspaceId}/GörevKategorileri/{projectId}/Kategoriler/{categoryId}           ← kategori belgesi
//   /Şantiyeler/{workspaceId}/GörevKategorileri/{projectId}/Kategoriler/{categoryId}/Aktif|Tamamlanan/{taskId}
private const val SANTIYELER        = "Santiyeler"
private const val GOREV_KATEGORILERI = "GorevKategorileri"
private const val KATEGORILER        = "Kategoriler"
private const val GOREV_KANITI       = "GörevKanıtı"
private const val AKTIF_GOVERLER     = "Aktif"
private const val TAMAMLANAN_GOVERLER = "Tamamlanan"
private const val MESAJLAR           = "Mesajlar"

// ---------------------------------------------------------------------------
// Yardımcı: Firestore yol referansları
// ---------------------------------------------------------------------------

private fun projectRef(db: FirebaseFirestore, workspaceId: String, projectId: String): DocumentReference =
    db.collection(SANTIYELER).document(workspaceId).collection(GOREV_KATEGORILERI).document(projectId)

private fun categoryRef(db: FirebaseFirestore, workspaceId: String, projectId: String, categoryId: String): DocumentReference =
    projectRef(db, workspaceId, projectId).collection(KATEGORILER).document(categoryId)

/** Görevin durumuna göre doğru koleksiyondaki (Aktif/Tamamlanan) görev dokümanına referans verir. */
private fun taskDocRef(
    db: FirebaseFirestore,
    workspaceId: String,
    projectId: String,
    categoryId: String,
    taskId: String,
    taskStatus: String
): DocumentReference {
    val coll = if (taskStatus == "completed") TAMAMLANAN_GOVERLER else AKTIF_GOVERLER
    return categoryRef(db, workspaceId, projectId, categoryId).collection(coll).document(taskId)
}

/** Görevin durumuna göre doğru koleksiyonu (Aktif/Tamamlanan) seçip o görevin altındaki
 *  Mesajlar alt-koleksiyonuna referans verir. */
private fun taskMessagesRef(
    db: FirebaseFirestore,
    workspaceId: String,
    projectId: String,
    categoryId: String,
    taskId: String,
    taskStatus: String
): CollectionReference =
    taskDocRef(db, workspaceId, projectId, categoryId, taskId, taskStatus).collection(MESAJLAR)

// ---------------------------------------------------------------------------
// Yardımcı: Firestore doküman → Task
// ---------------------------------------------------------------------------
private fun docToTask(doc: DocumentSnapshot): Task? {
    val id = doc.getString("id") ?: return null
    val checklistRaw = doc.get("checklist") as? List<Map<String, Any>> ?: emptyList()
    val checklist = checklistRaw.mapNotNull { map ->
        val itemId   = map["id"]   as? String  ?: return@mapNotNull null
        val itemText = map["text"] as? String  ?: ""
        val itemDone = map["isDone"] as? Boolean ?: false
        ChecklistItem(id = itemId, text = itemText, isDone = itemDone)
    }
    return Task(
        id               = id,
        title            = doc.getString("title")            ?: "",
        projectId        = doc.getString("projectId")        ?: "",
        categoryId       = doc.getString("categoryId")       ?: "",
        category         = doc.getString("category")         ?: "",
        description      = doc.getString("description")      ?: "",
        location         = doc.getString("location")          ?: "",
        assigneeEmail    = doc.getString("assigneeEmail")    ?: "",
        assigneeName     = doc.getString("assigneeName")     ?: "",
        priority         = doc.getString("priority")         ?: "medium",
        status           = doc.getString("status")           ?: "pending",
        deadline         = doc.getString("deadline")         ?: "",
        startedAt        = doc.getString("startedAt")        ?: "",
        completedAt      = doc.getString("completedAt")      ?: "",
        progressPercent  = doc.getLong("progressPercent")?.toInt() ?: 0,
        checklist        = checklist,
        isNumerical      = doc.getBoolean("isNumerical")     ?: false,
        targetValue      = doc.getDouble("targetValue")      ?: 0.0,
        currentValue     = doc.getDouble("currentValue")     ?: 0.0,
        unit             = doc.getString("unit")             ?: "",
        note             = doc.getString("note")             ?: "",
        blockedReason    = doc.getString("blockedReason")    ?: "",
        evidencePhotoUrl = doc.getString("evidencePhotoUrl") ?: "",
        creatorEmail     = doc.getString("creatorEmail")     ?: "",
        creatorName      = doc.getString("creatorName")      ?: "",
        creatorRole      = doc.getString("creatorRole")      ?: "",
        createdAt        = doc.getLong("createdAt")          ?: 0L,
        resolvedByName   = doc.getString("resolvedByName")   ?: "",
        resolvedByEmail  = doc.getString("resolvedByEmail")  ?: "",
        resolvedAt       = doc.getString("resolvedAt")       ?: "",
        revisionNote     = doc.getString("revisionNote")     ?: "",
        lastMessageAt      = doc.getLong("lastMessageAt")        ?: 0L,
        lastMessageByEmail = doc.getString("lastMessageByEmail") ?: "",
        lastMessageByName  = doc.getString("lastMessageByName")  ?: "",
        lastMessageByRole  = doc.getString("lastMessageByRole")  ?: "",
        conversationEmails = (doc.get("conversationEmails") as? List<*>)?.filterIsInstance<String>().orEmpty(),
        isPending        = doc.metadata.hasPendingWrites(),
        assignees        = (doc.get("assignees") as? List<*>)?.mapNotNull { raw ->
            val m = raw as? Map<*, *> ?: return@mapNotNull null
            TaskAssignee(
                email            = m["email"]            as? String ?: "",
                name             = m["name"]             as? String ?: "",
                contributedValue = (m["contributedValue"] as? Number)?.toDouble() ?: 0.0,
                note             = m["note"]             as? String ?: "",
                isActive         = m["isActive"]         as? Boolean ?: true
            )
        } ?: emptyList()
    )
}

// ---------------------------------------------------------------------------
// Yardımcı: Task → Firestore haritası
// ---------------------------------------------------------------------------
private fun taskToMap(task: Task, createdAtVal: Long): Map<String, Any?> =
    taskFieldMap(task) + mapOf(
        "createdAt" to createdAtVal,
        "updatedBy" to currentEmail()
    )

private fun currentEmail(): String =
    FirebaseAuth.getInstance().currentUser?.email?.lowercase().orEmpty()

// ---------------------------------------------------------------------------
// rememberTasksRepository — Android gerçek implementasyonu
// ---------------------------------------------------------------------------
@Composable
actual fun rememberTasksRepository(): TasksRepository {
    val db = remember { FirebaseFirestore.getInstance() }
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext

    return remember(db, context) {
        val taskErrorsMap = androidx.compose.runtime.mutableStateMapOf<String, String>()
        val messageErrorsMap = androidx.compose.runtime.mutableStateMapOf<String, String>()

        TasksRepository(

            // ── Projeleri dinle (GörevKategorileri'nin ÜST seviye dokümanları) ───
            observeProjects = { workspaceId, onUpdate ->
                val reg = db.collection(SANTIYELER).document(workspaceId)
                    .collection(GOREV_KATEGORILERI)
                    .addSnapshotListener { snap, err ->
                        if (err != null || snap == null) { onUpdate(emptyList()); return@addSnapshotListener }
                        val projs = snap.documents.mapNotNull { doc ->
                            val id = doc.getString("id") ?: return@mapNotNull null
                            Project(
                                id        = id,
                                name      = doc.getString("name") ?: "",
                                order     = doc.getLong("order")?.toInt() ?: 0,
                                createdAt = doc.getLong("createdAt") ?: 0L
                            )
                        }.sortedWith(compareBy({ it.createdAt }, { it.name }))
                        onUpdate(projs)
                    }
                ({ reg.remove() })
            },

            // ── Proje ekle ───────────────────────────────────────────────────
            addProject = { workspaceId, name, onDone ->
                // Belge kimliği addan TÜRETİLMEZ: aynı/benzer adlı ya da yeniden adlandırılmış
                // bir projenin üzerine yazılmasın diye Firestore'un rastgele kimliği kullanılır.
                val ref = db.collection(SANTIYELER).document(workspaceId)
                    .collection(GOREV_KATEGORILERI).document()
                val now = System.currentTimeMillis()
                val data = mapOf(
                    "id"        to ref.id,
                    "name"      to name.trim(),
                    "order"     to now,
                    "createdAt" to now
                )
                ref.set(data)
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },

            // ── Proje sil (altındaki TÜM kategorileri ve görevlerini cascade siler) ──
            deleteProject = { workspaceId, projectId, onDone ->
                deleteProjectAndAll(db, workspaceId, projectId, onDone)
            },

            // ── Proje yeniden adlandır (ID SABİT kalır — yalnız name alanı güncellenir;
            //     kategoriler/görevler onun altında yaşadığı için ID değişse tüm alt
            //     ağacın yeniden ebeveynlenmesi gerekirdi, bkz. Şantiye'nin kendi deseni) ──
            renameProject = { workspaceId, projectId, newName, onDone ->
                projectRef(db, workspaceId, projectId).update("name", newName.trim())
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },

            // ── Kategorileri dinle (bir PROJENİN Kategoriler alt-koleksiyonu) ────
            observeCategories = { workspaceId, projectId, onUpdate ->
                val reg = projectRef(db, workspaceId, projectId).collection(KATEGORILER)
                    .addSnapshotListener { snap, err ->
                        if (err != null || snap == null) { onUpdate(emptyList()); return@addSnapshotListener }
                        val cats = snap.documents.mapNotNull { doc ->
                            val catId = doc.getString("id") ?: return@mapNotNull null
                            TaskCategory(
                                id        = catId,
                                projectId = projectId,
                                name      = doc.getString("name") ?: "",
                                order     = doc.getLong("order")?.toInt() ?: 0,
                                createdAt = doc.getLong("createdAt") ?: 0L
                            )
                        }.sortedWith(compareBy({ it.createdAt }, { it.name }))
                        onUpdate(cats)
                    }
                ({ reg.remove() })
            },

            // ── Kategori ekle ───────────────────────────────────────────────
            addCategory = { workspaceId, projectId, name, onDone ->
                // Proje ile aynı gerekçe: kimlik addan türetilmez.
                val ref = projectRef(db, workspaceId, projectId).collection(KATEGORILER).document()
                val now = System.currentTimeMillis()
                val data = mapOf(
                    "id"        to ref.id,
                    "name"      to name.trim(),
                    "order"     to now,
                    "createdAt" to now
                )
                ref.set(data)
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },

            // ── Kategori VE tüm görevlerini sil ─────────────────────────────
            deleteCategory = { workspaceId, projectId, categoryId, onDone ->
                deleteCategoryAndAllTasks(db, workspaceId, projectId, categoryId, onDone)
            },

            // ── Kategori yeniden adlandır (ID SABİT kalır — aynı gerekçe: altındaki
            //     Aktif/Tamamlanan görev alt-koleksiyonlarının yeniden ebeveynlenmesi
            //     gerekmesin diye artık yalnız name alanı güncellenir) ───────────
            renameCategory = { workspaceId, projectId, categoryId, newName, onDone ->
                categoryRef(db, workspaceId, projectId, categoryId).update("name", newName.trim())
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },

            // ── Seçili kategorinin görevlerini dinle (Aktif + Tamamlanan) ───────
            observeTasks = { workspaceId, projectId, categoryId, onUpdate ->
                val refCat = categoryRef(db, workspaceId, projectId, categoryId)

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

            // ── Tüm proje/kategorilerdeki görevleri birleşik dinle ──────────────
            observeAllTasks = { workspaceId, onUpdate ->
                observeAllTasksImpl(db, workspaceId, onUpdate)
            },

            // ── Görev kaydet (Duruma göre Aktif veya Tamamlanan koleksiyonuna yazar) ──
            saveTask = { workspaceId, projectId, categoryId, task, onDone ->
                val createdAtVal = if (task.createdAt == 0L) System.currentTimeMillis() else task.createdAt
                // Yeni görev: Firestore'un rastgele kimliği (başlıktan türetilirse aynı başlıklı
                // ikinci görev öncekinin üzerine yazar). Var olan görev: belge ID sabit kalır.
                val docId = task.id.ifBlank {
                    categoryRef(db, workspaceId, projectId, categoryId).collection(AKTIF_GOVERLER).document().id
                }
                val finalTask = task.copy(id = docId, projectId = projectId, categoryId = categoryId)
                val data = taskToMap(finalTask, createdAtVal)

                val refCat = categoryRef(db, workspaceId, projectId, categoryId)

                val targetColl = if (finalTask.status == "completed") TAMAMLANAN_GOVERLER else AKTIF_GOVERLER
                val sourceColl = if (finalTask.status == "completed") AKTIF_GOVERLER else TAMAMLANAN_GOVERLER

                val batch = db.batch()
                batch.set(refCat.collection(targetColl).document(docId), data)
                batch.delete(refCat.collection(sourceColl).document(docId))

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
            },

            // ── Görev sil (Hem Aktif hem Tamamlanan koleksiyonundan siler) ────────
            deleteTask = { workspaceId, projectId, categoryId, taskId, onDone ->
                val refCat = categoryRef(db, workspaceId, projectId, categoryId)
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
                    val taskDocRefLocal = refCat.collection(coll).document(taskId)
                    taskDocRefLocal.get().addOnSuccessListener { doc ->
                        if (doc.exists()) {
                            deleteStorageUrl(doc.getString("evidencePhotoUrl") ?: "")
                        }
                    }
                    taskDocRefLocal.collection(MESAJLAR).get().addOnSuccessListener { snap ->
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

            // ── Kanıt fotoğrafı yükle (offline-güvenli kuyruk) ─────────────────
            uploadEvidencePhoto = { workspaceId, workspaceName, projectId, categoryId, taskId, taskStatus, localPath, subfolder, onDone ->
                val file = File(localPath)
                if (!file.exists()) {
                    onDone(null, "Fotoğraf dosyası bulunamadı: $localPath")
                    return@TasksRepository
                }

                // UI'yı hemen bilgilendir — gerçek Storage URL'si arka planda gelecek ve
                // Firestore dinleyicisi (observeTasks) üzerinden otomatik güncellenecek.
                onDone(localPath, null)

                // docPath artık burada dondurulmuyor: görev, kuyruğa alma ile worker'ın gerçekten
                // çalışması arasında Aktif↔Tamamlanan taşınmış olabilir. Worker, hangi koleksiyonda
                // gerçekten var olduğunu çalışma anında kontrol edip oraya yazacak (bkz. TaskPhotoSyncWorker).
                val storagePath = "$SANTIYELER/$workspaceId/$GOREV_KANITI/$subfolder/$projectId/$categoryId/$taskId.jpg"

                val syncData = androidx.work.workDataOf(
                    "localPath" to localPath,
                    "storagePath" to storagePath,
                    "workspaceId" to workspaceId,
                    "projectId" to projectId,
                    "categoryId" to categoryId,
                    "taskId" to taskId,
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
                    .enqueueUniqueWork("task_photo_${projectId}_${categoryId}_${taskId}_$subfolder", androidx.work.ExistingWorkPolicy.REPLACE, workRequest)
            },

            deleteEvidencePhoto = { workspaceId, projectId, categoryId, taskId, subfolder, onDone ->
                val storage = FirebaseStorage.getInstance()
                val newRef = storage.reference
                    .child("$SANTIYELER/$workspaceId/$GOREV_KANITI/$subfolder/$projectId/$categoryId/$taskId.jpg")
                val oldRef = storage.reference
                    .child("$SANTIYELER/$workspaceId/$GOREV_KANITI/$categoryId/$taskId.jpg")

                newRef.delete().addOnCompleteListener { task1 ->
                    oldRef.delete().addOnCompleteListener { task2 ->
                        val success = task1.isSuccessful || task2.isSuccessful
                        val errorMsg = if (success) null else (task1.exception?.message ?: task2.exception?.message)
                        onDone(success, errorMsg)
                    }
                }
            },

            // ── İlerleme Günlüğü: gerçek zamanlı dinle ─────────────────────────────────
            // Konuşma, görevin BULUNDUĞU yerin içinde tutulur:
            //   Aktif/{taskId}/Mesajlar/{msgId}       (görev aktifken)
            //   Tamamlanan/{taskId}/Mesajlar/{msgId}  (görev tamamlanınca)
            // Görev tamamlanıp taşındığında saveTask, mesajları da yeni yere taşır.
            observeProgressUpdates = { workspaceId, projectId, categoryId, taskId, taskStatus, onUpdate ->
                val reg = taskMessagesRef(db, workspaceId, projectId, categoryId, taskId, taskStatus)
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
                                stamp       = doc.getString("stamp")       ?: "",
                                isPending   = doc.metadata.hasPendingWrites()
                            )
                        }.sortedBy { it.timestamp } // Composite index gereksinimini önlemek için yerelde sırala
                        onUpdate(updates)
                    }
                ({ reg.remove() })
            },

            // ── İlerleme Günlüğü: mesaj ekle ─────────────────────────────────────
            addProgressUpdate = { workspaceId, projectId, categoryId, taskId, taskStatus, update, senderRole, onDone ->
                val data = mapOf(
                    "authorEmail" to update.authorEmail,
                    "authorName"  to update.authorName,
                    "text"        to update.text,
                    "photoUrl"    to update.photoUrl,
                    "timestamp"   to update.timestamp,
                    "stamp"       to update.stamp
                )
                taskMessagesRef(db, workspaceId, projectId, categoryId, taskId, taskStatus).document(update.id)
                    .set(data)
                    .addOnSuccessListener {
                        messageErrorsMap.remove(update.id)
                        onDone(true, null)
                    }
                    .addOnFailureListener { e ->
                        messageErrorsMap[update.id] = e.message ?: "Gönderilemedi"
                        onDone(false, e.message)
                    }
                // Görev dokümanına son-mesaj özetini de yaz (best-effort, ana onDone'u bloke etmez —
                // aynı denormalize-index deseni Faz 2/3'te de kullanıldı).
                taskDocRef(db, workspaceId, projectId, categoryId, taskId, taskStatus).update(
                    mapOf(
                        "lastMessageAt" to update.timestamp,
                        "lastMessageByEmail" to update.authorEmail,
                        "lastMessageByName" to update.authorName,
                        "lastMessageByRole" to senderRole,
                        "conversationEmails" to FieldValue.arrayUnion(update.authorEmail.lowercase())
                    )
                )
            },

            newMessageId = { workspaceId, projectId, categoryId, taskId, taskStatus ->
                taskMessagesRef(db, workspaceId, projectId, categoryId, taskId, taskStatus).document().id
            },

            // ── İlerleme Günlüğü: tüm konuşmayı sil (yalnız yetkili — UI kontrol eder) ──
            clearTaskConversation = { workspaceId, projectId, categoryId, taskId, taskStatus, onDone ->
                val msgsRef = taskMessagesRef(db, workspaceId, projectId, categoryId, taskId, taskStatus)
                msgsRef.get()
                    .addOnSuccessListener { snap ->
                        if (snap.isEmpty) { onDone(true, null); return@addOnSuccessListener }
                        val batch = db.batch()
                        snap.documents.forEach { batch.delete(it.reference) }
                        batch.commit()
                            .addOnSuccessListener { onDone(true, null) }
                            .addOnFailureListener { e -> onDone(false, e.message) }
                    }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },

            // ── İlerleme fotoğrafı yükle (offline-güvenli kuyruk) ────────────────
            uploadProgressPhoto = { workspaceId, workspaceName, projectId, categoryId, taskId, taskStatus, messageId, localPath, onDone ->
                val file = File(localPath)
                if (!file.exists()) { onDone(null, "Dosya bulunamadı"); return@TasksRepository }

                onDone(localPath, null)

                // docPath artık burada dondurulmuyor — bkz. uploadEvidencePhoto'daki aynı gerekçe;
                // mesajın ait olduğu görev de kuyruklama ile çalışma arasında taşınmış olabilir.
                val fileName = "${System.currentTimeMillis()}.jpg"
                val storagePath = "$SANTIYELER/$workspaceId/$GOREV_KANITI/ilerlemeler/$projectId/$categoryId/$taskId/$fileName"

                val syncData = androidx.work.workDataOf(
                    "localPath" to localPath,
                    "storagePath" to storagePath,
                    "workspaceId" to workspaceId,
                    "projectId" to projectId,
                    "categoryId" to categoryId,
                    "taskId" to taskId,
                    "messageId" to messageId,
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

            unassignUserFromActiveTasks = { workspaceId, email, onDone ->
                unassignUserFromActiveTasksImpl(db, workspaceId, email, onDone)
            },

            taskErrors = taskErrorsMap,
            messageErrors = messageErrorsMap,

            // ── Görev güncelle: yalnız değişen alanlar ───────────────────────────
            updateTask = { workspaceId, projectId, categoryId, original, updated, onDone ->
                val done: (Boolean, String?) -> Unit = { ok, err ->
                    if (ok) taskErrorsMap.remove(original.id) else taskErrorsMap[original.id] = err ?: "Kaydedilemedi"
                    onDone(ok, err)
                }
                updateTaskImpl(db, workspaceId, projectId, categoryId, original, updated, done)
            }
        )
    }
}

// ── Yardımcı: var olan görevi kısmi güncelle ──────────────────────────────────
private fun taskCollection(status: String): String =
    if (status == "completed") TAMAMLANAN_GOVERLER else AKTIF_GOVERLER

private fun updateTaskImpl(
    db: FirebaseFirestore,
    workspaceId: String,
    projectId: String,
    categoryId: String,
    original: Task,
    updated: Task,
    onDone: (Boolean, String?) -> Unit
) {
    val changes = changedTaskFields(original, updated)
    if (changes.isEmpty()) { onDone(true, null); return }
    val refCat = categoryRef(db, workspaceId, projectId, categoryId)
    val fromColl = taskCollection(original.status)
    val toColl = taskCollection(updated.status)
    if (fromColl != toColl) {
        moveTask(db, refCat, original.id, fromColl, toColl, changes + ("updatedBy" to currentEmail()), onDone)
        return
    }

    val docRef = refCat.collection(toColl).document(original.id)
    val plainUpdate = {
        docRef.update(changes + ("updatedBy" to currentEmail()))
            .addOnSuccessListener { onDone(true, null) }
            .addOnFailureListener { e -> onDone(false, e.message) }
    }
    val touchesContribution = "assignees" in changes || "currentValue" in changes
    if (!touchesContribution) { plainUpdate(); return }

    // Katkı değişikliği: sunucudaki güncel listeye yalnız FARK eklenir ki aynı anda ilerleme
    // giren iki kişinin kaydı birbirini silmesin. İşlem ağ ister; çevrimdışıysa düz güncellemeye düşer.
    db.runTransaction { tx ->
        val snap = tx.get(docRef)
        val server = docToTask(snap) ?: throw IllegalStateException("Görev bulunamadı")
        val merged = mergeContribution(server, original, updated)
        val finalChanges = changes.toMutableMap()
        finalChanges["assignees"] = assigneeMaps(merged.assignees)
        finalChanges["activeAssigneeEmails"] = merged.assignees.filter { it.isActive }.map { it.email }
        finalChanges["currentValue"] = merged.currentValue
        finalChanges["status"] = merged.status
        finalChanges["updatedBy"] = currentEmail()
        tx.update(docRef, finalChanges)
        null
    }
        .addOnSuccessListener { onDone(true, null) }
        .addOnFailureListener { plainUpdate() }
}

// ── Yardımcı: görevi sohbetiyle birlikte Aktif↔Tamamlanan arasında taşı ──────
// Görev belgesi ve mesajlar AYNI batch'te taşınır: arada bağlantı koparsa ya hepsi taşınır ya
// hiçbiri (eskiden mesajlar sonradan ayrı taşındığı için sohbet boş görünüp sahipsiz kalabiliyordu).
// Batch sınırı 500 işlem; 240'tan fazla mesajı olan görevde kalan mesajlar ek batch'lerle taşınır.
private fun moveTask(
    db: FirebaseFirestore,
    refCat: DocumentReference,
    taskId: String,
    fromColl: String,
    toColl: String,
    changes: Map<String, Any?>,
    onDone: (Boolean, String?) -> Unit
) {
    val source = refCat.collection(fromColl).document(taskId)
    val target = refCat.collection(toColl).document(taskId)
    source.get().addOnSuccessListener { snap ->
        val data = snap.data
        if (data == null) { onDone(false, "Görev bulunamadı"); return@addOnSuccessListener }
        source.collection(MESAJLAR).get().addOnSuccessListener { msgs ->
            val firstBatchMessages = msgs.documents.take(240)
            val rest = msgs.documents.drop(240)
            val batch = db.batch()
            batch.set(target, data + changes)
            batch.delete(source)
            firstBatchMessages.forEach { m ->
                batch.set(target.collection(MESAJLAR).document(m.id), m.data ?: emptyMap<String, Any>())
                batch.delete(m.reference)
            }
            batch.commit()
                .addOnSuccessListener {
                    rest.chunked(240).forEach { chunk ->
                        val extra = db.batch()
                        chunk.forEach { m ->
                            extra.set(target.collection(MESAJLAR).document(m.id), m.data ?: emptyMap<String, Any>())
                            extra.delete(m.reference)
                        }
                        extra.commit()
                    }
                    onDone(true, null)
                }
                .addOnFailureListener { e -> onDone(false, e.message) }
        }.addOnFailureListener { e -> onDone(false, e.message) }
    }.addOnFailureListener { e -> onDone(false, e.message) }
}

// ── Yardımcı: Görev Aktif↔Tamamlanan taşınınca konuşma mesajlarını da taşı ──
// Kaynaktaki mesajları hedefe kopyalar, sonra kaynaktakileri siler. Kaynak boşsa no-op.
// (Görev başına mesaj sayısı 500'ün çok altında olduğundan tek batch yeterli.)
private fun migrateTaskMessages(
    db: FirebaseFirestore,
    catRef: DocumentReference,
    sourceColl: String,
    targetColl: String,
    taskId: String
) {
    if (sourceColl == targetColl) return
    val sourceMsgs = catRef.collection(sourceColl).document(taskId).collection(MESAJLAR)
    val targetTaskDoc = catRef.collection(targetColl).document(taskId)
    sourceMsgs.get().addOnSuccessListener { snap ->
        if (snap.isEmpty) return@addOnSuccessListener
        val batch = db.batch()
        snap.documents.forEach { d ->
            batch.set(targetTaskDoc.collection(MESAJLAR).document(d.id), d.data ?: emptyMap<String, Any>())
            batch.delete(d.reference)
        }
        batch.commit()
    }
}

// ── Yardımcı: Bir kategoriyi VE altındaki (Aktif+Tamamlanan) tüm görevlerini, kanıt/sohbet
// fotoğrafları dahil kalıcı olarak siler. Storage temizliği best-effort'tur (Firestore silme
// işlemini bekletmez) — deleteTask'taki aynı desen, tek görev yerine kategorinin TÜM görevleri için. ──
private fun deleteCategoryAndAllTasks(
    db: FirebaseFirestore,
    workspaceId: String,
    projectId: String,
    categoryId: String,
    onDone: (Boolean, String?) -> Unit
) {
    val refCat = categoryRef(db, workspaceId, projectId, categoryId)
    val storage = FirebaseStorage.getInstance()

    fun deleteStorageUrl(url: String) {
        if (url.isBlank()) return
        try {
            storage.getReferenceFromUrl(url).delete()
        } catch (e: Exception) {
            // Görmezden gel — url biçimi bozuksa bile silme akışı devam etsin
        }
    }

    refCat.collection(AKTIF_GOVERLER).get().addOnSuccessListener { activeSnap ->
        refCat.collection(TAMAMLANAN_GOVERLER).get().addOnSuccessListener { completedSnap ->
            val allTaskDocs = activeSnap.documents + completedSnap.documents

            // Storage'daki kanıt fotoğrafları ve sohbet mesajlarındaki fotoğraflar — best-effort.
            allTaskDocs.forEach { doc ->
                deleteStorageUrl(doc.getString("evidencePhotoUrl") ?: "")
                doc.reference.collection(MESAJLAR).get().addOnSuccessListener { msgsSnap ->
                    if (msgsSnap.isEmpty) return@addOnSuccessListener
                    msgsSnap.documents.forEach { msgDoc -> deleteStorageUrl(msgDoc.getString("photoUrl") ?: "") }
                    val msgBatch = db.batch()
                    msgsSnap.documents.forEach { msgBatch.delete(it.reference) }
                    msgBatch.commit()
                }
            }

            val batch = db.batch()
            allTaskDocs.forEach { batch.delete(it.reference) }
            batch.delete(refCat)
            batch.commit()
                .addOnSuccessListener { onDone(true, null) }
                .addOnFailureListener { e -> onDone(false, e.message) }
        }.addOnFailureListener { e -> onDone(false, e.message) }
    }.addOnFailureListener { e -> onDone(false, e.message) }
}

// ── Yardımcı: Bir projeyi VE altındaki TÜM kategorileri/görevlerini kalıcı olarak siler. ──
private fun deleteProjectAndAll(
    db: FirebaseFirestore,
    workspaceId: String,
    projectId: String,
    onDone: (Boolean, String?) -> Unit
) {
    val projRef = projectRef(db, workspaceId, projectId)
    projRef.collection(KATEGORILER).get().addOnSuccessListener { catsSnap ->
        val catIds = catsSnap.documents.mapNotNull { it.getString("id") ?: it.id.ifBlank { null } }
        if (catIds.isEmpty()) {
            projRef.delete()
                .addOnSuccessListener { onDone(true, null) }
                .addOnFailureListener { e -> onDone(false, e.message) }
            return@addOnSuccessListener
        }

        var remaining = catIds.size
        var anyFailed = false
        catIds.forEach { catId ->
            deleteCategoryAndAllTasks(db, workspaceId, projectId, catId) { ok, _ ->
                if (!ok) anyFailed = true
                remaining--
                if (remaining <= 0) {
                    projRef.delete()
                        .addOnSuccessListener { onDone(!anyFailed, if (anyFailed) "Bazı kategoriler silinemedi" else null) }
                        .addOnFailureListener { e -> onDone(false, e.message) }
                }
            }
        }
    }.addOnFailureListener { e -> onDone(false, e.message) }
}

// ── Yardımcı: Bir görevin belirli koleksiyondaki (Aktif/Tamamlanan) Mesajlar'ını sil ──
private fun deleteTaskMessages(
    db: FirebaseFirestore,
    catRef: DocumentReference,
    coll: String,
    taskId: String
) {
    val msgsRef = catRef.collection(coll).document(taskId).collection(MESAJLAR)
    msgsRef.get()
        .addOnSuccessListener { snap ->
            if (snap.isEmpty) return@addOnSuccessListener
            val batch = db.batch()
            snap.documents.forEach { batch.delete(it.reference) }
            batch.commit()
        }
}

// ── Yardımcı: TÜM proje/kategorilerdeki görevleri birleşik dinler ────────────
// Firestore üst dokümanı silinince alt-koleksiyonu otomatik silmediği/collectionGroup
// bu projede hiç kullanılmadığı için, mevcut projeler/kategoriler değiştikçe iç içe
// dinleyicileri dinamik olarak kurup söken üç seviyeli bir yönetim burada tutulur.
private fun observeAllTasksImpl(db: FirebaseFirestore, workspaceId: String, onUpdate: (List<Task>) -> Unit) {
    val tasksByKey = HashMap<String, List<Task>>()
    val taskListeners = HashMap<String, ListenerRegistration>()
    val catListenersByProject = HashMap<String, ListenerRegistration>()
    val categoryIdsByProject = HashMap<String, Set<String>>()

    fun emitAll() {
        onUpdate(tasksByKey.values.flatten().sortedByDescending { it.createdAt })
    }

    fun stopTasksForCategory(projectId: String, categoryId: String) {
        val aktifKey = "$projectId/$categoryId/aktif"
        val compKey = "$projectId/$categoryId/completed"
        taskListeners.remove(aktifKey)?.remove()
        taskListeners.remove(compKey)?.remove()
        tasksByKey.remove(aktifKey)
        tasksByKey.remove(compKey)
    }

    fun listenTasksForCategory(projectId: String, categoryId: String) {
        val aktifKey = "$projectId/$categoryId/aktif"
        val compKey = "$projectId/$categoryId/completed"
        val catRef = categoryRef(db, workspaceId, projectId, categoryId)

        if (!taskListeners.containsKey(aktifKey)) {
            taskListeners[aktifKey] = catRef.collection(AKTIF_GOVERLER).addSnapshotListener { snap, err ->
                tasksByKey[aktifKey] = if (err == null && snap != null) snap.documents.mapNotNull { docToTask(it) } else emptyList()
                emitAll()
            }
        }
        if (!taskListeners.containsKey(compKey)) {
            taskListeners[compKey] = catRef.collection(TAMAMLANAN_GOVERLER).addSnapshotListener { snap, err ->
                tasksByKey[compKey] = if (err == null && snap != null) snap.documents.mapNotNull { docToTask(it) } else emptyList()
                emitAll()
            }
        }
    }

    fun stopCategoriesForProject(projectId: String) {
        catListenersByProject.remove(projectId)?.remove()
        val catIds = categoryIdsByProject.remove(projectId) ?: emptySet()
        catIds.forEach { catId -> stopTasksForCategory(projectId, catId) }
    }

    fun listenCategoriesForProject(projectId: String) {
        if (catListenersByProject.containsKey(projectId)) return
        val reg = projectRef(db, workspaceId, projectId).collection(KATEGORILER)
            .addSnapshotListener { catSnap, catErr ->
                if (catErr != null || catSnap == null) return@addSnapshotListener
                val currentCatIds = catSnap.documents.mapNotNull { it.getString("id") }.toSet()
                val previousCatIds = categoryIdsByProject[projectId] ?: emptySet()
                (previousCatIds - currentCatIds).forEach { removed -> stopTasksForCategory(projectId, removed) }
                currentCatIds.forEach { catId -> listenTasksForCategory(projectId, catId) }
                categoryIdsByProject[projectId] = currentCatIds
            }
        catListenersByProject[projectId] = reg
    }

    var knownProjectIds = setOf<String>()
    db.collection(SANTIYELER).document(workspaceId).collection(GOREV_KATEGORILERI)
        .addSnapshotListener { projSnap, projErr ->
            if (projErr != null || projSnap == null) return@addSnapshotListener
            val currentProjectIds = projSnap.documents.mapNotNull { it.getString("id") }.toSet()
            (knownProjectIds - currentProjectIds).forEach { removed -> stopCategoriesForProject(removed) }
            currentProjectIds.forEach { projId -> listenCategoriesForProject(projId) }
            knownProjectIds = currentProjectIds
        }
}

// ── Yardımcı: bir kullanıcıyı TÜM proje/kategorilerdeki aktif görevlerden çıkarır ────
private fun unassignUserFromActiveTasksImpl(
    db: FirebaseFirestore,
    workspaceId: String,
    email: String,
    onDone: (Int, String?) -> Unit
) {
    db.collection(SANTIYELER).document(workspaceId).collection(GOREV_KATEGORILERI).get()
        .addOnSuccessListener { projSnap ->
            val projectIds = projSnap.documents.mapNotNull { it.getString("id") }
            if (projectIds.isEmpty()) { onDone(0, null); return@addOnSuccessListener }

            val projectsRemaining = AtomicInteger(projectIds.size)
            val unassignedCount = AtomicInteger(0)
            fun projectDone() { if (projectsRemaining.decrementAndGet() <= 0) onDone(unassignedCount.get(), null) }

            projectIds.forEach { projectId ->
                projectRef(db, workspaceId, projectId).collection(KATEGORILER).get()
                    .addOnSuccessListener { catsSnap ->
                        val catIds = catsSnap.documents.mapNotNull { it.getString("id") }
                        if (catIds.isEmpty()) { projectDone(); return@addOnSuccessListener }

                        val catsRemaining = AtomicInteger(catIds.size)
                        fun catDone() { if (catsRemaining.decrementAndGet() <= 0) projectDone() }

                        catIds.forEach { catId ->
                            categoryRef(db, workspaceId, projectId, catId)
                                .collection(AKTIF_GOVERLER)
                                .get()
                                .addOnSuccessListener { tasksSnap ->
                                    val matching = tasksSnap.documents.filter { doc ->
                                        val assigneeEmail = doc.getString("assigneeEmail") ?: ""
                                        val assignees = (doc.get("assignees") as? List<*>)
                                            ?.mapNotNull { it as? Map<*, *> } ?: emptyList()
                                        assigneeEmail.equals(email, ignoreCase = true) ||
                                            assignees.any { (it["email"] as? String)?.equals(email, ignoreCase = true) == true }
                                    }
                                    if (matching.isEmpty()) { catDone(); return@addOnSuccessListener }

                                    val tasksRemaining = AtomicInteger(matching.size)
                                    matching.forEach { doc ->
                                        val assigneeEmail = doc.getString("assigneeEmail") ?: ""
                                        val isLegacyMatch = assigneeEmail.equals(email, ignoreCase = true)
                                        val assignees = (doc.get("assignees") as? List<*>)
                                            ?.mapNotNull { it as? Map<*, *> } ?: emptyList()
                                        val remainingAssignees = assignees.filterNot {
                                            (it["email"] as? String)?.equals(email, ignoreCase = true) == true
                                        }
                                        val updates = mutableMapOf<String, Any>()
                                        if (isLegacyMatch) {
                                            updates["assigneeEmail"] = ""
                                            updates["assigneeName"] = ""
                                        }
                                        if (assignees.size != remainingAssignees.size) {
                                            updates["assignees"] = remainingAssignees
                                        }
                                        // Kural, atanan yetkisini bu düz listeden okur; güncellenmezse
                                        // şantiyeden çıkarılan kişi göreve yazmaya devam edebilir.
                                        updates["activeAssigneeEmails"] = remainingAssignees
                                            .filter { it["isActive"] as? Boolean ?: true }
                                            .mapNotNull { it["email"] as? String }
                                        // Kimse kalmadıysa görev "bekliyor" durumuna düşer; başka atanan
                                        // kaldıysa (çoklu atamada) durum değişmez, göreve devam edilir.
                                        val stillHasSomeoneElse = (!isLegacyMatch && assigneeEmail.isNotBlank()) || remainingAssignees.isNotEmpty()
                                        if (!stillHasSomeoneElse) {
                                            updates["status"] = "pending"
                                        }
                                        doc.reference.update(updates)
                                            .addOnCompleteListener {
                                                unassignedCount.incrementAndGet()
                                                if (tasksRemaining.decrementAndGet() <= 0) catDone()
                                            }
                                    }
                                }
                                .addOnFailureListener { catDone() }
                        }
                    }
                    .addOnFailureListener { projectDone() }
            }
        }
        .addOnFailureListener { e -> onDone(0, e.message) }
}

// ── Yardımcı: Görev Kanıtı Resmini Sıkıştır ──────────────────────────────────
private fun compressImageToBytes(filePath: String): ByteArray? {
    return try {
        val file = File(filePath)
        if (!file.exists()) return null

        // 1. Orijinal boyutları öğren
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(filePath, options)

        val maxDim = 1200 // Maksimum genişlik veya yükseklik (görev kanıtı için oldukça yeterli)
        var sampleSize = 1
        if (options.outHeight > maxDim || options.outWidth > maxDim) {
            val halfHeight = options.outHeight / 2
            val halfWidth = options.outWidth / 2
            while ((halfHeight / sampleSize) >= maxDim && (halfWidth / sampleSize) >= maxDim) {
                sampleSize *= 2
            }
        }

        // 2. Örneklenmiş boyutta deşifre et
        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = BitmapFactory.decodeFile(filePath, decodeOptions) ?: return null

        // 3. EXIF yönünü düzelt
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

        // 4. JPEG formatında %70 kalitede sıkıştır
        val out = ByteArrayOutputStream()
        rotatedBitmap.compress(Bitmap.CompressFormat.JPEG, 70, out)
        rotatedBitmap.recycle()
        out.toByteArray()
    } catch (e: Exception) {
        null
    }
}
