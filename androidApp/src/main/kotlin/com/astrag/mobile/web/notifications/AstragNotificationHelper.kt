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
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
            val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(occurredAt))
            val label = when (kind) {
                "task_message" -> "Görev mesajı"
                "task_blocked" -> "Görevde sorun"
                "task_urgent" -> "Acil görev"
                "task_completed" -> "Görev tamamlandı"
                "task_resolved" -> "Sorun çözüldü"
                else -> if (kind.startsWith("leave_")) "İzin bildirimi" else "Görev bildirimi"
            }
            val builder = NotificationCompat.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_stat_astrag)
                .setContentTitle(data["title"] ?: "AstraG")
                .setContentText(data["body"] ?: "Yeni bir güncelleme var.")
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setCustomContentView(notificationView(context, R.layout.notification_compact, kind, data, label, time))
                .setCustomBigContentView(notificationView(context, R.layout.notification_expanded, kind, data, label, time))
                .setCustomHeadsUpContentView(notificationView(context, R.layout.notification_compact, kind, data, label, time))
                .setSubText("$label · $time").setWhen(occurredAt).setShowWhen(true)
                .setColor(when {
                    channel == URGENT_CHANNEL -> Color.rgb(198, 40, 40)
                    kind in setOf("task_resolved", "task_completed") -> Color.rgb(27, 94, 32)
                    else -> Color.rgb(25, 118, 210)
                })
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

    private fun notificationView(context: Context, layout: Int, kind: String, data: Map<String, String>, label: String, time: String): RemoteViews {
        val problem = kind in setOf("task_blocked", "task_urgent") || data["urgent"] == "true"
        val success = kind in setOf("task_resolved", "task_completed")
        val background = when {
            problem -> R.drawable.notification_background_problem
            success -> R.drawable.notification_background_success
            else -> R.drawable.notification_background_normal
        }
        val textColor = if (problem || success) Color.WHITE else Color.rgb(23, 32, 42)
        return RemoteViews(context.packageName, layout).apply {
            setInt(R.id.notification_card, "setBackgroundResource", background)
            setTextViewText(R.id.notification_title, data["title"] ?: "AstraG")
            setTextViewText(R.id.notification_body, data["body"] ?: "Yeni bir güncelleme var.")
            setTextColor(R.id.notification_title, textColor)
            setTextColor(R.id.notification_body, textColor)
            if (layout == R.layout.notification_expanded) {
                setTextViewText(R.id.notification_meta, "$label · $time")
                setTextColor(R.id.notification_meta, if (problem || success) Color.WHITE else Color.rgb(84, 97, 109))
            }
        }
    }
}
