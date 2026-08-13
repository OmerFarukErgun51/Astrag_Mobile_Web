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

/**
 * Kategori adını (Proje, Alt kategori) ikilisine ayırır.
 * "Proje A / Kaba İnşaat" -> ("Proje A", "Kaba İnşaat")
 * "Kanalizasyon" (hiç "/" yok) -> ("Kanalizasyon", "Genel")
 */
fun parseProjectCategory(categoryName: String): Pair<String, String> {
    val idx = categoryName.indexOf('/')
    if (idx < 0) return "Genel Projeler" to categoryName.trim().ifBlank { "Genel" }
    val project = categoryName.substring(0, idx).trim()
    val sub = categoryName.substring(idx + 1).trim()
    return project to sub.ifBlank { "Genel" }
}
