package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.domain.model.TaskAssignee
import com.astrag.mobile.web.domain.model.TaskCategory
import com.astrag.mobile.web.domain.model.ChecklistItem
import com.astrag.mobile.web.domain.model.ProgressUpdate
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.storage.FirebaseStorage
import android.net.Uri
import java.io.File
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream

// Firestore koleksiyon sabitleri
private const val SANTIYELER        = "Şantiyeler"
private const val GOREV_KATEGORILERI = "GörevKategorileri"
private const val PROJELER           = "Projeler"
private const val GOREVLER           = "Görevler"
private const val GOREV_KANITI       = "GörevKanıtı"
private const val AKTIF_GOVERLER     = "Aktif"
private const val TAMAMLANAN_GOVERLER = "Tamamlanan"
private const val MESAJLAR           = "Mesajlar"

/** Görevin durumuna göre doğru koleksiyonu (Aktif/Tamamlanan) seçip o görevin altındaki
 *  Mesajlar alt-koleksiyonuna referans verir: {kategori}/{Aktif|Tamamlanan}/{taskId}/Mesajlar. */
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
private fun taskToMap(task: Task, createdAtVal: Long): Map<String, Any?> {
    val checklistMaps = task.checklist.map { item ->
        mapOf("id" to item.id, "text" to item.text, "isDone" to item.isDone)
    }
    return mapOf(
        "id"               to task.id,
        "title"            to task.title,
        "categoryId"       to task.categoryId,
        "category"         to task.category,
        "description"      to task.description,
        "location"         to task.location,
        "assigneeEmail"    to task.assigneeEmail,
        "assigneeName"     to task.assigneeName,
        "priority"         to task.priority,
        "status"           to task.status,
        "deadline"         to task.deadline,
        "startedAt"        to task.startedAt,
        "completedAt"      to task.completedAt,
        "progressPercent"  to task.progressPercent,
        "checklist"        to checklistMaps,
        "isNumerical"      to task.isNumerical,
        "targetValue"      to task.targetValue,
        "currentValue"     to task.currentValue,
        "unit"             to task.unit,
        "note"             to task.note,
        "blockedReason"    to task.blockedReason,
        "evidencePhotoUrl" to task.evidencePhotoUrl,
        "creatorEmail"     to task.creatorEmail,
        "creatorName"      to task.creatorName,
        "creatorRole"      to task.creatorRole,
        "createdAt"        to createdAtVal,
        "resolvedByName"   to task.resolvedByName,
        "resolvedByEmail"  to task.resolvedByEmail,
        "resolvedAt"       to task.resolvedAt,
        "revisionNote"     to task.revisionNote,
        "lastMessageAt"      to task.lastMessageAt,
        "lastMessageByEmail" to task.lastMessageByEmail,
        "lastMessageByName"  to task.lastMessageByName,
        "lastMessageByRole"  to task.lastMessageByRole,
        "assignees"        to task.assignees.map { a ->
            mapOf(
                "email"            to a.email,
                "name"             to a.name,
                "contributedValue" to a.contributedValue,
                "note"             to a.note,
                "isActive"         to a.isActive
            )
        },
        // Firestore Rules düz liste üzerinde map alanı süzemediği için (assignees[i].email
        // gibi bir erişim yok), aktif atananların e-postalarını ayrıca düz bir dizi olarak
        // taşıyoruz — yalnız kural motoru için denormalize edilmiş bir alan; Task domain
        // modelinde karşılığı yok, assignees'in kendi okunma/yazılma biçimini değiştirmez.
        "activeAssigneeEmails" to task.assignees.filter { it.isActive }.map { it.email }
    )
}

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

        // ── Geriye Dönük Otomatik Veri Göçü (Görevler -> Aktif / Tamamlanan) ──
        db.collection(SANTIYELER).get().addOnSuccessListener { workspacesSnap ->
            workspacesSnap.documents.forEach { wsDoc ->
                val wsId = wsDoc.id
                db.collection(SANTIYELER).document(wsId).collection(GOREV_KATEGORILERI).get().addOnSuccessListener { catsSnap ->
                    catsSnap.documents.forEach { catDoc ->
                        val catId = catDoc.id
                        val oldCollRef = db.collection(SANTIYELER).document(wsId)
                            .collection(GOREV_KATEGORILERI).document(catId)
                            .collection(GOREVLER)
                        oldCollRef.get().addOnSuccessListener { tasksSnap ->
                            if (!tasksSnap.isEmpty) {
                                val batch = db.batch()
                                tasksSnap.documents.forEach { taskDoc ->
                                    val status = taskDoc.getString("status") ?: ""
                                    val targetColl = if (status == "completed") TAMAMLANAN_GOVERLER else AKTIF_GOVERLER
                                    val newDocRef = db.collection(SANTIYELER).document(wsId)
                                        .collection(GOREV_KATEGORILERI).document(catId)
                                        .collection(targetColl).document(taskDoc.id)
                                    batch.set(newDocRef, taskDoc.data ?: emptyMap<String, Any>())
                                    batch.delete(taskDoc.reference)
                                }
                                batch.commit()
                            }
                        }
                    }
                }
            }
        }

        TasksRepository(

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

            // ── Kategori ekle ───────────────────────────────────────────────
            addCategory = { workspaceId, name, onDone ->
                val catId = name.trim().replace("/", "-")
                val data = mapOf(
                    "id"        to catId,
                    "name"      to name.trim(),
                    "order"     to System.currentTimeMillis().toInt(),
                    "createdAt" to System.currentTimeMillis()
                )
                db.collection(SANTIYELER).document(workspaceId)
                    .collection(GOREV_KATEGORILERI).document(catId)
                    .set(data)
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },

            // ── Kategori sil ──────────────────────────────────────────────────
            deleteCategory = { workspaceId, categoryId, onDone ->
                db.collection(SANTIYELER).document(workspaceId)
                    .collection(GOREV_KATEGORILERI).document(categoryId)
                    .delete()
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },

            // ── Kategori VE tüm görevlerini sil (proje silme akışı bunu kullanır) ──
            deleteCategoryWithTasks = { workspaceId, categoryId, onDone ->
                deleteCategoryAndAllTasks(db, workspaceId, categoryId, onDone)
            },

            // ── Projeleri dinle (kategorilerden BAĞIMSIZ kalıcı kayıt) ──────────
            observeProjects = { workspaceId, onUpdate ->
                val reg = db.collection(SANTIYELER).document(workspaceId)
                    .collection(PROJELER)
                    .addSnapshotListener { snap, err ->
                        if (err != null || snap == null) { onUpdate(emptyList()); return@addSnapshotListener }
                        val projs = snap.documents.mapNotNull { doc ->
                            val id = doc.getString("id") ?: return@mapNotNull null
                            com.astrag.mobile.web.domain.model.Project(
                                id        = id,
                                name      = doc.getString("name") ?: "",
                                order     = doc.getLong("order")?.toInt() ?: 0,
                                createdAt = doc.getLong("createdAt") ?: 0L
                            )
                        }.sortedBy { it.order }
                        onUpdate(projs)
                    }
                ({ reg.remove() })
            },

            // ── Proje ekle ───────────────────────────────────────────────────
            addProject = { workspaceId, name, onDone ->
                val projId = name.trim().replace("/", "-")
                val data = mapOf(
                    "id"        to projId,
                    "name"      to name.trim(),
                    "order"     to System.currentTimeMillis().toInt(),
                    "createdAt" to System.currentTimeMillis()
                )
                db.collection(SANTIYELER).document(workspaceId)
                    .collection(PROJELER).document(projId)
                    .set(data)
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },

            // ── Proje sil (yalnız proje kaydı — kategori/görev silme ayrı çağrılır) ──
            deleteProject = { workspaceId, projectId, onDone ->
                db.collection(SANTIYELER).document(workspaceId)
                    .collection(PROJELER).document(projectId)
                    .delete()
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },

            // ── Proje yeniden adlandır ──────────────────────────────────────────
            renameProject = { workspaceId, projectId, newName, onDone ->
                val newProjectId = newName.trim().replace("/", "-")
                val oldRef = db.collection(SANTIYELER).document(workspaceId).collection(PROJELER).document(projectId)
                val newRef = db.collection(SANTIYELER).document(workspaceId).collection(PROJELER).document(newProjectId)

                if (newProjectId == projectId) {
                    // Yalnız isim düzeltmesi — doküman yoksa (eski/kategoriden türetilmiş proje) da
                    // merge ile oluşturur, .update() gibi "bulunamadı" hatası vermez.
                    oldRef.set(mapOf("id" to projectId, "name" to newName.trim()), com.google.firebase.firestore.SetOptions.merge())
                        .addOnSuccessListener { onDone(true, null) }
                        .addOnFailureListener { e -> onDone(false, e.message) }
                } else {
                    val data = mapOf(
                        "id"        to newProjectId,
                        "name"      to newName.trim(),
                        "order"     to System.currentTimeMillis().toInt(),
                        "createdAt" to System.currentTimeMillis()
                    )
                    val batch = db.batch()
                    batch.set(newRef, data)
                    batch.delete(oldRef)
                    batch.commit()
                        .addOnSuccessListener { onDone(true, null) }
                        .addOnFailureListener { e -> onDone(false, e.message) }
                }
            },

            // ── Kategori yeniden adlandır ──────────────────────────────────────────
            renameCategory = { workspaceId, categoryId, newName, onDone ->
                val newCategoryId = newName.trim().replace("/", "-")
                val oldCatRef = db.collection(SANTIYELER).document(workspaceId)
                    .collection(GOREV_KATEGORILERI).document(categoryId)
                val newCatRef = db.collection(SANTIYELER).document(workspaceId)
                    .collection(GOREV_KATEGORILERI).document(newCategoryId)

                if (newCategoryId == categoryId) {
                    // Sadece isim düzeltme (harf büyüklüğü vb.)
                    oldCatRef.update("name", newName.trim())
                        .addOnSuccessListener { onDone(true, null) }
                        .addOnFailureListener { e -> onDone(false, e.message) }
                } else {
                    // Kategori ID'si (ismi) değişti. Eski dokümanı ve tüm alt görevlerini yeni ID ile oluşturup eskilerini sileceğiz.
                    oldCatRef.get().addOnSuccessListener { catSnap ->
                        if (!catSnap.exists()) {
                            onDone(false, "Eski kategori bulunamadı")
                            return@addOnSuccessListener
                        }
                        
                        val catData = catSnap.data?.toMutableMap() ?: mutableMapOf()
                        catData["id"] = newCategoryId
                        catData["name"] = newName.trim()

                        // 1. Eski kategorinin Aktif görevlerini oku
                        oldCatRef.collection(AKTIF_GOVERLER).get().addOnSuccessListener { activeSnap ->
                            // 2. Eski kategorinin Tamamlanan görevlerini oku
                            oldCatRef.collection(TAMAMLANAN_GOVERLER).get().addOnSuccessListener { completedSnap ->
                                val batch = db.batch()

                                // Yeni kategoriyi oluştur
                                batch.set(newCatRef, catData)

                                // Aktif görevleri yeni kategori altına taşı
                                activeSnap.documents.forEach { doc ->
                                    val taskData = doc.data?.toMutableMap() ?: mutableMapOf()
                                    taskData["categoryId"] = newCategoryId
                                    taskData["category"] = newName.trim()

                                    val newTaskRef = newCatRef.collection(AKTIF_GOVERLER).document(doc.id)
                                    batch.set(newTaskRef, taskData)
                                    batch.delete(doc.reference)
                                }

                                // Tamamlanan görevleri yeni kategori altına taşı
                                completedSnap.documents.forEach { doc ->
                                    val taskData = doc.data?.toMutableMap() ?: mutableMapOf()
                                    taskData["categoryId"] = newCategoryId
                                    taskData["category"] = newName.trim()

                                    val newTaskRef = newCatRef.collection(TAMAMLANAN_GOVERLER).document(doc.id)
                                    batch.set(newTaskRef, taskData)
                                    batch.delete(doc.reference)
                                }

                                // 3. Eski kategori dökümanını sil
                                batch.delete(oldCatRef)

                                // İşlemi atomically çalıştır
                                batch.commit()
                                    .addOnSuccessListener { onDone(true, null) }
                                    .addOnFailureListener { e -> onDone(false, e.message) }
                            }.addOnFailureListener { e -> onDone(false, e.message) }
                        }.addOnFailureListener { e -> onDone(false, e.message) }
                    }.addOnFailureListener { e -> onDone(false, e.message) }
                }
            },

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

            // ── Tüm kategorilerin görevlerini birleşik dinle (Aktif + Tamamlanan) ──
            observeAllTasks = { workspaceId, onUpdate ->
                val tasksByCategory = HashMap<String, List<Task>>()
                val taskListeners   = HashMap<String, ListenerRegistration>()

                db.collection(SANTIYELER).document(workspaceId)
                    .collection(GOREV_KATEGORILERI)
                    .addSnapshotListener { catSnap, catErr ->
                        if (catErr != null || catSnap == null) return@addSnapshotListener

                        val currentCatIds = catSnap.documents
                            .mapNotNull { it.getString("id") }.toSet()

                        // Silinen kategorilerin aktif/tamamlanan dinleyicilerini kaldır
                        val removedKeys = taskListeners.keys.filter { key ->
                            val catId = key.substringBefore("_aktif").substringBefore("_completed")
                            catId !in currentCatIds
                        }
                        removedKeys.forEach { key ->
                            taskListeners.remove(key)?.remove()
                            tasksByCategory.remove(key)
                        }

                        if (currentCatIds.isEmpty()) {
                            onUpdate(emptyList())
                            return@addSnapshotListener
                        }

                        // Yeni kategoriler için aktif ve tamamlanan dinleyicileri ekle
                        currentCatIds.forEach { catId ->
                            val aktifKey = "${catId}_aktif"
                            val compKey  = "${catId}_completed"

                            if (!taskListeners.containsKey(aktifKey)) {
                                val reg = db.collection(SANTIYELER).document(workspaceId)
                                    .collection(GOREV_KATEGORILERI).document(catId)
                                    .collection(AKTIF_GOVERLER)
                                    .addSnapshotListener { snap, err ->
                                        tasksByCategory[aktifKey] =
                                            if (err == null && snap != null)
                                                snap.documents.mapNotNull { docToTask(it) }
                                            else emptyList()
                                        onUpdate(
                                            tasksByCategory.values.flatten()
                                                .sortedByDescending { it.createdAt }
                                        )
                                    }
                                taskListeners[aktifKey] = reg
                            }

                            if (!taskListeners.containsKey(compKey)) {
                                val reg = db.collection(SANTIYELER).document(workspaceId)
                                    .collection(GOREV_KATEGORILERI).document(catId)
                                    .collection(TAMAMLANAN_GOVERLER)
                                    .addSnapshotListener { snap, err ->
                                        tasksByCategory[compKey] =
                                            if (err == null && snap != null)
                                                snap.documents.mapNotNull { docToTask(it) }
                                            else emptyList()
                                        onUpdate(
                                            tasksByCategory.values.flatten()
                                                .sortedByDescending { it.createdAt }
                                        )
                                    }
                                taskListeners[compKey] = reg
                            }
                        }
                    }
            },

            // ── Görev kaydet (Duruma göre Aktif veya Tamamlanan koleksiyonuna yazar) ──
            saveTask = { workspaceId, categoryId, task, onDone ->
                val createdAtVal = if (task.createdAt == 0L) System.currentTimeMillis() else task.createdAt
                // Yeni görev: belge ID = başlık. Var olan görev: belge ID sabit kalır (değişmez).
                val docId = if (task.id.isBlank()) {
                    task.title.trim().replace("/", "-").ifBlank { "görev_${System.currentTimeMillis()}" }
                } else {
                    task.id  // Başlık değişse bile orijinal belge path korunur
                }
                val finalTask = task.copy(id = docId)
                val data = taskToMap(finalTask, createdAtVal)

                val refCat = db.collection(SANTIYELER).document(workspaceId)
                    .collection(GOREV_KATEGORILERI).document(categoryId)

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

                // docPath artık burada dondurulmuyor: görev, kuyruğa alma ile worker'ın gerçekten
                // çalışması arasında Aktif↔Tamamlanan taşınmış olabilir. Worker, hangi koleksiyonda
                // gerçekten var olduğunu çalışma anında kontrol edip oraya yazacak (bkz. TaskPhotoSyncWorker).
                val storagePath = "$SANTIYELER/$workspaceName/$GOREV_KANITI/$subfolder/$categoryId/$taskId.jpg"

                val syncData = androidx.work.workDataOf(
                    "localPath" to localPath,
                    "storagePath" to storagePath,
                    "workspaceId" to workspaceId,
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
                    .enqueueUniqueWork("task_photo_${categoryId}_${taskId}_$subfolder", androidx.work.ExistingWorkPolicy.REPLACE, workRequest)
            },

            deleteEvidencePhoto = { workspaceId, categoryId, taskId, subfolder, onDone ->
                val storage = FirebaseStorage.getInstance()
                val newRef = storage.reference
                    .child("$SANTIYELER/$workspaceId/$GOREV_KANITI/$subfolder/$categoryId/$taskId.jpg")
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
                                stamp       = doc.getString("stamp")       ?: "",
                                isPending   = doc.metadata.hasPendingWrites()
                            )
                        }.sortedBy { it.timestamp } // Composite index gereksinimini önlemek için yerelde sırala
                        onUpdate(updates)
                    }
                ({ reg.remove() })
            },

            // ── İlerleme Günlüğü: mesaj ekle ─────────────────────────────────────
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
                        messageErrorsMap.remove(update.id)
                        onDone(true, null)
                    }
                    .addOnFailureListener { e ->
                        messageErrorsMap[update.id] = e.message ?: "Gönderilemedi"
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

            newMessageId = { workspaceId, categoryId, taskId, taskStatus ->
                taskMessagesRef(db, workspaceId, categoryId, taskId, taskStatus).document().id
            },

            // ── İlerleme Günlüğü: tüm konuşmayı sil (yalnız yetkili — UI kontrol eder) ──
            clearTaskConversation = { workspaceId, categoryId, taskId, taskStatus, onDone ->
                val msgsRef = taskMessagesRef(db, workspaceId, categoryId, taskId, taskStatus)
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
            uploadProgressPhoto = { workspaceId, workspaceName, categoryId, taskId, taskStatus, messageId, localPath, onDone ->
                val file = File(localPath)
                if (!file.exists()) { onDone(null, "Dosya bulunamadı"); return@TasksRepository }

                onDone(localPath, null)

                // docPath artık burada dondurulmuyor — bkz. uploadEvidencePhoto'daki aynı gerekçe;
                // mesajın ait olduğu görev de kuyruklama ile çalışma arasında taşınmış olabilir.
                val fileName = "${System.currentTimeMillis()}.jpg"
                val storagePath = "$SANTIYELER/$workspaceName/$GOREV_KANITI/ilerlemeler/$categoryId/$taskId/$fileName"

                val syncData = androidx.work.workDataOf(
                    "localPath" to localPath,
                    "storagePath" to storagePath,
                    "workspaceId" to workspaceId,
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
                db.collection(SANTIYELER).document(workspaceId)
                    .collection(GOREV_KATEGORILERI).get()
                    .addOnSuccessListener { catsSnap ->
                        val catIds = catsSnap.documents.mapNotNull { it.getString("id") }
                        if (catIds.isEmpty()) { onDone(0, null); return@addOnSuccessListener }

                        val catsRemaining = java.util.concurrent.atomic.AtomicInteger(catIds.size)
                        val unassignedCount = java.util.concurrent.atomic.AtomicInteger(0)
                        fun catDone() { if (catsRemaining.decrementAndGet() <= 0) onDone(unassignedCount.get(), null) }

                        catIds.forEach { catId ->
                            db.collection(SANTIYELER).document(workspaceId)
                                .collection(GOREV_KATEGORILERI).document(catId)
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

                                    val tasksRemaining = java.util.concurrent.atomic.AtomicInteger(matching.size)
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
                    .addOnFailureListener { e -> onDone(0, e.message) }
            },

            taskErrors = taskErrorsMap,
            messageErrors = messageErrorsMap
        )
    }
}

// ── Yardımcı: Görev Aktif↔Tamamlanan taşınınca konuşma mesajlarını da taşı ──
// Kaynaktaki mesajları hedefe kopyalar, sonra kaynaktakileri siler. Kaynak boşsa no-op.
// (Görev başına mesaj sayısı 500'ün çok altında olduğundan tek batch yeterli.)
private fun migrateTaskMessages(
    db: FirebaseFirestore,
    catRef: com.google.firebase.firestore.DocumentReference,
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
    categoryId: String,
    onDone: (Boolean, String?) -> Unit
) {
    val refCat = db.collection(SANTIYELER).document(workspaceId)
        .collection(GOREV_KATEGORILERI).document(categoryId)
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

// ── Yardımcı: Bir görevin belirli koleksiyondaki (Aktif/Tamamlanan) Mesajlar'ını sil ──
private fun deleteTaskMessages(
    db: FirebaseFirestore,
    catRef: com.google.firebase.firestore.DocumentReference,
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
