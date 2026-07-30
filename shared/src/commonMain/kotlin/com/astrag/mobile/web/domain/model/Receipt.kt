package com.astrag.mobile.web.domain.model

data class Receipt(
    val id: String,
    val category: String, // "fuel" (yakıt) veya "meal" (yemek)
    val date: String,
    val amount: Double,
    val uploadedBy: String,
    val vendor: String // Bayi / Fişi kesen işletme
)