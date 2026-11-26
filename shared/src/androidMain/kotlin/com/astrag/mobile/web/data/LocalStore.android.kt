package com.astrag.mobile.web.data

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.astrag.mobile.web.domain.model.ActivityEvent
import com.astrag.mobile.web.domain.model.LeaveRequest
import com.astrag.mobile.web.domain.model.Receipt
import org.json.JSONArray
import org.json.JSONObject

private const val PREFS = "astrag_local_store"
private const val KEY_RECEIPTS = "receipts"
private const val KEY_LEAVES = "leaves"
private const val KEY_ACTIVITY = "activity"
private const val KEY_DARK_THEME = "dark_theme"

@Composable
actual fun rememberLocalStore(): LocalStore {
    val context = LocalContext.current.applicationContext
    return remember { AndroidLocalStore(context) }
}

/** SharedPreferences + org.json ile JSON serileştiren yerel depo. org.json alan kaçışını (tırnak, virgül) kendi halleder. */
private class AndroidLocalStore(context: Context) : LocalStore {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    override fun loadReceipts(): List<Receipt> {
        val raw = prefs.getString(KEY_RECEIPTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Receipt(
                    id = o.optString("id"),
                    category = o.optString("category"),
                    date = o.optString("date"),
                    amount = o.optDouble("amount", 0.0),
                    uploadedBy = o.optString("uploadedBy"),
                    uploaderEmail = o.optString("uploaderEmail"), uploaderRole = o.optString("uploaderRole"),
                    employeeId = o.optString("employeeId"), employeeName = o.optString("employeeName"),
                    paid = o.optBoolean("paid"), createdAt = o.optLong("createdAt"),
                    vendor = o.optString("vendor"),
                    photoPath = o.optString("photoPath")
                )
            }
        }.getOrDefault(emptyList())
    }

    override fun saveReceipts(list: List<Receipt>) {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("category", r.category)
                put("date", r.date)
                put("amount", r.amount)
                put("uploadedBy", r.uploadedBy)
                put("uploaderEmail", r.uploaderEmail); put("uploaderRole", r.uploaderRole)
                put("employeeId", r.employeeId); put("employeeName", r.employeeName)
                put("paid", r.paid); put("createdAt", r.createdAt)
                put("vendor", r.vendor)
                put("photoPath", r.photoPath)
            })
        }
        prefs.edit().putString(KEY_RECEIPTS, arr.toString()).apply()
    }

    override fun loadLeaves(): List<LeaveRequest> {
        val raw = prefs.getString(KEY_LEAVES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                LeaveRequest(
                    id = o.optString("id"),
                    workerName = o.optString("workerName"),
                    workerEmail = o.optString("workerEmail"),
                    employeeId = o.optString("employeeId"), recordedByEmail = o.optString("recordedByEmail"), recordedByName = o.optString("recordedByName"),
                    createdAt = o.optLong("createdAt"), decidedAt = o.optLong("decidedAt"),
                    role = o.optString("role"),
                    startDate = o.optString("startDate"),
                    endDate = o.optString("endDate"),
                    reason = o.optString("reason"),
                    status = o.optString("status"),
                    leaveType = o.optString("leaveType", "Yıllık İzin"),
                    totalDays = o.optInt("totalDays", 1),
                    rejectionReason = o.optString("rejectionReason"),
                    decidedBy = o.optString("decidedBy"),
                    decidedByEmail = o.optString("decidedByEmail"),
                    decidedByRole = o.optString("decidedByRole")
                )
            }
        }.getOrDefault(emptyList())
    }

    override fun saveLeaves(list: List<LeaveRequest>) {
        val arr = JSONArray()
        list.forEach { l ->
            arr.put(JSONObject().apply {
                put("id", l.id)
                put("workerName", l.workerName)
                put("workerEmail", l.workerEmail)
                put("employeeId", l.employeeId); put("recordedByEmail", l.recordedByEmail); put("recordedByName", l.recordedByName)
                put("createdAt", l.createdAt); put("decidedAt", l.decidedAt)
                put("role", l.role)
                put("startDate", l.startDate)
                put("endDate", l.endDate)
                put("reason", l.reason)
                put("status", l.status)
                put("leaveType", l.leaveType)
                put("totalDays", l.totalDays)
                put("rejectionReason", l.rejectionReason)
                put("decidedBy", l.decidedBy)
                put("decidedByEmail", l.decidedByEmail)
                put("decidedByRole", l.decidedByRole)
            })
        }
        prefs.edit().putString(KEY_LEAVES, arr.toString()).apply()
    }

    override fun loadActivity(): List<ActivityEvent> {
        val raw = prefs.getString(KEY_ACTIVITY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ActivityEvent(
                    id = o.optString("id"),
                    kind = o.optString("kind"),
                    message = o.optString("message"),
                    timeMillis = o.optLong("timeMillis", 0L),
                    actorEmail = o.optString("actorEmail"),
                    dayKey = o.optString("dayKey")
                )
            }
        }.getOrDefault(emptyList())
    }

    override fun saveActivity(list: List<ActivityEvent>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("kind", e.kind)
                put("message", e.message)
                put("timeMillis", e.timeMillis)
                put("actorEmail", e.actorEmail)
                put("dayKey", e.dayKey)
            })
        }
        prefs.edit().putString(KEY_ACTIVITY, arr.toString()).apply()
    }

    override fun loadDarkTheme(): Boolean = prefs.getBoolean(KEY_DARK_THEME, true)

    override fun saveDarkTheme(dark: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_THEME, dark).apply()
    }

    override fun loadDeletedNotifications(email: String): Set<String> {
        return prefs.getStringSet("deleted_${email.lowercase()}", null)?.toSet() ?: emptySet()
    }

    override fun saveDeletedNotifications(email: String, ids: Set<String>) {
        prefs.edit().putStringSet("deleted_${email.lowercase()}", ids).apply()
    }

    override fun loadReadNotifications(email: String): Set<String> {
        return prefs.getStringSet("read_${email.lowercase()}", null)?.toSet() ?: emptySet()
    }

    override fun saveReadNotifications(email: String, ids: Set<String>) {
        prefs.edit().putStringSet("read_${email.lowercase()}", ids).apply()
    }

    override fun loadTaskMessageReadAt(email: String, taskId: String): Long {
        return prefs.getLong("taskmsgread_${email.lowercase()}_$taskId", 0L)
    }

    override fun saveTaskMessageReadAt(email: String, taskId: String, timestamp: Long) {
        prefs.edit().putLong("taskmsgread_${email.lowercase()}_$taskId", timestamp).apply()
    }

    override fun loadCalendarNotes(email: String): Map<String, String> {
        val raw = prefs.getString("calnotes_${email.lowercase()}", null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            obj.keys().asSequence().associateWith { obj.getString(it) }
        }.getOrDefault(emptyMap())
    }

    override fun saveCalendarNotes(email: String, notes: Map<String, String>) {
        val obj = JSONObject()
        notes.forEach { (dateKey, note) -> obj.put(dateKey, note) }
        prefs.edit().putString("calnotes_${email.lowercase()}", obj.toString()).apply()
    }

    override fun clearAll() {
        // Tema tercihi test verisi değildir; temizlemede korunur.
        prefs.edit().remove(KEY_RECEIPTS).remove(KEY_LEAVES).remove(KEY_ACTIVITY).apply()
    }
}
