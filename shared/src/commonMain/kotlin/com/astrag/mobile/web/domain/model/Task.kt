package com.astrag.mobile.web.domain.model

data class Task(
    val id: String,
    val title: String, // Görev Başlığı
    val projectId: String = "", // GörevKategorileri (proje) belge ID'si — kategori bunun altında yaşar
    val categoryId: String = "", // Kategoriler alt-koleksiyonu belge ID'si
    val category: String = "", // Görüntülenen KATEGORİ adı (UI'da okunabilirlik için)
    val projectName: String = "", // Görüntülenen PROJE adı — TasksScreen'de projectId'den çözülür,
                                   // yalnız Excel dışa aktarmada "Proje" sütunu için kullanılır
                                   // (category'den ayrı: category = alt-kategori, projectName = proje)
    val description: String, // Görev Detayları / Talimatlar
    val location: String = "", // Görevin yapılacağı yer/konum (ADIM 9 — Excel'e dahil edilmez)
    val assigneeEmail: String, // Görevlendirilen Çalışanın E-postası (gerük. uyumluluk, ilk kisi)
    val assigneeName: String, // Görevlendirilen Çalışanın Adı Soyadı (geriye uyumluluk)
    val priority: String, // "low" (Düşük), "medium" (Orta), "high" (Yüksek), "urgent" (Acil)
    val status: String, // "pending", "in_progress", "blocked", "review", "completed", "revision"
    
    // Zaman Planlamasi
    val deadline: String, // Son teslim tarihi
    val startedAt: String = "", // İşe başlanan tarih/saat
    val completedAt: String = "", // İşin bitirildiği tarih/saat
    
    // İlerleme ve Kontrol Listesi
    val progressPercent: Int = 0, // Sayısal ilerleme oranı (%0 - %100)
    val checklist: List<ChecklistItem> = emptyList(), // Alt adımlar listesi
    val isNumerical: Boolean = false, // Sayısal hedefli görev mi?
    val targetValue: Double = 0.0, // Sayısal hedef (örn. 5.0)
    val currentValue: Double = 0.0, // Mevcut tamamlanan miktar (tüm katkıların toplamı)
    val unit: String = "", // Ölçü birimi (örn. "metre", "m²", "adet")
    
    // Çoklu Atama
    val assignees: List<TaskAssignee> = emptyList(), // Birden fazla kişiye atama
    
    // Engeller ve Notlar
    val note: String = "", // Çalışanın genel ilerleme notu
    val blockedReason: String = "", // YALNIZ "blocked" durumunda: neden yapılamadı
    val evidencePhotoUrl: String = "", // Çalışanın yüklediği kanıt fotoğrafı linki
    
    // Sistem Alanları
    val creatorEmail: String, // Görevi veren yetkilinin e-postası
    val creatorName: String,
    val creatorRole: String = "", // Görevi veren yetkilinin rütbesi (görev kartında atanana parantez içinde gösterilir)
    val createdAt: Long = 0L,
    
    // Sorun Çözüm Bilgileri
    val resolvedByName: String = "",
    val resolvedByEmail: String = "",
    val resolvedAt: String = "",

    // Revize Bilgileri
    val revisionNote: String = "", // Yetkili kişinin revize açıklaması

    // Görev sohbetindeki SON mesajın ay-bağımsız özeti (ADIM 8/3 ve 8/5 — okunmamış nokta göstergesi
    // ve "yönetici mesaj gönderdi" bildirimi için). addProgressUpdate her mesaj eklerken bu alanları
    // günceller; mesajların kendisi hâlâ Mesajlar alt-koleksiyonunda tutulur, bunlar yalnız bir özet.
    val lastMessageAt: Long = 0L,
    val lastMessageByEmail: String = "",
    val lastMessageByName: String = "",
    val lastMessageByRole: String = "",

    // Bu belgenin en son yazımı sunucuya ULAŞTI MI, yoksa hâlâ cihazda kuyrukta mı (offline ya
    // da ağ bekleniyor) — Firestore'un kendi DocumentSnapshot.metadata.hasPendingWrites'ından
    // türetilir, Firestore'a YAZILMAZ (ADIM 29 — senkron durumu rozeti için).
    val isPending: Boolean = false,
    val conversationEmails: List<String> = emptyList()
)

data class TaskAssignee(
    val email: String,
    val name: String,
    val contributedValue: Double = 0.0, // Bu kişinin katkısı
    val note: String = "",
    val isActive: Boolean = true
)

data class ChecklistItem(
    val id: String,
    val text: String,
    val isDone: Boolean = false
)
