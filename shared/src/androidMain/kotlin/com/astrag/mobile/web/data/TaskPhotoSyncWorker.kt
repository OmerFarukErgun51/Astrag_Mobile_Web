package com.astrag.mobile.web.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.tasks.await

/**
 * ADIM 28: Görev kanıt/ilerleme fotoğrafları için offline-güvenli yükleme kuyruğu.
 * ReceiptSyncWorker ile aynı desen: yerel dosya varsa sıkıştır, Storage'a yükle, gerçek
 * indirme URL'sini hedef Firestore alanına yaz, yerel geçici dosyayı sil. `docPath` ve
 * `targetField` parametreleştirildiği için hem görev belgesinin `evidencePhotoUrl` alanını
 * hem de bir mesaj belgesinin `photoUrl` alanını aynı worker ile hedefleyebilir.
 */
class TaskPhotoSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (com.google.firebase.FirebaseApp.getApps(applicationContext).isEmpty()) {
            com.google.firebase.FirebaseApp.initializeApp(applicationContext)
        }
        val localPath   = inputData.getString("localPath")   ?: return Result.failure()
        val storagePath = inputData.getString("storagePath") ?: return Result.failure()
        val docPath      = inputData.getString("docPath")      ?: return Result.failure()
        val targetField  = inputData.getString("targetField")  ?: return Result.failure()

        val file = File(localPath)
        if (!file.exists()) {
            // Yerel dosya artık yok (kullanıcı fotoğrafı değiştirmiş/silmiş olabilir) — sessizce
            // başarı say, tekrar denemenin bir anlamı yok.
            return Result.success()
        }

        return try {
            val compressedBytes = compressPhotoBytes(localPath) ?: file.readBytes()
            val storageRef = FirebaseStorage.getInstance().reference.child(storagePath)
            storageRef.putBytes(compressedBytes).await()
            val downloadUrl = storageRef.downloadUrl.await().toString()

            FirebaseFirestore.getInstance().document(docPath)
                .set(mapOf(targetField to downloadUrl), SetOptions.merge())
                .await()

            file.delete()
            Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            Result.retry()
        }
    }

    private fun compressPhotoBytes(filePath: String): ByteArray? {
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
