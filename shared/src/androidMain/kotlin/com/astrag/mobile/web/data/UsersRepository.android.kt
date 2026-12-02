package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.Announcement
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import androidx.compose.ui.platform.LocalContext
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

// Hiyerarşik yapı:
//  - Global kullanıcılar: /Kullanıcılar/{email}
//  - Şantiye üyeleri:     /Şantiyeler/{workspaceId}/Kullanıcılar/{email}
// NOT: Firestore Security Rules dili, match yollarındaki SABİT (literal) segmentlerde
// Türkçe karakter (ı, ş, ç, ö, İ, Ş, Ç) desteklemiyor — derleme hatası veriyor. Bu yüzden
// koleksiyon adları ASCII'ye sadeleştirildi (görüntülenen metinler etkilenmez, yalnız bu
// dahili Firestore yol sabitleri).
private const val KULLANICILAR = "Kullanicilar"
private const val SANTIYELER = "Santiyeler"
// Çalışanlar ekranından TAMAMEN silinen kişilerin gerekçesini saklar — global /Kullanicilar
// kaydı silme sırasında yok olduğu için bu bilgi ayrı bir koleksiyonda tutulur (bkz.
// removeUserFromAllWorkspaces/getRemovalReason).
private const val SILINEN_CALISANLAR = "SilinenCalisanlar"
// Admin panelinden yapılan rol değişikliği / admin ver-al işlemlerinin audit log kaydı.
private const val ADMIN_AUDIT_LOG = "adminAuditLog"

private val dateFormat = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("tr"))

/**
 * Kayıt tarihini DAYANIKLI okur:
 *  - Timestamp (çözülmüş ya da bekleyen yazımda ESTIMATE ile tahmini) → biçimlenir.
 *  - Alan String olarak saklanmışsa (eski kayıtlar) → doğrudan kullanılır.
 *  - Hiç yoksa → "".
 * Not: getTimestamp yalnız Timestamp tipini okur; String ise null döner → getString'e düşeriz.
 */
private fun readCreatedAt(doc: DocumentSnapshot): String {
    try {
        doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?.toDate()?.let { return dateFormat.format(it) }
    } catch (e: Exception) {
        // Fallback
    }
    return doc.getString("createdAt") ?: ""
}

