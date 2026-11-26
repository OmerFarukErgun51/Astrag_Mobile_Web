package com.astrag.mobile.web.notifications

import com.astrag.mobile.web.data.PushDeviceManager
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class AstragFirebaseMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        PushDeviceManager.onTokenChanged(applicationContext, token)
    }
    override fun onMessageReceived(message: RemoteMessage) {
        // Data-only delivery verifies the active account even with the UI closed.
        AstragNotificationHelper.showNotification(applicationContext, message.data)
    }
}
