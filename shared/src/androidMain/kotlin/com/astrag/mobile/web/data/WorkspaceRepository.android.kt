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
import com.astrag.mobile.web.domain.isEntityNameTaken
import com.astrag.mobile.web.presentation.receipts.receiptMonthFolder
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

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
        val slots = ListenerSlots()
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
                val ref = db.collection(WORKSPACES).document(docId)
                // Aynı (ya da büyük/küçük harf, boşluk, "/"→"-" farkıyla aynı) adlı şantiye varsa
                // oluşturma REDDEDİLİR: kimlik addan türediği için set() eskisinin üzerine yazar,
                // davet kodunu ve kurucuyu değiştirip eski veriyi yeni şantiyeye bağlardı.
                db.collection(WORKSPACES).get()
                    .addOnSuccessListener { all ->
                        val taken = isEntityNameTaken(displayName, all.documents.map { it.id to (it.getString("name") ?: it.id) }) ||
                            all.documents.any { it.id == docId }
                        if (taken) {
                            onDone(null, WORKSPACE_NAME_TAKEN)
                            return@addOnSuccessListener
                        }
                        db.runTransaction { tx ->
                            if (tx.get(ref).exists()) throw IllegalStateException(WORKSPACE_NAME_TAKEN)
                            tx.set(ref, data)
                            null
                        }
                            .addOnSuccessListener {
                                onDone(Workspace(docId, displayName, inviteCode, creatorEmail, System.currentTimeMillis()), null)
                            }
                            .addOnFailureListener { e ->
                                onDone(null, if (e.message?.contains(WORKSPACE_NAME_TAKEN) == true) WORKSPACE_NAME_TAKEN else e.message)
                            }
                    }
                    .addOnFailureListener { e -> onDone(null, e.message) }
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
                slots.put("workspaces", db.collection(WORKSPACES)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null || snapshot == null) return@addSnapshotListener
                        val list = snapshot.documents.mapNotNull { docToWorkspace(it) }
                        onUpdate(list)
                    })
            },
            deleteWorkspace = { id, name, onDone ->
                // Sıra: önce Firestore alt verisi (bir adım başarısız olursa DURULUR ve şantiye
                // belgesi silinmez — kullanıcı yeniden deneyebilir, sahipsiz veri kalmaz), sonra
                // Storage klasörü (Santiyeler/{id}/), en son kullanıcı bağlantıları ve şantiye belgesi.
                MainScope().launch {
                    try {
                        deleteWorkspaceTree(db, id)
                    } catch (e: Exception) {
                        onDone(false, e.message ?: "Şantiye verileri silinemedi")
                        return@launch
                    }
                    deleteWorkspaceStorage(id) {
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

// ─── Firestore: şantiyeye ait tüm alt verileri sil ───────────────────────────
// Görevler gerçek yapısıyla silinir: GorevKategorileri/{proje}/Kategoriler/{kategori}/Aktif|Tamamlanan
// /{görev}/Mesajlar (eski kod Aktif/Tamamlanan'ı proje belgesinin hemen altında arıyordu ve hiçbir
// görevi bulamıyordu). Fiş ay klasörleri "Kasım_2026" biçimindedir; eski "2026-11" biçimi de denenir.
// Herhangi bir adım hata verirse istisna yükselir ve çağıran şantiye belgesini SİLMEZ.

private const val WORKSPACE_NAME_TAKEN = "Bu isimde bir şantiye zaten var. Farklı bir ad seçin."

private val WORKSPACE_FLAT_COLLECTIONS = listOf("ilerlemeler", "CanliAkis", "Izinler", "BekleyenFisler", "Sayaclar", "Kullanicilar")

private suspend fun deleteWorkspaceTree(db: FirebaseFirestore, workspaceId: String) {
    val ws = db.collection(WORKSPACES).document(workspaceId)

    ws.collection("GorevKategorileri").get().await().documents.forEach { project ->
        deleteProjectTree(db, workspaceId, project.getString("id") ?: project.id)
    }

    val folders = receiptFolderCandidates()
    RECEIPT_CATEGORIES.forEach { cat ->
        val catDoc = ws.collection("Fisler").document(cat)
        folders.forEach { folder ->
            val docs = catDoc.collection(folder).get().await().documents
            if (docs.isNotEmpty()) deleteInChunks(db, docs.map { it.reference })
        }
        catDoc.delete().await()
    }

    // Üyeler (Kullanicilar) en sona: üyelik aynası silinince kurallar yazma yetkisini düşürebilir.
    WORKSPACE_FLAT_COLLECTIONS.forEach { name ->
        val docs = ws.collection(name).get().await().documents
        if (docs.isNotEmpty()) deleteInChunks(db, docs.map { it.reference })
    }
}

/** Uygulamanın kullanıldığı yıllardan (2024) gelecek yıla kadar tüm olası fiş ay klasörleri. */
private fun receiptFolderCandidates(): List<String> {
    val lastYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) + 1
    val folders = mutableListOf("Bilinmeyen")
    for (y in 2024..lastYear) {
        for (m in 1..12) {
            folders += receiptMonthFolder(y, m)
            folders += "$y-${m.toString().padStart(2, '0')}"
        }
    }
    return folders
}
