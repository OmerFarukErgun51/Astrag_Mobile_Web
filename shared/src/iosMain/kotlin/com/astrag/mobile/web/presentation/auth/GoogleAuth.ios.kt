package com.astrag.mobile.web.presentation.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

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
): GoogleAuthClient {
    val currentOnResult = rememberUpdatedState(onResult)
    return remember {
        GoogleAuthClient(
            signIn = {
                val customSignIn = IosAuthRegistry.signIn
                if (customSignIn != null) {
                    customSignIn { user, error -> currentOnResult.value(user, error) }
                } else {
                    currentOnResult.value(null, "Google giriş bağlantısı hazır değil.")
                }
            }
        )
    }
}
