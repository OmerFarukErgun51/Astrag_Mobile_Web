package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.domain.model.User
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Locale

private const val USERS = "users"

private val dateFormat = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("tr"))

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
                    if (error != null || snapshot == null) {
                        onUsers(emptyList())
                        return@addSnapshotListener
                    }
                    val list = snapshot.documents.mapNotNull { doc ->
                        val email = doc.getString("email") ?: return@mapNotNull null
                        val createdStr = doc.getTimestamp("createdAt")?.toDate()
                            ?.let { dateFormat.format(it) } ?: ""
                        User(
                            username = email.substringBefore("@"),
                            email = email,
                            name = doc.getString("name") ?: "",
                            surname = doc.getString("surname") ?: "",
                            role = doc.getString("role") ?: "",
                            phone = doc.getString("phone") ?: "",
                            hireDate = "",
                            dailyWage = 0.0,
                            workspaceStatus = doc.getString("status"),
                            uid = doc.getString("uid") ?: "",
                            shortId = doc.getString("shortId") ?: "",
                            createdAt = createdStr
                        )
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
                    .update("status", "approved", "role", role)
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
            }
        )
    }
}
