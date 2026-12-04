package com.astrag.mobile.web.domain.model

/** Older iOS versions could store the Swift object's description instead of the task field. */
fun taskDescriptionFromStorage(value: String): String {
    if (!value.startsWith("Task(id=") || !value.endsWith(")") ||
        ", projectId=" !in value || ", categoryId=" !in value || ", assigneeEmail=" !in value
    ) return value

    return value.substringAfter(", description=", "")
        .substringBeforeLast(", location=")
}
