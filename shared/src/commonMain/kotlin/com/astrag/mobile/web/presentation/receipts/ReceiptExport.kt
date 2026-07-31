package com.astrag.mobile.web.presentation.receipts

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import com.astrag.mobile.web.domain.model.Receipt

/**
 * Verilen dosya yolundaki fiş fotoğrafını Compose ImageBitmap olarak yükler.
 * Yol boşsa veya okunamazsa null döner. (Platforma özel: Android'de BitmapFactory + EXIF)
 */
expect fun loadReceiptImage(path: String): ImageBitmap?

/**
 * Fiş dışa aktarma denetleyicisi.
 * - [open]: dosyayı üretip görüntüleyici uygulamada açar (indirmeden önizleme).
 * - [download]: sistem "Farklı Kaydet" penceresini açar; kullanıcı telefon hafızasında
 *   konumu kendi seçer.
 * format: "excel" (gerçek .xlsx) veya "pdf" (fotoğraflı rapor).
 */
class ReceiptExporter(
    val open: (receipts: List<Receipt>, categoryLabel: String, format: String) -> Unit,
    val download: (receipts: List<Receipt>, categoryLabel: String, format: String) -> Unit
)

@Composable
expect fun rememberReceiptExporter(
    onResult: (success: Boolean, message: String) -> Unit
): ReceiptExporter
