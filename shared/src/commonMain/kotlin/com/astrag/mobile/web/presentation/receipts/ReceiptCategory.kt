package com.astrag.mobile.web.presentation.receipts

import androidx.compose.ui.graphics.Color

/**
 * Fiş kategorisi tanımı.
 * @param id     Kayıtta saklanan kimlik ("fuel", "meal", "transport", "material")
 * @param label  Sekmede görünen kısa etiket
 * @param name   Başlık/rapor için tam ad
 * @param exportLabel Dosya adında kullanılan ASCII etiket
 */
data class ReceiptCategory(
    val id: String,
    val label: String,
    val name: String,
    val exportLabel: String
)

val receiptCategories = listOf(
    ReceiptCategory("fuel", "Yakıt", "Yakıt", "Yakit"),
    ReceiptCategory("meal", "Yemek", "Yemek", "Yemek"),
    ReceiptCategory("transport", "Ulaşım", "Ulaşım", "Ulasim"),
    ReceiptCategory("material", "İş Malz.", "İş Malzemesi", "IsMalzemesi")
)

fun receiptCategoryName(id: String): String =
    receiptCategories.firstOrNull { it.id == id }?.name ?: id

fun receiptCategoryExportLabel(id: String): String =
    receiptCategories.firstOrNull { it.id == id }?.exportLabel ?: id

/** Her kategoriye ayırt edici bir renk (kart ikonu ve fiyat için). */
fun receiptCategoryColor(id: String): Color = when (id) {
    "fuel" -> Color(0xFFFFB74D)      // turuncu
    "meal" -> Color(0xFF81C784)      // yeşil
    "transport" -> Color(0xFF64B5F6) // mavi
    "material" -> Color(0xFFBA68C8)  // mor
    else -> Color(0xFF90A4AE)
}
