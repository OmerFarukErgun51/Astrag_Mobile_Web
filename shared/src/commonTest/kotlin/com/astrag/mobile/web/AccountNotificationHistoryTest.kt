package com.astrag.mobile.web

import com.astrag.mobile.web.domain.AccountNotificationHistory
import kotlin.test.*

class AccountNotificationHistoryTest {
    private val reads = mutableMapOf<String, Set<String>>()
    private val deletes = mutableMapOf<String, Set<String>>()
    private fun history(email: String) = AccountNotificationHistory(email,
        { reads[it].orEmpty() }, { deletes[it].orEmpty() }, { account, ids -> reads[account] = ids },
        { account, ids -> deletes[account] = ids })

    @Test fun readAndDeletedNotificationsStayRecordedAfterLogoutAndLogin() {
        history("engineer@test.com").apply { markRead(setOf("task", "leave")); delete(setOf("leave")) }
        val reopened = history("engineer@test.com").state.value
        assertEquals(setOf("task", "leave"), reopened.readIds)
        assertEquals(setOf("leave"), reopened.deletedIds)
    }

    @Test fun switchingAccountsNeverShowsOrOverwritesAnotherAccountsHistory() {
        val first = history("first@test.com")
        first.markRead(setOf("first-task"))
        val second = history("second@test.com")
        assertTrue(second.state.value.readIds.isEmpty())
        second.markRead(setOf("second-task"))
        // A previously captured panel callback still belongs to the first account.
        first.delete(setOf("first-task"))
        assertTrue(second.state.value.deletedIds.isEmpty())
        assertEquals(setOf("first-task"), history("first@test.com").state.value.readIds)
        assertEquals(setOf("second-task"), history("second@test.com").state.value.readIds)
    }

    @Test fun persistedHistoryIsAvailableImmediatelyBeforePanelComposition() {
        reads["user@test.com"] = setOf("seen")
        deletes["user@test.com"] = setOf("removed")
        val state = history(" USER@test.com ").state.value
        assertEquals(setOf("seen"), state.readIds)
        assertEquals(setOf("removed"), state.deletedIds)
    }

    @Test fun aLateCallbackMergesPreviouslySavedIdsInsteadOfLosingThem() {
        val oldPanel = history("user@test.com")
        history("user@test.com").markRead(setOf("newer"))
        oldPanel.markRead(setOf("older"))
        assertEquals(setOf("newer", "older"), reads["user@test.com"])
        history("user@test.com").delete(setOf("one"))
        oldPanel.delete(setOf("two"))
        assertEquals(setOf("one", "two"), deletes["user@test.com"])
    }

    @Test fun loggedOutStateDoesNotReadOrSaveAnyAccountsHistory() {
        val loggedOut = AccountNotificationHistory(" ", { error("must not load") }, { error("must not load") },
            { _, _ -> error("must not save") }, { _, _ -> error("must not save") })
        loggedOut.markRead(setOf("task")); loggedOut.delete(setOf("task"))
        assertTrue(loggedOut.state.value.readIds.isEmpty())
        assertTrue(loggedOut.state.value.deletedIds.isEmpty())
    }
}
