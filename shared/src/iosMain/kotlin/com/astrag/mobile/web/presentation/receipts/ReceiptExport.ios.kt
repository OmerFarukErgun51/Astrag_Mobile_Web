package com.astrag.mobile.web.presentation.receipts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import com.astrag.mobile.web.domain.model.Receipt

actual fun loadReceiptImage(path: String): ImageBitmap? = null

@Composable
actual fun rememberReceiptExporter(
    onResult: (success: Boolean, message: String) -> Unit
): ReceiptExporter = remember {
    ReceiptExporter(
        open = { _, _, _ -> onResult(true, "Açma simüle edildi") },
        download = { _, _, _ -> onResult(true, "İndirme simüle edildi") }
    )
}
