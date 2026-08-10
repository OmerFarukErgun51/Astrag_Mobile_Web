package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.domain.model.TaskCategory
import com.astrag.mobile.web.domain.model.ChecklistItem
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
private const val GOREVLER           = "Görevler"
private const val GOREV_KANITI       = "GörevKanıtı"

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
        createdAt        = doc.getLong("createdAt")          ?: 0L,
        resolvedByName   = doc.getString("resolvedByName")   ?: "",
        resolvedByEmail  = doc.getString("resolvedByEmail")  ?: "",
        resolvedAt       = doc.getString("resolvedAt")       ?: ""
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
        "createdAt"        to createdAtVal,
        "resolvedByName"   to task.resolvedByName,
        "resolvedByEmail"  to task.resolvedByEmail,
        "resolvedAt"       to task.resolvedAt
    )
}

// ---------------------------------------------------------------------------
// rememberTasksRepository — Android gerçek implementasyonu
// ---------------------------------------------------------------------------
@Composable
actual fun rememberTasksRepository(): TasksRepository {
    val db = remember { FirebaseFirestore.getInstance() }

    return remember(db) {

        TasksRepository(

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

                        // Eski kategorinin görevlerini oku
                        oldCatRef.collection(GOREVLER).get().addOnSuccessListener { tasksSnap ->
                            val batch = db.batch()

                            // 1. Yeni kategoriyi oluştur
                            batch.set(newCatRef, catData)

                            // 2. Altındaki tüm görevleri yeni kategori altına kopyala ve eski görevleri sil
                            tasksSnap.documents.forEach { taskDoc ->
                                val taskData = taskDoc.data?.toMutableMap() ?: mutableMapOf()
                                taskData["categoryId"] = newCategoryId
                                taskData["category"] = newName.trim()

                                val newTaskRef = newCatRef.collection(GOREVLER).document(taskDoc.id)
                                batch.set(newTaskRef, taskData)
                                batch.delete(taskDoc.reference)
                            }

                            // 3. Eski kategori dökümanını sil
                            batch.delete(oldCatRef)

                            // İşlemi atomically çalıştır
                            batch.commit()
                                .addOnSuccessListener { onDone(true, null) }
                                .addOnFailureListener { e -> onDone(false, e.message) }
                        }.addOnFailureListener { e -> onDone(false, e.message) }
                    }.addOnFailureListener { e -> onDone(false, e.message) }
                }
            },

            // ── Seçili kategorinin görevlerini dinle ────────────────────────
            observeTasks = { workspaceId, categoryId, onUpdate ->
                db.collection(SANTIYELER).document(workspaceId)
                    .collection(GOREV_KATEGORILERI).document(categoryId)
                    .collection(GOREVLER)
                    .addSnapshotListener { snap, err ->
                        if (err != null || snap == null) { onUpdate(emptyList()); return@addSnapshotListener }
                        val list = snap.documents.mapNotNull { docToTask(it) }
                        onUpdate(list.sortedByDescending { it.createdAt })
                    }
            },

            // ── Tüm kategorilerin görevlerini birleşik dinle (bildirimler) ─
            observeAllTasks = { workspaceId, onUpdate ->
                val tasksByCategory = HashMap<String, List<Task>>()
                val taskListeners   = HashMap<String, ListenerRegistration>()

                db.collection(SANTIYELER).document(workspaceId)
                    .collection(GOREV_KATEGORILERI)
                    .addSnapshotListener { catSnap, catErr ->
                        if (catErr != null || catSnap == null) return@addSnapshotListener

                        val currentCatIds = catSnap.documents
                            .mapNotNull { it.getString("id") }.toSet()

                        // Silinen kategorilerin dinleyicilerini kaldır
                        val removed = taskListeners.keys - currentCatIds
                        removed.forEach { id ->
                            taskListeners.remove(id)?.remove()
                            tasksByCategory.remove(id)
                        }

                        if (currentCatIds.isEmpty()) {
                            onUpdate(emptyList())
                            return@addSnapshotListener
                        }

                        // Yeni kategoriler için dinleyici ekle
                        currentCatIds.forEach { catId ->
                            if (!taskListeners.containsKey(catId)) {
                                val reg = db.collection(SANTIYELER).document(workspaceId)
                                    .collection(GOREV_KATEGORILERI).document(catId)
                                    .collection(GOREVLER)
                                    .addSnapshotListener { snap, err ->
                                        tasksByCategory[catId] =
                                            if (err == null && snap != null)
                                                snap.documents.mapNotNull { docToTask(it) }
                                            else emptyList()
                                        onUpdate(
                                            tasksByCategory.values.flatten()
                                                .sortedByDescending { it.createdAt }
                                        )
                                    }
                                taskListeners[catId] = reg
                            }
                        }
                    }
            },

            saveTask = { workspaceId, categoryId, task, onDone ->
                val createdAtVal = if (task.createdAt == 0L) System.currentTimeMillis() else task.createdAt
                // Yeni görev için (ID'si boş gelmişse) kategori adı ile başlayan okunabilir doküman ID’si üret
                val docId = if (task.id.isBlank()) {
                    val cleanedTitle = task.title.trim().replace("/", "-")
                    if (cleanedTitle.isBlank()) "görev_${System.currentTimeMillis()}" else cleanedTitle
                } else task.id
                val finalTask = if (docId != task.id) task.copy(id = docId) else task
                val data = taskToMap(finalTask, createdAtVal)
                db.collection(SANTIYELER).document(workspaceId)
                    .collection(GOREV_KATEGORILERI).document(categoryId)
                    .collection(GOREVLER).document(docId)
                    .set(data)
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },

            // ── Görev sil (kategori kapsamlı) ──────────────────────────────
            deleteTask = { workspaceId, categoryId, taskId, onDone ->
                db.collection(SANTIYELER).document(workspaceId)
                    .collection(GOREV_KATEGORILERI).document(categoryId)
                    .collection(GOREVLER).document(taskId)
                    .delete()
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },

            // ── Kanıt fotoğrafı yükle ───────────────────────────────────────
            uploadEvidencePhoto = { workspaceId, categoryId, taskId, localPath, subfolder, onDone ->
                val file = File(localPath)
                if (!file.exists()) {
                    onDone(null, "Fotoğraf dosyası bulunamadı: $localPath")
                    return@TasksRepository
                }

                // Fotoğraf boyutunu sıkıştır (200-300 kb aralığına çekmek için)
                val compressedBytes = compressImageToBytes(localPath) ?: file.readBytes()
                val storageRef = FirebaseStorage.getInstance().reference
                    .child("$SANTIYELER/$workspaceId/$GOREV_KANITI/$subfolder/$categoryId/$taskId.jpg")

                storageRef.putBytes(compressedBytes)
                    .addOnSuccessListener {
                        storageRef.downloadUrl
                            .addOnSuccessListener { uri -> onDone(uri.toString(), null) }
                            .addOnFailureListener { e -> onDone(null, e.message) }
                    }
                    .addOnFailureListener { e -> onDone(null, e.message) }
            },

            // ── Kanıt fotoğrafı sil ──────────────────────────────────────────
            deleteEvidencePhoto = { workspaceId, categoryId, taskId, subfolder, onDone ->
                val storageRef = FirebaseStorage.getInstance().reference
                    .child("$SANTIYELER/$workspaceId/$GOREV_KANITI/$subfolder/$categoryId/$taskId.jpg")
                storageRef.delete()
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            }
        )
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
