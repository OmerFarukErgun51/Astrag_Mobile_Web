package com.astrag.mobile.web.presentation.auth

/** Firebase oturumunu kapatır. "Çıkış yap" yalnız ekranı sıfırlamakla kalmasın diye çağrılır. */
expect fun signOutFromFirebase()

/** Firebase'de şu an oturum açık olan hesabın e-postası (küçük harf); oturum yoksa null. */
expect fun signedInAuthEmail(): String?

/**
 * Hesap değiştirmeden hemen ÖNCE çağrılır: o an açık oturumun kimlik kanıtını saklar, sonra
 * [onReady] ile yeni hesabın seçimine geçilir. Sunucudaki hesap taşıma işlemi iki hesabın da
 * sahibi olunduğunu bu kanıtla doğrular.
 */
expect fun prepareAccountSwitch(onReady: () -> Unit)
