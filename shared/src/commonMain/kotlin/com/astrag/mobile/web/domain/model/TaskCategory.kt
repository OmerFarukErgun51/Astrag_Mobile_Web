package com.astrag.mobile.web.domain.model

/**
 * Görev kategorisi — bir PROJENİN altında yaşar (gerçek Firestore alt-koleksiyonu, isim
 * kuralı değil). Firestore yolu:
 *   /Şantiyeler/{workspaceId}/GörevKategorileri/{projectId}/Kategoriler/{id}
 */
data class TaskCategory(
    val id: String,
    val projectId: String,
    val name: String,
    val order: Int = 0,
    val createdAt: Long = 0L
)
