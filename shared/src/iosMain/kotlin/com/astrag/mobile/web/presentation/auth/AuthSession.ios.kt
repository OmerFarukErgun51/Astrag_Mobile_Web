package com.astrag.mobile.web.presentation.auth

// Swift tarafı (FirebaseRepositories.initialize) IosAuthRegistry.signOut / currentEmail
// kancalarını FirebaseAuth ile doldurur; doldurulmamışsa oturum yok sayılır.
actual fun signOutFromFirebase() {
    IosAuthRegistry.signOut?.invoke()
}

actual fun signedInAuthEmail(): String? =
    IosAuthRegistry.currentEmail?.invoke()?.lowercase()?.ifBlank { null }

actual fun prepareAccountSwitch(onReady: () -> Unit) {
    val hook = IosAuthRegistry.prepareSwitch
    if (hook == null) onReady() else hook(onReady)
}
