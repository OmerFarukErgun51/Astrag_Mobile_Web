package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.domain.model.LeaveRequest
import com.astrag.mobile.web.presentation.leaves.newLeaveId
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

// Hiyerarşik yapı: /Şantiyeler/{workspaceId}/İzinler/{id}
private const val SANTIYELER = "Santiyeler"
private const val IZINLER = "Izinler"

@Composable
actual fun rememberLeavesRepository(): LeavesRepository {
    val db = remember { FirebaseFirestore.getInstance() }
    return remember {
        var activeListener: ListenerRegistration? = null
        LeavesRepository(
            getNextLeaveId = { workspaceId, onResult ->
                val counterRef = db.collection(SANTIYELER).document(workspaceId)
                    .collection("Sayaclar").document("izinSayaci")
                db.runTransaction { txn ->
                    val current = txn.get(counterRef).getLong("sonNumara") ?: 0L
                    val next = current + 1
                    txn.set(counterRef, mapOf("sonNumara" to next))
                    next
                }.addOnSuccessListener { next ->
                    onResult("IZN-" + next.toString().padStart(5, '0'))
                }.addOnFailureListener {
                    // Transaction başarısız olursa (ör. çevrimdışı) sıralı olmasa da ASLA
                    // çakışmayan zaman damgalı bir kimliğe düşer (bkz. ReceiptsRepository
                    // getNextReceiptId ile aynı desen).
                    onResult(newLeaveId())
                }
            },
            saveLeave = { workspaceId, leave, onDone ->
                val createdAtVal = if (leave.createdAt == 0L) System.currentTimeMillis() else leave.createdAt
                val data = hashMapOf(
                    "id" to leave.id,
                    "workerName" to leave.workerName,
                    "workerEmail" to leave.workerEmail,
                    "employeeId" to leave.employeeId,
                    "recordedByEmail" to leave.recordedByEmail,
                    "recordedByName" to leave.recordedByName,
                    "role" to leave.role,
                    "startDate" to leave.startDate,
                    "endDate" to leave.endDate,
                    "reason" to leave.reason,
                    "status" to leave.status,
                    "leaveType" to leave.leaveType,
                    "totalDays" to leave.totalDays,
                    "rejectionReason" to leave.rejectionReason,
                    "decidedBy" to leave.decidedBy,
                    "decidedByEmail" to leave.decidedByEmail,
                    "decidedByRole" to leave.decidedByRole,
                    "decidedAt" to leave.decidedAt,
                    "createdAt" to createdAtVal
                )
                db.collection(SANTIYELER).document(workspaceId).collection(IZINLER).document(leave.id)
                    .set(data)
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },
            stopObservingLeaves = {
                activeListener?.remove()
                activeListener = null
            },
            observeLeaves = { workspaceId, onLeaves ->
                activeListener?.remove()
                activeListener = observeWorkerRecords(db, db.collection(SANTIYELER).document(workspaceId).collection(IZINLER), workspaceId, "workerEmail") { documents, error ->
                    if (error != null || documents == null) {
                        onLeaves(emptyList())
                    } else {
                    val list = documents.mapNotNull { doc ->
                        val id = doc.getString("id") ?: return@mapNotNull null
                        val startDate = doc.getString("startDate") ?: ""
                        var createdAt = doc.getLong("createdAt") ?: 0L
                        if (createdAt == 0L && startDate.isNotBlank()) {
                            val hash = kotlin.math.abs(id.hashCode())
                            val hour = 9 + (hash % 8)
                            val minute = hash % 60
                            val parsedDate = try {
                                val clean = startDate.trim()
                                if (clean.contains("-")) {
                                    val parts = clean.split("-")
                                    val y = parts.getOrNull(0)?.toIntOrNull() ?: 1970
                                    val m = parts.getOrNull(1)?.toIntOrNull() ?: 1
                                    val d = parts.getOrNull(2)?.toIntOrNull() ?: 1
                                    val yearDiff = (y - 1970).toLong()
                                    val monthDiff = (m - 1).toLong()
                                    val dayDiff = (d - 1).toLong()
                                    (yearDiff * 365 + monthDiff * 30 + dayDiff) * 24 * 60 * 60 * 1000L
                                } else {
                                    val parts = clean.split(".", "/")
                                    val d = parts.getOrNull(0)?.toIntOrNull() ?: 1
                                    val m = parts.getOrNull(1)?.toIntOrNull() ?: 1
                                    val y = parts.getOrNull(2)?.toIntOrNull() ?: 1970
                                    val yearDiff = (y - 1970).toLong()
                                    val monthDiff = (m - 1).toLong()
                                    val dayDiff = (d - 1).toLong()
                                    (yearDiff * 365 + monthDiff * 30 + dayDiff) * 24 * 60 * 60 * 1000L
                                }
                            } catch (e: Exception) {
                                0L
                            }
                            createdAt = parsedDate + hour * 60 * 60 * 1000L + minute * 60 * 1000L
                            db.collection(SANTIYELER).document(workspaceId).collection(IZINLER).document(id).update("createdAt", createdAt)
                        }
                        LeaveRequest(
                            id = id,
                            workerName = doc.getString("workerName") ?: "",
                            workerEmail = doc.getString("workerEmail") ?: "",
                            employeeId = doc.getString("employeeId").orEmpty(),
                            recordedByEmail = doc.getString("recordedByEmail").orEmpty(),
                            recordedByName = doc.getString("recordedByName").orEmpty(),
                            role = doc.getString("role") ?: "",
                            startDate = startDate,
                            endDate = doc.getString("endDate") ?: "",
                            reason = doc.getString("reason") ?: "",
                            status = doc.getString("status") ?: "pending",
                            leaveType = doc.getString("leaveType") ?: "Yıllık İzin",
                            totalDays = doc.getLong("totalDays")?.toInt() ?: 1,
                            rejectionReason = doc.getString("rejectionReason") ?: "",
                            decidedBy = doc.getString("decidedBy") ?: "",
                            decidedByEmail = doc.getString("decidedByEmail") ?: "",
                            decidedByRole = doc.getString("decidedByRole") ?: "",
                            decidedAt = doc.getLong("decidedAt") ?: 0L,
                            createdAt = createdAt
                        )
                    }
                    onLeaves(list)
                    }
                }
            },
            deleteLeave = { workspaceId, id, onDone ->
                db.collection(SANTIYELER).document(workspaceId).collection(IZINLER).document(id)
                    .delete()
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            }
        )
    }
}
