package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.domain.model.Receipt
import com.google.firebase.firestore.FirebaseFirestore

private const val RECEIPTS = "receipts"

@Composable
actual fun rememberReceiptsRepository(): ReceiptsRepository {
    val db = remember { FirebaseFirestore.getInstance() }

    return remember {
        ReceiptsRepository(
            saveReceipt = { receipt, onDone ->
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
                db.collection(RECEIPTS).document(id)
                    .delete()
                    .addOnSuccessListener { onDone(true, null) }
                    .addOnFailureListener { e -> onDone(false, e.message) }
            }
        )
    }
}
