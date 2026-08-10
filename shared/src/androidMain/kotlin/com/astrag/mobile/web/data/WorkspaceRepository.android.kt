package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.domain.model.Workspace
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageReference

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
        id = doc.getString("id") ?: "",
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
                // Doküman kimliği = şantiyenin adı. UI'da "/" ve "\" engellenir; yine de
                // GÜVENLİK AĞI: buraya bir şekilde gelirse ID'de temizlenir. Aksi halde
                // "a/b" gibi bir ID Firestore'da geçersiz yol olur ve uygulama ÇÖKER.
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
            deleteWorkspace = { id, onDone ->
                db.collection(WORKSPACES).document(id)
                    .delete()
                    .addOnSuccessListener {
                        onDone(true, "")
                    }
                    .addOnFailureListener { e ->
                        onDone(false, e.message ?: "Unknown error")
                    }
            },
            updateWorkspace = { id, name, inviteCode, onDone ->
                val newName = name.trim()
                val newId = newName.replace("/", "-").replace("\\", "-")
                val oldId = id

                if (oldId == newId) {
                    db.collection(WORKSPACES).document(oldId)
                        .update(mapOf("name" to newName, "inviteCode" to inviteCode.trim()))
                        .addOnSuccessListener { onDone(true, null) }
                        .addOnFailureListener { e -> onDone(false, e.message) }
                } else {
                    migrateStorageFiles(oldId, newId) { urlMap ->
                        db.collection(WORKSPACES).document(oldId).get()
                            .addOnSuccessListener { oldDoc ->
                                if (!oldDoc.exists()) {
                                    onDone(false, "Şantiye bulunamadı")
                                    return@addOnSuccessListener
                                }
                                val oldData = oldDoc.data ?: hashMapOf()
                                val newData = HashMap(oldData).apply {
                                    put("id", newId)
                                    put("name", newName)
                                    put("inviteCode", inviteCode.trim())
                                }

                                db.collection(WORKSPACES).document(newId).set(newData)
                                    .addOnSuccessListener {
                                        db.collection("Kullanıcılar").get()
                                            .addOnSuccessListener { usersSnap ->
                                                val batch = db.batch()
                                                for (userDoc in usersSnap.documents) {
                                                    var changed = false
                                                    val updatesMap = hashMapOf<String, Any>()
                                                    
                                                    val uWorkspaceId = userDoc.getString("workspaceId") ?: ""
                                                    if (uWorkspaceId == oldId) {
                                                        updatesMap["workspaceId"] = newId
                                                        changed = true
                                                    }
                                                    
                                                    val uWorkspaceIds = userDoc.getString("workspaceIds") ?: ""
                                                    if (uWorkspaceIds.split(",").contains(oldId)) {
                                                        val newList = uWorkspaceIds.split(",").map { if (it == oldId) newId else it }
                                                        updatesMap["workspaceIds"] = newList.joinToString(",")
                                                        changed = true
                                                    }
                                                    
                                                    val uApprovedWorkspaceIds = userDoc.getString("approvedWorkspaceIds") ?: ""
                                                    if (uApprovedWorkspaceIds.split(",").contains(oldId)) {
                                                        val newList = uApprovedWorkspaceIds.split(",").map { if (it == oldId) newId else it }
                                                        updatesMap["approvedWorkspaceIds"] = newList.joinToString(",")
                                                        changed = true
                                                    }
                                                    
                                                    if (changed) {
                                                        batch.update(userDoc.reference, updatesMap)
                                                    }
                                                }
                                                
                                                batch.commit()
                                                    .addOnSuccessListener {
                                                        migrateSubcollections(db, oldId, newId, urlMap) {
                                                            db.collection(WORKSPACES).document(oldId).delete()
                                                                .addOnSuccessListener { onDone(true, null) }
                                                                .addOnFailureListener { e -> onDone(true, "Eski şantiye silinemedi: ${e.message}") }
                                                        }
                                                    }
                                                    .addOnFailureListener { e ->
                                                        onDone(false, "Kullanıcılar güncellenemedi: ${e.message}")
                                                    }
                                            }
                                            .addOnFailureListener { e ->
                                                onDone(false, "Kullanıcı listesi okunamadı: ${e.message}")
                                            }
                                    }
                                    .addOnFailureListener { e ->
                                        onDone(false, "Yeni şantiye oluşturulamadı: ${e.message}")
                                    }
                            }
                            .addOnFailureListener { e ->
                                onDone(false, "Eski şantiye okunamadı: ${e.message}")
                            }
                    }
                }
            }
        )
    }
}

