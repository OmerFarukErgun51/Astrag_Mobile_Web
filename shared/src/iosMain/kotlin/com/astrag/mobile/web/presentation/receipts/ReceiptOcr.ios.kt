package com.astrag.mobile.web.presentation.receipts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@Composable
actual fun rememberReceiptScanner(
    onResult: (ReceiptOcrResult?) -> Unit
): () -> Unit {
    return remember {
        {
            onResult(ReceiptOcrResult(amount = 250.75, date = "12.08.2026", vendor = "Mock Market", rawText = "Fiş detayları"))
        }
    }
}

@Composable
actual fun rememberCameraLauncher(
    onResult: (String?) -> Unit
): () -> Unit {
    return remember {
        {
            onResult("/mock/path/receipt.jpg")
        }
    }
}
