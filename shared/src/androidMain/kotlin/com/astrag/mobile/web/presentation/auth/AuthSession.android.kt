package com.astrag.mobile.web.presentation.auth

import com.google.firebase.auth.FirebaseAuth

actual fun signOutFromFirebase() {
    FirebaseAuth.getInstance().signOut()
}

actual fun signedInAuthEmail(): String? =
    FirebaseAuth.getInstance().currentUser?.email?.lowercase()
