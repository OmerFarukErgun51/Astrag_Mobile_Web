package com.astrag.mobile.web.presentation.leaves

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@Composable
actual fun rememberLeaveExporter(
    onResult: (success: Boolean, message: String) -> Unit
): LeaveExporter = remember {
    LeaveExporter(
        open = { onResult(true, "Açma simüle edildi") },
        download = { onResult(true, "İndirme simüle edildi") }
    )
}
