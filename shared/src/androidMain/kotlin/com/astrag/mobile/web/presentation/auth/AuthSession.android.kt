package com.astrag.mobile.web.presentation.auth

import com.google.firebase.auth.FirebaseAuth

actual fun signOutFromFirebase() {
    FirebaseAuth.getInstance().signOut()
}

actual fun signedInAuthEmail(): String? =
    FirebaseAuth.getInstance().currentUser?.email?.lowercase()

/** Hesap değiştirmeden önce alınan eski oturum token'ı; taşıma çağrısı bir kez tüketir. */
internal object AccountSwitchSession {
    @Volatile private var oldIdToken: String? = null

    fun store(token: String?) { oldIdToken = token }

    fun take(): String? = oldIdToken.also { oldIdToken = null }
}

actual fun prepareAccountSwitch(onReady: () -> Unit) {
    val user = FirebaseAuth.getInstance().currentUser
    if (user == null) {
        AccountSwitchSession.store(null)
        onReady()
        return
    }
    user.getIdToken(true).addOnCompleteListener { task ->
        AccountSwitchSession.store(if (task.isSuccessful) task.result?.token else null)
        onReady()
    }
}