private fun migrateSubcollections(
    db: FirebaseFirestore,
    oldId: String,
    newId: String,
    urlMap: Map<String, String>,
    onComplete: () -> Unit
) {
    val collections = listOf("GörevKategorileri", "ilerlemeler", "CanlıAkış", "İzinler")
    var pendingCollections = collections.size

    fun checkDone() {
        pendingCollections--
        if (pendingCollections <= 0) {
            migrateReceipts(db, oldId, newId, urlMap) { onComplete() }
        }
    }

    fun updateUrl(data: HashMap<String, Any>): HashMap<String, Any> {
        val updated = HashMap(data)
        fun fix(v: Any?): Any? {
            if (v !is String) return v
            urlMap[v]?.let { return it }
            val enc = android.net.Uri.encode(oldId)
            val encN = android.net.Uri.encode(newId)
            return when {
                v.contains(enc)   -> v.replace(enc, encN)
                v.contains(oldId) -> v.replace(oldId, newId)
                else              -> v
            }
        }
        listOf("photoPath", "photoUrl").forEach { key ->
            if (updated.containsKey(key)) updated[key] = fix(updated[key]) ?: ""
        }
        return updated
    }

    for (colName in collections) {
        val oldCol = db.collection("Şantiyeler").document(oldId).collection(colName)
        val newCol = db.collection("Şantiyeler").document(newId).collection(colName)

        oldCol.get()
            .addOnSuccessListener { colSnap ->
                if (colSnap.isEmpty) { checkDone(); return@addOnSuccessListener }

                // 1) Tüm dokümanları yeni koleksiyona yaz
                val wb = db.batch()
                colSnap.documents.forEach { doc ->
                    wb.set(newCol.document(doc.id), updateUrl(HashMap(doc.data ?: hashMapOf())))
                }

                wb.commit()
                    .addOnFailureListener { checkDone() }
                    .addOnSuccessListener {
                        if (colName == "GörevKategorileri") {
                            // GörevKategorileri: Aktif + Tamamlanan alt koleksiyonlarını taşı
                            val subNames = listOf("Aktif", "Tamamlanan")
                            val totalJobs = colSnap.documents.size * subNames.size
                            val doneJobs = java.util.concurrent.atomic.AtomicInteger(0)

                            fun subDone() {
                                if (doneJobs.incrementAndGet() >= totalJobs) {
                                    val del = db.batch()
                                    colSnap.documents.forEach { del.delete(it.reference) }
                                    del.commit().addOnCompleteListener { checkDone() }
                                }
                            }

                            for (catDoc in colSnap.documents) {
                                val newCatRef = newCol.document(catDoc.id)
                                for (sub in subNames) {
                                    catDoc.reference.collection(sub).get()
                                        .addOnSuccessListener { ss ->
                                            if (ss.isEmpty) { subDone(); return@addOnSuccessListener }
                                            val sb = db.batch()
                                            ss.documents.forEach { sd ->
                                                sb.set(
                                                    newCatRef.collection(sub).document(sd.id),
                                                    updateUrl(HashMap(sd.data ?: hashMapOf()))
                                                )
                                            }
                                            sb.commit()
                                                .addOnSuccessListener {
                                                    val db2 = db.batch()
                                                    ss.documents.forEach { db2.delete(it.reference) }
                                                    db2.commit().addOnCompleteListener { subDone() }
                                                }
                                                .addOnFailureListener { subDone() }
                                        }
                                        .addOnFailureListener { subDone() }
                                }
                            }
                        } else {
                            // Düz koleksiyon: eski dokümanları direkt sil
                            val del = db.batch()
                            colSnap.documents.forEach { del.delete(it.reference) }
                            del.commit().addOnCompleteListener { checkDone() }
                        }
                    }
            }
            .addOnFailureListener { checkDone() }
    }
}

