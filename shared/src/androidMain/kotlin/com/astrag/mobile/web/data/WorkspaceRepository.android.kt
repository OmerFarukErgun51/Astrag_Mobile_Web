package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.domain.model.Workspace
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.astrag.mobile.web.domain.isEntityNameTaken

// NOT: Firestore/Storage Security Rules dili literal yol segmentlerinde Türkçe karakter
// desteklemiyor (derleme hatası) — koleksiyon adları ASCII'ye sadeleştirildi.
private const val WORKSPACES = "Santiyeler"
private const val WORKSPACE_NAME_TAKEN = "Bu isimde bir şantiye zaten var. Farklı bir ad seçin."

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
            deleteWorkspace = { id, _, onDone ->
                com.google.firebase.functions.FirebaseFunctions.getInstance("europe-west1")
                    .getHttpsCallable("deleteWorkspace").call(mapOf("workspaceId" to id))
                    .addOnSuccessListener { onDone(true, "") }
                    .addOnFailureListener { onDone(false, it.message ?: "Şantiye temizliği tamamlanamadı. Tekrar deneyin.") }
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
