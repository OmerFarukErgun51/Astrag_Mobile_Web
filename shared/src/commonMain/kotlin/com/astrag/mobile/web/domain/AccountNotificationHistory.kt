package com.astrag.mobile.web.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NotificationHistoryState(val readIds: Set<String>, val deletedIds: Set<String>)

/** Load before displaying the account's panel; callbacks retain their original account. */
class AccountNotificationHistory(
    email: String,
    private val loadRead: (String) -> Set<String>,
    private val loadDeleted: (String) -> Set<String>,
    private val saveRead: (String, Set<String>) -> Unit,
    private val saveDeleted: (String, Set<String>) -> Unit
) {
    private val account = email.trim().lowercase()
    private val mutableState = MutableStateFlow(NotificationHistoryState(
        if (account.isBlank()) emptySet() else loadRead(account),
        if (account.isBlank()) emptySet() else loadDeleted(account)
    ))
    val state = mutableState.asStateFlow()

    fun markRead(ids: Set<String>) {
        if (account.isBlank() || ids.isEmpty()) return
        val merged = loadRead(account) + mutableState.value.readIds + ids
        if (merged == mutableState.value.readIds) return
        saveRead(account, merged)
        mutableState.value = mutableState.value.copy(readIds = merged)
    }

    fun delete(ids: Set<String>) {
        if (account.isBlank() || ids.isEmpty()) return
        val merged = loadDeleted(account) + mutableState.value.deletedIds + ids
        if (merged == mutableState.value.deletedIds) return
        saveDeleted(account, merged)
        mutableState.value = mutableState.value.copy(deletedIds = merged)
    }
}
