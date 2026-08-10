package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.domain.model.Workspace
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageReference
import java.util.concurrent.atomic.AtomicInteger

private const val WORKSPACES = "Şantiyeler"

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
        createdAt = createdAtMillis
    )
}

@Composable
actual fun rememberWorkspaceRepository(): WorkspaceRepository {
    val db = remember { FirebaseFirestore.getInstance() }

    return remember {
        WorkspaceRepository(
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
                        onDone(Workspace(docId, displayName, inviteCode, creatorEmail, System.currentTimeMillis()), null)
                    }
                    .addOnFailureListener { e ->
                        onDone(null, e.message)
                    }
            },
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
            getWorkspaceById = { id, onResult ->
                db.collection(WORKSPACES).document(id)
                    .get()
                    .addOnSuccessListener { doc ->
                        if (doc.exists()) {
                            onResult(docToWorkspace(doc), null)
                        } else {
                            onResult(null, null)
                        }
                    }
                    .addOnFailureListener { e ->
                        onResult(null, e.message)
                    }
            },
            observeWorkspaces = { onUpdate ->
                db.collection(WORKSPACES)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null || snapshot == null) return@addSnapshotListener
                        val list = snapshot.documents.mapNotNull { docToWorkspace(it) }
                        onUpdate(list)
                    }
            },
            deleteWorkspace = { id, name, onDone ->
                // Storage klasörü isim tabanlı (Şantiyeler/{name}/), belge ID’si değil.
                deleteWorkspaceStorage(name) {
                    deleteWorkspaceFirestore(db, id) {
                        db.collection(WORKSPACES).document(id)
                            .delete()
                            .addOnSuccessListener { onDone(true, "") }
                            .addOnFailureListener { e -> onDone(false, e.message ?: "Bilinmeyen hata") }
                    }
                }
            },
            updateWorkspace = { id, name, inviteCode, onDone ->
                val newName = name.trim()
                // Sadece alan güncelle — doküman path'i hiç değişmez.
                db.collection(WORKSPACES).document(id).get()
                    .addOnSuccessListener { doc ->
                        val oldStorageName = doc.getString("name")?.trim() ?: id
                        // Storage klasörünü eski isimden yeni isme taşı (name bazı).
                        val migrateStorage = oldStorageName != newName
                        val updateFields = mapOf("name" to newName, "inviteCode" to inviteCode.trim())

                        if (migrateStorage) {
                            migrateStorageFolder(oldStorageName, newName) {
                                db.collection(WORKSPACES).document(id)
                                    .update(updateFields)
                                    .addOnSuccessListener { onDone(true, null) }
                                    .addOnFailureListener { e -> onDone(false, e.message) }
                            }
                        } else {
                            db.collection(WORKSPACES).document(id)
                                .update(updateFields)
                                .addOnSuccessListener { onDone(true, null) }
                                .addOnFailureListener { e -> onDone(false, e.message) }
                        }
                    }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            }
        )
    }
}

// ─── Firebase Storage: şantiyeye ait tüm dosyaları sil ───────────────────────

private fun deleteWorkspaceStorage(workspaceName: String, onComplete: () -> Unit) {
    val ref = FirebaseStorage.getInstance().reference.child("Şantiyeler/$workspaceName")
    deleteStorageRef(ref) { onComplete() }
}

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

// ─── Firestore: şantiye alt koleksiyonlarını yeni belgeye kopyala ────────────

private fun copyWorkspaceSubcollections(
    db: FirebaseFirestore,
    oldId: String,
    newId: String,
    onComplete: () -> Unit
) {
    val flatCollections = listOf("ilerlemeler", "CanlıAkış", "İzinler", "Kullanıcılar")
    var pending = flatCollections.size + 2  // +2 → GörevKategorileri, Fişler
    fun checkDone() { if (--pending <= 0) onComplete() }

    for (colName in flatCollections) {
        copyFlatCollection(db, oldId, newId, colName) { checkDone() }
    }
    copyGorevKategorileri(db, oldId, newId) { checkDone() }
    copyFisler(db, oldId, newId) { checkDone() }
}

private fun copyFlatCollection(
    db: FirebaseFirestore,
    oldId: String,
    newId: String,
    collectionName: String,
    onComplete: () -> Unit
) {
    db.collection(WORKSPACES).document(oldId).collection(collectionName)
        .get()
        .addOnSuccessListener { snap ->
            if (snap.isEmpty) { onComplete(); return@addOnSuccessListener }
            val batch = db.batch()
            snap.documents.forEach { doc ->
                val newRef = db.collection(WORKSPACES).document(newId)
                    .collection(collectionName).document(doc.id)
                batch.set(newRef, doc.data ?: emptyMap<String, Any>())
            }
            batch.commit().addOnCompleteListener { onComplete() }
        }
        .addOnFailureListener { onComplete() }
}

