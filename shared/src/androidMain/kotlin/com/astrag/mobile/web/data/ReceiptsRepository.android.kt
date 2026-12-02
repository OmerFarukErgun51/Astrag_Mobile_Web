package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit
import com.astrag.mobile.web.domain.model.Receipt
import com.astrag.mobile.web.presentation.receipts.receiptMonthFolder
import com.astrag.mobile.web.presentation.receipts.newReceiptId
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.storage.FirebaseStorage
import android.net.Uri
import java.io.File
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayOutputStream

// Hiyerarşik yapı: /Şantiyeler/{workspaceId}/Fişler/{kategori}/{Ay_Yıl}/{id}
private const val SANTIYELER = "Santiyeler"
private const val FISLER = "Fisler"
// Ödenmemiş fişlerin AY BAĞIMSIZ düz aynası: /Santiyeler/{workspaceId}/BekleyenFisler/{id}.
// Fişler koleksiyonu her ay için AYRI bir alt-koleksiyon adı kullandığından (Ay_Yıl), collectionGroup
// ile aylar arası tek sorguda toplanamaz — bu yüzden ödenmemiş fişler ayrıca burada tutulur.
private const val BEKLEYEN_FISLER = "BekleyenFisler"
// "material" (İş Malzemesi) artık iki alt-kategoriye bölündü: material_saf / material_el_aletleri.
// Eski "material" da listede KALIR — bu kategoriye daha önce (bölünmeden önce) yazılmış fişler
// okunmaya/silinmeye devam etsin diye (geriye dönük uyumluluk). Yeni fişler yalnız alt-kategorilere
// yazılır (bkz. ReceiptCategory.kt receiptCategories yaprak listesi ve ReceiptHeader alt-satırları).
internal val RECEIPT_CATEGORIES = listOf("fuel", "meal", "transport", "material", "material_saf", "material_el_aletleri")

/** Kategori klasör/doküman adı (boşsa "diger"). */
private fun categoryFolder(category: String): String =
    category.ifBlank { "diger" }

/** Son 24 ay + gelecek 2 ay (cihaz saati/saat dilimi kaymalarına karşı pay) için ay klasör
 *  adları — ay klasörleri dinamik olduğundan (Ay_Yıl) tek sorguda toplanamaz, taranacak
 *  adayları üretir. */
private fun candidateMonthFolders(): List<String> {
    val cal = java.util.Calendar.getInstance()
    cal.add(java.util.Calendar.MONTH, 2)
    return (0 until 27).map {
        val y = cal.get(java.util.Calendar.YEAR)
        val m = cal.get(java.util.Calendar.MONTH) + 1
        val folder = receiptMonthFolder(y, m)
        cal.add(java.util.Calendar.MONTH, -1)
        folder
    }
}

/** Fişin Storage yolu: Şantiyeler/<workspaceId>/Fişler/<kategori>/<Ay_Yıl>/<id>.jpg */
private fun receiptStoragePath(workspaceId: String, category: String, monthFolder: String, id: String): String =
    "$SANTIYELER/$workspaceId/$FISLER/${categoryFolder(category)}/$monthFolder/$id.jpg"

/** Firestore fiş dokümanı: /Şantiyeler/<workspaceId>/Fişler/<kategori>/<Ay_Yıl>/<id> */
private fun receiptDoc(db: FirebaseFirestore, workspaceId: String, category: String, monthFolder: String, id: String) =
    db.collection(SANTIYELER).document(workspaceId).collection(FISLER)
        .document(categoryFolder(category)).collection(monthFolder).document(id)

/** Ödenmemiş fiş ay-bağımsız aynası: /Şantiyeler/<workspaceId>/BekleyenFişler/<id> */
private fun pendingReceiptDoc(db: FirebaseFirestore, workspaceId: String, id: String) =
    db.collection(SANTIYELER).document(workspaceId).collection(BEKLEYEN_FISLER).document(id)

