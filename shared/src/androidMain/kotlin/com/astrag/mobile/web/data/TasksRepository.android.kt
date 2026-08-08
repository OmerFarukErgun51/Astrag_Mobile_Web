package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.domain.model.ChecklistItem
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.storage.FirebaseStorage
import java.io.File

private const val SANTIYELER = "Şantiyeler"
private const val GOREVLER = "Görevler"

private fun docToTask(doc: DocumentSnapshot): Task? {
    val id = doc.getString("id") ?: return null
    
    // Checklist parse et
    val checklistRaw = doc.get("checklist") as? List<Map<String, Any>> ?: emptyList()
    val checklist = checklistRaw.mapNotNull { map ->
        val itemId = map["id"] as? String ?: return@mapNotNull null
        val itemText = map["text"] as? String ?: ""
        val itemDone = map["isDone"] as? Boolean ?: false
        ChecklistItem(id = itemId, text = itemText, isDone = itemDone)
    }

    return Task(
        id = id,
        title = doc.getString("title") ?: "",
        category = doc.getString("category") ?: "",
        description = doc.getString("description") ?: "",
        assigneeEmail = doc.getString("assigneeEmail") ?: "",
        assigneeName = doc.getString("assigneeName") ?: "",
        priority = doc.getString("priority") ?: "medium",
        status = doc.getString("status") ?: "pending",
        deadline = doc.getString("deadline") ?: "",
        startedAt = doc.getString("startedAt") ?: "",
        completedAt = doc.getString("completedAt") ?: "",
        progressPercent = doc.getLong("progressPercent")?.toInt() ?: 0,
        checklist = checklist,
        isNumerical = doc.getBoolean("isNumerical") ?: false,
        targetValue = doc.getDouble("targetValue") ?: 0.0,
        currentValue = doc.getDouble("currentValue") ?: 0.0,
        unit = doc.getString("unit") ?: "",
        note = doc.getString("note") ?: "",
        blockedReason = doc.getString("blockedReason") ?: "",
        evidencePhotoUrl = doc.getString("evidencePhotoUrl") ?: "",
        creatorEmail = doc.getString("creatorEmail") ?: "",
        creatorName = doc.getString("creatorName") ?: "",
        createdAt = doc.getLong("createdAt") ?: 0L
    )
}

@Composable
actual fun rememberTasksRepository(): TasksRepository {
    val db = remember { FirebaseFirestore.getInstance() }
    return remember {
        TasksRepository(
            saveTask = { workspaceId, task, onDone ->
                val createdAtVal = if (task.createdAt == 0L) System.currentTimeMillis() else task.createdAt
                
                // Checklist'i map listesine çevir
                val checklistMaps = task.checklist.map { item ->
                    mapOf("id" to item.id, "text" to item.text, "isDone" to item.isDone)
                }

                val data = hashMapOf(
                    "id" to task.id,
                    "title" to task.title,
                    "category" to task.category,
                    "description" to task.description,
                    "assigneeEmail" to task.assigneeEmail,
                    "assigneeName" to task.assigneeName,
                    "priority" to task.priority,
                    "status" to task.status,
                    "deadline" to task.deadline,
                    "startedAt" to task.startedAt,
                    "completedAt" to task.completedAt,
                    "progressPercent" to task.progressPercent,
                    "checklist" to checklistMaps,
                    "isNumerical" to task.isNumerical,
                    "targetValue" to task.targetValue,
                    "currentValue" to task.currentValue,
                    "unit" to task.unit,
                    "note" to task.note,
                    "blockedReason" to task.blockedReason,
                    "evidencePhotoUrl" to task.evidencePhotoUrl,
                    "creatorEmail" to task.creatorEmail,
                    "creatorName" to task.creatorName,
                    "createdAt" to createdAtVal
                )

                db.collection(SANTIYELER).document(workspaceId).collection(GOREVLER).document(task.id)
                    .set(data)
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },
            observeTasks = { workspaceId, onUpdate ->
                db.collection(SANTIYELER).document(workspaceId).collection(GOREVLER)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null || snapshot == null) {
                            onUpdate(emptyList())
                            return@addSnapshotListener
                        }
                        val list = snapshot.documents.mapNotNull { docToTask(it) }
                        onUpdate(list.sortedByDescending { it.createdAt })
                    }
            },
            deleteTask = { workspaceId, taskId, onDone ->
                db.collection(SANTIYELER).document(workspaceId).collection(GOREVLER).document(taskId)
                    .delete()
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            },
            uploadEvidencePhoto = { workspaceId, taskId, localPath, onDone ->
                val file = File(localPath)
                var ok = true
                if (!file.exists()) {
                    try {
                        file.parentFile?.mkdirs()
                        file.createNewFile()
                        val bmp = android.graphics.Bitmap.createBitmap(200, 200, android.graphics.Bitmap.Config.ARGB_8888)
                        val out = java.io.FileOutputStream(file)
                        bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
                        out.flush()
                        out.close()
                    } catch (e: Exception) {
                        onDone(null, "Mock dosya oluşturulamadı: ${e.message}")
                        ok = false
                    }
                }
                if (ok) {
                    val storageRef = FirebaseStorage.getInstance().reference
                        .child("Şantiyeler/$workspaceId/GörevKanıtı/$taskId.jpg")
                    
                    storageRef.putFile(android.net.Uri.fromFile(file))
                        .addOnSuccessListener {
                            storageRef.downloadUrl.addOnSuccessListener { uri ->
                                onDone(uri.toString(), null)
                            }.addOnFailureListener { e ->
                                onDone(null, e.message)
                            }
                        }
                        .addOnFailureListener { e ->
                            onDone(null, e.message)
                        }
                }
            }
        )
    }
}