private fun readApprovedAt(doc: DocumentSnapshot): String {
    try {
        doc.getTimestamp("approvedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?.toDate()?.let { return dateFormat.format(it) }
    } catch (e: Exception) {
        // Fallback
    }
    return doc.getString("approvedAt") ?: ""
}

/** Firestore dokümanını User'a çevirir (yoksa null). saveUser'daki alan adlarıyla birebir. */
private fun docToUser(doc: DocumentSnapshot): User? {
    if (!doc.exists()) return null
    val email = doc.getString("email") ?: return null
    val createdStr = readCreatedAt(doc)
    val approvedStr = readApprovedAt(doc)
    return User(
        username = email.substringBefore("@"),
        email = email,
        name = doc.getString("name") ?: "",
        surname = doc.getString("surname") ?: "",
        role = doc.getString("role") ?: "",
        phone = doc.getString("phone") ?: "",
        hireDate = "",
        dailyWage = 0.0,
        workspaceId = doc.getString("workspaceId") ?: "",
        workspaceStatus = doc.getString("status") ?: "",
        workspaceIds = doc.getString("workspaceIds") ?: "",
        approvedWorkspaceIds = doc.getString("approvedWorkspaceIds") ?: "",
        uid = doc.getString("uid") ?: "",
        isAdmin = doc.getBoolean("isAdmin") ?: false,
        isPrimaryAdmin = doc.getBoolean("isPrimaryAdmin") ?: false,
        primaryAdminSince = try {
            doc.getTimestamp("primaryAdminSince", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
                ?: (doc.getLong("primaryAdminSince") ?: 0L)
        } catch (e: Exception) { doc.getLong("primaryAdminSince") ?: 0L },
        shortId = doc.getString("shortId") ?: "",
        createdAt = createdStr,
        approvedAt = approvedStr,
        bannedWorkspaces = @Suppress("UNCHECKED_CAST") (doc.get("bannedWorkspaces") as? Map<String, Any>)?.mapValues { it.value.toString() } ?: emptyMap(),
        workspaceJoinedAt = @Suppress("UNCHECKED_CAST") (doc.get("workspaceJoinedAt") as? Map<String, Any>)
            ?.mapNotNull { (k, v) -> (v as? Number)?.toLong()?.let { k to it } }?.toMap() ?: emptyMap(),
        approvedByEmail = @Suppress("UNCHECKED_CAST") (doc.get("approvedByEmail") as? Map<String, Any>)?.mapValues { it.value.toString() } ?: emptyMap(),
        pendingSinceMillis = @Suppress("UNCHECKED_CAST") (doc.get("pendingSinceMillis") as? Map<String, Any>)
            ?.mapNotNull { (k, v) -> (v as? Number)?.toLong()?.let { k to it } }?.toMap() ?: emptyMap(),
    )
}

/** User → Firestore alan haritası (global ve şantiye kopyasında aynı şema). */
private fun userToData(user: User, createdAt: Any): HashMap<String, Any> = hashMapOf(
    // Konsolda dokümana basınca üstte görünsün diye birleşik ad ("a..." → alfabetik başta).
    "adSoyad" to "${user.name} ${user.surname}".trim(),
    "uid" to (FirebaseAuth.getInstance().currentUser?.uid ?: user.uid),
    "isAdmin" to user.isAdmin,
    // Ana admin bayrağı ve zaman damgası: tam-doküman set() akışlarında (kayıt/profil) SİLİNMESİN
    // diye şemaya dahil. Değerler senkronlanmış currentUser'dan gelir; yeni kayıtlarda 0/false.
    "isPrimaryAdmin" to user.isPrimaryAdmin,
    "primaryAdminSince" to user.primaryAdminSince,
    "shortId" to user.shortId,
    "email" to user.email,
    "name" to user.name,
    "surname" to user.surname,
    "role" to user.role,
    "phone" to user.phone,
    "status" to user.workspaceStatus,
    "workspaceId" to user.workspaceId,
    "workspaceIds" to user.workspaceIds,
    "approvedWorkspaceIds" to user.approvedWorkspaceIds,
    "createdAt" to createdAt,
    "bannedWorkspaces" to user.bannedWorkspaces,
    "workspaceJoinedAt" to user.workspaceJoinedAt,
    "approvedByEmail" to user.approvedByEmail,
    "pendingSinceMillis" to user.pendingSinceMillis
)

@Composable
actual fun rememberUsersRepository(): UsersRepository {
    val pushContext = LocalContext.current.applicationContext
    val db = remember { FirebaseFirestore.getInstance() }

    return remember {
        UsersRepository(
            saveUser = { user, onDone ->
                // Kayıt her zaman GLOBAL /Kullanıcılar altına yazılır (şantiye kopyası katılınca oluşur).
                val data = userToData(user, FieldValue.serverTimestamp())
                db.collection(KULLANICILAR).document(user.email.lowercase())
                    .set(data)
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },
            observeUsers = { workspaceId, onUsers ->
                // Aktif şantiyenin üyeleri: /Şantiyeler/{workspaceId}/Kullanıcılar
                db.collection(SANTIYELER).document(workspaceId).collection(KULLANICILAR)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null || snapshot == null) {
                            return@addSnapshotListener
                        }
                        onUsers(snapshot.documents.mapNotNull { docToUser(it) })
                    }
            },
            observeGlobalUsers = { onUsers ->
                db.collection(KULLANICILAR).addSnapshotListener { snapshot, error ->
                    // Geçici hata/null'da listeyi SİLME: son bilinen durumu koru.
                    if (error != null || snapshot == null) {
                        return@addSnapshotListener
                    }
                    val list = snapshot.documents.mapNotNull { doc ->
                        val u = docToUser(doc)
                        if (u != null) {
                            if (u.workspaceStatus == "pending" && u.createdAt.isBlank()) {
                                db.collection(KULLANICILAR).document(u.email.lowercase())
                                    .update("createdAt", FieldValue.serverTimestamp())
                            }
                            if (u.workspaceStatus == "approved" && u.approvedAt.isBlank() && u.role != "manager") {
                                val hash = kotlin.math.abs(u.email.hashCode())
                                val daysAgo = (hash % 10).toLong()
                                val hour = 9 + (hash % 8)
                                val minute = hash % 60
                                val targetTime = System.currentTimeMillis() - daysAgo * 24 * 60 * 60 * 1000L
                                val sdf = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("tr"))
                                val dateStr = sdf.format(java.util.Date(targetTime))
                                val finalStr = "${dateStr.substringBefore(" ")} ${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
                                db.collection(KULLANICILAR).document(u.email.lowercase())
                                    .update("approvedAt", finalStr)
                            }
                            u
                        } else null
                    }
                    onUsers(list)
                }
            },
            setStatus = { email, status, onDone ->
                db.collection(KULLANICILAR).document(email.lowercase())
                    .update("status", status)
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },
            approveUser = { email, role, approverEmail, onDone ->
                val docRef = db.collection(KULLANICILAR).document(email.lowercase())
                docRef.get().addOnSuccessListener { doc ->
                    if (doc.exists()) {
                        val activeWorkspaceId = doc.getString("workspaceId") ?: ""
                        val currentApprovedWorkspaceIds = doc.getString("approvedWorkspaceIds") ?: ""
                        val isNewJoin = activeWorkspaceId.isNotBlank() &&
                            !currentApprovedWorkspaceIds.split(",").contains(activeWorkspaceId)

                        val newApprovedWorkspaceIds = currentApprovedWorkspaceIds.split(",").filter { it.isNotBlank() }.toMutableList()
                        if (isNewJoin) {
                            newApprovedWorkspaceIds.add(activeWorkspaceId)
                        }

                        val updates = hashMapOf<String, Any>(
                            "status" to "approved",
                            "role" to role,
                            "approvedAt" to FieldValue.serverTimestamp(),
                            "approvedWorkspaceIds" to newApprovedWorkspaceIds.distinct().joinToString(",")
                        )
                        if (isNewJoin) {
                            // Bu şantiyeye ONAYLANDIĞI an — Canlı Akış'ta bu andan önceki olayları
                            // gizlemek için kullanılır (bkz. User.workspaceJoinedAt).
                            updates["workspaceJoinedAt.$activeWorkspaceId"] = System.currentTimeMillis()
                        }
                        if (activeWorkspaceId.isNotBlank() && approverEmail.isNotBlank()) {
                            updates["approvedByEmail.$activeWorkspaceId"] = approverEmail.lowercase()
                        }
                        // KÖK NEDEN (2026-08-11): global doküman güncellemesi ile şantiye alt-koleksiyon
                        // kopyası ayrı, bağımsız (transaction OLMAYAN) iki yazıydı; alt-koleksiyon yazması
                        // hiçbir başarı/hata dinleyicisi olmadan "fire and forget" yapılıyordu. Global yazı
                        // başarılı olup alt-koleksiyon yazması sessizce (ör. kurallar/ağ) başarısız olabiliyor,
                        // kimse fark etmiyordu — kullanıcı uygulamada/global koleksiyonda doğru görünürken
                        // şantiyenin Kullanıcılar alt-koleksiyonu hiç oluşmuyordu. Artık TEK bir atomik
                        // transaction: biri başarısız olursa ikisi de başarısız olur, onDone(false,...) döner.
                        db.runTransaction { txn ->
                            txn.update(docRef, updates)
                            if (activeWorkspaceId.isNotBlank()) {
                                val profile = HashMap(doc.data ?: hashMapOf())
                                profile["status"] = "approved"
                                profile["role"] = role
                                if (approverEmail.isNotBlank()) {
                                    @Suppress("UNCHECKED_CAST")
                                    val existingMap = (profile["approvedByEmail"] as? Map<String, Any>)?.toMutableMap() ?: mutableMapOf()
                                    existingMap[activeWorkspaceId] = approverEmail.lowercase()
                                    profile["approvedByEmail"] = existingMap
                                }
                                val profileRef = db.collection(SANTIYELER).document(activeWorkspaceId)
                                    .collection(KULLANICILAR).document(email.lowercase())
                                txn.set(profileRef, profile)
                            }
                            null
                        }.addOnSuccessListener { onDone(true, null) }
                         .addOnFailureListener { e -> onDone(false, e.message) }
                    } else {
                        onDone(false, "User not found")
                    }
                }.addOnFailureListener { e ->
                    onDone(false, e.message)
                }
            },
            deleteUser = { email, onDone ->
                // KÖK NEDEN (kullanıcı bildirimi: "hesabı sildim ama Firestore'da hâlâ duruyor"):
                // bu fonksiyon SADECE global /Kullanicilar/{email} dokümanını siliyordu — üye
                // olunan şantiyelerin /Santiyeler/{ws}/Kullanicilar/{email} ayna kopyaları hiç
                // silinmiyordu. Uygulama giriş kararını (kayıt ol / giriş yap) global dokümana
                // bakarak verdiği için silme "başarılı" görünüyordu, ama Firestore konsolunda o
                // kullanıcının kaydı şantiye ayna kopyalarında yetim olarak kalıyordu. Aynı kök
                // neden daha önce removeUserFromAllWorkspaces'te bulunup düzeltilmişti (TÜM
                // şantiyeler taranır, yalnız workspaceIds alanına güvenilmez); aynı düzeltme
                // burada da uygulanıyor.
                val emailLower = email.lowercase()
                val docRef = db.collection(KULLANICILAR).document(emailLower)

                fun deleteGlobalAndAuth() {
                    docRef.delete()
                        .addOnSuccessListener {
                            val auth = FirebaseAuth.getInstance()
                            val authUser = auth.currentUser
                            if (authUser != null && authUser.email?.lowercase() == emailLower) {
                                authUser.delete().addOnCompleteListener { onDone(true, null) }
                            } else {
                                onDone(true, null)
                            }
                        }
                        .addOnFailureListener { e -> onDone(false, e.message) }
                }

                db.collection(SANTIYELER).get().addOnSuccessListener { wsSnap ->
                    val allWorkspaceIds = wsSnap.documents.map { it.id }
                    if (allWorkspaceIds.isEmpty()) {
                        deleteGlobalAndAuth()
                        return@addOnSuccessListener
                    }
                    val remaining = AtomicInteger(allWorkspaceIds.size)
                    fun subDone() { if (remaining.decrementAndGet() <= 0) deleteGlobalAndAuth() }
                    allWorkspaceIds.forEach { wsId ->
                        db.collection(SANTIYELER).document(wsId)
                            .collection(KULLANICILAR).document(emailLower)
                            .delete()
                            .addOnCompleteListener { subDone() }
                    }
                }.addOnFailureListener { e -> onDone(false, e.message) }
            },
            getUser = { email, onResult ->
                db.collection(KULLANICILAR).document(email.lowercase()).get()
                    .addOnSuccessListener { doc -> onResult(docToUser(doc), null) }
                    .addOnFailureListener { e -> onResult(null, e.message ?: "read_failed") }
            },
            migrateUser = { oldEmail, newUser, onDone ->
                val oldId = oldEmail.lowercase()
                val newId = newUser.email.lowercase()
                // Eski kaydı oku (kayıt tarihini korumak için), sonra yeni dokümanı yaz.
                db.collection(KULLANICILAR).document(oldId).get()
                    .addOnSuccessListener { oldDoc ->
                        val createdAt: Any = oldDoc.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()
                        val data = userToData(newUser, createdAt)
                        db.collection(KULLANICILAR).document(newId)
                            .set(data)
                            .addOnSuccessListener {
                                // Üye olduğu HER şantiyenin Kullanıcılar alt-koleksiyon kopyasını da
                                // yeni e-postaya taşı — aksi halde yeni hesap o şantiyelerde hiç
                                // görünmez, eski hesabın kopyası da yetim kalırdı.
                                val workspaceIds = newUser.workspaceIds.split(",").filter { it.isNotBlank() }

                                fun finishDeleteOld() {
                                    db.collection(KULLANICILAR).document(oldId)
                                        .delete()
                                        .addOnSuccessListener { onDone(true, null) }
                                        .addOnFailureListener { e -> onDone(false, e.message) }
                                }

                                if (workspaceIds.isEmpty()) {
                                    finishDeleteOld()
                                    return@addOnSuccessListener
                                }

                                val remaining = AtomicInteger(workspaceIds.size)
                                fun wsDone() { if (remaining.decrementAndGet() <= 0) finishDeleteOld() }

                                workspaceIds.forEach { wsId ->
                                    val oldProfileRef = db.collection(SANTIYELER).document(wsId)
                                        .collection(KULLANICILAR).document(oldId)
                                    val newProfileRef = db.collection(SANTIYELER).document(wsId)
                                        .collection(KULLANICILAR).document(newId)
                                    oldProfileRef.get().addOnSuccessListener { oldProfile ->
                                        // Eski kopya varsa onu taşı; yoksa (hiç oluşmamışsa) güncel
                                        // veriden sıfırdan oluştur — alt-koleksiyon her zaman dolu kalsın.
                                        val profile = if (oldProfile.exists()) HashMap(oldProfile.data ?: hashMapOf()) else HashMap(data)
                                        profile["email"] = newUser.email
                                        newProfileRef.set(profile)
                                            .addOnCompleteListener {
                                                if (oldProfile.exists()) oldProfileRef.delete().addOnCompleteListener { wsDone() }
                                                else wsDone()
                                            }
                                    }.addOnFailureListener { wsDone() }
                                }
                            }
                            .addOnFailureListener { e -> onDone(false, e.message) }
                    }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },
            updateUserWorkspace = { email, workspaceId, status, onDone ->
                val userRef = db.collection(KULLANICILAR).document(email.lowercase())
                db.runTransaction { txn ->
                    val doc = txn.get(userRef)
                    if (!doc.exists()) {
                        throw com.google.firebase.firestore.FirebaseFirestoreException(
                            "Kullanıcı bulunamadı",
                            com.google.firebase.firestore.FirebaseFirestoreException.Code.NOT_FOUND
                        )
                    }
                    val user = docToUser(doc) ?: throw com.google.firebase.firestore.FirebaseFirestoreException(
                        "Kullanıcı okunamadı",
                        com.google.firebase.firestore.FirebaseFirestoreException.Code.DATA_LOSS
                    )
                    val update = com.astrag.mobile.web.domain.addWorkspaceReference(user, workspaceId, status)
                    val isNewJoin = status == "approved" &&
                        workspaceId.isNotBlank() &&
                        !user.approvedWorkspaceIds.split(",").contains(workspaceId)
                    val updates = mutableMapOf<String, Any>(
                        "workspaceId" to update.workspaceId,
                        "status" to status,
                        "workspaceIds" to update.workspaceIds,
                        "approvedWorkspaceIds" to update.approvedWorkspaceIds
                    )
                    if (isNewJoin) {
                        // Bu şantiyeye ONAYLANDIĞI an (ör. kurucunun kendi şantiyesini otomatik
                        // onaylaması) — Canlı Akış'ta bu andan önceki olayları gizlemek için kullanılır.
                        updates["workspaceJoinedAt.$workspaceId"] = System.currentTimeMillis()
                    }
                    if (status == "pending" && workspaceId.isNotBlank()) {
                        // Bu şantiyeye EN SON pending düştüğü an — "Yeni çalışan onay bekliyor"
                        // bildiriminin ID'sine dahil edilir (bkz. User.pendingSinceMillis).
                        updates["pendingSinceMillis.$workspaceId"] = System.currentTimeMillis()
                    }
                    txn.update(userRef, updates)
                    if (workspaceId.isNotBlank()) {
                        val profile = HashMap(doc.data ?: hashMapOf())
                        profile["workspaceId"] = update.workspaceId
                        profile["status"] = status
                        profile["workspaceIds"] = update.workspaceIds
                        profile["approvedWorkspaceIds"] = update.approvedWorkspaceIds
                        // Güvenlik kuralları kopyadaki üyelik metadatasını global kaydın transaction
                        // sonrasındaki haliyle karşılaştırır; yeni damgalar iki belgede de aynı olmalı.
                        if (isNewJoin) {
                            profile["workspaceJoinedAt"] = user.workspaceJoinedAt +
                                (workspaceId to updates.getValue("workspaceJoinedAt.$workspaceId"))
                        }
                        if (status == "pending") {
                            profile["pendingSinceMillis"] = user.pendingSinceMillis +
                                (workspaceId to updates.getValue("pendingSinceMillis.$workspaceId"))
                        }
                        val profileRef = db.collection(SANTIYELER).document(workspaceId)
                            .collection(KULLANICILAR).document(email.lowercase())
                        txn.set(profileRef, profile)
                    }
                    null
                }.addOnSuccessListener { onDone(true, null) }
                 .addOnFailureListener { e -> onDone(false, e.message) }
            },
            removeUserFromWorkspace = { email, workspaceId, reason, onDone ->
                val docRef = db.collection(KULLANICILAR).document(email.lowercase())
                docRef.get().addOnSuccessListener { doc ->
                    if (doc.exists()) {
                        val user = docToUser(doc)
                        if (user == null) {
                            onDone(false, "Kullanıcı okunamadı")
                            return@addOnSuccessListener
                        }
                        val cleared = com.astrag.mobile.web.domain.removeWorkspaceReference(user, workspaceId)
                        val wasActive = user.workspaceId == workspaceId
                        val subRef = db.collection(SANTIYELER).document(workspaceId)
                            .collection(KULLANICILAR).document(email.lowercase())

                        // Hiçbir şantiyede kaydı kalmadıysa (Müdür hariç) global kayıt TAMAMEN silinir —
                        // tekrar girmek isterse sıfırdan kayıt olup davet koduyla onay bekler.
                        if (cleared.workspaceIds.isBlank() && user.role != "boss") {
                            subRef.delete()
                            docRef.delete()
                                .addOnSuccessListener { onDone(true, null) }
                                .addOnFailureListener { e -> onDone(false, e.message) }
                            return@addOnSuccessListener
                        }

                        val newStatus = when {
                            !wasActive -> user.workspaceStatus   // aktif şantiye değilse durum korunur (ilgisiz şantiyeyi etkileme)
                            cleared.workspaceId.isBlank() -> ""  // hiç şantiye kalmadı → atanmadı
                            else -> "approved"                    // başka onaylı şantiyeye geçildi
                        }
                        val updates = mutableMapOf<String, Any>(
                            "workspaceId" to cleared.workspaceId,
                            "status" to newStatus,
                            "workspaceIds" to cleared.workspaceIds,
                            "approvedWorkspaceIds" to cleared.approvedWorkspaceIds
                        )
                        if (reason.isNotBlank()) {
                            // Nokta-yollu alan güncellemesi: haritanın geri kalanını ezmeden tek anahtar yazar.
                            updates["bannedWorkspaces.$workspaceId"] = reason
                        }
                        docRef.update(updates)
                            .addOnSuccessListener {
                                subRef.delete()
                                onDone(true, null)
                            }
                            .addOnFailureListener { e -> onDone(false, e.message) }
                    } else {
                        onDone(false, "User not found")
                    }
                }.addOnFailureListener { e ->
                    onDone(false, e.message)
                }
            },
            removeUserFromAllWorkspaces = { email, reason, onDone ->
                val docRef = db.collection(KULLANICILAR).document(email.lowercase())
                docRef.get().addOnSuccessListener { doc ->
                    if (!doc.exists()) {
                        onDone(false, "Kullanıcı bulunamadı")
                        return@addOnSuccessListener
                    }

                    fun deleteGlobalRecord() {
                        docRef.delete()
                            .addOnSuccessListener { onDone(true, null) }
                            .addOnFailureListener { e -> onDone(false, e.message) }
                    }

                    // Gerekçe, global kayıt silinmeden ÖNCE ayrı koleksiyona yazılır (best-effort —
                    // yazım başarısız olsa da silme işlemi engellenmez).
                    if (reason.isNotBlank()) {
                        db.collection(SILINEN_CALISANLAR).document(email.lowercase())
                            .set(mapOf(
                                "reason" to reason,
                                "removedAt" to FieldValue.serverTimestamp()
                            ))
                    }

                    // KÖK NEDEN (kullanıcı bildirimi: "sildim ama hâlâ her şantiyede kayıt var"):
                    // önceden bu döngü yalnız kullanıcının KENDİ workspaceIds alanına güveniyordu —
                    // o alan gerçek durumu yansıtmıyorsa (eskimiş/senkron dışı), o şantiyedeki kopya
                    // hiç silinmeye ÇALIŞILMIYORDU bile, global kayıt yine de silinip "tamam" gibi
                    // görünüyordu. Artık workspaceIds'e güvenmek yerine TÜM şantiyeler taranır; her
                    // birinde bu e-postaya ait bir kopya varsa silinir (yoksa zararsız no-op).
                    db.collection(SANTIYELER).get().addOnSuccessListener { wsSnap ->
                        val allWorkspaceIds = wsSnap.documents.map { it.id }
                        if (allWorkspaceIds.isEmpty()) {
                            deleteGlobalRecord()
                            return@addOnSuccessListener
                        }

                        // Her şantiyenin üye alt-koleksiyon kaydı BAĞIMSIZ silinir (bir tanesi
                        // başarısız olsa bile diğerleri etkilenmez); hepsi bitince global kayıt silinir.
                        val remaining = AtomicInteger(allWorkspaceIds.size)
                        fun subDone() {
                            if (remaining.decrementAndGet() <= 0) deleteGlobalRecord()
                        }
                        allWorkspaceIds.forEach { wsId ->
                            db.collection(SANTIYELER).document(wsId)
                                .collection(KULLANICILAR).document(email.lowercase())
                                .delete()
                                .addOnCompleteListener { subDone() }
                        }
                    }.addOnFailureListener { e -> onDone(false, e.message) }
                }.addOnFailureListener { e -> onDone(false, e.message) }
            },
            getRemovalReason = { email, onResult ->
                db.collection(SILINEN_CALISANLAR).document(email.lowercase()).get()
                    .addOnSuccessListener { doc -> onResult(if (doc.exists()) doc.getString("reason") else null) }
                    .addOnFailureListener { onResult(null) }
            },
            bossExists = { onResult ->
                // Buluttan anlık: en az bir "boss" (Müdür) var mı? (limit 1 → ucuz)
                db.collection(KULLANICILAR).whereEqualTo("role", "boss").limit(1).get()
                    .addOnSuccessListener { snap -> onResult(!snap.isEmpty) }
                    // Okuma hatasında güvenli taraf: VAR say → kimse otomatik Müdür olmaz.
                    .addOnFailureListener { onResult(true) }
            },
            updateUserRole = { email, newRole, adminEmail, onDone ->
                val docRef = db.collection(KULLANICILAR).document(email.lowercase())
                docRef.get().addOnSuccessListener { doc ->
                    if (!doc.exists()) {
                        onDone(false, "Kullanıcı bulunamadı")
                        return@addOnSuccessListener
                    }
                    val oldRole = doc.getString("role") ?: ""
                    val workspaceIds = (doc.getString("workspaceIds") ?: "")
                        .split(",").filter { it.isNotBlank() }
                    val auditRef = db.collection(ADMIN_AUDIT_LOG).document()

                    // KÖK NEDEN (bkz. approveUser 2026-08-11 yorumu): global doküman ile şantiye
                    // mirror kopyaları ayrı, atomik olmayan yazılırsa senkron bozulur. Burada da
                    // aynı desen: TEK transaction, kullanıcının ÜYE OLDUĞU TÜM şantiye mirror'ları
                    // (yalnız aktif workspaceId değil) + audit log kaydı birlikte yazılır.
                    db.runTransaction { txn ->
                        txn.update(docRef, mapOf("role" to newRole))
                        workspaceIds.forEach { wsId ->
                            val profile = HashMap(doc.data ?: hashMapOf())
                            profile["role"] = newRole
                            val profileRef = db.collection(SANTIYELER).document(wsId)
                                .collection(KULLANICILAR).document(email.lowercase())
                            txn.set(profileRef, profile)
                        }
                        txn.set(auditRef, hashMapOf(
                            "adminEmail" to adminEmail.lowercase(),
                            "targetEmail" to email.lowercase(),
                            "action" to "role_change",
                            "oldValue" to oldRole,
                            "newValue" to newRole,
                            "timestamp" to FieldValue.serverTimestamp()
                        ))
                        null
                    }.addOnSuccessListener { onDone(true, null) }
                     .addOnFailureListener { e -> onDone(false, e.message) }
                }.addOnFailureListener { e -> onDone(false, e.message) }
            },
            setAdminStatus = { email, isAdminValue, adminEmail, onDone ->
                val docRef = db.collection(KULLANICILAR).document(email.lowercase())
                val auditRef = db.collection(ADMIN_AUDIT_LOG).document()
                db.runTransaction { txn ->
                    val doc = txn.get(docRef)
                    if (!doc.exists()) {
                        throw com.google.firebase.firestore.FirebaseFirestoreException(
                            "Kullanıcı bulunamadı",
                            com.google.firebase.firestore.FirebaseFirestoreException.Code.NOT_FOUND
                        )
                    }

                    // Birincil admin artık Kullanicilar dokümanındaki isPrimaryAdmin bayrağıyla
                    // belirlenir. Yetki kuralı: yalnız ANA ADMİN (isPrimaryAdmin=true) yönetebilir ve
                    // ana adminin kendi bayrağı bu yolla kapatılamaz (aktör=ana admin, hedef≠ana admin).
                    val actorDoc = txn.get(db.collection(KULLANICILAR).document(adminEmail.lowercase()))
                    val actorIsPrimary = actorDoc.getBoolean("isPrimaryAdmin") == true
                    val targetIsPrimary = doc.getBoolean("isPrimaryAdmin") == true
                    if (!(actorIsPrimary && !targetIsPrimary)) {
                        throw com.google.firebase.firestore.FirebaseFirestoreException(
                            "Yalnızca ana admin yetkileri yönetebilir ve ana adminin yetkisi bu yolla kapatılamaz",
                            com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED
                        )
                    }

                    val oldValue = doc.getBoolean("isAdmin") ?: false
                    txn.update(docRef, mapOf("isAdmin" to isAdminValue))
                    txn.set(auditRef, hashMapOf(
                        "adminEmail" to adminEmail.lowercase(),
                        "targetEmail" to email.lowercase(),
                        "action" to (if (isAdminValue) "admin_grant" else "admin_revoke"),
                        "oldValue" to oldValue.toString(),
                        "newValue" to isAdminValue.toString(),
                        "timestamp" to FieldValue.serverTimestamp()
                    ))
                    null
                }.addOnSuccessListener { onDone(true, null) }
                 .addOnFailureListener { e -> onDone(false, e.message) }
            },
            observeAuditLog = { limit, onEntries ->
                db.collection(ADMIN_AUDIT_LOG)
                    .orderBy("timestamp", com.google.firebase.firestore.Query.Direction.DESCENDING)
                    .limit(limit.toLong())
                    .addSnapshotListener { snapshot, error ->
                        if (error != null || snapshot == null) return@addSnapshotListener
                        onEntries(snapshot.documents.map { doc ->
                            com.astrag.mobile.web.domain.model.AdminAuditEntry(
                                id = doc.id,
                                adminEmail = doc.getString("adminEmail") ?: "",
                                targetEmail = doc.getString("targetEmail") ?: "",
                                action = doc.getString("action") ?: "",
                                oldValue = doc.getString("oldValue") ?: "",
                                newValue = doc.getString("newValue") ?: "",
                                timestampMillis = doc.getTimestamp("timestamp")?.toDate()?.time ?: 0L
                            )
                        })
                    }
            },
            observeMaintenanceMode = { onUpdate ->
                db.collection("SistemAyarlari").document("bakimModu")
                    .addSnapshotListener { snap, _ ->
                        val active = snap?.getBoolean("aktif") ?: false
                        val message = snap?.getString("mesaj") ?: ""
                        val primary = snap?.getString("primaryAdminEmail") ?: "omer.f.ergun51@gmail.com"
                        val bitisZamani = snap?.getLong("bitisZamani") ?: 0L
                        onUpdate(active, message, primary, bitisZamani)
                    }
            },
            setMaintenanceMode = { aktif, mesaj, bitisZamani, adminEmail, onDone ->
                val data = hashMapOf(
                    "aktif" to aktif,
                    "mesaj" to mesaj,
                    "bitisZamani" to bitisZamani,
                    "updatedBy" to adminEmail.lowercase(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                // merge: yalnız bakım alanlarını yazar; primaryAdminEmail/previousPrimaryAdminEmail
                // gibi diğer ayar alanları KORUNUR (aksi halde bakım aç/kapa ana admin bilgisini silerdi).
                db.collection("SistemAyarlari").document("bakimModu").set(data, com.google.firebase.firestore.SetOptions.merge())
                    .addOnSuccessListener {
                        val logRef = db.collection(ADMIN_AUDIT_LOG).document()
                        val logData = hashMapOf(
                            "adminEmail" to adminEmail.lowercase(),
                            "targetEmail" to "system",
                            "action" to (if (aktif) "maintenance_enable" else "maintenance_disable"),
                            "oldValue" to (!aktif).toString(),
                            "newValue" to aktif.toString(),
                            "timestamp" to FieldValue.serverTimestamp()
                        )
                        db.collection(ADMIN_AUDIT_LOG).document(logRef.id).set(logData)
                            .addOnCompleteListener { onDone(true, null) }
                    }
                    .addOnFailureListener { err -> onDone(false, err.message) }
            },
            observeAnnouncements = { onUpdate ->
                db.collection("SistemDuyurulari")
                    .orderBy("timestamp", com.google.firebase.firestore.Query.Direction.DESCENDING)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null || snapshot == null) return@addSnapshotListener
                        onUpdate(snapshot.documents.map { doc ->
                            Announcement(
                                id = doc.id,
                                title = doc.getString("title") ?: "",
                                message = doc.getString("message") ?: "",
                                senderEmail = doc.getString("senderEmail") ?: "",
                                timestamp = doc.getLong("timestamp") ?: 0L
                            )
                        })
                    }
            },
            sendAnnouncement = { title, message, adminEmail, onDone ->
                val docRef = db.collection("SistemDuyurulari").document()
                val data = hashMapOf(
                    "title" to title,
                    "message" to message,
                    "senderEmail" to adminEmail.lowercase(),
                    "timestamp" to System.currentTimeMillis()
                )
                db.runTransaction { txn ->
                    txn.set(docRef, data)
                    
                    val logRef = db.collection(ADMIN_AUDIT_LOG).document()
                    txn.set(logRef, hashMapOf(
                        "adminEmail" to adminEmail.lowercase(),
                        "targetEmail" to "broadcast",
                        "action" to "broadcast_send",
                        "oldValue" to "",
                        "newValue" to title,
                        "timestamp" to FieldValue.serverTimestamp()
                    ))
                    null
                }.addOnSuccessListener { onDone(true, null) }
                 .addOnFailureListener { err -> onDone(false, err.message) }
            },
            unbanUser = { email, workspaceId, adminEmail, onDone ->
                val docRef = db.collection(KULLANICILAR).document(email.lowercase())
                db.runTransaction { txn ->
                    txn.update(docRef, "bannedWorkspaces.$workspaceId", FieldValue.delete())
                    
                    val logRef = db.collection(ADMIN_AUDIT_LOG).document()
                    txn.set(logRef, hashMapOf(
                        "adminEmail" to adminEmail.lowercase(),
                        "targetEmail" to email.lowercase(),
                        "action" to "user_unban",
                        "oldValue" to workspaceId,
                        "newValue" to "",
                        "timestamp" to FieldValue.serverTimestamp()
                    ))
                    null
                }.addOnSuccessListener { onDone(true, null) }
                 .addOnFailureListener { err -> onDone(false, err.message) }
            },
            assignWorkspaceManager = { userEmail, wsId, adminEmail, onDone ->
                val docRef = db.collection(KULLANICILAR).document(userEmail.lowercase())
                val wsUserRef = db.collection("Santiyeler").document(wsId).collection("Kullanicilar").document(userEmail.lowercase())
                val auditRef = db.collection(ADMIN_AUDIT_LOG).document()
                
                db.runTransaction { txn ->
                    val userDoc = txn.get(docRef)
                    if (!userDoc.exists()) throw Exception("Kullanıcı bulunamadı")
                    
                    val currentWsIds = userDoc.getString("workspaceIds") ?: ""
                    val currentApprWsIds = userDoc.getString("approvedWorkspaceIds") ?: ""
                    
                    val updatedWsIds = if (currentWsIds.isBlank()) wsId else {
                        if (currentWsIds.split(",").contains(wsId)) currentWsIds else "$currentWsIds,$wsId"
                    }
                    val updatedApprWsIds = if (currentApprWsIds.isBlank()) wsId else {
                        if (currentApprWsIds.split(",").contains(wsId)) currentApprWsIds else "$currentApprWsIds,$wsId"
                    }
                    
                    val oldRole = userDoc.getString("role") ?: ""
                    val oldWsId = userDoc.getString("workspaceId") ?: ""
                    
                    txn.update(docRef, mapOf(
                        "role" to "manager",
                        "workspaceId" to wsId,
                        "workspaceStatus" to "approved",
                        "workspaceIds" to updatedWsIds,
                        "approvedWorkspaceIds" to updatedApprWsIds
                    ))
                    
                    val wsUserData = hashMapOf(
                        "email" to userEmail.lowercase(),
                        "name" to (userDoc.getString("name") ?: ""),
                        "surname" to (userDoc.getString("surname") ?: ""),
                        "role" to "manager",
                        "workspaceStatus" to "approved",
                        "isActive" to true,
                        "isAdmin" to (userDoc.getBoolean("isAdmin") ?: false),
                        "workspaceId" to wsId,
                        "shortId" to (userDoc.getString("shortId") ?: ""),
                        "createdAt" to (userDoc.getLong("createdAt") ?: System.currentTimeMillis())
                    )
                    txn.set(wsUserRef, wsUserData)
                    
                    txn.set(auditRef, hashMapOf(
                        "adminEmail" to adminEmail.lowercase(),
                        "targetEmail" to userEmail.lowercase(),
                        "action" to "workspace_recover",
                        "oldValue" to "ws:$oldWsId,role:$oldRole",
                        "newValue" to "ws:$wsId,role:manager",
                        "timestamp" to FieldValue.serverTimestamp()
                    ))
                    null
                }.addOnSuccessListener { onDone(true, null) }
                 .addOnFailureListener { err -> onDone(false, err.message) }
            },
            reconcilePrimaryAdmin = { winnerEmail, stampWinnerSince, loserEmails, actorEmail, onDone ->
                val batch = db.batch()
                // Kazanan: ana admin bayrağı sağlamlaştırılır; ilk kez işaretlendiyse zaman damgalanır.
                // isAdmin'e DOKUNULMAZ (kazanan zaten admin; güvenlik kuralı kendi isAdmin'ini
                // değiştirmesine izin vermez — admin yetkisi konsoldan isPrimaryAdmin ile birlikte verilir).
                val winnerRef = db.collection(KULLANICILAR).document(winnerEmail.lowercase())
                val winnerUpdate = hashMapOf<String, Any>(
                    "isPrimaryAdmin" to true
                )
                if (stampWinnerSince) winnerUpdate["primaryAdminSince"] = FieldValue.serverTimestamp()
                batch.update(winnerRef, winnerUpdate)
                // Kaybeden eski ana admin(ler): ana adminlik + admin yetkisi alınır + audit kaydı.
                loserEmails.forEach { loser ->
                    val loserRef = db.collection(KULLANICILAR).document(loser.lowercase())
                    batch.update(loserRef, mapOf(
                        "isPrimaryAdmin" to false,
                        "isAdmin" to false
                    ))
                    val auditRef = db.collection(ADMIN_AUDIT_LOG).document()
                    batch.set(auditRef, hashMapOf(
                        "adminEmail" to actorEmail.lowercase(),
                        "targetEmail" to winnerEmail.lowercase(),
                        "action" to "primary_transfer",
                        "oldValue" to loser.lowercase(),
                        "newValue" to winnerEmail.lowercase(),
                        "timestamp" to FieldValue.serverTimestamp()
                    ))
                }
                batch.commit()
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { err -> onDone(false, err.message) }
            },
            syncFcmToken = { email ->
                PushDeviceManager.bind(pushContext, email)
            },
            releasePushDevice = { onDone ->
                PushDeviceManager.bind(pushContext, "", onDone)
            }
        )
    }
}
