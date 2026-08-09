package com.astrag.mobile.web.domain.model

/**
 * Görev kategorisi – bir şantiyedeki tüm görevler bu kategoriler altında tutulur.
 * Firestore yolu: /Şantiyeler/{workspaceId}/GörevKategorileri/{id}
 */
data class TaskCategory(
    val id: String,
    val name: String,
    val order: Int = 0,
    val createdAt: Long = 0L
)
