package com.astrag.mobile.web.presentation.receipts

import androidx.compose.ui.graphics.Color

/**
 * Fiş kategorisi tanımı.
 * @param id     Kayıtta saklanan kimlik ("fuel", "meal", "transport", "material_saf", "material_el_aletleri")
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

/**
 * ÜST DÜZEY (sekme) kategoriler — fiş ekranındaki ana sekme satırı bunları gösterir.
 * "material" (İş Malzemesi) artık DOĞRUDAN seçilebilir bir kategori DEĞİL; bir GRUP başlığıdır:
 * sekmeye basınca altında iki alt-kategori (Saf Malzeme / El Aletleri) açılır (bkz.
 * materialSubCategories). Yakıt/Yemek/Ulaşım tek yapraklıdır (kendileri seçilir).
 */
val receiptTopCategories = listOf(
    ReceiptCategory("fuel", "Yakıt", "Yakıt", "Yakit"),
    ReceiptCategory("meal", "Yemek", "Yemek", "Yemek"),
    ReceiptCategory("transport", "Ulaşım", "Ulaşım", "Ulasim"),
    ReceiptCategory("material", "İş Malz.", "İş Malzemesi", "IsMalzemesi")
)

/**
 * "İş Malzemesi" grubunun alt-kategorileri. Fişler bunlardan BİRİNİN id'siyle saklanır; Firestore
 * ve Storage'da her biri kendi klasörüne yazılır (Fisler/material_saf/... ve
 * Fisler/material_el_aletleri/...). Böylece İş Malzemesi harcaması saf malzeme / el aletleri diye
 * ayrı tutulur ve ayrı filtrelenip dışa aktarılabilir.
 */
val materialSubCategories = listOf(
    ReceiptCategory("material_saf", "Saf Malzeme", "Saf Malzeme", "SafMalzeme"),
    ReceiptCategory("material_el_aletleri", "El Aletleri", "El Aletleri", "ElAletleri")
)

/**
 * Fişlerin GERÇEKTEN saklandığı YAPRAK kategoriler (filtreleme, depolama, gider panosu ve
 * Excel/PDF dışa aktarma bunları kullanır). "material" grup başlığı bu listede YOKTUR — yerine
 * iki alt-kategorisi vardır.
 */
val receiptCategories = listOf(
    receiptTopCategories[0], // fuel
    receiptTopCategories[1], // meal
    receiptTopCategories[2]  // transport
) + materialSubCategories

/** Bir yaprak kategori hangi ÜST gruba ait? (material_saf / material_el_aletleri -> "material") */
fun receiptParentGroup(categoryId: String): String =
    if (categoryId.startsWith("material_")) "material" else categoryId

/** Kategori id'sinin bir İş Malzemesi ALT-kategorisi olup olmadığı. */
fun isMaterialSubCategory(categoryId: String): Boolean = categoryId.startsWith("material_")

private val allNamedCategories = receiptTopCategories + materialSubCategories

fun receiptCategoryName(id: String): String =
    allNamedCategories.firstOrNull { it.id == id }?.name ?: id

fun receiptCategoryExportLabel(id: String): String =
    allNamedCategories.firstOrNull { it.id == id }?.exportLabel ?: id

/** Her kategoriye ayırt edici bir renk (kart ikonu ve fiyat için). */
fun receiptCategoryColor(id: String): Color = when (id) {
    "fuel" -> Color(0xFFFFB74D)              // turuncu
    "meal" -> Color(0xFF81C784)              // yeşil
    "transport" -> Color(0xFF64B5F6)         // mavi
    "material" -> Color(0xFFBA68C8)          // mor (grup başlığı)
    "material_saf" -> Color(0xFFBA68C8)      // mor — İş Malzemesi ailesi
    "material_el_aletleri" -> Color(0xFF9575CD) // menekşe — İş Malzemesi ailesi
    else -> Color(0xFF90A4AE)
}
