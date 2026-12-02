package com.astrag.mobile.web.presentation.tasks

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.presentation.export.IosExport
import com.astrag.mobile.web.domain.model.Task

@Composable
actual fun rememberTaskExporter(
    onResult: (Boolean, String) -> Unit
): TaskExporter = remember {
    object : TaskExporter {
        override fun download(tasks: List<Task>) {
            IosExport.tasks?.invoke(tasks, onResult)
                ?: onResult(false, "Dışa aktarma bağlantısı hazır değil.")
        }
    }
}
