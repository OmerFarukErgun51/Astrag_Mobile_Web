package com.astrag.mobile.web.data

import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.domain.model.TaskAssignee

/**
 * Görevin Firestore'a yazılan alanları (createdAt ve updatedBy hariç — onları platform katmanı
 * ekler). Kısmi güncellemede hangi alanın değiştiğini bulmak için tek kaynak.
 */
fun taskFieldMap(task: Task): Map<String, Any?> = mapOf(
    "id"                 to task.id,
    "title"              to task.title,
    "projectId"          to task.projectId,
    "categoryId"         to task.categoryId,
    "category"           to task.category,
    "description"        to task.description,
    "location"           to task.location,
    "assigneeEmail"      to task.assigneeEmail,
    "assigneeName"       to task.assigneeName,
    "priority"           to task.priority,
    "status"             to task.status,
    "deadline"           to task.deadline,
    "startedAt"          to task.startedAt,
    "completedAt"        to task.completedAt,
    "progressPercent"    to task.progressPercent,
    "checklist"          to task.checklist.map { mapOf("id" to it.id, "text" to it.text, "isDone" to it.isDone) },
    "isNumerical"        to task.isNumerical,
    "targetValue"        to task.targetValue,
    "currentValue"       to task.currentValue,
    "unit"               to task.unit,
    "note"               to task.note,
    "blockedReason"      to task.blockedReason,
    "evidencePhotoUrl"   to task.evidencePhotoUrl,
    "creatorEmail"       to task.creatorEmail,
    "creatorName"        to task.creatorName,
    "creatorRole"        to task.creatorRole,
    "resolvedByName"     to task.resolvedByName,
    "resolvedByEmail"    to task.resolvedByEmail,
    "resolvedAt"         to task.resolvedAt,
    "revisionNote"       to task.revisionNote,
    "lastMessageAt"      to task.lastMessageAt,
    "lastMessageByEmail" to task.lastMessageByEmail,
    "lastMessageByName"  to task.lastMessageByName,
    "lastMessageByRole"  to task.lastMessageByRole,
    "conversationEmails" to task.conversationEmails,
    "assignees"          to assigneeMaps(task.assignees),
    // Kurallar liste içindeki map alanını süzemediği için aktif atananların düz e-posta listesi.
    "activeAssigneeEmails" to task.assignees.filter { it.isActive }.map { it.email }
)

fun assigneeMaps(assignees: List<TaskAssignee>): List<Map<String, Any?>> = assignees.map { a ->
    mapOf(
        "email"            to a.email,
        "name"             to a.name,
        "contributedValue" to a.contributedValue,
        "note"             to a.note,
        "isActive"         to a.isActive
    )
}

/**
 * Kullanıcının [original] üzerinde yaptığı değişiklikler: yalnız farklı olan alanlar. İkisi de
 * aynı ekran görüntüsünden türetildiği için, başka cihazların arada yaptığı değişiklikler (son
 * mesaj özeti, yüklenen fotoğraf adresi vb.) bu kayıtla geri alınmaz.
 */
fun changedTaskFields(original: Task, updated: Task): Map<String, Any?> {
    val before = taskFieldMap(original)
    return taskFieldMap(updated).filter { (key, value) -> before[key] != value }
}

data class ContributionMerge(
    val assignees: List<TaskAssignee>,
    val currentValue: Double,
    val status: String
)

/**
 * Sunucudaki güncel görev [server] üzerine, kullanıcının [original]→[updated] arasında yaptığı
 * katkı değişikliğini uygular. Aynı anda iki kişi ilerleme girerse ikisinin katkısı da korunur:
 * kişi başına yalnız FARK eklenir, toplam sunucudaki listeden yeniden hesaplanır.
 */
fun mergeContribution(server: Task, original: Task, updated: Task): ContributionMerge {
    fun key(email: String) = email.lowercase()
    val originalBy = original.assignees.associateBy { key(it.email) }
    val updatedBy = updated.assignees.associateBy { key(it.email) }

    val merged = server.assignees.mapNotNull { current ->
        val before = originalBy[key(current.email)]
        val after = updatedBy[key(current.email)]
        when {
            before == null -> current
            after == null -> null // kullanıcı bu kişiyi listeden çıkardı
            else -> current.copy(
                contributedValue = current.contributedValue + (after.contributedValue - before.contributedValue),
                note = if (after.note != before.note) after.note else current.note,
                isActive = if (after.isActive != before.isActive) after.isActive else current.isActive
            )
        }
    }.toMutableList()
    val serverEmails = server.assignees.map { key(it.email) }.toSet()
    updated.assignees
        .filter { key(it.email) !in serverEmails && key(it.email) !in originalBy }
        .forEach { merged += it }

    val currentValue = if (merged.isNotEmpty()) {
        merged.sumOf { it.contributedValue }
    } else {
        server.currentValue + (updated.currentValue - original.currentValue)
    }

    var status = if (updated.status != original.status) updated.status else server.status
    if (updated.isNumerical && updated.targetValue > 0.0 && currentValue >= updated.targetValue &&
        (status == "pending" || status == "in_progress")
    ) {
        status = "review"
    }
    return ContributionMerge(merged, currentValue, status)
}
