package com.astrag.mobile.web.domain.model

/**
 * Uygulama içi bildirim.
 * - kind = "request": onay bekleyen izin talebi (yönetici/İK'ya gider, recipientName boş)
 * - kind = "approved" / "rejected": talep sonucu (talep sahibine gider, recipientName = çalışan adı)
 */
data class AppNotification(
    val id: String,
    val leaveId: String, // ilişki anahtarı: izinde leave id, çalışanda kişinin e-postası
    val kind: String, // izin: "request"|"approved"|"rejected"|"overturned" — çalışan: "worker_new"|"worker_approved"
    val recipientName: String, // sonuç bildiriminde çalışan adı; talep bildiriminde ""
    val workerName: String,
    val workerRole: String = "", // izinde talep sahibinin rolü; çalışanda atanan rol
    val dateRange: String,
    val message: String, // gerekçe / red sebebi
    val category: String = "leave", // "leave" | "worker" — bildirim grubu/renk/başlık için
    val actorName: String = "", // işlemi yapan (onaylayan) kişinin adı
    val actorRole: String = "", // işlemi yapan kişinin rolü (rütbe)
    var read: Boolean = false
)
