package com.astrag.mobile.web.presentation.receipts

// Oturum boyunca artan sayaç — her çağrıda benzersiz bir değer verir.
private var receiptCounter = 0

/**
 * Her fişe benzersiz bir kimlik üretir (ör. "FIS-00001").
 * Kimlik fişe bir kez atanır ve Receipt.id'de saklanır; bu yüzden Excel, PDF ve
 * uygulama içindeki gösterim hep aynı ID'yi kullanır.
 */
fun nextReceiptId(): String {
    receiptCounter += 1
    return "FIS-" + receiptCounter.toString().padStart(5, '0')
}
