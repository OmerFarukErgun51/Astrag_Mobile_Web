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
private const val AD_INDEKSI = "ŞantiyeAdIndeksi"
private const val KOD_INDEKSI = "ŞantiyeKodları"
private const val GIZLI = "Gizli"
private const val KOD_DOC = "kod"
private const val KOD_ALANI = "code"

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
        creatorEmail = doc.getString("creatorEmail") ?: "",
        createdAt = createdAtMillis,
        isMigrating = doc.getBoolean("isMigrating") ?: false
    )
}

/** isMigrating bayrağını false'a çeker; ilk deneme başarısız olursa bir kez daha dener
 *  (nadir ağ hatasında bayrak kalıcı takılı kalmasın diye). */
private fun clearMigratingFlag(wsRef: com.google.firebase.firestore.DocumentReference) {
    wsRef.update("isMigrating", false)
        .addOnFailureListener {
            wsRef.update("isMigrating", false)
        }
}

@Composable
actual fun rememberWorkspaceRepository(): WorkspaceRepository {
    val db = remember { FirebaseFirestore.getInstance() }
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext

    return remember(db, context) {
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
                    "creatorEmail" to creatorEmail,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                db.collection(WORKSPACES).document(docId)
                    .set(data)
                    .addOnSuccessListener {
                        writeNameIndex(db, displayName, docId) {
                            writeInviteCode(db, docId, inviteCode) {
                                writeInviteCodeIndex(db, inviteCode, docId) {
                                    onDone(Workspace(docId, displayName, inviteCode, creatorEmail, System.currentTimeMillis()), null)
                                }
                            }
                        }
                    }
                    .addOnFailureListener { e ->
                        onDone(null, e.message)
                    }
            },
            getWorkspaceByInviteCode = { code, onResult ->
                val normalizedCode = code.trim().uppercase()
                db.collection(KOD_INDEKSI).document(normalizedCode).get()
                    .addOnSuccessListener { indexDoc ->
                        val workspaceId = indexDoc.getString("id")
                        if (workspaceId.isNullOrBlank()) {
                            onResult(null, null)
                            return@addOnSuccessListener
                        }
                        db.collection(WORKSPACES).document(workspaceId).get()
                            .addOnSuccessListener { wsDoc -> onResult(docToWorkspace(wsDoc), null) }
                            .addOnFailureListener { e -> onResult(null, e.message) }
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
                    readInviteCode(db, id) { code ->
                        deleteWorkspaceFirestore(db, id) {
                            clearWorkspaceReferencesFromAllUsers(db, id) {
                                deleteNameIndex(db, name) {
                                    deleteInviteCodeIndex(db, code) {
                                        db.collection(WORKSPACES).document(id)
                                            .delete()
                                            .addOnSuccessListener { onDone(true, "") }
                                            .addOnFailureListener { e -> onDone(false, e.message ?: "Bilinmeyen hata") }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            updateWorkspace = { id, name, inviteCode, onDone ->
                val newName = name.trim()
                val newCode = inviteCode.trim()
                val wsRef = db.collection(WORKSPACES).document(id)
                wsRef.get()
                    .addOnSuccessListener { doc ->
                        val oldStorageName = doc.getString("name")?.trim() ?: id
                        val migrateStorage = oldStorageName != newName
                        val updateFields = mapOf("name" to newName)

                        fun swapCodeThenFinish(onFinished: () -> Unit) {
                            readInviteCode(db, id) { oldCode ->
                                if (oldCode == newCode) { onFinished(); return@readInviteCode }
                                writeInviteCode(db, id, newCode) {
                                    writeInviteCodeIndex(db, newCode, id) {
                                        deleteInviteCodeIndex(db, oldCode, onFinished)
                                    }
                                }
                            }
                        }

                        if (migrateStorage) {
                            wsRef.update("isMigrating", true).addOnCompleteListener {
                                migrateStorageFolder(oldStorageName, newName, context) {
                                    writeNameIndex(db, newName, id) {
                                        deleteNameIndex(db, oldStorageName) {
                                            swapCodeThenFinish {
                                                wsRef.update(updateFields)
                                                    .addOnSuccessListener {
                                                        clearMigratingFlag(wsRef)
                                                        onDone(true, null)
                                                    }
                                                    .addOnFailureListener { e ->
                                                        clearMigratingFlag(wsRef)
                                                        onDone(false, e.message)
                                                    }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            swapCodeThenFinish {
                                wsRef.update(updateFields)
                                    .addOnSuccessListener { onDone(true, null) }
                                    .addOnFailureListener { e -> onDone(false, e.message) }
                            }
                        }
                    }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },
            getInviteCode = { workspaceId, onResult ->
                readInviteCode(db, workspaceId, onResult)
            }
        )
    }
}

// ─── Firebase Storage: şantiyeye ait tüm dosyaları sil ───────────────────────

private fun deleteWorkspaceStorage(workspaceName: String, onComplete: () -> Unit) {
    val ref = FirebaseStorage.getInstance().reference.child("Şantiyeler/$workspaceName")
    deleteStorageRef(ref) { onComplete() }
}

/** Şantiyenin GÜNCEL adını, gerçek Firestore doküman ID'sine eşleyen indeks kaydını yazar/günceller.
 *  Storage Rules bu indeksi kullanarak "Şantiyeler/{ad}/..." yolundaki AD'den gerçek ID'ye ulaşır
 *  (Storage kuralları sorgu çalıştıramaz, yalnız doğrudan yol okuyabilir). */
private fun writeNameIndex(db: FirebaseFirestore, name: String, workspaceId: String, onComplete: () -> Unit) {
    db.collection(AD_INDEKSI).document(name)
        .set(mapOf("id" to workspaceId))
        .addOnCompleteListener { onComplete() }
}

/** Eski ad indeks kaydını siler (isim değişince veya şantiye silinince çağrılır). */
private fun deleteNameIndex(db: FirebaseFirestore, name: String, onComplete: () -> Unit) {
    db.collection(AD_INDEKSI).document(name)
        .delete()
        .addOnCompleteListener { onComplete() }
}

/** Şantiyenin GÜNCEL davet kodunu, gerçek Firestore doküman ID'sine eşleyen indeks kaydını
 *  yazar/günceller. "Davet koduyla katıl" akışı bunu bir get() ile (list DEĞİL) çözer. */
private fun writeInviteCodeIndex(db: FirebaseFirestore, code: String, workspaceId: String, onComplete: () -> Unit) {
    db.collection(KOD_INDEKSI).document(code)
        .set(mapOf("id" to workspaceId))
        .addOnCompleteListener { onComplete() }
}

/** Eski kod indeks kaydını siler (kod değişince veya şantiye silinince çağrılır). */
private fun deleteInviteCodeIndex(db: FirebaseFirestore, code: String, onComplete: () -> Unit) {
    if (code.isBlank()) { onComplete(); return }
    db.collection(KOD_INDEKSI).document(code)
        .delete()
        .addOnCompleteListener { onComplete() }
}

/** Şantiyenin gerçek davet kodunu ana dokümanın DIŞINDA, kısıtlı bir alt dokümanda saklar
 *  (bkz. firestore.rules: yalnız boss/manager okuyup yazabilir). */
private fun writeInviteCode(db: FirebaseFirestore, workspaceId: String, code: String, onComplete: () -> Unit) {
    db.collection(WORKSPACES).document(workspaceId).collection(GIZLI).document(KOD_DOC)
        .set(mapOf(KOD_ALANI to code))
        .addOnCompleteListener { onComplete() }
}

/** Şantiyenin güncel davet kodunu okur. Yetkisiz/okunamaz/hiç yazılmamışsa "" döner. */
private fun readInviteCode(db: FirebaseFirestore, workspaceId: String, onResult: (String) -> Unit) {
    db.collection(WORKSPACES).document(workspaceId).collection(GIZLI).document(KOD_DOC)
        .get()
        .addOnSuccessListener { doc -> onResult(doc.getString(KOD_ALANI) ?: "") }
        .addOnFailureListener { onResult("") }
}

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
                val tempFile = try {
                    java.io.File.createTempFile("wsmigrate_", ".tmp", context.cacheDir)
                } catch (e: java.io.IOException) {
                    checkDone()
                    return@forEach
                }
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
    db.collection("Kullanıcılar").get()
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
    val flatCollections = listOf("ilerlemeler", "CanlıAkış", "İzinler", "Kullanıcılar", "Gizli")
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
    val catCol = db.collection(WORKSPACES).document(workspaceId).collection("GörevKategorileri")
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
            val catRefs = categories.map {
                db.collection(WORKSPACES).document(workspaceId).collection("Fişler").document(it)
            }
            commitChunkedDeletes(db, catRefs, onComplete)
        }
    }

    for (cat in categories) {
        for (month in months) {
            db.collection(WORKSPACES).document(workspaceId)
                .collection("Fişler").document(cat).collection(month)
                .get()
                .addOnSuccessListener { snap ->
                    if (snap.isEmpty) { jobDone(); return@addOnSuccessListener }
                    commitChunkedDeletes(db, snap.documents.map { it.reference }) { jobDone() }
                }
                .addOnFailureListener { jobDone() }
        }
    }
}
