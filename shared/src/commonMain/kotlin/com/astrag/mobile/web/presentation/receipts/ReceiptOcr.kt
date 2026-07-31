package com.astrag.mobile.web.presentation.receipts

import androidx.compose.runtime.Composable

/**
 * OCR sonucundan ayıklanan alanlar. Hiçbiri garanti değildir; okunamayan alan null gelir
 * ve kullanıcı ekranda düzeltebilir.
 */
data class ReceiptOcrResult(
    val vendor: String?,   // İşletme / bayi adı (fişin en üst satırı, tahmini)
    val date: String?,     // Normalize tarih "yyyy-MM-dd"
    val amount: Double?,   // Toplam tutar
    val rawText: String,   // OCR'ın okuduğu ham metnin tamamı (hata ayıklama için)
    val imagePath: String? = null // Çekilen fişin cihazda kalıcı olarak saklanan yolu
)

/**
 * Kamerayı açıp fiş fotoğrafı çektiren ve fotoğraf üzerinde OCR çalıştırıp
 * tarih/tutar/işletme ayıklayan platforma özel tarayıcı.
 *
 * translateText'teki gibi expect/actual desenini kullanır. Android tarafında
 * Google ML Kit (cihaz üzerinde, ücretsiz, internetsiz) ile gerçeklenir.
 *
 * Dönen lambda çağrıldığında sistem kamerası açılır. Kullanıcı fotoğrafı çekince
 * OCR çalışır ve sonuç (iptal/başarısızlıkta null) [onResult] ile bildirilir.
 */
@Composable
expect fun rememberReceiptScanner(
    onResult: (ReceiptOcrResult?) -> Unit
): () -> Unit

/**
 * ML Kit'in okuduğu ham metinden tarih ve tutarı ayıklayan saf fonksiyon.
 * Platform bağımsız olduğu için commonMain'de; böylece test edilebilir ve
 * ileride iOS actual'ı da aynı ayrıştırmayı kullanır.
 */
fun parseReceiptText(raw: String): ReceiptOcrResult {
    val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }

    // --- TUTAR (GENEL TOPLAM) ---
    // Para gibi görünen sayı: 1.850,00 / 1850,00 / 1850.00
    val amountRegex = Regex("""\d{1,3}(?:[.\s]\d{3})*[.,]\d{2}""")
    // "İşlem bedeli / KDV / ara toplam" gibi ara satırları toplam sanmayı önle
    val excludeWords = listOf("ARA TOPLAM", "İŞLEM", "IŞLEM", "ISLEM", "BEDEL", "KDV")
    val totalKeywords = listOf("GENEL TOPLAM", "TOPLAM", "ÖDENECEK", "ODENECEK", "TOTAL")

    var amount: Double? = null
    for (kw in totalKeywords) {
        val line = lines.lastOrNull { l ->
            val u = l.uppercase()
            u.contains(kw) && excludeWords.none { u.contains(it) }
        }
        if (line != null) {
            val v = amountRegex.findAll(line).lastOrNull()?.value?.let { normalizeAmount(it) }
            if (v != null) { amount = v; break }
        }
    }
    // Bulunamazsa: tüm metindeki en büyük para benzeri sayıyı al (genelde toplamdır)
    if (amount == null) {
        amount = amountRegex.findAll(raw)
            .mapNotNull { normalizeAmount(it.value) }
            .maxOrNull()
    }

    // --- TARIH --- Önce "TARİH" içeren satırı, olmazsa tüm metni tara
    val dateKeywords = listOf("TARİH", "TARIH", "DATE")
    val dateLine = lines.firstOrNull { l -> dateKeywords.any { l.uppercase().contains(it) } }
    val date = extractDate(dateLine ?: "") ?: extractDate(raw)

    // --- İŞLETME (İSİM) --- Yalnızca net okunan, RAKAM İÇERMEYEN bir isim satırı doldurulur
    // (fişin üstündeki ilk temiz satır). Okunamıyorsa null döner ve isim elle girilir.
    // Böylece hem net fotoğraflarda isim yazılır hem de sayı asla isim alanına düşmez.
    val vendor = lines.firstOrNull { l ->
        l.length in 3..40 && l.none { it.isDigit() } && l.count { it.isLetter() } >= 3
    }

    return ReceiptOcrResult(vendor = vendor, date = date, amount = amount, rawText = raw)
}

/**
 * Metinden tarih ayıklar. Desteklenen biçimler:
 * dd.MM.yyyy, d/M/yy, dd-MM-yyyy (gün önce) ve yyyy-MM-dd (yıl önce).
 * Ayıraç olarak . / - veya boşluk kabul eder; ay 1-12, gün 1-31 doğrulaması yapar.
 * Normalize çıktı: "gg.AA.yyyy" (gün.ay.yıl).
 */
private fun extractDate(text: String): String? {
    if (text.isBlank()) return null

    // Yıl önce: yyyy-MM-dd
    Regex("""(\d{4})[./\-\s](\d{1,2})[./\-\s](\d{1,2})""").findAll(text).forEach { m ->
        val y = m.groupValues[1]
        val mo = m.groupValues[2].toIntOrNull() ?: return@forEach
        val d = m.groupValues[3].toIntOrNull() ?: return@forEach
        if (mo in 1..12 && d in 1..31) {
            return "${d.toString().padStart(2, '0')}.${mo.toString().padStart(2, '0')}.$y"
        }
    }

    // Gün önce: dd.MM.yyyy veya dd.MM.yy
    Regex("""(\d{1,2})[./\-\s](\d{1,2})[./\-\s](\d{2,4})""").findAll(text).forEach { m ->
        val d = m.groupValues[1].toIntOrNull() ?: return@forEach
        val mo = m.groupValues[2].toIntOrNull() ?: return@forEach
        var yStr = m.groupValues[3]
        if (yStr.length == 2) yStr = "20$yStr"
        if (mo in 1..12 && d in 1..31) {
            return "${d.toString().padStart(2, '0')}.${mo.toString().padStart(2, '0')}.$yStr"
        }
    }

    return null
}

/**
 * Türkçe para biçimini Double'a çevirir. Varsayım: nokta binlik ayıracı, virgül ondalık.
 * "1.850,00" -> 1850.0   "640,00" -> 640.0   "1850.00" -> 1850.0
 */
private fun normalizeAmount(s: String): Double? {
    val cleaned = s.trim().replace(" ", "")
    val normalized = if (cleaned.contains(',')) {
        cleaned.replace(".", "").replace(",", ".")
    } else {
        cleaned
    }
    return normalized.toDoubleOrNull()
}
