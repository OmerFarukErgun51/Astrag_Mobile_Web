package com.astrag.mobile.web.domain.model

/**
 * Uygulama içi bildirim.
 * - kind = "request": onay bekleyen izin talebi (yönetici/İK'ya gider, recipientName boş)
 * - kind = "approved" / "rejected": talep sonucu (talep sahibine gider, recipientName = çalışan adı)
 */
data class AppNotification(
    val id: String,
    val leaveId: String,
    val kind: String, // "request" | "approved" | "rejected"
    val recipientName: String, // sonuç bildiriminde çalışan adı; talep bildiriminde ""
    val workerName: String,
    val workerRole: String = "", // talep sahibinin rolü — bildirimi doğru onaylayıcılara yönlendirmek için
    val dateRange: String,
    val message: String, // gerekçe / red sebebi
    var read: Boolean = false
)
