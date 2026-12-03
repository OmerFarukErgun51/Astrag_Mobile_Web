package com.astrag.mobile.web

import com.astrag.mobile.web.domain.*
import kotlin.test.*

class PhoneNotificationDeliveryTest {
    private val now = 1_800_000_000_000L
    private val email = "engineer@test.com"
    private val payload = mapOf("schema" to "1", "kind" to "task_message", "category" to "task",
        "eventId" to "a".repeat(64), "recipientEmail" to email, "workspaceId" to "site", "referenceId" to "task",
        "sentAt" to (now - 1_000).toString())

    @Test fun aColdProcessWaitsForFirebaseAndThenShowsWithoutOpeningTheApp() {
        assertEquals(PhoneNotificationDelivery.WAIT_FOR_AUTH, phoneNotificationDelivery(payload, email, null, now))
        assertEquals(PhoneNotificationDelivery.SHOW, phoneNotificationDelivery(payload, email, email, now, 1))
    }

    @Test fun logoutAndAccountSwitchDiscardQueuedMessagesForThePreviousAccount() {
        assertEquals(PhoneNotificationDelivery.DROP, phoneNotificationDelivery(payload, "", email, now))
        assertEquals(PhoneNotificationDelivery.DROP, phoneNotificationDelivery(payload, "other@test.com", "other@test.com", now))
        assertEquals(PhoneNotificationDelivery.DROP, phoneNotificationDelivery(payload, email, "other@test.com", now))
    }

    @Test fun authRetriesAreBoundedAndExpiredNotificationsAreNotReplayed() {
        assertEquals(PhoneNotificationDelivery.DROP, phoneNotificationDelivery(payload, email, null, now, 5))
        val expired = payload + ("sentAt" to (now - 86_400_000L).toString())
        assertEquals(PhoneNotificationDelivery.DROP, phoneNotificationDelivery(expired, email, email, now))
        assertEquals(PhoneNotificationDelivery.DROP, phoneNotificationDelivery(expired, email, null, now))
    }

    @Test fun malformedOrReceiptPayloadsNeverCreateBackgroundAuthWork() {
        for (patch in listOf(mapOf("eventId" to "invalid"), mapOf("schema" to "2"), mapOf("kind" to "receipt_paid"),
            mapOf("referenceId" to ""), mapOf("category" to "receipt"))) {
            assertEquals(PhoneNotificationDelivery.DROP, phoneNotificationDelivery(payload + patch, email, null, now))
        }
    }
}
