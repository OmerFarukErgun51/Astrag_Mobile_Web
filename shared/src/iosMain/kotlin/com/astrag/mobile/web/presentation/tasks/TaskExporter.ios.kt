package com.astrag.mobile.web.presentation.tasks

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.domain.model.Task

@Composable
actual fun rememberTaskExporter(
    onResult: (Boolean, String) -> Unit
): TaskExporter = remember {
    object : TaskExporter {
        override fun open(tasks: List<Task>) {
            onResult(true, "Açma simüle edildi")
        }
        override fun download(tasks: List<Task>) {
            onResult(true, "İndirme simüle edildi")
        }
    }
}
