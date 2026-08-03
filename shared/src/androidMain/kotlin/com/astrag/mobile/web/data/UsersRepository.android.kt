package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.domain.model.User
import com.google.firebase.firestore.FirebaseFirestore

private const val USERS = "users"

@Composable
actual fun rememberUsersRepository(): UsersRepository {
    val db = remember { FirebaseFirestore.getInstance() }

    return remember {
        UsersRepository(
            saveUser = { user, onDone ->
                val data = hashMapOf(
                    "email" to user.email,
                    "name" to user.name,
                    "role" to user.role,
                    "phone" to user.phone,
                    "status" to (user.workspaceStatus ?: "approved"),
                    "dailyWage" to user.dailyWage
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
                        User(
                            username = email.substringBefore("@"),
                            email = email,
                            name = doc.getString("name") ?: "",
                            role = doc.getString("role") ?: "worker",
                            phone = doc.getString("phone") ?: "",
                            hireDate = "",
                            dailyWage = doc.getDouble("dailyWage") ?: 0.0,
                            workspaceStatus = doc.getString("status")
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
            deleteUser = { email, onDone ->
                db.collection(USERS).document(email.lowercase())
                    .delete()
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            }
        )
    }
}
