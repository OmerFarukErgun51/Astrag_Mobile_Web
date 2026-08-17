package com.astrag.mobile.web.presentation.leaves

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.LeaveRequest

/**
 * İzin dışa aktarma denetleyicisi (gerçek .xlsx).
 * - [download]: telefonun İndirilenler klasörüne indirir (aynı gün tekrar indirilirse (1),(2)
 *   klonlar), ardından hangi uygulamayla açılacağını soran bir seçici gösterir.
 */
class LeaveExporter(
    val download: (leaves: List<LeaveRequest>) -> Unit
)

@Composable
expect fun rememberLeaveExporter(
    onResult: (success: Boolean, message: String) -> Unit
): LeaveExporter