private fun copyGorevKategorileri(
    db: FirebaseFirestore,
    oldId: String,
    newId: String,
    onComplete: () -> Unit
) {
    db.collection(WORKSPACES).document(oldId).collection("GörevKategorileri")
        .get()
        .addOnSuccessListener { catSnap ->
            if (catSnap.isEmpty) { onComplete(); return@addOnSuccessListener }

            val subNames = listOf("Aktif", "Tamamlanan")
            // Her kategori: 1 doc + her sub 1 batch = (1 + subNames.size) işlem
            val totalJobs = catSnap.documents.size * (1 + subNames.size)
            val done = AtomicInteger(0)
            fun subDone() { if (done.incrementAndGet() >= totalJobs) onComplete() }

            for (catDoc in catSnap.documents) {
                val newCatRef = db.collection(WORKSPACES).document(newId)
                    .collection("GörevKategorileri").document(catDoc.id)
                // Kategori belgesini kopyala
                newCatRef.set(catDoc.data ?: emptyMap<String, Any>())
                    .addOnCompleteListener { subDone() }
                // Alt koleksiyonları (Aktif/Tamamlanan) kopyala
                for (sub in subNames) {
                    catDoc.reference.collection(sub).get()
                        .addOnSuccessListener { subSnap ->
                            if (subSnap.isEmpty) { subDone(); return@addOnSuccessListener }
                            val batch = db.batch()
                            subSnap.documents.forEach { taskDoc ->
                                batch.set(newCatRef.collection(sub).document(taskDoc.id),
                                    taskDoc.data ?: emptyMap<String, Any>())
                            }
                            batch.commit().addOnCompleteListener { subDone() }
                        }
                        .addOnFailureListener { subDone() }
                }
            }
        }
        .addOnFailureListener { onComplete() }
}

private fun copyFisler(
    db: FirebaseFirestore,
    oldId: String,
    newId: String,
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
    fun jobDone() { if (done.incrementAndGet() >= totalJobs) onComplete() }

    for (cat in categories) {
        for (month in months) {
            db.collection(WORKSPACES).document(oldId)
                .collection("Fişler").document(cat).collection(month)
                .get()
                .addOnSuccessListener { snap ->
                    if (snap.isEmpty) { jobDone(); return@addOnSuccessListener }
                    val batch = db.batch()
                    snap.documents.forEach { doc ->
                        batch.set(
                            db.collection(WORKSPACES).document(newId)
                                .collection("Fişler").document(cat).collection(month).document(doc.id),
                            doc.data ?: emptyMap<String, Any>()
                        )
                    }
                    batch.commit().addOnCompleteListener { jobDone() }
                }
                .addOnFailureListener { jobDone() }
        }
    }
}

/** Tüm kullanıcı kayıtlarında eski şantiye ID'sini yeni isimle günceller. */
private fun updateUserWorkspaceReferences(
    db: FirebaseFirestore,
    oldId: String,
    newId: String,
    onComplete: () -> Unit
) {
    db.collection("Kullanıcılar").get()
        .addOnSuccessListener { snap ->
            if (snap.isEmpty) { onComplete(); return@addOnSuccessListener }

            val batch = db.batch()
            var hasChanges = false

            snap.documents.forEach { userDoc ->
                val updates = mutableMapOf<String, Any>()

                if (userDoc.getString("workspaceId") == oldId) {
                    updates["workspaceId"] = newId
                }

                val wsIds = userDoc.getString("workspaceIds") ?: ""
                if (wsIds.split(",").map { it.trim() }.contains(oldId)) {
                    updates["workspaceIds"] = wsIds.split(",")
                        .map { if (it.trim() == oldId) newId else it.trim() }
                        .filter { it.isNotBlank() }.distinct().joinToString(",")
                }

                val approvedIds = userDoc.getString("approvedWorkspaceIds") ?: ""
                if (approvedIds.split(",").map { it.trim() }.contains(oldId)) {
                    updates["approvedWorkspaceIds"] = approvedIds.split(",")
                        .map { if (it.trim() == oldId) newId else it.trim() }
                        .filter { it.isNotBlank() }.distinct().joinToString(",")
                }

                if (updates.isNotEmpty()) {
                    batch.update(userDoc.reference, updates)
                    hasChanges = true
                }
            }

            if (hasChanges) {
                batch.commit().addOnCompleteListener { onComplete() }
            } else {
                onComplete()
            }
        }
        .addOnFailureListener { onComplete() }
}

