package com.astrag.mobile.web.domain.model

data class ProgressUpdate(
    val id: String,
    val authorEmail: String,
    val authorName: String,
    val text: String,
    val photoUrl: String = "",
    val timestamp: Long = 0L,
    val stamp: String = "", // Okunabilir tarih+saat "dd.MM.yyyy HH:mm" — Firestore'da doğrudan görünsün diye

    // Bu belgenin en son yazımı sunucuya ULAŞTI MI, yoksa hâlâ cihazda kuyrukta mı (offline ya
    // da ağ bekleniyor) — Firestore'un kendi DocumentSnapshot.metadata.hasPendingWrites'ından
    // türetilir, Firestore'a YAZILMAZ (ADIM 29 — senkron durumu rozeti için).
    val isPending: Boolean = false
)
