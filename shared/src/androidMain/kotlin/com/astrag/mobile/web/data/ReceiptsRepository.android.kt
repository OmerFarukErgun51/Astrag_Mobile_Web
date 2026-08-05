package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.domain.model.Receipt
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import android.net.Uri
import java.io.File

private const val RECEIPTS = "receipts"

@Composable
actual fun rememberReceiptsRepository(): ReceiptsRepository {
    val db = remember { FirebaseFirestore.getInstance() }

    return remember {
        ReceiptsRepository(
            saveReceipt = { receipt, onDone ->
                val isLocal = receipt.photoPath.isNotBlank() && 
                        !receipt.photoPath.startsWith("http://") && 
                        !receipt.photoPath.startsWith("https://")
                
                if (isLocal) {
                    val file = File(receipt.photoPath)
                    if (file.exists()) {
                        val storageRef = FirebaseStorage.getInstance().reference.child("receipts/${receipt.id}.jpg")
                        val fileUri = Uri.fromFile(file)
                        storageRef.putFile(fileUri)
                            .addOnSuccessListener {
                                storageRef.downloadUrl
                                    .addOnSuccessListener { uri ->
                                        val downloadUrl = uri.toString()
                                        val data = hashMapOf(
                                            "id" to receipt.id,
                                            "category" to receipt.category,
                                            "date" to receipt.date,
                                            "amount" to receipt.amount,
                                            "uploadedBy" to receipt.uploadedBy,
                                            "vendor" to receipt.vendor,
                                            "photoPath" to downloadUrl
                                        )
                                        db.collection(RECEIPTS).document(receipt.id)
                                            .set(data)
                                            .addOnSuccessListener { onDone(true, null) }
                                            .addOnFailureListener { e -> onDone(false, e.message) }
                                    }
                                    .addOnFailureListener { e -> onDone(false, "Resim linki alınamadı: ${e.message}") }
                            }
                            .addOnFailureListener { e -> onDone(false, "Resim yüklenemedi: ${e.message}") }
                    } else {
                        val data = hashMapOf(
                            "id" to receipt.id,
                            "category" to receipt.category,
                            "date" to receipt.date,
                            "amount" to receipt.amount,
                            "uploadedBy" to receipt.uploadedBy,
                            "vendor" to receipt.vendor,
                            "photoPath" to receipt.photoPath
                        )
                        db.collection(RECEIPTS).document(receipt.id)
                            .set(data)
                            .addOnSuccessListener { onDone(true, null) }
                            .addOnFailureListener { e -> onDone(false, e.message) }
                    }
                } else {
                    val data = hashMapOf(
                        "id" to receipt.id,
                        "category" to receipt.category,
                        "date" to receipt.date,
                        "amount" to receipt.amount,
                        "uploadedBy" to receipt.uploadedBy,
                        "vendor" to receipt.vendor,
                        "photoPath" to receipt.photoPath
                    )
                    db.collection(RECEIPTS).document(receipt.id)
                        .set(data)
                        .addOnSuccessListener { onDone(true, null) }
                        .addOnFailureListener { e -> onDone(false, e.message) }
                }
            },
            observeReceipts = { onReceipts ->
                db.collection(RECEIPTS).addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) {
                        onReceipts(emptyList())
                        return@addSnapshotListener
                    }
                    val list = snapshot.documents.mapNotNull { doc ->
                        val id = doc.getString("id") ?: return@mapNotNull null
                        Receipt(
                            id = id,
                            category = doc.getString("category") ?: "",
                            date = doc.getString("date") ?: "",
                            amount = doc.getDouble("amount") ?: 0.0,
                            uploadedBy = doc.getString("uploadedBy") ?: "",
                            vendor = doc.getString("vendor") ?: "",
                            photoPath = doc.getString("photoPath") ?: ""
                        )
                    }
                    onReceipts(list)
                }
            },
            deleteReceipt = { id, onDone ->
                val storageRef = FirebaseStorage.getInstance().reference.child("receipts/$id.jpg")
                storageRef.delete().addOnCompleteListener {
                    db.collection(RECEIPTS).document(id)
                        .delete()
                        .addOnSuccessListener { onDone(true, null) }
                        .addOnFailureListener { e -> onDone(false, e.message) }
                }
            }
        )
    }
}