/** receipt ödenmemişse ayna dokümanını yazar/günceller; ödenmişse (varsa) aynadan kaldırır. */
private fun syncPendingReceiptMirror(db: FirebaseFirestore, workspaceId: String, receipt: Receipt, createdAtVal: Long) {
    val mirrorRef = pendingReceiptDoc(db, workspaceId, receipt.id)
    if (receipt.paid) {
        mirrorRef.delete()
    } else {
        mirrorRef.set(
            hashMapOf(
                "id" to receipt.id,
                "category" to receipt.category,
                "date" to receipt.date,
                "amount" to receipt.amount,
                "uploadedBy" to receipt.uploadedBy,
                "uploaderEmail" to receipt.uploaderEmail,
                "uploaderRole" to receipt.uploaderRole,
                "employeeId" to receipt.employeeId,
                "employeeName" to receipt.employeeName,
                "monthFolder" to receiptMonthFolder(receipt.date),
                "vendor" to receipt.vendor,
                "photoPath" to receipt.photoPath,
                "paid" to false,
                "createdAt" to createdAtVal
            )
        )
    }
}

private fun parseReceipt(doc: DocumentSnapshot): Receipt? {
    val id = doc.getString("id") ?: return null
    return Receipt(
        id = id,
        category = doc.getString("category") ?: "",
        date = doc.getString("date") ?: "",
        amount = doc.getDouble("amount") ?: 0.0,
        uploadedBy = doc.getString("uploadedBy") ?: "",
        uploaderEmail = doc.getString("uploaderEmail") ?: "",
        uploaderRole = doc.getString("uploaderRole") ?: "",
        employeeId = doc.getString("employeeId").orEmpty(),
        employeeName = doc.getString("employeeName").orEmpty(),
        vendor = doc.getString("vendor") ?: "",
        photoPath = doc.getString("photoPath") ?: "",
        paid = doc.getBoolean("paid") ?: false,
        createdAt = doc.getLong("createdAt") ?: 0L,
        isPending = doc.metadata.hasPendingWrites()
    )
}

/**
 * Fiş fotoğraf yükleme işinin adı. Fiş numarası (FIS-00001) her şantiyede baştan başladığından
 * ad şantiye kimliğini de içerir; aksi halde iki şantiyedeki aynı numaralı fişler birbirinin
 * yüklemesini REPLACE ile iptal ediyordu.
 */
internal fun receiptSyncWorkName(workspaceId: String, receiptId: String): String = "sync_${workspaceId}_$receiptId"

/** Yeni adlı işi ve güncellemeden önce kuyruğa girmiş olabilecek eski adlı işi iptal eder. */
private fun cancelReceiptSync(context: android.content.Context, workspaceId: String, receiptId: String) {
    val wm = androidx.work.WorkManager.getInstance(context)
    wm.cancelUniqueWork(receiptSyncWorkName(workspaceId, receiptId))
    wm.cancelUniqueWork("sync_$receiptId")
}

