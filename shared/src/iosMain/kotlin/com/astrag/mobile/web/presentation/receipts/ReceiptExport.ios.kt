package com.astrag.mobile.web.presentation.receipts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.presentation.export.IosExport
import androidx.compose.ui.graphics.ImageBitmap
import com.astrag.mobile.web.presentation.loadIosPhoto

actual suspend fun loadReceiptImage(path: String): ImageBitmap? = loadIosPhoto(path)

@Composable
actual fun rememberReceiptExporter(
    onResult: (success: Boolean, message: String) -> Unit
): ReceiptExporter = remember {
    ReceiptExporter(
        download = { receipts, category, format -> IosExport.receipts?.invoke(receipts, category, format, onResult)
                ?: onResult(false, "Dışa aktarma bağlantısı hazır değil.") }
    )
}
