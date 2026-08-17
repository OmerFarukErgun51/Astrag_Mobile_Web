package com.astrag.mobile.web.presentation.leaves

import com.astrag.mobile.web.presentation.dashboard.components.nowMillis

private const val LEAVE_ID_PREFIX = "IZN-"

/**
 * Yalnız ÇEVRİMDIŞI düşen durumda kullanılan yedek kimlik üretici (ör. LeavesRepository
 * getNextLeaveId'deki atomik Firestore transaction ağ olmadan çalışamaz).
 *
 * ÖNCEKİ YÖNTEM (nextLeaveId(existing)) o an istemcide yüklü olan izin listesindeki en büyük
 * numaraya +1 yapıyordu — ama o liste her zaman TEK BİR ŞANTİYENİN verisiydi (bkz.
 * LeavesRepository.observeLeaves), bu yüzden farklı şantiyelerde (hatta aynı anda iki farklı
 * cihazda) üretilen izin talepleri aynı "sıradaki" numarayı hesaplayıp ÇAKIŞABİLİYORDU — tıpkı
 * fiş kimliklerinde yaşanan ve ReceiptId.kt'de aynı şekilde düzeltilen sorun gibi. Artık kimlik,
 * hangi şantiyeye ait olduğuna VEYA o an hangi izinlerin yüklü olduğuna hiç bakmadan; üretim
 * anının kesin zaman damgası + kısa rastgele bir ek ile üretilir.
 */
fun newLeaveId(): String {
    val suffixChars = ('A'..'Z') + ('0'..'9')
    val suffix = (1..4).map { suffixChars.random() }.joinToString("")
    return "$LEAVE_ID_PREFIX${nowMillis()}-$suffix"
}
