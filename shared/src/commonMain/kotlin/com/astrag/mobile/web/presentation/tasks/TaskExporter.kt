package com.astrag.mobile.web.presentation.tasks

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.Task

interface TaskExporter {
    fun open(tasks: List<Task>)
    fun download(tasks: List<Task>)
}

@Composable
expect fun rememberTaskExporter(
    onResult: (Boolean, String) -> Unit
): TaskExporter
