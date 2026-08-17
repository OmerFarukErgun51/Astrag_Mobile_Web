package com.astrag.mobile.web.domain.model

/**
 * Admin panelinden yapılan bir rol değişikliği veya admin ver/al işleminin kaydı.
 * Firestore `adminAuditLog` koleksiyonundaki bir dokümanın karşılığı — koleksiyon
 * yalnız admin'ler tarafından create edilebilir, kimse update/delete edemez
 * (bkz. firestore.rules).
 */
data class AdminAuditEntry(
    val id: String = "",
    val adminEmail: String = "",
    val targetEmail: String = "",
    val action: String = "", // "role_change" | "admin_grant" | "admin_revoke"
    val oldValue: String = "",
    val newValue: String = "",
    val timestampMillis: Long = 0L
)
