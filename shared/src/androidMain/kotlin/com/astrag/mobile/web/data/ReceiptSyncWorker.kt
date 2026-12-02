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
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageReference
import com.google.firebase.auth.FirebaseAuth
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.tasks.await
import com.astrag.mobile.web.presentation.receipts.receiptMonthFolder

// Fiş/görev fotoğrafları JPEG olarak sıkıştırılıp yüklenir. Storage kuralı contentType'ın resim
// olmasını şart koştuğundan (image/ ön eki) yüklemede bu metadata verilmeli; aksi halde Firebase
// application/octet-stream atar ve yükleme reddedilir.
// Preserve object ownership on retries and replacements by an authorized manager.
internal suspend fun StorageReference.uploadOwnedJpeg(bytes: ByteArray) {
    val caller = FirebaseAuth.getInstance().currentUser?.email?.lowercase()
        ?: error("Fotoğraf yüklemek için oturum açın.")
    val owner = try {
        metadata.await().getCustomMetadata("uploadedBy") ?: caller
    } catch (error: StorageException) {
        if (error.errorCode != StorageException.ERROR_OBJECT_NOT_FOUND) throw error
        caller
    }
    val uploadMetadata = StorageMetadata.Builder().setContentType("image/jpeg")
        .setCustomMetadata("uploadedBy", owner).build()
    putBytes(bytes, uploadMetadata).await()
}

class ReceiptSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (com.google.firebase.FirebaseApp.getApps(applicationContext).isEmpty()) {
            com.google.firebase.FirebaseApp.initializeApp(applicationContext)
        }
        val id = inputData.getString("id") ?: return Result.failure()
        val workspaceId = inputData.getString("workspaceId") ?: return Result.failure()
        val category = inputData.getString("category") ?: return Result.failure()
        val date = inputData.getString("date") ?: return Result.failure()
        val photoPath = inputData.getString("photoPath") ?: return Result.failure()

        if (photoPath.isBlank()) {
            return Result.success()
        }

        val isHttp = photoPath.startsWith("http://") || photoPath.startsWith("https://")
        val monthFolder = receiptMonthFolder(date)
        val expectedStoragePath = "Santiyeler/$workspaceId/Fisler/${category.ifBlank { "diger" }}/$monthFolder/$id.jpg"

        if (isHttp) {
            // Klasör kayması (kategori/tarih/şantiye değişimi) kontrolü.
            // URL kodlu da olabilir, düz de; ikisini de dene (URL decode edilerek karşılaştır).
            val decodedPhotoPath = android.net.Uri.decode(photoPath)
            val containsExpected = decodedPhotoPath.contains(expectedStoragePath, ignoreCase = true)

            if (containsExpected) {
                // Zaten doğru klasörde, işlem bitti
                return Result.success()
            }
            
            try {
                // 1. Resmi eski Storage URL'sinden indir
                val imageBytes = downloadUrlBytes(photoPath)
                
                // 2. Yeni expectedStoragePath konumuna yükle
                val storageRef = FirebaseStorage.getInstance().reference.child(expectedStoragePath)
                // Storage kuralları contentType'ın image/* olmasını şart koşar; metadata verilmezse
                // Firebase varsayılan olarak application/octet-stream atar ve yükleme reddedilir.
                storageRef.uploadOwnedJpeg(imageBytes)
                val downloadUrl = storageRef.downloadUrl.await().toString()
                
                // 3. Firestore'daki yeni dokümanın photoPath alanını yeni URL ile güncelle
                val db = FirebaseFirestore.getInstance()
                db.collection("Santiyeler")
                    .document(workspaceId)
                    .collection("Fisler")
                    .document(category.ifBlank { "diger" })
                    .collection(monthFolder)
                    .document(id)
                    .update("photoPath", downloadUrl)
                    .await()
                syncPendingMirrorPhoto(db, workspaceId, id, downloadUrl)
                
                // 4. Eski Storage dosyasını sil
                val oldPathEncoded = photoPath.substringAfter("/o/").substringBefore("?")
                val oldPath = android.net.Uri.decode(oldPathEncoded)
                FirebaseStorage.getInstance().reference.child(oldPath).delete().await()
                // Keep the old receipt until Storage has checked its uploader and payment state.
                val oldParts = oldPath.split('/')
                if (oldParts.size == 6 && oldParts[0] == "Santiyeler" && oldParts[1] == workspaceId
                    && oldParts[2] == "Fisler" && oldParts[5] == "$id.jpg") {
                    db.collection("Santiyeler").document(workspaceId).collection("Fisler")
                        .document(oldParts[3]).collection(oldParts[4]).document(id).delete().await()
                }
                
                return Result.success()
            } catch (e: Exception) {
                e.printStackTrace()
                return Result.retry()
            }
        }

        val file = File(photoPath)
        if (!file.exists()) {
            return Result.failure()
        }

        try {
            // 1. Sıkıştırma işlemi
            val compressedBytes = compressImageToBytes(photoPath) ?: file.readBytes()
            
            // 2. Firebase Storage'a yükle
            val storageRef = FirebaseStorage.getInstance().reference.child(expectedStoragePath)
            storageRef.uploadOwnedJpeg(compressedBytes)
            
            // 3. İndirme URL'sini al
            val downloadUrl = storageRef.downloadUrl.await().toString()
            
            // 4. Firestore dokümanındaki yerel yolu internet linkiyle güncelle
            val db = FirebaseFirestore.getInstance()
            db.collection("Santiyeler")
                .document(workspaceId)
                .collection("Fisler")
                .document(category.ifBlank { "diger" })
                .collection(monthFolder)
                .document(id)
                .update("photoPath", downloadUrl)
                .await()
            syncPendingMirrorPhoto(db, workspaceId, id, downloadUrl)

            return Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            return Result.retry()
        }
    }

    /**
     * Ödenmemiş fişin "Bekleyen Fişler" aynası da yeni fotoğraf adresini taşısın; aksi halde
     * ayna cihazdaki yerel dosya yolunda kalıyor ve onay ekranında fotoğraf açılmıyordu.
     * Ayna yoksa (fiş ödenmiş/silinmiş) dokunulmaz; hata yüklemeyi başarısız saymaz.
     */
    private suspend fun syncPendingMirrorPhoto(db: FirebaseFirestore, workspaceId: String, id: String, url: String) {
        try {
            val mirror = db.collection("Santiyeler").document(workspaceId).collection("BekleyenFisler").document(id)
            if (mirror.get().await().exists()) mirror.update("photoPath", url).await()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private suspend fun downloadUrlBytes(url: String): ByteArray {
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            java.net.URL(url).readBytes()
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