@Composable
actual fun rememberReceiptsRepository(): ReceiptsRepository {
    val db = remember { FirebaseFirestore.getInstance() }
    val context = LocalContext.current.applicationContext

    return remember(db, context) {
        // Seçili aya ait 4 kategori dinleyicisi; ay değişince eskiler kaldırılır.
        val activeRegs = mutableListOf<ListenerRegistration>()
        val perCat = HashMap<String, List<Receipt>>()
        val receiptErrorsMap = androidx.compose.runtime.mutableStateMapOf<String, String>()
        var pendingListener: ListenerRegistration? = null

        // Fişi kendi ay/kategori konumuna yazar, ödenmemişse bekleyen fiş aynasını günceller ve
        // fotoğraf yükleme işini kuyruğa alır. onWritten: sunucu yazımı kabul edince null, aksi halde hata.
        fun persistReceipt(workspaceId: String, workspaceName: String, receipt: Receipt, onWritten: (Exception?) -> Unit) {
            val monthFolder = receiptMonthFolder(receipt.date)
            val isLocal = receipt.photoPath.isNotBlank() &&
                    !receipt.photoPath.startsWith("http://") &&
                    !receipt.photoPath.startsWith("https://")

            val createdAtVal = if (receipt.createdAt == 0L) System.currentTimeMillis() else receipt.createdAt
            val data = hashMapOf(
                "id" to receipt.id,
                "category" to receipt.category,
                "date" to receipt.date,
                "amount" to receipt.amount,
                "uploadedBy" to receipt.uploadedBy,
                "uploaderEmail" to receipt.uploaderEmail,
                "uploaderRole" to receipt.uploaderRole,
                "employeeId" to receipt.employeeId,
                "employeeName" to receipt.employeeName,
                "vendor" to receipt.vendor,
                "photoPath" to receipt.photoPath,
                "paid" to receipt.paid,
                "createdAt" to createdAtVal
            )

            val docRef = receiptDoc(db, workspaceId, receipt.category, monthFolder, receipt.id)
            docRef.set(data)
                .addOnSuccessListener {
                    receiptErrorsMap.remove(receipt.id)
                    syncPendingReceiptMirror(db, workspaceId, receipt, createdAtVal)
                    onWritten(null)
                }
                .addOnFailureListener { e ->
                    receiptErrorsMap[receipt.id] = e.message ?: "Kaydedilemedi"
                    onWritten(e)
                }

            if (receipt.photoPath.isNotBlank()) {
                val workManager = WorkManager.getInstance(context)
                val syncData = workDataOf(
                    "id" to receipt.id,
                    "workspaceId" to workspaceId,
                    "workspaceName" to workspaceName,
                    "category" to receipt.category,
                    "date" to receipt.date,
                    "photoPath" to receipt.photoPath
                )
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()

                val workRequest = OneTimeWorkRequestBuilder<ReceiptSyncWorker>()
                    .setInputData(syncData)
                    .setConstraints(constraints)
                    .setBackoffCriteria(
                        androidx.work.BackoffPolicy.EXPONENTIAL,
                        10,
                        TimeUnit.SECONDS
                    )
                    .build()

                workManager.enqueueUniqueWork(
                    receiptSyncWorkName(workspaceId, receipt.id),
                    ExistingWorkPolicy.REPLACE,
                    workRequest
                )
            }
        }

        ReceiptsRepository(
            getNextReceiptId = { workspaceId, onResult ->
                val counterRef = db.collection(SANTIYELER).document(workspaceId)
                    .collection("Sayaclar").document("fisSayaci")
                db.runTransaction { txn ->
                    val current = txn.get(counterRef).getLong("sonNumara") ?: 0L
                    val next = current + 1
                    txn.set(counterRef, mapOf("sonNumara" to next))
                    next
                }.addOnSuccessListener { next ->
                    onResult("FIS-" + next.toString().padStart(5, '0'))
                }.addOnFailureListener {
                    // Transaction başarısız olursa (ör. çevrimdışı — transaction'lar cihaz
                    // önbelleğiyle çalışamaz, ağ gerektirir) sıralı olmasa da ASLA çakışmayan
                    // zaman damgalı bir kimliğe düşer; fiş ekleme çevrimdışıyken de bozulmaz.
                    onResult(newReceiptId())
                }
            },
            saveReceipt = { workspaceId, workspaceName, receipt, onDone ->
                persistReceipt(workspaceId, workspaceName, receipt) { }
                // Arayüze anında yanıt (çevrimdışı-dostu); yazım hatası receiptErrors'a düşer.
                onDone(true, null)
            },
            moveReceipt = { workspaceId, workspaceName, original, updated, onDone ->
                val oldRef = receiptDoc(db, workspaceId, original.category, receiptMonthFolder(original.date), original.id)
                persistReceipt(workspaceId, workspaceName, updated) { error ->
                    if (error != null) {
                        onDone(false, error.message)
                        return@persistReceipt
                    }
                    // Bekleyen fiş aynası kimliğe bağlı ve az önce yeni konuma göre yazıldı:
                    // burada yalnız eski fiş belgesi silinir (deleteReceipt aynayı da silerdi).
                    oldRef.delete()
                        .addOnSuccessListener { onDone(true, null) }
                        .addOnFailureListener { e -> onDone(false, "Fiş yeni yerine kaydedildi ama eski kaydı silinemedi: ${e.message}") }
                }
            },
            observeReceiptsForMonth = { workspaceId, monthFolder, onReceipts ->
                // Önceki ayın dinleyicilerini bırak
                activeRegs.forEach { it.remove() }
                activeRegs.clear()
                perCat.clear()
                RECEIPT_CATEGORIES.forEach { cat ->
                    val source = db.collection(SANTIYELER).document(workspaceId).collection(FISLER).document(cat).collection(monthFolder)
                    val reg = observeWorkerRecords(db, source, workspaceId, "uploaderEmail") { documents, err ->
                            if (err == null && documents != null) {
                                val list = documents.mapNotNull { doc ->
                                    val r = parseReceipt(doc)
                                    if (r != null) {
                                        if (r.createdAt == 0L && r.photoPath.isNotBlank()) {
                                            try {
                                                val storage = FirebaseStorage.getInstance()
                                                val ref = if (r.photoPath.startsWith("http://") || r.photoPath.startsWith("https://") || r.photoPath.startsWith("gs://")) {
                                                    storage.getReferenceFromUrl(r.photoPath)
                                                } else {
                                                    storage.reference.child(receiptStoragePath(workspaceId, r.category, monthFolder, r.id))
                                                }
                                                ref.metadata.addOnSuccessListener { metadata ->
                                                    val timeCreated = metadata.creationTimeMillis
                                                    if (timeCreated > 0L) {
                                                        db.collection(SANTIYELER).document(workspaceId).collection(FISLER)
                                                            .document(cat).collection(monthFolder).document(r.id)
                                                            .update("createdAt", timeCreated)
                                                    }
                                                }
                                            } catch (e: Exception) {
                                                // Ignored
                                            }
                                        }
                                        // Fotoğraf hâlâ YEREL bir yoldaysa (Storage'a hiç yüklenmemiş —
                                        // ör. WorkManager işi cihaz kapanınca/pil optimizasyonu yüzünden
                                        // hiç çalışmadıysa), ve o yerel dosya BU cihazda hâlâ varsa,
                                        // yükleme işini kendiliğinden yeniden kuyruğa alır. Dosya bu
                                        // cihazda yoksa (ör. başka bir kullanıcı bu ekranı açtıysa) no-op.
                                        val isLocalUnsynced = r.photoPath.isNotBlank() &&
                                            !r.photoPath.startsWith("http://") && !r.photoPath.startsWith("https://")
                                        if (isLocalUnsynced && File(r.photoPath).exists()) {
                                            val retryData = androidx.work.workDataOf(
                                                "id" to r.id,
                                                "workspaceId" to workspaceId,
                                                "workspaceName" to workspaceId,
                                                "category" to r.category,
                                                "date" to r.date,
                                                "photoPath" to r.photoPath
                                            )
                                            val retryRequest = androidx.work.OneTimeWorkRequestBuilder<ReceiptSyncWorker>()
                                                .setInputData(retryData)
                                                .setConstraints(
                                                    androidx.work.Constraints.Builder()
                                                        .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                                                        .build()
                                                )
                                                .build()
                                            androidx.work.WorkManager.getInstance(context)
                                                .enqueueUniqueWork(receiptSyncWorkName(workspaceId, r.id), androidx.work.ExistingWorkPolicy.REPLACE, retryRequest)
                                        }
                                        // Onay bekleyen fiş "aynası" (BekleyenFisler) bazı eski/yarışlı
                                        // yazımlarda hiç oluşmamış olabilir (bkz. App.kt onUpdateReceipt —
                                        // kategori/ay değişince eski konum silinirken ayna da silinip, saveReceipt
                                        // sırasız tamamlanırsa boş kalabiliyordu). Burada, ödenmemiş bir fiş
                                        // görüldüğünde ayna yoksa kendiliğinden onarılır.
                                        if (!r.paid) {
                                            val mirrorRef = db.collection(SANTIYELER).document(workspaceId)
                                                .collection(BEKLEYEN_FISLER).document(r.id)
                                            mirrorRef.get().addOnSuccessListener { mirrorSnap ->
                                                if (!mirrorSnap.exists()) {
                                                    mirrorRef.set(
                                                        hashMapOf(
                                                            "id" to r.id,
                                                            "category" to r.category,
                                                            "date" to r.date,
                                                            "amount" to r.amount,
                                                            "uploadedBy" to r.uploadedBy,
                                                            "uploaderEmail" to r.uploaderEmail,
                                                            "uploaderRole" to r.uploaderRole,
                                                            "employeeId" to r.employeeId,
                                                            "employeeName" to r.employeeName,
                                                            "monthFolder" to receiptMonthFolder(r.date),
                                                            "vendor" to r.vendor,
                                                            "photoPath" to r.photoPath,
                                                            "paid" to false,
                                                            "createdAt" to r.createdAt
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                        r
                                    } else null
                                }
                                perCat[cat] = list
                                onReceipts(perCat.values.flatten().sortedByDescending { it.date })
                            } else {
                                perCat[cat] = emptyList()
                                onReceipts(perCat.values.flatten().sortedByDescending { it.date })
                            }
                        }
                    activeRegs.add(reg)
                }
            },
            stopObservingPendingReceipts = {
                pendingListener?.remove()
                pendingListener = null
            },
            observePendingReceipts = { workspaceId, onReceipts ->
                pendingListener?.remove()
                pendingListener = observeWorkerRecords(db, db.collection(SANTIYELER).document(workspaceId).collection(BEKLEYEN_FISLER), workspaceId, "uploaderEmail") { documents, err ->
                        if (err == null && documents != null) {
                            onReceipts(documents.mapNotNull { parseReceipt(it) }.sortedByDescending { it.date })
                        } else {
                            onReceipts(emptyList())
                        }
                    }
            },
            deleteReceipt = { workspaceId, id, category, monthFolder, deleteStorage, onDone ->
                // KÖK NEDEN: fotoğraf henüz Storage'a yüklenmemişken (saveReceipt'in kuyruğa aldığı
                // WorkManager işi "sync_$id" hâlâ bekliyor/çalışıyorken) fiş silinirse, aşağıdaki
                // Storage.delete() o an ORTADA OLMAYAN bir dosyayı silmeye çalışıp sessizce başarısız
                // olur — SONRA yükleme işi tamamlanıp dosyayı Storage'a YENİDEN oluşturur. Fiş zaten
                // silindiği için bu dosyayı bir daha kimse silmez → kalıcı yetim dosya. Bu yüzden
                // silmeden ÖNCE bekleyen/çalışan yükleme işi iptal edilir (ReceiptsRepository.android.kt
                // saveReceipt'teki receiptSyncWorkName adıyla aynı iş).
                cancelReceiptSync(context, workspaceId, id)

                // Firestore belgesini anında sil (yerel veritabanında hemen kaybolur, çevrimdışı-dostu!)
                // Bekleyen fiş aynası yalnız asıl kayıt silindikten SONRA silinir: asıl silme
                // reddedilirse fiş "onay bekleyen" listesinden kaybolmasın.
                receiptDoc(db, workspaceId, category, monthFolder, id).delete()
                    .addOnCompleteListener { task ->
                        if (task.isSuccessful) {
                            pendingReceiptDoc(db, workspaceId, id).delete()
                            onDone(true, null)
                        } else {
                            onDone(false, task.exception?.message)
                        }
                    }

                // Eğer deleteStorage true ise resmi Storage'dan da arka planda sil. Başarısız olursa
                // artık ESKİDEN OLDUĞU GİBİ sessizce yutulmuyor — en azından logda görünür kalır
                // (bu repo'da Crashlytics/merkezi hata raporlama yok, bkz. admin panel Faz 3 planı).
                if (deleteStorage) {
                    FirebaseStorage.getInstance().reference
                        .child(receiptStoragePath(workspaceId, category, monthFolder, id))
                        .delete()
                        .addOnFailureListener { e ->
                            android.util.Log.e("ReceiptsRepository", "Storage silme başarısız: $id (${e.message})", e)
                        }
                }
            },
            payReceipt = { workspaceId, id, category, monthFolder, onDone ->
                // Firestore belgesini anında güncelle (çevrimdışı-dostu). Fotoğraf ARTIK silinmiyor —
                // ödenmiş fişin kanıt fotoğrafı, muhasebe kaydı olarak kalıcı korunur.
                receiptDoc(db, workspaceId, category, monthFolder, id)
                    .update(mapOf("paid" to true))
                    .addOnCompleteListener { task ->
                        if (task.isSuccessful) {
                            // Ayna yalnız ödeme kaydı kabul edildikten SONRA kalkar: ödeme reddedilirse
                            // fiş onay bekleyen sayaçtan sessizce düşmesin.
                            pendingReceiptDoc(db, workspaceId, id).delete()
                            onDone(true, null)
                        } else {
                            onDone(false, task.exception?.message)
                        }
                    }
            },
            deleteReceiptsBulk = { workspaceId, receiptsToDelete, onDone ->
                if (receiptsToDelete.isEmpty()) {
                    onDone(true, null)
                } else {
                    // Aynı yarış durumu tekli silmedeki gibi: her fiş için bekleyen/çalışan yükleme
                    // işi, Firestore/Storage silmelerinden ÖNCE iptal edilir (bkz. deleteReceipt).
                    receiptsToDelete.forEach { r ->
                        cancelReceiptSync(context, workspaceId, r.id)
                    }

                    // Firestore WriteBatch en fazla 500 işlem alır — 500'lük gruplara böl.
                    val chunks = receiptsToDelete.chunked(500)
                    var remaining = chunks.size
                    var anyFailure: String? = null
                    chunks.forEach { chunk ->
                        val batch = db.batch()
                        chunk.forEach { r ->
                            val monthFolder = receiptMonthFolder(r.date)
                            batch.delete(receiptDoc(db, workspaceId, r.category, monthFolder, r.id))
                            batch.delete(pendingReceiptDoc(db, workspaceId, r.id))
                        }
                        batch.commit()
                            .addOnCompleteListener { task ->
                                if (!task.isSuccessful) anyFailure = task.exception?.message
                                remaining -= 1
                                if (remaining == 0) onDone(anyFailure == null, anyFailure)
                            }
                    }
                    // Storage fotoğrafları arka planda, tek tek silinir (client SDK toplu silme desteklemiyor).
                    receiptsToDelete.forEach { r ->
                        val monthFolder = receiptMonthFolder(r.date)
                        FirebaseStorage.getInstance().reference
                            .child(receiptStoragePath(workspaceId, r.category, monthFolder, r.id))
                            .delete()
                            .addOnFailureListener { e ->
                                android.util.Log.e("ReceiptsRepository", "Storage toplu silme başarısız: ${r.id} (${e.message})", e)
                            }
                    }
                }
            },
            fetchReceiptsForWorkspacesMonth = { workspaceIds, monthFolder, onResult ->
                if (workspaceIds.isEmpty()) {
                    onResult(emptyMap())
                } else {
                    val acc = HashMap<String, MutableList<Receipt>>()
                    workspaceIds.forEach { acc[it] = mutableListOf() }
                    // Her şantiye × her kategori için o ayın fişlerini TEK SEFERLİK oku.
                    var pending = workspaceIds.size * RECEIPT_CATEGORIES.size
                    val done = { pending -= 1; if (pending == 0) onResult(acc.mapValues { it.value.toList() }) }
                    workspaceIds.forEach { wsId ->
                        RECEIPT_CATEGORIES.forEach { cat ->
                            db.collection(SANTIYELER).document(wsId).collection(FISLER)
                                .document(cat).collection(monthFolder).get()
                                .addOnSuccessListener { snap ->
                                    snap.documents.mapNotNull { parseReceipt(it) }.let { acc[wsId]?.addAll(it) }
                                    done()
                                }
                                .addOnFailureListener { done() }
                        }
                    }
                }
            },

            fetchAllReceiptsAllTime = { workspaceId, onResult ->
                val months = candidateMonthFolders()
                val acc = mutableListOf<Receipt>()
                var pending = months.size * RECEIPT_CATEGORIES.size
                if (pending == 0) {
                    onResult(emptyList())
                } else {
                    val done = { pending -= 1; if (pending == 0) onResult(acc.toList()) }
                    months.forEach { monthFolder ->
                        RECEIPT_CATEGORIES.forEach { cat ->
                            db.collection(SANTIYELER).document(workspaceId).collection(FISLER)
                                .document(cat).collection(monthFolder).get()
                                .addOnSuccessListener { snap ->
                                    acc.addAll(snap.documents.mapNotNull { parseReceipt(it) })
                                    done()
                                }
                                .addOnFailureListener { done() }
                        }
                    }
                }
            },

            repairAllPendingReceiptMirrors = { workspaceId, onDone ->
                val months = candidateMonthFolders()
                var repaired = 0
                var pending = months.size * RECEIPT_CATEGORIES.size
                if (pending == 0) {
                    onDone(0)
                } else {
                    val done = { pending -= 1; if (pending == 0) onDone(repaired) }
                    months.forEach { monthFolder ->
                        RECEIPT_CATEGORIES.forEach { cat ->
                            db.collection(SANTIYELER).document(workspaceId).collection(FISLER)
                                .document(cat).collection(monthFolder).get()
                                .addOnSuccessListener { snap ->
                                    val unpaid = snap.documents.mapNotNull { parseReceipt(it) }.filter { !it.paid }
                                    if (unpaid.isEmpty()) {
                                        done()
                                    } else {
                                        var innerPending = unpaid.size
                                        unpaid.forEach { r ->
                                            val mirrorRef = db.collection(SANTIYELER).document(workspaceId)
                                                .collection(BEKLEYEN_FISLER).document(r.id)
                                            mirrorRef.get().addOnSuccessListener { mirrorSnap ->
                                                if (!mirrorSnap.exists()) {
                                                    repaired += 1
                                                    mirrorRef.set(
                                                        hashMapOf(
                                                            "id" to r.id,
                                                            "category" to r.category,
                                                            "date" to r.date,
                                                            "amount" to r.amount,
                                                            "uploadedBy" to r.uploadedBy,
                                                            "uploaderEmail" to r.uploaderEmail,
                                                            "uploaderRole" to r.uploaderRole,
                                                            "employeeId" to r.employeeId,
                                                            "employeeName" to r.employeeName,
                                                            "monthFolder" to receiptMonthFolder(r.date),
                                                            "vendor" to r.vendor,
                                                            "photoPath" to r.photoPath,
                                                            "paid" to false,
                                                            "createdAt" to r.createdAt
                                                        )
                                                    )
                                                }
                                                innerPending -= 1
                                                if (innerPending == 0) done()
                                            }.addOnFailureListener {
                                                innerPending -= 1
                                                if (innerPending == 0) done()
                                            }
                                        }
                                    }
                                }
                                .addOnFailureListener { done() }
                        }
                    }
                }
            },

            receiptErrors = receiptErrorsMap
        )
    }
}

private fun compressImageToBytes(filePath: String): ByteArray? {
    return try {
        val file = File(filePath)
        if (!file.exists()) return null
        
        // 1. Decode bounds to get original dimensions
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(filePath, options)
        
        val maxDim = 1200 // Max width or height (plenty for a receipt)
        var sampleSize = 1
        if (options.outHeight > maxDim || options.outWidth > maxDim) {
            val halfHeight = options.outHeight / 2
            val halfWidth = options.outWidth / 2
            while ((halfHeight / sampleSize) >= maxDim && (halfWidth / sampleSize) >= maxDim) {
                sampleSize *= 2
            }
        }
        
        // 2. Decode with inSampleSize
        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = BitmapFactory.decodeFile(filePath, decodeOptions) ?: return null
        
        // 3. Fix orientation using ExifInterface if needed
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
        
        // 4. Compress to byte array
        val out = ByteArrayOutputStream()
        rotatedBitmap.compress(Bitmap.CompressFormat.JPEG, 70, out) // 70% quality is great for receipts
        rotatedBitmap.recycle()
        out.toByteArray()
    } catch (e: Exception) {
        null
    }
}
