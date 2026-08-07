package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.domain.model.ActivityEvent
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore

private const val ACTIVITY = "canli_akis"

private fun docToEvent(doc: DocumentSnapshot): ActivityEvent? {
    val id = doc.getString("id") ?: return null
    return ActivityEvent(
        id = id,
        kind = doc.getString("kind") ?: "",
        message = doc.getString("message") ?: "",
        timeMillis = doc.getLong("timeMillis") ?: 0L,
        actorEmail = doc.getString("actorEmail") ?: "",
        dayKey = doc.getString("dayKey") ?: "",
        stamp = doc.getString("stamp") ?: ""
    )
}

@Composable
actual fun rememberActivityRepository(): ActivityRepository {
    val db = remember { FirebaseFirestore.getInstance() }

    return remember {
        ActivityRepository(
            logActivity = { event, onDone ->
                val data = hashMapOf(
                    "id" to event.id,
                    "kind" to event.kind,
                    "message" to event.message,
                    "timeMillis" to event.timeMillis,
                    "actorEmail" to event.actorEmail,
                    "dayKey" to event.dayKey,
                    "stamp" to event.stamp
                )
                db.collection(ACTIVITY).document(event.id)
                    .set(data)
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },
            observeActivity = { onEvents ->
                db.collection(ACTIVITY).addSnapshotListener { snap, err ->
                    // Geçici hata/null'da mevcut durumu koru (boş liste yayma).
                    if (err != null || snap == null) return@addSnapshotListener
                    onEvents(snap.documents.mapNotNull { docToEvent(it) })
                }
            },
            purgeOldEvents = { todayKey ->
                // Gün bitince: bugüne ait OLMAYAN olayları sil (dün ve öncesi tamamen temizlenir).
                db.collection(ACTIVITY)
                    .whereNotEqualTo("dayKey", todayKey)
                    .get()
                    .addOnSuccessListener { snap ->
                        snap.documents.forEach { it.reference.delete() }
                    }
            }
        )
    }
}
