package com.astrag.mobile.web.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.tasks.await
import com.astrag.mobile.web.presentation.receipts.receiptMonthFolder

class ReceiptSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (com.google.firebase.FirebaseApp.getApps(applicationContext).isEmpty()) {
            com.google.firebase.FirebaseApp.initializeApp(applicationContext)
        }
        val id = inputData.getString("id") ?: return Result.failure()
        val category = inputData.getString("category") ?: return Result.failure()
        val date = inputData.getString("date") ?: return Result.failure()
        val photoPath = inputData.getString("photoPath") ?: return Result.failure()

        if (photoPath.isBlank() || photoPath.startsWith("http://") || photoPath.startsWith("https://")) {
            return Result.success()
        }

        val file = File(photoPath)
        if (!file.exists()) {
            return Result.failure()
        }

        try {
            // 1. Sıkıştırma işlemi
            val compressedBytes = compressImageToBytes(photoPath) ?: file.readBytes()
            
            val monthFolder = receiptMonthFolder(date)
            val storagePath = "receipts/${category.ifBlank { "diger" }}/$monthFolder/$id.jpg"
            
            // 2. Firebase Storage'a yükle
            val storageRef = FirebaseStorage.getInstance().reference.child(storagePath)
            storageRef.putBytes(compressedBytes).await()
            
            // 3. İndirme URL'sini al
            val downloadUrl = storageRef.downloadUrl.await().toString()
            
            // 4. Firestore dokümanındaki yerel yolu internet linkiyle güncelle
            val db = FirebaseFirestore.getInstance()
            db.collection("receipts")
                .document(category.ifBlank { "diger" })
                .collection(monthFolder)
                .document(id)
                .update("photoPath", downloadUrl)
                .await()

            return Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            return Result.retry()
        }
    }

    private fun compressImageToBytes(filePath: String): ByteArray? {
        return try {
            val file = File(filePath)
            if (!file.exists()) return null
            
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(filePath, options)
            
            val maxDim = 1200
            var sampleSize = 1
            if (options.outHeight > maxDim || options.outWidth > maxDim) {
                val halfHeight = options.outHeight / 2
                val halfWidth = options.outWidth / 2
                while ((halfHeight / sampleSize) >= maxDim && (halfWidth / sampleSize) >= maxDim) {
                    sampleSize *= 2
                }
            }
            
            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = BitmapFactory.decodeFile(filePath, decodeOptions) ?: return null
            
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
            
            val out = ByteArrayOutputStream()
            rotatedBitmap.compress(Bitmap.CompressFormat.JPEG, 70, out)
            rotatedBitmap.recycle()
            out.toByteArray()
        } catch (e: Exception) {
            null
        }
    }
}
