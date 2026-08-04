package com.astrag.mobile.web.presentation.receipts

import com.astrag.mobile.web.domain.model.Receipt
import kotlin.math.roundToLong

/**
 * Harcama analizi için saf (UI'sız, test edilebilir) toplama fonksiyonları.
 * Fiş tarihleri "gg.AA.yyyy" biçimindedir (bkz. parseReceiptText); okunamayan
 * tarihler ("-", boş, geçersiz) aylık gruplamalarda hariç tutulur.
 */

/** Halka grafik dilimi: bir kategorinin toplamı ve tüm harcamaya oranı (0..1). */
data class CategorySlice(
    val categoryId: String,
    val total: Double,
    val fraction: Double
)

/** Aylık bar: "yyyy-MM" anahtarı ve o ayın toplam harcaması. */
data class MonthBucket(
    val key: String,
    val total: Double
)

/** "gg.AA.yyyy" -> "yyyy-MM". Bozuk/boş/geçersiz tarihte null döner. */
fun monthKeyOf(date: String): String? {
    val parts = date.trim().split(".")
    if (parts.size != 3) return null
    val d = parts[0].toIntOrNull() ?: return null
    val mo = parts[1].toIntOrNull() ?: return null
    val y = parts[2].toIntOrNull() ?: return null
    if (d !in 1..31 || mo !in 1..12 || y < 1000) return null
    val mm = if (mo < 10) "0$mo" else "$mo"
    return "$y-$mm"
}

/**
 * Kategori dağılımı. [monthKey] verilirse yalnız o ayın fişleri sayılır (null = tüm zaman).
 * Yalnızca toplamı > 0 olan kategoriler, büyükten küçüğe sıralı döner.
 */
fun categorySlices(receipts: List<Receipt>, monthKey: String?): List<CategorySlice> {
    val scoped = if (monthKey == null) receipts
        else receipts.filter { monthKeyOf(it.date) == monthKey }
    val totalsByCat = scoped.groupBy { it.category }
        .mapValues { (_, list) -> list.sumOf { it.amount } }
        .filter { it.value > 0.0 }
    val grandTotal = totalsByCat.values.sum()
    if (grandTotal <= 0.0) return emptyList()
    return totalsByCat.entries
        .map { CategorySlice(it.key, it.value, it.value / grandTotal) }
        .sortedByDescending { it.total }
}

/** Aylık toplamlar, kronolojik (eskiden yeniye). Okunamayan tarihli fişler hariç. */
fun monthlyBuckets(receipts: List<Receipt>): List<MonthBucket> =
    receipts.mapNotNull { r -> monthKeyOf(r.date)?.let { it to r.amount } }
        .groupBy({ it.first }, { it.second })
        .map { MonthBucket(it.key, it.value.sum()) }
        .sortedBy { it.key }

/** Veride bulunan farklı aylar, yeniden eskiye (ay seçici çipleri için). */
fun distinctMonths(receipts: List<Receipt>): List<String> =
    receipts.mapNotNull { monthKeyOf(it.date) }
        .distinct()
        .sortedDescending()

private val monthsTr = listOf(
    "Oca", "Şub", "Mar", "Nis", "May", "Haz", "Tem", "Ağu", "Eyl", "Eki", "Kas", "Ara"
)
private val monthsEn = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
)

/** "yyyy-MM" -> "Ağu 2026" (tr) / "Aug 2026" (en). Geçersizse anahtarı olduğu gibi döndürür. */
fun monthShortLabel(key: String, lang: String): String {
    val parts = key.split("-")
    val y = parts.getOrNull(0)
    val mo = parts.getOrNull(1)?.toIntOrNull()
    if (y == null || mo == null || mo !in 1..12) return key
    val names = if (lang == "en") monthsEn else monthsTr
    return "${names[mo - 1]} $y"
}

/** Tutarı Türkçe binlik ayıraçla (nokta), yuvarlanmış tam sayı olarak biçimler: 1850.0 -> "1.850". */
fun formatTl(amount: Double): String {
    val n = amount.roundToLong()
    val digits = n.toString()
    val sb = StringBuilder()
    val len = digits.length
    for (i in 0 until len) {
        if (i > 0 && (len - i) % 3 == 0) sb.append('.')
        sb.append(digits[i])
    }
    return sb.toString()
}
