package com.astrag.mobile.web.domain.model

data class ProgressUpdate(
    val id: String,
    val authorEmail: String,
    val authorName: String,
    val text: String,
    val photoUrl: String = "",
    val timestamp: Long = 0L,
    val stamp: String = "" // Okunabilir tarih+saat "dd.MM.yyyy HH:mm" — Firestore'da doğrudan görünsün diye
)
