package com.astrag.mobile.web.presentation.receipts

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.astrag.mobile.web.presentation.dashboard.components.currentDate
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File

@Composable
actual fun rememberReceiptScanner(
    onResult: (ReceiptOcrResult?) -> Unit
): () -> Unit {
    val context = LocalContext.current
    // Çekilecek fotoğrafın yazılacağı geçici dosyanın URI'si (launch'tan önce üretilir)
    val photoUri = remember { mutableStateOf<Uri?>(null) }
    // Çekilen ham dosya (OCR sonrası kalıcı klasöre kopyalanır)
    val photoFile = remember { mutableStateOf<File?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = photoUri.value
        if (!success || uri == null) {
            onResult(null) // Kullanıcı iptal etti veya fotoğraf çekilemedi
            return@rememberLauncherForActivityResult
        }
        try {
            // EXIF döndürmesini de dikkate alarak görüntüyü ML Kit'e ver
            val image = InputImage.fromFilePath(context, uri)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    // Fotoğrafı cache'ten kalıcı filesDir'e taşı ki uygulama boyunca gösterilebilsin
                    val savedPath = photoFile.value?.let { src ->
                        try {
                            val receiptsDir = File(context.filesDir, "receipts").apply { mkdirs() }
                            val dst = File(receiptsDir, "receipt_${System.currentTimeMillis()}.jpg")
                            src.copyTo(dst, overwrite = true)
                            dst.absolutePath
                        } catch (e: Exception) {
                            src.absolutePath // kopyalanamazsa cache yolunu kullan
                        }
                    }
                    onResult(parseReceiptText(visionText.text, currentDate().first).copy(imagePath = savedPath))
                }
                .addOnFailureListener {
                    onResult(null)
                }
        } catch (e: Exception) {
            onResult(null)
        }
    }

    // ReceiptScanDialog'un tetikleyeceği lambda: kamerayı açar
    return {
        val imageFile = File.createTempFile("receipt_", ".jpg", context.cacheDir)
        photoFile.value = imageFile
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            imageFile
        )
        photoUri.value = uri
        cameraLauncher.launch(uri)
    }
}

@Composable
actual fun rememberCameraLauncher(
    onResult: (String?) -> Unit
): () -> Unit {
    val context = LocalContext.current
    val photoUri = remember { mutableStateOf<Uri?>(null) }
    val photoFile = remember { mutableStateOf<File?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = photoUri.value
        if (!success || uri == null) {
            onResult(null)
            return@rememberLauncherForActivityResult
        }
        try {
            val savedPath = photoFile.value?.let { src ->
                try {
                    val receiptsDir = File(context.filesDir, "receipts").apply { mkdirs() }
                    val dst = File(receiptsDir, "photo_${System.currentTimeMillis()}.jpg")
                    src.copyTo(dst, overwrite = true)
                    dst.absolutePath
                } catch (e: Exception) {
                    src.absolutePath
                }
            }
            onResult(savedPath)
        } catch (e: Exception) {
            onResult(null)
        }
    }

    return {
        val imageFile = File.createTempFile("photo_", ".jpg", context.cacheDir)
        photoFile.value = imageFile
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            imageFile
        )
        photoUri.value = uri
        cameraLauncher.launch(uri)
    }
}
