package com.astrag.mobile.web.presentation.leaves

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.presentation.export.IosExport

@Composable
actual fun rememberLeaveExporter(
    onResult: (success: Boolean, message: String) -> Unit
): LeaveExporter = remember {
    LeaveExporter(
        download = { leaves -> IosExport.leaves?.invoke(leaves, onResult)
                ?: onResult(false, "Dışa aktarma bağlantısı hazır değil.") }
    )
}
