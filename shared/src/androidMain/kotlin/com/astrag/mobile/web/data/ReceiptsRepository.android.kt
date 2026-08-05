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

/** Storage'da fotoğrafın duracağı kategori klasörü (fuel/meal/transport/material; boşsa "diger"). */
private fun categoryFolder(category: String): String =
    category.ifBlank { "diger" }

/** Fişin Storage yolu: receipts/<kategori>/<id>.jpg — resimler kategoriye göre klasörlenir. */
private fun receiptStoragePath(category: String, id: String): String =
    "receipts/${categoryFolder(category)}/$id.jpg"

@Composable
actual fun rememberReceiptsRepository(): ReceiptsRepository {
    val db = remember { FirebaseFirestore.getInstance() }

    return remember {
        ReceiptsRepository(
            saveReceipt = { receipt, onDone ->
                val isLocal = receipt.photoPath.isNotBlank() && 
                        !receipt.photoPath.startsWith("http://") && 
                        !receipt.photoPath.startsWith("https://")
                
                val data = hashMapOf(
                    "id" to receipt.id,
                    "category" to receipt.category,
                    "date" to receipt.date,
                    "amount" to receipt.amount,
                    "uploadedBy" to receipt.uploadedBy,
                    "vendor" to receipt.vendor,
                    "photoPath" to receipt.photoPath,
                    "paid" to receipt.paid
                )
                
                db.collection(RECEIPTS).document(receipt.id)
                    .set(data)
                    .addOnSuccessListener {
                        onDone(true, null)
                        
                        if (isLocal) {
                            val file = File(receipt.photoPath)
                            if (file.exists()) {
                                val storageRef = FirebaseStorage.getInstance().reference.child(receiptStoragePath(receipt.category, receipt.id))
                                val compressedBytes = compressImageToBytes(receipt.photoPath)
                                val uploadTask = if (compressedBytes != null) {
                                    storageRef.putBytes(compressedBytes)
                                } else {
                                    storageRef.putFile(Uri.fromFile(file))
                                }
                                
                                uploadTask.addOnSuccessListener {
                                    storageRef.downloadUrl.addOnSuccessListener { uri ->
                                        val downloadUrl = uri.toString()
                                        db.collection(RECEIPTS).document(receipt.id)
                                            .update("photoPath", downloadUrl)
                                    }
                                }
                            }
                        }
                    }
                    .addOnFailureListener { e ->
                        onDone(false, e.message)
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
                            photoPath = doc.getString("photoPath") ?: "",
                            paid = doc.getBoolean("paid") ?: false
                        )
                    }
                    onReceipts(list)
                }
            },
            deleteReceipt = { id, category, onDone ->
                val storageRef = FirebaseStorage.getInstance().reference.child(receiptStoragePath(category, id))
                storageRef.delete().addOnCompleteListener {
                    db.collection(RECEIPTS).document(id)
                        .delete()
                        .addOnSuccessListener { onDone(true, null) }
                        .addOnFailureListener { e -> onDone(false, e.message) }
                }
            },
            payReceipt = { id, category, onDone ->
                // 1) Ağır fotoğrafı Storage'dan sil (yer açılır). Sonuçtan bağımsız devam.
                FirebaseStorage.getInstance().reference.child(receiptStoragePath(category, id))
                    .delete().addOnCompleteListener {
                        // 2) Firestore kaydını "Ödendi" olarak işaretle, foto yolunu temizle.
                        db.collection(RECEIPTS).document(id)
                            .update(mapOf("paid" to true, "photoPath" to ""))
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
