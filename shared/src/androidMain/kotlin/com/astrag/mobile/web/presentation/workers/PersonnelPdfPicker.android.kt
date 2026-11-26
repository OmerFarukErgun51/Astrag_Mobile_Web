package com.astrag.mobile.web.presentation.workers

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.astrag.mobile.web.domain.model.MAX_PERSONNEL_PDF_BYTES
import com.astrag.mobile.web.domain.model.SelectedPdf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

actual fun discardPersonnelPdf(pdf: SelectedPdf) {
    val file = File(pdf.localPath)
    if (file.parentFile?.name == "personnel-uploads" && file.name.startsWith("pdf-")) file.delete()
}

@Composable
actual fun rememberPersonnelPdfPicker(onSelected: (SelectedPdf) -> Unit, onError: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val selected by rememberUpdatedState(onSelected)
    val failed by rememberUpdatedState(onError)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    var name = "belge.pdf"
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (nameIndex >= 0) name = cursor.getString(nameIndex) ?: name
                            val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) require(cursor.getLong(sizeIndex) <= MAX_PERSONNEL_PDF_BYTES) { "PDF en fazla 10 MB olabilir." }
                        }
                    }
                    val directory = File(context.cacheDir, "personnel-uploads").apply { mkdirs() }
                    val file = File.createTempFile("pdf-", ".pdf", directory)
                    try {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            file.outputStream().use { output ->
                                val buffer = ByteArray(8192)
                                var total = 0L
                                while (true) {
                                    val count = input.read(buffer)
                                    if (count == -1) break
                                    total += count
                                    require(total <= MAX_PERSONNEL_PDF_BYTES) { "PDF en fazla 10 MB olabilir." }
                                    output.write(buffer, 0, count)
                                }
                            }
                        } ?: error("Seçilen dosya okunamadı.")
                        val header = file.inputStream().use { input -> ByteArray(1024).let { bytes ->
                            val count = input.read(bytes)
                            if (count <= 0) "" else String(bytes, 0, count, Charsets.ISO_8859_1)
                        } }
                        require(header.contains("%PDF-")) { "Geçerli bir PDF dosyası seçin." }
                        SelectedPdf(file.absolutePath, name.take(200), file.length())
                    } catch (error: Exception) { file.delete(); throw error }
                }
            }
            result.onSuccess(selected).onFailure {
                val message = when (it.message) {
                    "PDF en fazla 10 MB olabilir." -> "PDF en fazla 10 MB olabilir."
                    "Geçerli bir PDF dosyası seçin." -> "Geçerli bir PDF dosyası seçin."
                    else -> "PDF seçilemedi. Dosyaya erişiminizi kontrol edip yeniden deneyin."
                }
                failed(message)
            }
        }
    }
    return { launcher.launch(arrayOf("application/pdf")) }
}
