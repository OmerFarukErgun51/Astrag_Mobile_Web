package com.astrag.mobile.web.presentation.auth

import androidx.compose.runtime.Composable

/** Google ile giriş sonucu Firebase Auth'tan dönen kullanıcı kimliği. */
data class AuthUser(
    val uid: String,
    val email: String,
    val displayName: String
)

/** Google giriş akışını tetikleyen istemci. */
class GoogleAuthClient(
    val signIn: () -> Unit
)

/**
 * Google ile giriş (Firebase Auth üzerinden).
 * Başarılıysa onResult(AuthUser, null); hata/iptalde onResult(null, "mesaj").
 */
@Composable
expect fun rememberGoogleAuthClient(
    onResult: (AuthUser?, String?) -> Unit
): GoogleAuthClient
