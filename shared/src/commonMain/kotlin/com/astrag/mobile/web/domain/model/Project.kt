package com.astrag.mobile.web.domain.model

/**
 * Proje — kategorilerden BAĞIMSIZ, kalıcı bir kayıt. Kategori adlarındaki "/" önekinden
 * (bkz. parseProjectCategory) türetilen proje adları bu kaydı kopyalamaz; ikisi birlikte
 * (birleşim/union olarak) TasksScreen'de proje listesini oluşturur — böylece bir projenin
 * son kategorisi de silinse proje listede kaybolmaz.
 * Firestore yolu: /Şantiyeler/{workspaceId}/Projeler/{id}
 */
data class Project(
    val id: String,
    val name: String,
    val order: Int = 0,
    val createdAt: Long = 0L
)
