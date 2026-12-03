package com.astrag.mobile.web.presentation.receipts

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import com.astrag.mobile.web.domain.model.Receipt

/**
 * Verilen dosya yolundaki fiş fotoğrafını Compose ImageBitmap olarak yükler.
 * Yol boşsa veya okunamazsa null döner. (Platforma özel: Android'de BitmapFactory + EXIF)
 */
expect suspend fun loadReceiptImage(path: String): ImageBitmap?

/**
 * Fiş dışa aktarma denetleyicisi.
 * - [download]: telefonun İndirilenler klasörüne indirir (aynı gün tekrar indirilirse (1),(2)
 *   klonlar), ardından hangi uygulamayla açılacağını soran bir seçici gösterir.
 * format: "excel" (gerçek .xlsx) veya "pdf" (fotoğraflı rapor).
 */
class ReceiptExporter(
    val download: (receipts: List<Receipt>, categoryLabel: String, format: String) -> Unit
)

@Composable
expect fun rememberReceiptExporter(
    onResult: (success: Boolean, message: String) -> Unit
): ReceiptExporter
