package com.astrag.mobile.web.domain.model

data class LeaveRequest(
    val id: String,
    val workerName: String,
    val workerEmail: String = "", // talep sahibinin BENZERSİZ kimliği (ad tekil değil; sahiplik bununla belirlenir)
    val role: String,
    val startDate: String,
    val endDate: String,
    val reason: String,
    var status: String, // "pending", "approved", "rejected"
    val leaveType: String = "Yıllık İzin", // izin türü (Yıllık / Mazeret / Hastalık / Ücretsiz)
    val totalDays: Int = 1, // toplam izin günü (başlangıç–bitiş dahil)
    var rejectionReason: String = "", // reddedilince yöneticinin yazdığı sebep
    var decidedBy: String = "", // onaylayan/reddeden kişinin adı
    var decidedByEmail: String = "", // onaylayan/reddeden kişinin e-postası (üst-onay iptali bildirimini doğru kişiye yollamak için)
    var decidedByRole: String = "", // onaylayan/reddeden kişinin rolü (rütbe gösterimi + üst-onay iptali için)
    // Kararın verildiği an (epoch ms). Bildirim ID'sine dahil edilir — aynı talep birden fazla kez
    // karara bağlanırsa (düzenlenip yeniden onaya düşme, ret sonrası tekrar onay vb.) her karar
    // BENZERSİZ bir bildirim ID'si üretir; aksi halde önceki kararın bildirimi "okundu/silindi"
    // işaretliyse aynı ID'yi paylaşan yeni karar sessizce gizli kalırdı.
    var decidedAt: Long = 0L,
    val createdAt: Long = 0L,
    val employeeId: String = "",
    val recordedByEmail: String = "",
    val recordedByName: String = ""
)
