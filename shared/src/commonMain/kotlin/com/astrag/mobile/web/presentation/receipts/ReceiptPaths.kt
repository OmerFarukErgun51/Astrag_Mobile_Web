package com.astrag.mobile.web.presentation.receipts

/**
 * Fişlerin Firestore ve Storage'da AYLIK klasörlenmesi için yardımcılar.
 * Yapı: receipts/{kategori}/{Ay_Yıl}/{id}  (ör. receipts/fuel/Temmuz_2026/FIS-00007)
 * Klasör adı Türkçe ay + yıl: "Temmuz_2026". Fiş tarihi "gg.AA.yyyy" biçimindedir.
 */

val receiptMonthNamesTr = listOf(
    "Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran",
    "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık"
)
private val receiptMonthNamesEn = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December"
)

/** (yıl, ay) → "Temmuz_2026" klasör adı. */
fun receiptMonthFolder(year: Int, month: Int): String {
    val name = if (month in 1..12) receiptMonthNamesTr[month - 1] else "Bilinmeyen"
    return "${name}_$year"
}

/** "gg.AA.yyyy" → "Temmuz_2026". Tarih çözümlenemezse "Bilinmeyen". */
fun receiptMonthFolder(date: String): String {
    val parts = date.trim().split(".")
    val mo = parts.getOrNull(1)?.toIntOrNull()
    val y = parts.getOrNull(2)?.toIntOrNull()
    if (mo == null || y == null || mo !in 1..12 || y < 1000) return "Bilinmeyen"
    return receiptMonthFolder(y, mo)
}

/** (yıl, ay) → ekranda gösterilecek etiket "Temmuz 2026" / "July 2026". */
fun receiptMonthLabel(year: Int, month: Int, lang: String): String {
    val names = if (lang == "en") receiptMonthNamesEn else receiptMonthNamesTr
    val name = if (month in 1..12) names[month - 1] else "?"
    return "$name $year"
}
