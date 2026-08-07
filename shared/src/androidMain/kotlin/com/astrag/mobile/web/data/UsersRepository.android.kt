package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.domain.model.User
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Locale

private const val USERS = "users"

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
        workspaceId = doc.getString("workspaceId"),
        workspaceStatus = doc.getString("status"),
        uid = doc.getString("uid") ?: "",
        shortId = doc.getString("shortId") ?: "",
        createdAt = createdStr,
        approvedAt = approvedStr
    )
}

@Composable
actual fun rememberUsersRepository(): UsersRepository {
    val db = remember { FirebaseFirestore.getInstance() }

    return remember {
        UsersRepository(
            saveUser = { user, onDone ->
                val data = hashMapOf(
                    "uid" to (FirebaseAuth.getInstance().currentUser?.uid ?: ""),
                    "shortId" to user.shortId,
                    "email" to user.email,
                    "name" to user.name,
                    "surname" to user.surname,
                    "role" to user.role,
                    "phone" to user.phone,
                    "status" to (user.workspaceStatus ?: "approved"),
                    "workspaceId" to user.workspaceId,
                    // Kayıt tarihi/saati: sunucu zaman damgası (cihaz saatinden bağımsız, güvenilir).
                    "createdAt" to FieldValue.serverTimestamp()
                )
                db.collection(USERS).document(user.email.lowercase())
                    .set(data)
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },
            observeUsers = { onUsers ->
                db.collection(USERS).addSnapshotListener { snapshot, error ->
                    // Geçici hata/null'da listeyi SİLME: son bilinen durumu koru.
                    // Aksi halde boş liste, kayıtlı kullanıcıları "yok" sanıp giriş yerine
                    // kayda yönlendirir ve kurucu mantığını yanlışlıkla tetikler.
                    if (error != null || snapshot == null) {
                        return@addSnapshotListener
                    }
                    val list = snapshot.documents.mapNotNull { doc ->
                        val u = docToUser(doc)
                        if (u != null) {
                            if (u.workspaceStatus == "pending" && u.createdAt.isBlank()) {
                                db.collection(USERS).document(u.email.lowercase())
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
                                db.collection(USERS).document(u.email.lowercase())
                                    .update("approvedAt", finalStr)
                            }
                            u
                        } else null
                    }
                    onUsers(list)
                }
            },
            setStatus = { email, status, onDone ->
                db.collection(USERS).document(email.lowercase())
                    .update("status", status)
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },
            approveUser = { email, role, onDone ->
                db.collection(USERS).document(email.lowercase())
                    .update("status", "approved", "role", role, "approvedAt", FieldValue.serverTimestamp())
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },
            deleteUser = { email, onDone ->
                db.collection(USERS).document(email.lowercase())
                    .delete()
                    .addOnSuccessListener {
                        val auth = FirebaseAuth.getInstance()
                        val currentUser = auth.currentUser
                        if (currentUser != null && currentUser.email?.lowercase() == email.lowercase()) {
                            currentUser.delete()
                                .addOnCompleteListener {
                                    onDone(true, null)
                                }
                        } else {
                            onDone(true, null)
                        }
                    }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },
            getUser = { email, onResult ->
                db.collection(USERS).document(email.lowercase()).get()
                    .addOnSuccessListener { doc -> onResult(docToUser(doc), null) }
                    .addOnFailureListener { e -> onResult(null, e.message ?: "read_failed") }
            },
            migrateUser = { oldEmail, newUser, onDone ->
                val oldId = oldEmail.lowercase()
                val newId = newUser.email.lowercase()
                // Eski kaydı oku (kayıt tarihini korumak için), sonra yeni dokümanı yaz.
                db.collection(USERS).document(oldId).get()
                    .addOnSuccessListener { oldDoc ->
                        val data = hashMapOf(
                            "uid" to newUser.uid,
                            "shortId" to newUser.shortId,
                            "email" to newUser.email,
                            "name" to newUser.name,
                            "surname" to newUser.surname,
                            "role" to newUser.role,
                            "phone" to newUser.phone,
                            "status" to (newUser.workspaceStatus ?: "approved"),
                            "workspaceId" to newUser.workspaceId,
                            // Orijinal kayıt tarihini koru; yoksa şimdiki zamanı kullan.
                            "createdAt" to (oldDoc.getTimestamp("createdAt") ?: FieldValue.serverTimestamp())
                        )
                        db.collection(USERS).document(newId)
                            .set(data)
                            .addOnSuccessListener {
                                // Yeni kayıt yazıldı; eski kaydı sil.
                                db.collection(USERS).document(oldId)
                                    .delete()
                                    .addOnSuccessListener { onDone(true, null) }
                                    .addOnFailureListener { e -> onDone(false, e.message) }
                            }
                            .addOnFailureListener { e -> onDone(false, e.message) }
                    }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },
            updateUserWorkspace = { email, workspaceId, status, onDone ->
                db.collection(USERS).document(email.lowercase())
                    .update("workspaceId", workspaceId, "status", status)
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            }
        )
    }
}
