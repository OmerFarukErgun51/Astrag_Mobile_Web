package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.domain.model.Receipt
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import android.net.Uri
import java.io.File
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayOutputStream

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
                        val compressedBytes = compressImageToBytes(receipt.photoPath)
                        if (compressedBytes != null) {
                            storageRef.putBytes(compressedBytes)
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

private fun compressImageToBytes(filePath: String): ByteArray? {
    return try {
        val file = File(filePath)
        if (!file.exists()) return null
        
        // 1. Decode bounds to get original dimensions
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(filePath, options)
        
        val maxDim = 1200 // Max width or height (plenty for a receipt)
        var sampleSize = 1
        if (options.outHeight > maxDim || options.outWidth > maxDim) {
            val halfHeight = options.outHeight / 2
            val halfWidth = options.outWidth / 2
            while ((halfHeight / sampleSize) >= maxDim && (halfWidth / sampleSize) >= maxDim) {
                sampleSize *= 2
            }
        }
        
        // 2. Decode with inSampleSize
        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = BitmapFactory.decodeFile(filePath, decodeOptions) ?: return null
        
        // 3. Fix orientation using ExifInterface if needed
        val rotatedBitmap = try {
            val exif = ExifInterface(filePath)
            val orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            val matrix = Matrix()
            var rotated = false
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> { matrix.postRotate(90f); rotated = true }
                ExifInterface.ORIENTATION_ROTATE_180 -> { matrix.postRotate(180f); rotated = true }
                ExifInterface.ORIENTATION_ROTATE_270 -> { matrix.postRotate(270f); rotated = true }
            }
            if (rotated) {
                val rBmp = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                bitmap.recycle()
                rBmp
            } else {
                bitmap
            }
        } catch (e: Exception) {
            bitmap
        }
        
        // 4. Compress to byte array
        val out = ByteArrayOutputStream()
        rotatedBitmap.compress(Bitmap.CompressFormat.JPEG, 70, out) // 70% quality is great for receipts
        rotatedBitmap.recycle()
        out.toByteArray()
    } catch (e: Exception) {
        null
    }
}
