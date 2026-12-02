package com.astrag.mobile.web

import com.astrag.mobile.web.domain.*
import kotlin.test.*

class PhoneNotificationTest {
    private val payload = mapOf("schema" to "1", "kind" to "task_assigned", "category" to "task", "eventId" to "a".repeat(64),
        "recipientEmail" to "foreman@test.com", "workspaceId" to "site", "referenceId" to "task")

    @Test fun onlyAllowedEventsForTheActiveAuthenticatedAccountCanBeShown() {
        assertEquals("task", phoneNotificationTarget(payload, "foreman@test.com", "foreman@test.com")?.referenceId)
        assertNull(phoneNotificationTarget(payload, "", "foreman@test.com"))
        assertNull(phoneNotificationTarget(payload, "engineer@test.com", "engineer@test.com"))
        assertNull(phoneNotificationTarget(payload, "foreman@test.com", null))
        assertNull(phoneNotificationTarget(payload, "foreman@test.com", "engineer@test.com"))
        for (patch in listOf(mapOf("kind" to "receipt_paid"), mapOf("category" to "receipt"), mapOf("schema" to "2"), mapOf("eventId" to "bad"), mapOf("workspaceId" to ""), mapOf("referenceId" to ""))) {
            assertNull(phoneNotificationTarget(payload + patch, "foreman@test.com", "foreman@test.com"))
        }
    }

    @Test fun tappingOneEventCannotConsumeADifferentPendingEvent() {
        val target = phoneNotificationTarget(payload, "foreman@test.com", "foreman@test.com")!!
        PhoneNotificationRouter.open(target)
        PhoneNotificationRouter.consume("other")
        assertEquals(target, PhoneNotificationRouter.route.value)
        PhoneNotificationRouter.consume(target.eventId)
        assertNull(PhoneNotificationRouter.route.value)
    }

    @Test fun resolvedTaskNotificationsUseTheAuthorizedTaskRoute() {
        val resolved = payload + mapOf("kind" to "task_resolved")
        assertEquals("task_resolved", phoneNotificationTarget(resolved, "foreman@test.com", "foreman@test.com")?.kind)
        assertNull(phoneNotificationTarget(resolved, "engineer@test.com", "engineer@test.com"))
        assertNull(phoneNotificationTarget(resolved + mapOf("category" to "leave"), "foreman@test.com", "foreman@test.com"))
    }
}
