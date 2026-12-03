package com.astrag.mobile.web.notifications

import com.astrag.mobile.web.data.PushDeviceManager
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.google.firebase.auth.FirebaseAuth
import com.astrag.mobile.web.domain.PhoneNotificationDelivery
import com.astrag.mobile.web.domain.phoneNotificationDelivery
import androidx.work.*
import java.util.concurrent.TimeUnit

class AstragFirebaseMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        PushDeviceManager.onTokenChanged(applicationContext, token)
    }
    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        when (phoneNotificationDelivery(data, PushDeviceManager.activeEmail(applicationContext),
            FirebaseAuth.getInstance().currentUser?.email, System.currentTimeMillis())) {
            PhoneNotificationDelivery.SHOW -> AstragNotificationHelper.showNotification(applicationContext, data)
            PhoneNotificationDelivery.WAIT_FOR_AUTH -> {
                val request = OneTimeWorkRequestBuilder<PhoneNotificationWorker>()
                    .setInputData(Data.Builder().apply { data.forEach { (key, value) -> putString(key, value) } }.build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .build()
                WorkManager.getInstance(applicationContext).enqueueUniqueWork("astrag_push_${data["eventId"]}", ExistingWorkPolicy.KEEP, request)
            }
            PhoneNotificationDelivery.DROP -> Unit
        }
    }
}
