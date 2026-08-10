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

/** Makullük kontrolü için varsayılan referans yıl (gerçek çağrıda cihazın güncel yılı geçilir). */
const val DEFAULT_RECEIPT_YEAR = 2026

/**
 * ML Kit'in okuduğu ham metinden tarih ve tutarı ayıklayan saf fonksiyon.
 * Platform bağımsız olduğu için commonMain'de; böylece test edilebilir ve
 * ileride iOS actual'ı da aynı ayrıştırmayı kullanır.
 *
 * [currentYear] makul tarih penceresi için referanstır (cihazın güncel yılı).
 */
fun parseReceiptText(raw: String, currentYear: Int = DEFAULT_RECEIPT_YEAR): ReceiptOcrResult {
    val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }

    // --- TUTAR (GENEL TOPLAM) ---
    // Para gibi görünen sayı: 1.850,00 / 1850,00 / 1850.00
    val amountRegex = Regex("""\d{1,3}(?:[.\s]\d{3})*[.,]\d{2}""")
    // "İşlem bedeli / KDV / ara toplam" gibi ara satırları toplam sanmayı önle
    val excludeWords = listOf("ARA TOPLAM", "İŞLEM", "IŞLEM", "ISLEM", "BEDEL", "KDV")
    
    // Yüksek ve düşük öncelikli anahtar kelimeler
    val highPriorityKeywords = listOf("GENEL TOPLAM", "TOPLAM", "ÖDENECEK", "ODENECEK", "TOTAL")
    val lowPriorityKeywords = listOf("TOP.", "TOP", "TL", "TRY", "KKARTI", "K.KARTI", "NAKİT", "NAKIT", "NET TUTAR")

    var amount: Double? = null
    
    // 1. Aşama: Yüksek öncelikli kelimeleri ara
    for (kw in highPriorityKeywords) {
        val line = lines.lastOrNull { l ->
            val u = l.uppercase()
            u.contains(kw) && excludeWords.none { u.contains(it) }
        }
        if (line != null) {
            val v = amountRegex.findAll(line).lastOrNull()?.value?.let { normalizeAmount(it) }
            if (v != null) { amount = v; break }
        }
    }
    
    // 2. Aşama: Bulunamadıysa düşük öncelikli kelimeleri ara (boşlukları ve noktaları temizleyerek kontrol et)
    if (amount == null) {
        for (kw in lowPriorityKeywords) {
            val line = lines.lastOrNull { l ->
                val u = l.uppercase().replace(" ", "").replace(".", "")
                u.contains(kw.replace(" ", "").replace(".", "")) && excludeWords.none { u.contains(it) }
            }
            if (line != null) {
                val v = amountRegex.findAll(line).lastOrNull()?.value?.let { normalizeAmount(it) }
                if (v != null) { amount = v; break }
            }
        }
    }

    // 3. Aşama: Hala bulunamadıysa metindeki en büyük para benzeri sayıyı al
    if (amount == null) {
        amount = amountRegex.findAll(raw)
            .mapNotNull { normalizeAmount(it.value) }
            .maxOrNull()
    }

    // --- TARIH --- Önce "TARİH" içeren satırı, olmazsa tüm metni tara.
    val dateKeywords = listOf("TARİH", "TARIH", "DATE")
    val dateLine = lines.firstOrNull { l -> dateKeywords.any { l.uppercase().contains(it) } }
    val date = normalizeReceiptDate(dateLine ?: "", currentYear) ?: normalizeReceiptDate(raw, currentYear)

    // --- İŞLETME (İSİM) --- Yalnızca net okunan gürültüsüz satırlar işletme adı olarak atanır
    val noiseWords = listOf(
        "TARIH", "TARİH", "SAAT", "FİŞ", "FIS", "NO", "KDV", "VKN", "TCK", 
        "TOPLAM", "MALI", "MALİ", "GELIR", "GELİR", "TEL", "FAX", "GSM", 
        "ADRES", "VERGI", "VERGİ", "MÜŞTERİ", "MUSTERI", "TÜRKİYE", "TURKIYE",
        "İDARESİ", "IDARESI", "BAKANLIĞI", "BAKANLIGI", "MÜDÜRLÜĞÜ", "MUDURLUGU"
    )
    val vendor = lines.firstOrNull { l ->
        l.length in 3..40 && 
        l.none { it.isDigit() } && 
        l.count { it.isLetter() } >= 3 &&
        noiseWords.none { l.uppercase().contains(it) }
    }

    return ReceiptOcrResult(vendor = vendor, date = date, amount = amount, rawText = raw)
}

/**
 * Metinden MAKUL bir tarih ayıklar ve "gg.AA.yyyy" olarak normalize eder.
 * Tarih işaretlerinin etrafında oluşabilecek gereksiz boşlukları (\s*) tolere eder.
 */
fun normalizeReceiptDate(text: String, currentYear: Int): String? {
    if (text.isBlank()) return null
    val range = (currentYear - 1)..(currentYear + 1)

    // Yıl önce: yyyy-MM-dd
    Regex("""(\d{4})\s*[./\-]\s*(\d{1,2})\s*[./\-]\s*(\d{1,2})""").findAll(text).forEach { m ->
        val y = m.groupValues[1].toIntOrNull() ?: return@forEach
        val mo = m.groupValues[2].toIntOrNull() ?: return@forEach
        val d = m.groupValues[3].toIntOrNull() ?: return@forEach
        if (mo in 1..12 && d in 1..31 && y in range) return formatDate(d, mo, y)
    }

    // Gün önce: dd.MM.yyyy veya dd.MM.yy
    Regex("""(\d{1,2})\s*[./\-]\s*(\d{1,2})\s*[./\-]\s*(\d{2,4})""").findAll(text).forEach { m ->
        val d = m.groupValues[1].toIntOrNull() ?: return@forEach
        val mo = m.groupValues[2].toIntOrNull() ?: return@forEach
        var y = m.groupValues[3].toIntOrNull() ?: return@forEach
        if (m.groupValues[3].length == 2) y += 2000 // "26" -> 2026
        if (mo in 1..12 && d in 1..31 && y in range) return formatDate(d, mo, y)
    }

    return null
}

private fun formatDate(d: Int, mo: Int, y: Int): String =
    "${d.toString().padStart(2, '0')}.${mo.toString().padStart(2, '0')}.$y"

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

@Composable
expect fun rememberCameraLauncher(
    onResult: (String?) -> Unit
): () -> Unit
