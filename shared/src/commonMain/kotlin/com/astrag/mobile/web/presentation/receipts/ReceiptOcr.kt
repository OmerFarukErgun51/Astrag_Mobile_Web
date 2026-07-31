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

    // --- TUTAR ---
    // Para gibi görünen sayı: 1.850,00 / 1850,00 / 1850.00
    val amountRegex = Regex("""\d{1,3}(?:[.\s]\d{3})*[.,]\d{2}""")
    val keywords = listOf("GENEL TOPLAM", "TOPLAM", "TUTAR", "ÖDENECEK", "ODENECEK", "TOTAL")

    var amount: Double? = null
    // Önce "TOPLAM/TUTAR" gibi bir anahtar kelime içeren satırdaki tutarı dene
    for (kw in keywords) {
        val line = lines.lastOrNull { it.uppercase().contains(kw) }
        if (line != null) {
            val m = amountRegex.findAll(line).lastOrNull()
            val v = m?.value?.let { normalizeAmount(it) }
            if (v != null) { amount = v; break }
        }
    }
    // Bulunamazsa: tüm metindeki en büyük para benzeri sayıyı al (genelde toplamdır)
    if (amount == null) {
        amount = amountRegex.findAll(raw)
            .mapNotNull { normalizeAmount(it.value) }
            .maxOrNull()
    }

    // --- TARIH ---  30.07.2026 / 30/07/26 / 30-07-2026
    val dateRegex = Regex("""\b(\d{2})[./-](\d{2})[./-](\d{2,4})\b""")
    val date = dateRegex.find(raw)?.let { m ->
        val day = m.groupValues[1]
        val month = m.groupValues[2]
        var year = m.groupValues[3]
        if (year.length == 2) year = "20$year"
        "$year-$month-$day"
    }

    // --- İŞLETME --- fişin en üstündeki ilk anlamlı (harf içeren) satır
    val vendor = lines.firstOrNull { l -> l.length in 3..40 && l.any { it.isLetter() } }

    return ReceiptOcrResult(vendor = vendor, date = date, amount = amount, rawText = raw)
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
