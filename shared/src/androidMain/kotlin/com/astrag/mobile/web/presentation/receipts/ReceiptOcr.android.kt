package com.astrag.mobile.web.presentation.receipts

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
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
                    onResult(parseReceiptText(visionText.text))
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
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            imageFile
        )
        photoUri.value = uri
        cameraLauncher.launch(uri)
    }
}
