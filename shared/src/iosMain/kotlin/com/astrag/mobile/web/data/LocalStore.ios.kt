package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.domain.model.ActivityEvent
import com.astrag.mobile.web.domain.model.LeaveRequest
import com.astrag.mobile.web.domain.model.Receipt

@Composable
actual fun rememberLocalStore(): LocalStore = remember { IosLocalStore }

private object IosLocalStore : LocalStore {
    private var receipts = mutableListOf<Receipt>()
    private var leaves = mutableListOf<LeaveRequest>()
    private var activities = mutableListOf<ActivityEvent>()
    private var darkTheme = true
    private val deletedNotifications = mutableMapOf<String, Set<String>>()
    private val readNotifications = mutableMapOf<String, Set<String>>()
    private val readTaskMessages = mutableMapOf<String, Long>()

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

    override fun loadDarkTheme(): Boolean = darkTheme
    override fun saveDarkTheme(dark: Boolean) {
        darkTheme = dark
    }

    override fun loadDeletedNotifications(email: String): Set<String> = deletedNotifications[email.lowercase()] ?: emptySet()
    override fun saveDeletedNotifications(email: String, ids: Set<String>) {
        deletedNotifications[email.lowercase()] = ids
    }

    override fun loadReadNotifications(email: String): Set<String> = readNotifications[email.lowercase()] ?: emptySet()
    override fun saveReadNotifications(email: String, ids: Set<String>) {
        readNotifications[email.lowercase()] = ids
    }

    override fun loadTaskMessageReadAt(email: String, taskId: String): Long = readTaskMessages["${email.lowercase()}_$taskId"] ?: 0L
    override fun saveTaskMessageReadAt(email: String, taskId: String, timestamp: Long) {
        readTaskMessages["${email.lowercase()}_$taskId"] = timestamp
    }

    override fun clearAll() {
        receipts.clear()
        leaves.clear()
        activities.clear()
    }
}