private fun deleteStorageRef(ref: StorageReference, onComplete: () -> Unit) {
    ref.listAll()
        .addOnSuccessListener { result ->
            val total = result.items.size + result.prefixes.size
            if (total == 0) { onComplete(); return@addOnSuccessListener }

            val counter = AtomicInteger(0)
            fun checkDone() { if (counter.incrementAndGet() >= total) onComplete() }

            // Dosyaları sil
            result.items.forEach { item ->
                item.delete()
                    .addOnCompleteListener { checkDone() }
            }
            // Alt klasörleri özyinelemeli sil
            result.prefixes.forEach { prefix ->
                deleteStorageRef(prefix) { checkDone() }
            }
        }
        .addOnFailureListener { onComplete() } // Storage başarısız olsa bile devam et
}

// ─── Firestore: şantiyeye ait tüm alt koleksiyonları sil ─────────────────────

private fun deleteWorkspaceFirestore(
    db: FirebaseFirestore,
    workspaceId: String,
    onComplete: () -> Unit
) {
    // 1) Düz koleksiyonlar
    val flatCollections = listOf("ilerlemeler", "CanlıAkış", "İzinler")
    // 2) GörevKategorileri (alt koleksiyonlu: Aktif, Tamamlanan)
    // 3) Fişler (alt koleksiyonlu: fuel/meal/transport/material > ay klasörleri)

    var pending = flatCollections.size + 2 // +2 → GörevKategorileri, Fişler
    fun checkDone() { if (--pending <= 0) onComplete() }

    // Düz koleksiyonları sil
    for (colName in flatCollections) {
        deleteFlatCollection(db, workspaceId, colName) { checkDone() }
    }

    // GörevKategorileri (her kategorinin Aktif + Tamamlanan alt koleksiyonlarını sil)
    deleteGorevKategorileri(db, workspaceId) { checkDone() }

    // Fişler (kategori > ay > doküman hiyerarşisi)
    deleteFisler(db, workspaceId) { checkDone() }
}

/** Düz koleksiyon: doğrudan altındaki tüm dokümanları batch ile sil */
private fun deleteFlatCollection(
    db: FirebaseFirestore,
    workspaceId: String,
    collectionName: String,
    onComplete: () -> Unit
) {
    db.collection(WORKSPACES).document(workspaceId).collection(collectionName)
        .get()
        .addOnSuccessListener { snap ->
            if (snap.isEmpty) { onComplete(); return@addOnSuccessListener }
            val batch = db.batch()
            snap.documents.forEach { batch.delete(it.reference) }
            batch.commit().addOnCompleteListener { onComplete() }
        }
        .addOnFailureListener { onComplete() }
}

/** GörevKategorileri: her kategori dokümanının Aktif + Tamamlanan alt koleksiyonlarını sil,
 *  sonra kategori dokümanlarını sil. */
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
                    // Alt koleksiyonlar silindi; şimdi kategori dokümanlarını sil
                    val batch = db.batch()
                    catSnap.documents.forEach { batch.delete(it.reference) }
                    batch.commit().addOnCompleteListener { onComplete() }
                }
            }

            for (catDoc in catSnap.documents) {
                for (sub in subNames) {
                    catDoc.reference.collection(sub).get()
                        .addOnSuccessListener { subSnap ->
                            if (subSnap.isEmpty) { subDone(); return@addOnSuccessListener }
                            val batch = db.batch()
                            subSnap.documents.forEach { batch.delete(it.reference) }
                            batch.commit().addOnCompleteListener { subDone() }
                        }
                        .addOnFailureListener { subDone() }
                }
            }
        }
        .addOnFailureListener { onComplete() }
}

/** Fişler: fuel/meal/transport/material > ay klasörleri > dokümanlar hiyerarşisini sil */
private fun deleteFisler(
    db: FirebaseFirestore,
    workspaceId: String,
    onComplete: () -> Unit
) {
    val categories = listOf("fuel", "meal", "transport", "material")

    // Son 3 yıl + gelecek 1 yıl ay listesi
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
            // Ay dokümanları silindi; kategori dokümanlarını sil
            val batch = db.batch()
            for (cat in categories) {
                batch.delete(
                    db.collection(WORKSPACES).document(workspaceId)
                        .collection("Fişler").document(cat)
                )
            }
            batch.commit().addOnCompleteListener { onComplete() }
        }
    }

    for (cat in categories) {
        for (month in months) {
            db.collection(WORKSPACES).document(workspaceId)
                .collection("Fişler").document(cat).collection(month)
                .get()
                .addOnSuccessListener { snap ->
                    if (snap.isEmpty) { jobDone(); return@addOnSuccessListener }
                    val batch = db.batch()
                    snap.documents.forEach { batch.delete(it.reference) }
                    batch.commit().addOnCompleteListener { jobDone() }
                }
                .addOnFailureListener { jobDone() }
        }
    }
}
