package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.domain.model.ActivityEvent
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore

// Hiyerarşik yapı: /Şantiyeler/{workspaceId}/CanlıAkış/{id}
private const val SANTIYELER = "Santiyeler"
private const val CANLI_AKIS = "CanliAkis"

private fun docToEvent(doc: DocumentSnapshot): ActivityEvent? {
    val id = doc.getString("id") ?: return null
    return ActivityEvent(
        id = id,
        kind = doc.getString("kind") ?: "",
        message = doc.getString("message") ?: "",
        timeMillis = doc.getLong("timeMillis") ?: 0L,
        actorEmail = doc.getString("actorEmail") ?: "",
        dayKey = doc.getString("dayKey") ?: "",
        stamp = doc.getString("stamp") ?: "",
        targetEmail = doc.getString("targetEmail") ?: ""
    )
}

@Composable
actual fun rememberActivityRepository(): ActivityRepository {
    val db = remember { FirebaseFirestore.getInstance() }

    return remember {
        val slots = ListenerSlots()
        ActivityRepository(
            logActivity = { workspaceId, event, onDone ->
                val data = hashMapOf(
                    "id" to event.id,
                    "kind" to event.kind,
                    "message" to event.message,
                    "timeMillis" to event.timeMillis,
                    "actorEmail" to event.actorEmail,
                    "dayKey" to event.dayKey,
                    "stamp" to event.stamp,
                    "targetEmail" to event.targetEmail
                )
                db.collection(SANTIYELER).document(workspaceId).collection(CANLI_AKIS).document(event.id)
                    .set(data)
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },
            stopObservingActivity = { slots.stop("activity") },
            observeActivity = { workspaceId, onEvents ->
                slots.put("activity", db.collection(SANTIYELER).document(workspaceId).collection(CANLI_AKIS)
                    .addSnapshotListener { snap, err ->
                        // Geçici hata/null'da mevcut durumu koru (boş liste yayma).
                        if (err != null || snap == null) return@addSnapshotListener
                        onEvents(snap.documents.mapNotNull { docToEvent(it) })
                    })
            },
            purgeOldEvents = { workspaceId, todayKey ->
                // Gün bitince: bugüne ait OLMAYAN, HEDEFSİZ (genel akış) olayları sil. Hedefli
                // (targetEmail dolu) olaylar silinmez — bunlar artık bildirim zili kaynağı da
                // olabiliyor (ör. worker_removed_by_other); okunmadan sessizce kaybolmamalı.
                db.collection(SANTIYELER).document(workspaceId).collection(CANLI_AKIS)
                    .whereNotEqualTo("dayKey", todayKey)
                    .whereEqualTo("targetEmail", "")
                    .get()
                    .addOnSuccessListener { snap ->
                        snap.documents.forEach { it.reference.delete() }
                    }
            }
        )
    }
}
