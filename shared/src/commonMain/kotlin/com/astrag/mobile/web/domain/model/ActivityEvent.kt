package com.astrag.mobile.web.domain.model

/**
 * Canlı Şantiye Akışı olayı. Yalnız yönetici/İK/mühendis görür.
 * @param kind İkon seçimi için tür: "receipt","leave_request","leave_decided","worker_new","worker_approved"
 * @param message Olay anında oluşturulan hazır (Türkçe) metin; UI'da Localization.t ile çevrilir.
 * @param timeMillis Olayın epoch (ms) zamanı; göreli zaman etiketi için.
 */
data class ActivityEvent(
    val id: String,
    val kind: String,
    val message: String,
    val timeMillis: Long,
    val actorEmail: String = "", // olayı YAPAN kişinin kimliği — kendi olayını kendi akışında görmesin diye
    val dayKey: String = "", // olayın YEREL günü "yyyy-M-d"; gün değişince eski gün kayıtları silinir (yer kaplamasın)
    val stamp: String = "", // olayın YAPILDIĞI yerel tarih+saat "dd.MM.yyyy HH:mm"; akışta aynen gösterilir
    val targetEmail: String = "" // BOŞSA herkese (akışı görenlere) açık; DOLUYSA yalnız bu e-postaya görünür (özel olay)
)
