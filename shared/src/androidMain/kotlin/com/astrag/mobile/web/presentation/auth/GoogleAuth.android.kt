package com.astrag.mobile.web.presentation.auth

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider

// google-services.json içindeki web client (client_type 3) ile aynı değer; gizli değildir.
private const val WEB_CLIENT_ID =
    "364606190020-gstb01kd205ovr645re94a8krfo8m0td.apps.googleusercontent.com"

@Composable
actual fun rememberGoogleAuthClient(
    onResult: (AuthUser?, String?) -> Unit
): GoogleAuthClient {
    val context = LocalContext.current

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        try {
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            val account = task.getResult(ApiException::class.java)
            val idToken = account.idToken
            if (idToken == null) {
                onResult(null, "Google kimlik doğrulaması başarısız (token alınamadı).")
                return@rememberLauncherForActivityResult
            }
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            FirebaseAuth.getInstance().signInWithCredential(credential)
                .addOnSuccessListener { authResult ->
                    val u = authResult.user
                    if (u == null) {
                        onResult(null, "Firebase kullanıcı bilgisi alınamadı.")
                    } else {
                        onResult(
                            AuthUser(
                                uid = u.uid,
                                email = u.email ?: account.email ?: "",
                                displayName = u.displayName ?: account.displayName ?: ""
                            ),
                            null
                        )
                    }
                }
                .addOnFailureListener { e ->
                    onResult(null, "Firebase girişi başarısız: ${e.message}")
                }
        } catch (e: ApiException) {
            val msg = when (e.statusCode) {
                12501 -> "Giriş iptal edildi."
                7 -> "Ağ hatası. İnternet bağlantını kontrol et."
                10 -> "Yapılandırma hatası (SHA-1 / Client ID). Kod: 10"
                else -> "Google giriş hatası. Kod: ${e.statusCode}"
            }
            onResult(null, msg)
        } catch (e: Exception) {
            onResult(null, "Beklenmeyen hata: ${e.message}")
        }
    }

    return remember {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(WEB_CLIENT_ID)
            .requestEmail()
            .build()
        val signInClient = GoogleSignIn.getClient(context, gso)
        GoogleAuthClient(
            signIn = {
                // Önce çıkış yap ki her girişte hesap seçtirsin (hesap değiştirilebilsin).
                signInClient.signOut().addOnCompleteListener {
                    launcher.launch(signInClient.signInIntent)
                }
            }
        )
    }
}
