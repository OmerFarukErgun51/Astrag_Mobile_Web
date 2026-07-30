package com.astrag.mobile.web.domain.model

data class User(
    val username: String,
    val email: String,
    val name: String,
    val role: String, // "manager", "hr", "foreman", "engineer", "worker"
    val hireDate: String, // Uygulama üzerinden girilecek dinamik tarih (YYYY-MM-DD)
    val totalLeaveDays: Int = 14,
    val usedLeaveDays: Int = 0,
    val dailyWage: Double, // Uygulama üzerinden girilecek dinamik yevmiye ücreti
    val profilePictureUrl: String = "",
    val isActive: Boolean = true
) {
    // Kalan izin gününü otomatik hesaplayan yardımcı değişken
    val remainingLeaveDays: Int
        get() = totalLeaveDays - usedLeaveDays
}