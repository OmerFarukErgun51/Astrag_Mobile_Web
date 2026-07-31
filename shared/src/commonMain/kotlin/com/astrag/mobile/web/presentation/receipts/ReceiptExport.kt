package com.astrag.mobile.web.presentation.receipts

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import com.astrag.mobile.web.domain.model.Receipt

/**
 * Verilen dosya yolundaki fiş fotoğrafını Compose ImageBitmap olarak yükler.
 * Yol boşsa veya okunamazsa null döner. (Platforma özel: Android'de BitmapFactory)
 */
expect fun loadReceiptImage(path: String): ImageBitmap?

/**
 * Fiş listesini dışa aktaran platforma özel yardımcı.
 * format: "excel" (CSV + fotoğraflar ayrı dosya) veya "pdf" (fotoğraf gömülü rapor).
 * Android'de dosyalar üretilip paylaşım (share) menüsü açılır; sonuç [onResult] ile bildirilir.
 */
@Composable
expect fun rememberReceiptExporter(
    onResult: (success: Boolean, message: String) -> Unit
): (receipts: List<Receipt>, categoryLabel: String, format: String) -> Unit
