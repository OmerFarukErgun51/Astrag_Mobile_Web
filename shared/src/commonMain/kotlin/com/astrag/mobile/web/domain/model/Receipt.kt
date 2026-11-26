package com.astrag.mobile.web.domain.model

data class Receipt(
    val id: String,
    val category: String, // "fuel" (yakıt) veya "meal" (yemek)
    val date: String,
    val amount: Double,
    val uploadedBy: String,
    val uploaderEmail: String = "", // yükleyenin BENZERSİZ kimliği (işçi/formen yalnız kendi fişini görür)
    val uploaderRole: String = "", // yükleyenin rütbesi (Excel'de "Yükleyen" sütununda ada eklenir)
    val vendor: String, // Bayi / Fişi kesen işletme
    val photoPath: String = "", // Çekilen fiş fotoğrafının cihazdaki dosya yolu (boşsa foto yok)
    val paid: Boolean = false, // Ödendi mi? Ödenince foto Storage'dan silinir, küçük kayıt "Ödendi" kalır.
    val createdAt: Long = 0L,

    // Bu belgenin en son yazımı sunucuya ULAŞTI MI, yoksa hâlâ cihazda kuyrukta mı (offline ya
    // da ağ bekleniyor) — Firestore'un kendi DocumentSnapshot.metadata.hasPendingWrites'ından
    // türetilir, Firestore'a YAZILMAZ (ADIM 29 — senkron durumu rozeti için).
    val isPending: Boolean = false,
    val employeeId: String = "",
    val employeeName: String = ""
)
