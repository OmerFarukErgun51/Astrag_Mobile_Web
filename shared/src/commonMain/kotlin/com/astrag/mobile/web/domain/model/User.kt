package com.astrag.mobile.web.domain.model

data class User(
    val username: String,
    val email: String,
    val name: String,
    val role: String, // "manager", "hr", "foreman", "engineer", "worker"
    val phone: String = "", // Telefon numarası (kayıtta girilir)
    val hireDate: String, // İşe giriş tarihi
    val totalLeaveDays: Int = 14,
    val usedLeaveDays: Int = 0,
    val dailyWage: Double, // Günlük yevmiye ücreti
    val profilePictureUrl: String = "",
    val isActive: Boolean = true,

    // YENİ GÜVENLİK ALANLARI:
    val workspaceId: String? = null, // Şantiye ID'si
    val workspaceStatus: String? = null // Katılım Durumu: null (girmemiş), "pending" (beklemede), "approved" (onaylı)
) {
    val remainingLeaveDays: Int
        get() = totalLeaveDays - usedLeaveDays
}