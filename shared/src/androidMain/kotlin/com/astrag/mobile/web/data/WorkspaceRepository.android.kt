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

// NOT: Firestore/Storage Security Rules dili literal yol segmentlerinde Türkçe karakter
// desteklemiyor (derleme hatası) — koleksiyon adları ASCII'ye sadeleştirildi.
private const val WORKSPACES = "Santiyeler"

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
        createdAt = createdAtMillis,
        maintenanceActive = doc.getBoolean("maintenanceActive") ?: false,
        maintenanceMessage = doc.getString("maintenanceMessage") ?: "",
        maintenanceUntil = doc.getLong("maintenanceUntil") ?: 0L
    )
}

@Composable
actual fun rememberWorkspaceRepository(): WorkspaceRepository {
    val db = remember { FirebaseFirestore.getInstance() }

    return remember(db) {
        WorkspaceRepository(
            createWorkspace = { name, creatorEmail, onDone ->
                // Doküman kimliği = şantiyenin adı (ilk oluşturmada sabitlenir, sonradan değişmez).
                // Storage klasörü de bu SABİT ID'yi kullanır (bkz. Storage kuralları) — isim
                // sonradan değişse bile Storage yolu değişmez, ayrı bir ad→ID indeksine gerek yok.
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
                // Storage klasörü de belge ID'si tabanlı (Santiyeler/{id}/).
                deleteWorkspaceStorage(id) {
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
            updateWorkspace = { id, name, inviteCode, onDone ->
                val newName = name.trim()
                val wsRef = db.collection(WORKSPACES).document(id)
                // Storage klasörü ID tabanlı (isim değil), bu yüzden isim değişikliği Storage
                // taşıması gerektirmez — yalnız Firestore alanları güncellenir.
                val updateFields = mapOf("name" to newName, "inviteCode" to inviteCode.trim())
                wsRef.update(updateFields)
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },
            setWorkspaceMaintenance = { workspaceId, active, message, until, adminEmail, onDone ->
                val wsRef = db.collection(WORKSPACES).document(workspaceId)
                // merge: yalnız bakım alanlarını yazar, şantiyenin geri kalanını (id/name/...) korur.
                wsRef.set(
                    mapOf(
                        "maintenanceActive" to active,
                        "maintenanceMessage" to message,
                        "maintenanceUntil" to until
                    ),
                    com.google.firebase.firestore.SetOptions.merge()
                ).addOnSuccessListener {
                    val logRef = db.collection("adminAuditLog").document()
                    logRef.set(
                        hashMapOf(
                            "adminEmail" to adminEmail.lowercase(),
                            "targetEmail" to workspaceId,
                            "action" to (if (active) "ws_maintenance_enable" else "ws_maintenance_disable"),
                            "oldValue" to (!active).toString(),
                            "newValue" to active.toString(),
                            "timestamp" to FieldValue.serverTimestamp()
                        )
                    ).addOnCompleteListener { onDone(true, null) }
                }.addOnFailureListener { e -> onDone(false, e.message) }
            }
        )
    }
}

// ─── Firebase Storage: şantiyeye ait tüm dosyaları sil ───────────────────────

private fun deleteWorkspaceStorage(workspaceId: String, onComplete: () -> Unit) {
    val ref = FirebaseStorage.getInstance().reference.child("Santiyeler/$workspaceId")
    deleteStorageRef(ref) { onComplete() }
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

/**
 * Silinen şantiyenin ID'sini TÜM kullanıcıların workspaceId/workspaceIds/approvedWorkspaceIds
 * alanlarından temizler. Her kullanıcı BAĞIMSIZ .update() ile yazılır — batch DEĞİL.
 * KÖK NEDEN (2026-08-11 tespit edildi): Kullanıcılar/{email} güvenlik kuralı hedef kullanıcının
 * rütbesine göre değişir (rank(silen) > rank(hedef) gerekir); aynı şantiyede rütbe eşit/yüksek
 * başka biri (ör. bir Müdür veya başka Yönetici) de referanslıysa o TEK yazı kuralca reddedilir.
 * Firestore'da bir batch içindeki TEK bir yazı reddedilirse TÜM batch reddedilir — hiçbir kullanıcı
 * temizlenmez (silen kullanıcının kendi referansı bile). Uygulama bunu sessizce "tamam" sayıp
 * şantiye dokümanını yine de siliyordu; sonuç: silinen şantiyenin ID'si (isim bazlı, sabit)
 * kullanıcıların workspaceIds/approvedWorkspaceIds'inde kalıyor, aynı isimle yeniden şantiye
 * kurulunca eski çalışanlar "içindeymiş gibi" görünüyordu. Bağımsız yazılarda tek bir kullanıcının
 * reddi diğerlerini etkilemez.
 */
private fun clearWorkspaceReferencesFromAllUsers(db: FirebaseFirestore, workspaceId: String, onComplete: () -> Unit) {
    db.collection("Kullanicilar").get()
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

            val remaining = AtomicInteger(affected.size)
            fun docDone() { if (remaining.decrementAndGet() <= 0) onComplete() }

            affected.forEach { doc ->
                val user = com.astrag.mobile.web.domain.model.User(
                    username = "", email = doc.getString("email") ?: "", name = "",
                    role = doc.getString("role") ?: "", hireDate = "",
                    workspaceId = doc.getString("workspaceId") ?: "",
                    workspaceIds = doc.getString("workspaceIds") ?: "",
                    approvedWorkspaceIds = doc.getString("approvedWorkspaceIds") ?: "",
                    workspaceStatus = doc.getString("status") ?: ""
                )
                val cleared = com.astrag.mobile.web.domain.removeWorkspaceReference(user, workspaceId)

                // Hiçbir şantiyede kaydı kalmadıysa (Müdür hariç) global kayıt TAMAMEN silinir.
                if (cleared.workspaceIds.isBlank() && user.role != "boss") {
                    doc.reference.delete().addOnCompleteListener { docDone() }
                    return@forEach
                }

                val wasActive = user.workspaceId == workspaceId
                val newStatus = when {
                    !wasActive -> user.workspaceStatus   // silinen şantiye aktif değilse durum korunur (ilgisiz şantiyeyi etkileme)
                    cleared.workspaceId.isBlank() -> ""  // hiç şantiye kalmadı → atanmadı
                    else -> "approved"                    // başka onaylı şantiyeye geçildi
                }
                doc.reference.update(mapOf(
                    "workspaceId" to cleared.workspaceId,
                    "workspaceIds" to cleared.workspaceIds,
                    "approvedWorkspaceIds" to cleared.approvedWorkspaceIds,
                    "status" to newStatus
                )).addOnCompleteListener { docDone() }
            }
        }
        .addOnFailureListener { onComplete() }
}

// ─── Firestore: şantiyeye ait tüm alt koleksiyonları sil ─────────────────────

private fun deleteWorkspaceFirestore(
    db: FirebaseFirestore,
    workspaceId: String,
    onComplete: () -> Unit
) {
    // 1) Düz koleksiyonlar
    val flatCollections = listOf("ilerlemeler", "CanliAkis", "Izinler", "Kullanicilar")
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
            commitChunkedDeletes(db, snap.documents.map { it.reference }, onComplete)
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
    val catCol = db.collection(WORKSPACES).document(workspaceId).collection("GorevKategorileri")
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

/** Fişler: fuel/meal/transport/material(+alt) > ay klasörleri > dokümanlar hiyerarşisini sil */
private fun deleteFisler(
    db: FirebaseFirestore,
    workspaceId: String,
    onComplete: () -> Unit
) {
    // "material" (eski) + iki yeni alt-kategori de dahil — bölünmeden önce/sonra yazılmış tüm
    // İş Malzemesi fişleri silinsin (bkz. ReceiptCategory.kt / ReceiptsRepository RECEIPT_CATEGORIES).
    val categories = listOf("fuel", "meal", "transport", "material", "material_saf", "material_el_aletleri")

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
            val catRefs = categories.map {
                db.collection(WORKSPACES).document(workspaceId).collection("Fisler").document(it)
            }
            commitChunkedDeletes(db, catRefs, onComplete)
        }
    }

    for (cat in categories) {
        for (month in months) {
            db.collection(WORKSPACES).document(workspaceId)
                .collection("Fisler").document(cat).collection(month)
                .get()
                .addOnSuccessListener { snap ->
                    if (snap.isEmpty) { jobDone(); return@addOnSuccessListener }
                    commitChunkedDeletes(db, snap.documents.map { it.reference }) { jobDone() }
                }
                .addOnFailureListener { jobDone() }
        }
    }
}
