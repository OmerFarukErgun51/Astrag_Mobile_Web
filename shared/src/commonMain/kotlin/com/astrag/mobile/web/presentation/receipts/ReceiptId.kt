package com.astrag.mobile.web.presentation.receipts

import com.astrag.mobile.web.domain.model.Receipt

private const val RECEIPT_ID_PREFIX = "FIS-"

/**
 * Sıradaki benzersiz fiş kimliğini üretir (ör. "FIS-00001").
 *
 * Kimlik, KATEGORİDEN BAĞIMSIZ olarak mevcut TÜM fişlerin en büyük numarasından +1'dir;
 * böylece kalıcı depodan yüklenen fişlerle çakışmaz ve uygulama kapanıp açılsa bile
 * numaralar kaldığı yerden artmaya devam eder (eski hatada sayaç sıfırlanıp ID'ler
 * tekrar ediyordu). Kimlik fişe bir kez atanır; Excel/PDF/uygulama aynı ID'yi kullanır.
 */
fun nextReceiptId(existing: List<Receipt>): String {
    val maxNum = existing
        .mapNotNull { it.id.removePrefix(RECEIPT_ID_PREFIX).toIntOrNull() }
        .maxOrNull() ?: 0
    return RECEIPT_ID_PREFIX + (maxNum + 1).toString().padStart(5, '0')
}
