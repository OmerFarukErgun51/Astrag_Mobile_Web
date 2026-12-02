package com.astrag.mobile.web.presentation.auth

/** Firebase oturumunu kapatır. "Çıkış yap" yalnız ekranı sıfırlamakla kalmasın diye çağrılır. */
expect fun signOutFromFirebase()

/** Firebase'de şu an oturum açık olan hesabın e-postası (küçük harf); oturum yoksa null. */
expect fun signedInAuthEmail(): String?
