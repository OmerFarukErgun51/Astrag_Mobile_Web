package com.astrag.mobile.web.domain.model

data class User(
    val username: String,
    val email: String,
    val name: String, // Ad (ilk isim)
    val surname: String = "", // Soyad
    val role: String, // "manager", "hr", "foreman", "engineer", "worker" ("" = atanmadı)
    val phone: String = "", // Telefon numarası (kayıtta girilir)
    val hireDate: String, // İşe giriş tarihi
    val totalLeaveDays: Int = 14,
    val usedLeaveDays: Int = 0,
    val dailyWage: Double = 0.0, // (Kullanılmıyor) Günlük yevmiye — sahte değer tutulmuyor
    val profilePictureUrl: String = "",
    val isActive: Boolean = true,

    // YENİ GÜVENLİK ALANLARI:
    val workspaceId: String? = null, // Şantiye ID'si
    val workspaceStatus: String? = null, // Katılım Durumu: null (girmemiş), "pending" (beklemede), "approved" (onaylı)

    // FIRESTORE ALANLARI:
    val uid: String = "", // Firebase Auth'tan gelen uzun kimlik (arka planda tutulur, gösterilmez)
    val shortId: String = "", // Kısa, benzersiz, aranabilir kullanıcı kodu (kayıtta üretilir)
    val createdAt: String = "", // Kayıt tarihi/saati (Firestore sunucu zaman damgasından biçimlenir)
    val approvedAt: String = ""
) {
    val remainingLeaveDays: Int
        get() = totalLeaveDays - usedLeaveDays
}