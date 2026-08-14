package com.astrag.mobile.web.presentation.receipts

import com.astrag.mobile.web.presentation.dashboard.components.nowMillis

private const val RECEIPT_ID_PREFIX = "FIS-"

/**
 * Benzersiz bir fiş kimliği üretir (ör. "FIS-1786712867243-K9X2").
 *
 * ÖNCEKİ YÖNTEM (nextReceiptId(existing)) o an istemcide YÜKLÜ olan fiş listesindeki en büyük
 * numaraya +1 yapıyordu — ama o liste her zaman TEK BİR AYIN verisiydi (bkz. observeReceiptsForMonth),
 * bu yüzden farklı aylarda (hatta aynı anda iki farklı cihazda) yüklenen fişler aynı "sıradaki"
 * numarayı hesaplayıp ÇAKIŞABİLİYORDU. Artık kimlik, hangi ay/kategoriye ait olduğuna VEYA o an
 * hangi fişlerin yüklü olduğuna hiç bakmadan; yükleme anının kesin zaman damgası + kısa rastgele
 * bir ek ile üretilir — kategoriden tamamen bağımsız, gerçek anlamda benzersiz ve okunduğunda
 * ne zaman yüklendiği belli olan bir kimliktir.
 */
fun newReceiptId(): String {
    val suffixChars = ('A'..'Z') + ('0'..'9')
    val suffix = (1..4).map { suffixChars.random() }.joinToString("")
    return "$RECEIPT_ID_PREFIX${nowMillis()}-$suffix"
}
