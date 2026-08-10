package com.astrag.mobile.web.domain.model

data class Task(
    val id: String,
    val title: String, // Görev Başlığı
    val categoryId: String = "", // GörevKategorileri belge ID'si
    val category: String = "", // Görüntülenen kategori adı (UI'da okunabilirlik için)
    val description: String, // Görev Detayları / Talimatlar
    val assigneeEmail: String, // Görevlendirilen Çalışanın E-postası
    val assigneeName: String, // Görevlendirilen Çalışanın Adı Soyadı
    val priority: String, // "low" (Düşük), "medium" (Orta), "high" (Yüksek), "urgent" (Acil)
    val status: String, // "pending" (Beklemede), "in_progress" (Devam Ediyor), "blocked" (Engellendi), "review" (Onay Bekliyor), "completed" (Tamamlandı)
    
    // Zaman Planlaması
    val deadline: String, // Son teslim tarihi
    val startedAt: String = "", // İşe başlanan tarih/saat
    val completedAt: String = "", // İşin bitirildiği tarih/saat
    
    // İlerleme ve Kontrol Listesi
    val progressPercent: Int = 0, // Sayısal ilerleme oranı (%0 - %100)
    val checklist: List<ChecklistItem> = emptyList(), // Alt adımlar listesi
    val isNumerical: Boolean = false, // Sayısal hedefli görev mi?
    val targetValue: Double = 0.0, // Sayısal hedef (örn. 5.0)
    val currentValue: Double = 0.0, // Mevcut tamamlanan miktar (örn. 2.0)
    val unit: String = "", // Ölçü birimi (örn. "metre", "m²", "adet")
    
    // Engeller ve Notlar
    val note: String = "", // Çalışanın genel ilerleme notu (engel nedeninden AYRI)
    val blockedReason: String = "", // YALNIZ "blocked" durumunda: neden yapılamadı
    val evidencePhotoUrl: String = "", // Çalışanın yüklediği kanıt fotoğrafı linki
    
    // Sistem Alanları
    val creatorEmail: String, // Görevi veren yetkilinin e-postası
    val creatorName: String,
    val createdAt: Long = 0L,
    
    // Sorun Çözüm Bilgileri
    val resolvedByName: String = "",
    val resolvedByEmail: String = "",
    val resolvedAt: String = ""
)

data class ChecklistItem(
    val id: String,
    val text: String,
    val isDone: Boolean = false
)
