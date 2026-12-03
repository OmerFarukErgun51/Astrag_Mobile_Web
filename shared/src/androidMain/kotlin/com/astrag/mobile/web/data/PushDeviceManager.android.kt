package com.astrag.mobile.web.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import java.util.UUID

/** Private per-installation binding; tokens never go into globally readable profiles. */
object PushDeviceManager {
    private const val PREFS = "astrag_push_device"
    private var authListener: FirebaseAuth.AuthStateListener? = null
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    @Synchronized
    fun initialize(context: Context) {
        if (authListener != null) return
        val app = context.applicationContext
        val listener = FirebaseAuth.AuthStateListener { auth ->
            val bound = activeEmail(app)
            if (bound.isNotBlank() && bound.equals(auth.currentUser?.email, true)) refresh(app)
        }
        authListener = listener
        FirebaseAuth.getInstance().addAuthStateListener(listener)
    }
    fun activeEmail(context: Context): String = prefs(context).getString("email", "").orEmpty()
    fun bind(context: Context, email: String, onUnbound: () -> Unit = {}) {
        val app = context.applicationContext
        val normalized = email.trim().lowercase()
        val previous = activeEmail(app)
        prefs(app).edit().putString("email", normalized).apply()
        if (previous != normalized) NotificationManagerCompat.from(app).cancelAll()
        if (normalized.isBlank()) {
            val installation = prefs(app).getString("installation", null)
            val authUid = FirebaseAuth.getInstance().currentUser?.uid
            if (installation != null && authUid != null) {
                val db = FirebaseFirestore.getInstance()
                val device = db.collection("PushCihazlari").document(installation)
                db.runTransaction { tx ->
                    val row = tx.get(device)
                    if (row.getString("email") == previous && row.getString("uid") == authUid) tx.delete(device)
                }
                    .addOnFailureListener { Log.w("Push", "Device unregistration will be retried") }
                    .addOnCompleteListener { onUnbound() }
            } else {
                onUnbound()
            }
            return
        }
        refresh(app)
    }
    fun refresh(context: Context) {
        val app = context.applicationContext
        val email = activeEmail(app)
        val auth = FirebaseAuth.getInstance().currentUser ?: return
        if (email.isBlank() || !email.equals(auth.email, true)) return
        FirebaseMessaging.getInstance().token.addOnSuccessListener { token -> register(app, email, auth.uid, token) }
            .addOnFailureListener { Log.w("Push", "Device token is not available") }
    }
    fun onTokenChanged(context: Context, token: String) {
        val auth = FirebaseAuth.getInstance().currentUser ?: return
        val email = activeEmail(context)
        if (email.isNotBlank() && email.equals(auth.email, true)) register(context, email, auth.uid, token)
    }
    private fun register(context: Context, email: String, uid: String, token: String) {
        if (token.isBlank() || activeEmail(context) != email || FirebaseAuth.getInstance().currentUser?.uid != uid) return
        val settings = prefs(context)
        val installation = settings.getString("installation", null) ?: UUID.randomUUID().toString().also {
            settings.edit().putString("installation", it).apply()
        }
        val permitted = (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
            && NotificationManagerCompat.from(context).areNotificationsEnabled()
        FirebaseFirestore.getInstance().collection("PushCihazlari").document(installation).set(mapOf(
            "email" to email, "uid" to uid, "token" to token, "enabled" to permitted,
            "platform" to "android", "updatedAt" to FieldValue.serverTimestamp()
        )).addOnFailureListener { Log.w("Push", "Device registration failed; will retry on resume") }
    }
}
