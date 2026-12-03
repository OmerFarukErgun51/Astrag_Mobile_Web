package com.astrag.mobile.web.notifications

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.astrag.mobile.web.data.PushDeviceManager
import com.astrag.mobile.web.domain.PhoneNotificationDelivery
import com.astrag.mobile.web.domain.phoneNotificationDelivery
import com.google.firebase.auth.FirebaseAuth
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** The OS owns this short job even if no Activity is open. Account checks are repeated before display. */
class PhoneNotificationWorker(context: Context, parameters: WorkerParameters) : Worker(context, parameters) {
    override fun doWork(): Result {
        val data = inputData.keyValueMap.mapNotNull { (key, value) -> (value as? String)?.let { key to it } }.toMap()
        val auth = FirebaseAuth.getInstance()
        if (PushDeviceManager.activeEmail(applicationContext).isBlank()) return Result.success()
        if (auth.currentUser == null) {
            val ready = CountDownLatch(1)
            val listener = FirebaseAuth.AuthStateListener { ready.countDown() }
            auth.addAuthStateListener(listener)
            try {
                ready.await(3, TimeUnit.SECONDS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return Result.retry()
            } finally {
                auth.removeAuthStateListener(listener)
            }
        }
        return when (phoneNotificationDelivery(data, PushDeviceManager.activeEmail(applicationContext),
            auth.currentUser?.email, System.currentTimeMillis(), runAttemptCount)) {
            PhoneNotificationDelivery.SHOW -> {
                AstragNotificationHelper.showNotification(applicationContext, data)
                Result.success()
            }
            PhoneNotificationDelivery.WAIT_FOR_AUTH -> Result.retry()
            PhoneNotificationDelivery.DROP -> Result.success()
        }
    }
}
