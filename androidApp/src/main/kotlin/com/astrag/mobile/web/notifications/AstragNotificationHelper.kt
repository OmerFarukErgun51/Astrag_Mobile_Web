package com.astrag.mobile.web.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.graphics.Color
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.astrag.mobile.web.MainActivity
import com.astrag.mobile.web.R
import com.astrag.mobile.web.data.PushDeviceManager
import com.astrag.mobile.web.domain.phoneNotificationTarget
import com.google.firebase.auth.FirebaseAuth

object AstragNotificationHelper {
    private const val LEAVE_CHANNEL = "astrag_leaves"
    private const val TASK_CHANNEL = "astrag_tasks"
    private const val URGENT_CHANNEL = "astrag_urgent_tasks"

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(NotificationManager::class.java)
            listOf(
                Triple(LEAVE_CHANNEL, "İzin Bildirimleri", "İzin talepleri ve kararları"),
                Triple(TASK_CHANNEL, "Görev Bildirimleri", "Görev atamaları, durumlar ve görev mesajları"),
                Triple(URGENT_CHANNEL, "Acil Görev ve Sorunlar", "Acil görevler ve bildirilen görev sorunları")
            ).forEach { (id, name, descriptionText) ->
                manager.createNotificationChannel(NotificationChannel(id, name, NotificationManager.IMPORTANCE_HIGH).apply {
                    description = descriptionText
                    enableVibration(true)
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
                })
            }
        }
    }

    fun showNotification(context: Context, data: Map<String, String>) {
        val target = phoneNotificationTarget(data, PushDeviceManager.activeEmail(context), FirebaseAuth.getInstance().currentUser?.email) ?: return
        val kind = target.kind
        val eventId = target.eventId
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        val prefs = context.getSharedPreferences("astrag_push_seen", Context.MODE_PRIVATE)
        synchronized(this) {
            val seen = prefs.getString("ids", "").orEmpty().split(',').filter { it.isNotBlank() }
            if (eventId in seen) return
            createNotificationChannel(context)
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("astragPush", true)
                data.forEach { (key, value) -> putExtra(key, value) }
                this.data = android.net.Uri.parse("astrag://push/$eventId")
            }
            val pending = PendingIntent.getActivity(context, eventId.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val channel = if (kind in setOf("task_urgent", "task_blocked") || data["urgent"] == "true") URGENT_CHANNEL
                else if (kind.startsWith("leave_")) LEAVE_CHANNEL else TASK_CHANNEL
            val occurredAt = data["sentAt"]?.toLongOrNull()?.takeIf { it > 0L } ?: System.currentTimeMillis()
            val label = when (kind) {
                "task_message" -> "Görev mesajı"
                "task_blocked" -> "Görevde sorun"
                "task_urgent" -> "Acil görev"
                "task_completed" -> "Görev tamamlandı"
                "task_resolved" -> "Sorun çözüldü"
                else -> if (kind.startsWith("leave_")) "İzin bildirimi" else "Görev bildirimi"
            }
            val emphasisColor = when (kind) {
                "task_blocked", "task_urgent" -> Color.rgb(183, 28, 28)
                "task_resolved", "task_completed" -> Color.rgb(27, 94, 32)
                else -> null
            }
            val title = emphasizedText(data["title"] ?: "AstraG", emphasisColor)
            val body = emphasizedText(data["body"] ?: "Yeni bir güncelleme var.", emphasisColor)
            val builder = NotificationCompat.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_stat_astrag)
                .setColor(Color.rgb(255, 27, 2))
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setSubText(label).setWhen(occurredAt).setShowWhen(true)
                .setAutoCancel(true).setOnlyAlertOnce(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setCategory(when (kind) {
                    "task_message" -> NotificationCompat.CATEGORY_MESSAGE
                    "task_blocked" -> NotificationCompat.CATEGORY_ERROR
                    else -> NotificationCompat.CATEGORY_EVENT
                })
                .setPriority(NotificationCompat.PRIORITY_HIGH).setContentIntent(pending)
            try {
                NotificationManagerCompat.from(context).notify(eventId, eventId.hashCode(), builder.build())
                prefs.edit().putString("ids", (seen.takeLast(199) + eventId).joinToString(",")).apply()
            } catch (_: SecurityException) { /* Permission may change between check and notify. */ }
        }
    }

    private fun emphasizedText(text: String, color: Int?): CharSequence {
        if (color == null) return text
        return SpannableString(text).apply {
            setSpan(ForegroundColorSpan(color), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
}
