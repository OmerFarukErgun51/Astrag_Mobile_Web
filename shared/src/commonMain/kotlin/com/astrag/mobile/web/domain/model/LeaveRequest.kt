package com.astrag.mobile.web.domain.model

data class LeaveRequest(
    val id: String,
    val workerName: String,
    val role: String,
    val startDate: String,
    val endDate: String,
    val reason: String,
    var status: String, // "pending", "approved", "rejected"
    val leaveType: String = "Yıllık İzin", // izin türü (Yıllık / Mazeret / Hastalık / Ücretsiz)
    val totalDays: Int = 1, // toplam izin günü (başlangıç–bitiş dahil)
    var rejectionReason: String = "", // reddedilince yöneticinin yazdığı sebep
    var decidedBy: String = "", // onaylayan/reddeden kişinin adı
    var decidedByRole: String = "" // onaylayan/reddeden kişinin rolü (rütbe gösterimi + üst-onay iptali için)
)