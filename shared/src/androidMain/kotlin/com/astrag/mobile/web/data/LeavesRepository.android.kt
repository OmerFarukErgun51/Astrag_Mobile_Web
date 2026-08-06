package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.domain.model.LeaveRequest
import com.google.firebase.firestore.FirebaseFirestore

private const val LEAVES = "leaves"

@Composable
actual fun rememberLeavesRepository(): LeavesRepository {
    val db = remember { FirebaseFirestore.getInstance() }
    return remember {
        LeavesRepository(
            saveLeave = { leave, onDone ->
                val createdAtVal = if (leave.createdAt == 0L) System.currentTimeMillis() else leave.createdAt
                val data = hashMapOf(
                    "id" to leave.id,
                    "workerName" to leave.workerName,
                    "workerEmail" to leave.workerEmail,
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
                    "createdAt" to createdAtVal
                )
                db.collection(LEAVES).document(leave.id)
                    .set(data)
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },
            observeLeaves = { onLeaves ->
                db.collection(LEAVES).addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) {
                        onLeaves(emptyList())
                        return@addSnapshotListener
                    }
                    val list = snapshot.documents.mapNotNull { doc ->
                        val id = doc.getString("id") ?: return@mapNotNull null
                        LeaveRequest(
                            id = id,
                            workerName = doc.getString("workerName") ?: "",
                            workerEmail = doc.getString("workerEmail") ?: "",
                            role = doc.getString("role") ?: "",
                            startDate = doc.getString("startDate") ?: "",
                            endDate = doc.getString("endDate") ?: "",
                            reason = doc.getString("reason") ?: "",
                            status = doc.getString("status") ?: "pending",
                            leaveType = doc.getString("leaveType") ?: "Yıllık İzin",
                            totalDays = doc.getLong("totalDays")?.toInt() ?: 1,
                            rejectionReason = doc.getString("rejectionReason") ?: "",
                            decidedBy = doc.getString("decidedBy") ?: "",
                            decidedByEmail = doc.getString("decidedByEmail") ?: "",
                            decidedByRole = doc.getString("decidedByRole") ?: "",
                            createdAt = doc.getLong("createdAt") ?: 0L
                        )
                    }
                    onLeaves(list)
                }
            },
            deleteLeave = { id, onDone ->
                db.collection(LEAVES).document(id)
                    .delete()
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            }
        )
    }
}
