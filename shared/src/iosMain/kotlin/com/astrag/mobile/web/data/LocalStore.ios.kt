package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.domain.model.ActivityEvent
import com.astrag.mobile.web.domain.model.LeaveRequest
import com.astrag.mobile.web.domain.model.Receipt
import platform.Foundation.NSUserDefaults

@Composable
actual fun rememberLocalStore(): LocalStore = remember { IosLocalStore }

private object IosLocalStore : LocalStore {
    private val defaults = NSUserDefaults.standardUserDefaults
    
    private var receipts = mutableListOf<Receipt>()
    private var leaves = mutableListOf<LeaveRequest>()
    private var activities = mutableListOf<ActivityEvent>()

    override fun loadReceipts(): List<Receipt> = receipts
    override fun saveReceipts(list: List<Receipt>) {
        receipts = list.toMutableList()
    }

    override fun loadLeaves(): List<LeaveRequest> = leaves
    override fun saveLeaves(list: List<LeaveRequest>) {
        leaves = list.toMutableList()
    }

    override fun loadActivity(): List<ActivityEvent> = activities
    override fun saveActivity(list: List<ActivityEvent>) {
        activities = list.toMutableList()
    }

    override fun loadDarkTheme(): Boolean {
        val key = "dark_theme"
        return if (defaults.objectForKey(key) == null) {
            true
        } else {
            defaults.boolForKey(key)
        }
    }

    override fun saveDarkTheme(dark: Boolean) {
        defaults.setBool(dark, "dark_theme")
        defaults.synchronize()
    }

    override fun loadDeletedNotifications(email: String): Set<String> {
        val raw = defaults.stringForKey("deleted_${email.lowercase()}") ?: ""
        return raw.split(",").filter { it.isNotEmpty() }.toSet()
    }

    override fun saveDeletedNotifications(email: String, ids: Set<String>) {
        defaults.setObject(ids.joinToString(","), "deleted_${email.lowercase()}")
        defaults.synchronize()
    }

    override fun loadReadNotifications(email: String): Set<String> {
        val raw = defaults.stringForKey("read_${email.lowercase()}") ?: ""
        return raw.split(",").filter { it.isNotEmpty() }.toSet()
    }

    override fun saveReadNotifications(email: String, ids: Set<String>) {
        defaults.setObject(ids.joinToString(","), "read_${email.lowercase()}")
        defaults.synchronize()
    }

    override fun loadTaskMessageReadAt(email: String, taskId: String): Long {
        val raw = defaults.stringForKey("taskmsgread_${email.lowercase()}_$taskId")
        return raw?.toLongOrNull() ?: 0L
    }

    override fun saveTaskMessageReadAt(email: String, taskId: String, timestamp: Long) {
        defaults.setObject(timestamp.toString(), "taskmsgread_${email.lowercase()}_$taskId")
        defaults.synchronize()
    }

    override fun loadCalendarNotes(email: String): Map<String, String> {
        val keysRaw = defaults.stringForKey("calnotes_keys_${email.lowercase()}") ?: ""
        val keys = keysRaw.split(",").filter { it.isNotEmpty() }
        val map = mutableMapOf<String, String>()
        for (key in keys) {
            val note = defaults.stringForKey("calnote_${email.lowercase()}_$key")
            if (note != null) {
                map[key] = note
            }
        }
        return map
    }

    override fun saveCalendarNotes(email: String, notes: Map<String, String>) {
        val keys = notes.keys.joinToString(",")
        defaults.setObject(keys, "calnotes_keys_${email.lowercase()}")
        notes.forEach { (dateKey, note) ->
            defaults.setObject(note, "calnote_${email.lowercase()}_$dateKey")
        }
        defaults.synchronize()
    }

    override fun clearAll() {
        receipts.clear()
        leaves.clear()
        activities.clear()
    }
}
