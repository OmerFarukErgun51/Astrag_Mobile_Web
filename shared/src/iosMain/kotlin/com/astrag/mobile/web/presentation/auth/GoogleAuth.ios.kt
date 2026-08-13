package com.astrag.mobile.web.presentation.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@Composable
actual fun rememberGoogleAuthClient(
    onResult: (AuthUser?, String?) -> Unit
): GoogleAuthClient = remember {
    GoogleAuthClient(
        signIn = {
            onResult(AuthUser("mock_uid", "test@astrag.com", "Test Kullanıcı"), null)
        }
    )
}
