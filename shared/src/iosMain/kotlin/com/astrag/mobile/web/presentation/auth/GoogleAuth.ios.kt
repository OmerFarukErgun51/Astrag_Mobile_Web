package com.astrag.mobile.web.presentation.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

object IosAuthRegistry {
    var signIn: ((onResult: (AuthUser?, String?) -> Unit) -> Unit)? = null
    var signOut: (() -> Unit)? = null
    var currentEmail: (() -> String?)? = null
    // Hesap değiştirmeden önce açık oturumun ID token'ını saklar (sunucu taşıması için), sonra devam eder.
    var prepareSwitch: ((onReady: () -> Unit) -> Unit)? = null
}

@Composable
actual fun rememberGoogleAuthClient(
    onResult: (AuthUser?, String?) -> Unit
): GoogleAuthClient = remember {
    GoogleAuthClient(
        signIn = {
            val customSignIn = IosAuthRegistry.signIn
            if (customSignIn != null) {
                customSignIn(onResult)
            } else {
                // Fallback to mock
                onResult(AuthUser("mock_uid", "test@astrag.com", "Test Kullanıcı"), null)
            }
        }
    )
}
