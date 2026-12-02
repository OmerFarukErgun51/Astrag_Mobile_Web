package com.astrag.mobile.web.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.astrag.mobile.web.domain.model.Task

data class PhoneNotificationRoute(val eventId: String, val recipientEmail: String, val workspaceId: String, val category: String, val kind: String, val referenceId: String,
    val projectId: String = "", val categoryId: String = "")

data class PhoneNotificationText(val title: String, val body: String)

fun phoneNotificationText(data: Map<String, String>): PhoneNotificationText {
    val workspace = data["workspaceName"]?.takeIf { it.isNotBlank() } ?: data["workspaceId"].orEmpty()
    val lines = mutableListOf<String>()
    if (data["category"] == "task") {
        val project = data["projectName"]?.takeIf { it.isNotBlank() } ?: data["projectId"].orEmpty()
        if (project.isNotBlank()) lines += "Proje: $project"
        val taskCategory = data["taskCategoryName"]?.takeIf { it.isNotBlank() }
            ?: data["categoryId"]?.takeIf { it.isNotBlank() }
        if (taskCategory != null) lines += "Görev: $taskCategory"
    }
    if (data["kind"] != "task_message") data["title"]?.takeIf { it.isNotBlank() }?.let {
        lines += if (data["category"] == "task") it.substringBefore(" · ") else it
    }
    lines += data["body"]?.takeIf { it.isNotBlank() } ?: "Yeni bir güncelleme var."
    return PhoneNotificationText(if (workspace.isNotBlank()) "Şantiye: $workspace" else "AstraG", lines.joinToString("\n"))
}

fun findNotificationTask(tasks: List<Task>, taskId: String, projectId: String?, categoryId: String?): Task? =
    tasks.singleOrNull { it.id == taskId && (projectId.isNullOrBlank() || it.projectId == projectId) && (categoryId.isNullOrBlank() || it.categoryId == categoryId) }

fun phoneNotificationTarget(data: Map<String, String>, activeEmail: String, authenticatedEmail: String?): PhoneNotificationRoute? {
    val kind = data["kind"] ?: return null
    val category = when (kind) {
        "leave_request", "leave_decision" -> "leave"
        "task_assigned", "task_urgent", "task_blocked", "task_resolved", "task_status", "task_completed", "task_message" -> "task"
        else -> return null
    }
    val eventId = data["eventId"].orEmpty()
    val recipient = data["recipientEmail"].orEmpty()
    val workspace = data["workspaceId"].orEmpty()
    val reference = data["referenceId"].orEmpty()
    if (data["schema"] != "1" || data["category"] != category || !Regex("[a-f0-9]{64}").matches(eventId) ||
        recipient.isBlank() || !recipient.equals(activeEmail, true) || !recipient.equals(authenticatedEmail, true) ||
        workspace.isBlank() || reference.isBlank()) return null
    return PhoneNotificationRoute(eventId, recipient, workspace, category, kind, reference, data["projectId"].orEmpty(), data["categoryId"].orEmpty())
}

object PhoneNotificationRouter {
    private val pending = MutableStateFlow<PhoneNotificationRoute?>(null)
    val route = pending.asStateFlow()
    fun open(target: PhoneNotificationRoute) { pending.value = target }
    fun consume(eventId: String) { if (pending.value?.eventId == eventId) pending.value = null }
}
