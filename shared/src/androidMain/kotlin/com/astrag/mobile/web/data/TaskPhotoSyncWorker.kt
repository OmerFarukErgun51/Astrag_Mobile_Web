package com.astrag.mobile.web.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.astrag.mobile.web.domain.canPublishQueuedPhoto
import com.astrag.mobile.web.domain.queuedPhotoAccountMatches
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.storage.FirebaseStorage
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.tasks.await

// Firestore koleksiyon sabitleri — TasksRepository.android.kt'deki private sabitlerle
// birebir aynı Türkçe değerler (o dosyadaki sabitler private olduğundan burada tekrarlanır).
private const val SANTIYELER          = "Santiyeler"
private const val GOREV_KATEGORILERI  = "GorevKategorileri"
private const val KATEGORILER         = "Kategoriler"
private const val AKTIF_GOVERLER      = "Aktif"
private const val TAMAMLANAN_GOVERLER = "Tamamlanan"
private const val MESAJLAR            = "Mesajlar"

/**
 * ADIM 28: Görev kanıt/ilerleme fotoğrafları için offline-güvenli yükleme kuyruğu.
 * ReceiptSyncWorker ile aynı desen: yerel dosya varsa sıkıştır, Storage'a yükle, gerçek
 * indirme URL'sini hedef Firestore alanına yaz. `targetField` parametreleştirildiği için hem
 * görev belgesinin `evidencePhotoUrl` alanını hem de bir mesaj belgesinin `photoUrl` alanını
 * aynı worker ile hedefleyebilir.
 *
 * Hedef doküman yolu, kuyruğa alma anında DONDURULMAZ — bu iş kuyruğa girdikten sonra görev
 * Aktif↔Tamamlanan arasında taşınmış olabilir (saveTask bunu sil+ekle olarak yapar). Bu yüzden
 * worker, çalışma anında hem Aktif hem Tamamlanan varyantını dener ve GERÇEKTEN var olanı
 * bulup ona yazar — aksi halde `set(merge=true)` silinmiş eski yolda hayalet bir doküman
 * oluşturabilir ve gerçek görev URL'yi hiç almaz.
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
        val workspaceId = inputData.getString("workspaceId")  ?: return Result.failure()
        val projectId    = inputData.getString("projectId")    ?: return Result.failure()
        val categoryId   = inputData.getString("categoryId")   ?: return Result.failure()
        val taskId       = inputData.getString("taskId")       ?: return Result.failure()
        val messageId    = inputData.getString("messageId") // yalnız ilerleme fotoğraflarında dolu
        val targetField  = inputData.getString("targetField")  ?: return Result.failure()
        val ownerUid = inputData.getString("ownerUid")
        if (!queuedPhotoAccountMatches(ownerUid, FirebaseAuth.getInstance().currentUser?.uid)) return Result.retry()

        val file = File(localPath)
        if (!file.exists()) {
            // Yerel dosya artık yok (kullanıcı fotoğrafı değiştirmiş/silmiş olabilir) — sessizce
            // başarı say, tekrar denemenin bir anlamı yok.
            return Result.success()
        }

        return try {
            val db = FirebaseFirestore.getInstance()
            // Santiyeler/{ws}/GorevKategorileri/{projectId}/Kategoriler/{categoryId} — TasksRepository
            // .android.kt'deki categoryRef() ile birebir aynı hiyerarşi (bkz. taskDocRef orada).
            val catRef = db.collection(SANTIYELER).document(workspaceId)
                .collection(GOREV_KATEGORILERI).document(projectId)
                .collection(KATEGORILER).document(categoryId)

            // İki aday yol: görev şu an Aktif'te mi Tamamlanan'da mı olduğu bilinmiyor —
            // ikisini de dene, gerçekten var olan hangisiyse ona yaz.
            fun candidateDoc(coll: String): com.google.firebase.firestore.DocumentReference {
                val taskDoc = catRef.collection(coll).document(taskId)
                return if (messageId != null) taskDoc.collection(MESAJLAR).document(messageId) else taskDoc
            }
            val activeDoc = candidateDoc(AKTIF_GOVERLER)
            val completedDoc = candidateDoc(TAMAMLANAN_GOVERLER)

            val activeExists = activeDoc.get(Source.SERVER).await().exists()
            val targetDoc = if (activeExists) {
                activeDoc
            } else {
                val completedExists = completedDoc.get(Source.SERVER).await().exists()
                if (completedExists) completedDoc else null
            }

            if (targetDoc == null) {
                // Görev/mesaj iş beklerken tamamen silinmiş — hayalet doküman oluşturmadan çık.
                // The message batch may still be on its way to Firestore when work starts.
                return if (runAttemptCount < 5) Result.retry() else Result.failure()
            }

            val compressedBytes = compressPhotoBytes(localPath) ?: file.readBytes()
            val storageRef = FirebaseStorage.getInstance().reference.child(storagePath)
            // Storage kuralı contentType image/* şart koşar (bkz. jpegMetadata) — metadata'sız
            // putBytes application/octet-stream olarak yüklenir ve reddedilir.
            storageRef.uploadOwnedJpeg(compressedBytes, ownerUid)
            val downloadUrl = storageRef.downloadUrl.await().toString()

            // Re-read in a transaction: upload time can include a move, deletion or replacement.
            // update (never merge-set) prevents a deleted task/message from being recreated.
            val publishedOrObsolete = db.runTransaction { transaction ->
                check(queuedPhotoAccountMatches(ownerUid, FirebaseAuth.getInstance().currentUser?.uid))
                val active = transaction.get(activeDoc)
                val completed = transaction.get(completedDoc)
                val activeParent = if (messageId != null) transaction.get(activeDoc.parent.parent!!) else active
                val completedParent = if (messageId != null) transaction.get(completedDoc.parent.parent!!) else completed
                val current = when {
                    active.exists() && activeParent.exists() && activeParent.getString("moveTarget").isNullOrBlank() -> active
                    completed.exists() && completedParent.exists() && completedParent.getString("moveTarget").isNullOrBlank() -> completed
                    else -> null
                }
                if (canPublishQueuedPhoto(current?.getString(targetField), localPath)) {
                    transaction.update(current!!.reference, targetField, downloadUrl)
                }
                current != null
            }.await()
            if (!publishedOrObsolete) return if (runAttemptCount < 5) Result.retry() else Result.failure()

            // Yerel geçici dosya BİLEREK silinmiyor: TaskNetworkImage'ın yerel-dosya yedeği,
            // gerçek URL bir sebeple (ör. eski bir saveTask/addProgressUpdate çağrısı) tekrar
            // yerel yola üzerine yazılırsa hâlâ bir şey gösterebilsin diye.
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

            val sampleSize = com.astrag.mobile.web.domain.photoDecodeSampleSize(options.outWidth, options.outHeight)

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
