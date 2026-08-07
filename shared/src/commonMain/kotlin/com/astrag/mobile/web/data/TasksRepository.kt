package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.Task

class TasksRepository(
    val saveTask: (workspaceId: String, task: Task, onDone: (Boolean, String?) -> Unit) -> Unit,
    val observeTasks: (workspaceId: String, onUpdate: (List<Task>) -> Unit) -> Unit,
    val deleteTask: (workspaceId: String, taskId: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    val uploadEvidencePhoto: (workspaceId: String, taskId: String, localPath: String, onDone: (String?, String?) -> Unit) -> Unit
)

@Composable
expect fun rememberTasksRepository(): TasksRepository
