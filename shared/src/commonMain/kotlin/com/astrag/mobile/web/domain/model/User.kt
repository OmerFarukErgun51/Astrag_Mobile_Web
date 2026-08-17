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
    // Uygulama geneli admin yetkisi — şantiye `role` hiyerarşisinden TAMAMEN bağımsız.
    // İlk admin Firestore konsolundan elle atanır (bkz. spec "Veri Modeli").
    val isAdmin: Boolean = false,

    // YENİ GÜVENLİK ALANLARI:
    val workspaceId: String = "", // Aktif Şantiye ID'si
    val workspaceStatus: String = "", // Aktif Katılım Durumu: "", "pending" (beklemede), "approved" (onaylı)
    val workspaceIds: String = "", // Bağlı olduğu tüm şantiyelerin ID'leri (virgülle ayrılmış)
    val approvedWorkspaceIds: String = "", // Onaylandığı tüm şantiyelerin ID'leri (virgülle ayrılmış)

    // FIRESTORE ALANLARI:
    val uid: String = "", // Firebase Auth'tan gelen uzun kimlik (arka planda tutulur, gösterilmez)
    val shortId: String = "", // Kısa, benzersiz, aranabilir kullanıcı kodu (kayıtta üretilir)
    val createdAt: String = "", // Kayıt tarihi/saati (Firestore sunucu zaman damgasından biçimlenir)
    val approvedAt: String = "",
    // ŞantiyeID -> Atılma Nedeni. Bir yetkili çalışanı bir şantiyeden çıkarırken sebep girerse burada tutulur;
    // aynı kişi tekrar aynı şantiyeye katılım isteği gönderdiğinde onay ekranında uyarı olarak gösterilir.
    val bannedWorkspaces: Map<String, String> = emptyMap(),
    // ŞantiyeID -> o şantiyeye ONAYLANDIĞI an (epoch ms). Canlı Akış'ı bu andan ÖNCEKİ olayları
    // gizlemek için filtrelemede kullanılır — yeni katılan biri kendinden önce olmuş bitmiş
    // olayları görmesin. Kayıt yoksa (eski üyeler, kurucu) kısıtlama uygulanmaz (0 kabul edilir).
    val workspaceJoinedAt: Map<String, Long> = emptyMap(),
    // ŞantiyeID -> o şantiyeye ONAYLAYAN yetkilinin e-postası. "Çakışan Yetki Bildirimi" (ADIM 8/2)
    // için: bir yetkili bu işçiyi işe aldıktan sonra BAŞKA bir yetkili onu şantiyeden atarsa,
    // asıl onaylayana "aldığınız işçiyi X attı" bildirimi gitsin diye tutulur.
    val approvedByEmail: Map<String, String> = emptyMap(),
    // ŞantiyeID -> bu şantiyede EN SON "pending" durumuna düştüğü an (epoch ms). "Yeni çalışan
    // onay bekliyor" bildiriminin ID'sine dahil edilir — aksi halde aynı e-posta daha önce bu
    // şantiyeden çıkarılıp bildirimi silinmişse, yeniden katılım isteği gönderdiğinde bildirim
    // sessizce hiç görünmezdi (aynı ID zaten deletedNotificationIds'te).
    val pendingSinceMillis: Map<String, Long> = emptyMap()
) {
    val remainingLeaveDays: Int
        get() = totalLeaveDays - usedLeaveDays
}