private fun migrateReceipts(
    db: FirebaseFirestore,
    oldId: String,
    newId: String,
    urlMap: Map<String, String>,
    onComplete: () -> Unit
) {
    val categories = listOf("fuel", "meal", "transport", "material")
    val months = mutableListOf<String>()
    val cal = java.util.Calendar.getInstance()
    cal.add(java.util.Calendar.MONTH, -36) // Past 3 years
    for (i in 0..48) { // 4 years total
        val y = cal.get(java.util.Calendar.YEAR)
        val m = cal.get(java.util.Calendar.MONTH) + 1
        val mStr = if (m < 10) "0$m" else "$m"
        months.add("$y-$mStr")
        cal.add(java.util.Calendar.MONTH, 1)
    }
    
    var pendingQueries = categories.size * months.size
    
    fun checkQueryDone() {
        pendingQueries--
        if (pendingQueries <= 0) {
            // Delete category documents from the old workspace
            val finalDeleteBatch = db.batch()
            for (cat in categories) {
                finalDeleteBatch.delete(db.collection("Şantiyeler").document(oldId).collection("Fişler").document(cat))
            }
            finalDeleteBatch.commit().addOnCompleteListener {
                onComplete()
            }
        }
    }
    
    fun updateUrlsInMap(data: HashMap<String, Any>): HashMap<String, Any> {
        val updated = HashMap(data)
        fun getNewValue(oldVal: Any?): Any? {
            if (oldVal is String) {
                urlMap[oldVal]?.let { return it }
                val oldIdEncoded = android.net.Uri.encode(oldId)
                val newIdEncoded = android.net.Uri.encode(newId)
                if (oldVal.contains(oldIdEncoded)) {
                    return oldVal.replace(oldIdEncoded, newIdEncoded)
                }
                if (oldVal.contains(oldId)) {
                    return oldVal.replace(oldId, newId)
                }
            }
            return oldVal
        }
        if (updated.containsKey("photoPath")) {
            updated["photoPath"] = getNewValue(updated["photoPath"]) ?: ""
        }
        return updated
    }
    
    for (cat in categories) {
        for (month in months) {
            val oldCol = db.collection("Şantiyeler").document(oldId).collection("Fişler")
                .document(cat).collection(month)
            val newCol = db.collection("Şantiyeler").document(newId).collection("Fişler")
                .document(cat).collection(month)
                
            oldCol.get()
                .addOnSuccessListener { snap ->
                    if (snap.isEmpty) {
                        checkQueryDone()
                        return@addOnSuccessListener
                    }
                    
                    val batch = db.batch()
                    for (doc in snap.documents) {
                        val docData = doc.data ?: hashMapOf()
                        val updatedData = updateUrlsInMap(HashMap(docData))
                        batch.set(newCol.document(doc.id), updatedData)
                    }
                    
                    batch.commit()
                        .addOnSuccessListener {
                            val deleteBatch = db.batch()
                            for (doc in snap.documents) {
                                deleteBatch.delete(doc.reference)
                            }
                            deleteBatch.commit()
                                .addOnCompleteListener {
                                    checkQueryDone()
                                }
                        }
                        .addOnFailureListener {
                            checkQueryDone()
                        }
                }
                .addOnFailureListener {
                    checkQueryDone()
                }
        }
    }
}

private fun migrateStorageFiles(
    oldId: String,
    newId: String,
    onComplete: (Map<String, String>) -> Unit
) {
    val storage = FirebaseStorage.getInstance()
    val oldRef = storage.reference.child("Şantiyeler/$oldId")
    val urlMap = java.util.concurrent.ConcurrentHashMap<String, String>()
    
    fun migrateDirectory(ref: StorageReference, onDirDone: () -> Unit) {
        ref.listAll()
            .addOnSuccessListener { listResult ->
                val items = listResult.items
                val prefixes = listResult.prefixes
                
                var pendingCount = items.size + prefixes.size
                
                fun checkDirDone() {
                    pendingCount--
                    if (pendingCount <= 0) {
                        onDirDone()
                    }
                }
                
                if (items.isEmpty() && prefixes.isEmpty()) {
                    onDirDone()
                    return@addOnSuccessListener
                }
                
                for (item in items) {
                    val oldPath = item.path
                    val newPath = oldPath.replaceFirst("Şantiyeler/$oldId", "Şantiyeler/$newId")
                    val newItemRef = storage.reference.child(newPath)
                    
                    item.downloadUrl.addOnCompleteListener { oldUrlTask ->
                        val oldUrl = oldUrlTask.result?.toString()
                        val limit: Long = 20 * 1024 * 1024
                        item.getBytes(limit).addOnCompleteListener { bytesTask ->
                            val bytes = bytesTask.result
                            if (bytesTask.isSuccessful && bytes != null) {
                                newItemRef.putBytes(bytes).addOnCompleteListener { uploadTask ->
                                    if (uploadTask.isSuccessful) {
                                        newItemRef.downloadUrl.addOnCompleteListener { newUrlTask ->
                                            val newUrl = newUrlTask.result?.toString()
                                            if (oldUrl != null && newUrl != null) {
                                                urlMap[oldUrl] = newUrl
                                            }
                                            item.delete().addOnCompleteListener {
                                                checkDirDone()
                                            }
                                        }
                                    } else {
                                        checkDirDone()
                                    }
                                }
                            } else {
                                checkDirDone()
                            }
                        }
                    }
                }
                
                for (prefix in prefixes) {
                    migrateDirectory(prefix) {
                        checkDirDone()
                    }
                }
            }
            .addOnFailureListener {
                onDirDone()
            }
    }
    
    migrateDirectory(oldRef) {
        onComplete(urlMap)
    }
}
