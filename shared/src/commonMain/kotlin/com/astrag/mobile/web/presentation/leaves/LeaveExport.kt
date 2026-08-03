package com.astrag.mobile.web.presentation.leaves

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.LeaveRequest

/**
 * İzin dışa aktarma denetleyicisi (gerçek .xlsx).
 * - [open]: o günün AYNI isimli dosyasını (güncel içerikle) görüntüleyicide açar; klon üretmez.
 * - [download]: telefonun İndirilenler klasörüne indirir; aynı gün tekrar indirilirse (1),(2) klonlar.
 */
class LeaveExporter(
    val open: (leaves: List<LeaveRequest>) -> Unit,
    val download: (leaves: List<LeaveRequest>) -> Unit
)

@Composable
expect fun rememberLeaveExporter(
    onResult: (success: Boolean, message: String) -> Unit
): LeaveExporter
