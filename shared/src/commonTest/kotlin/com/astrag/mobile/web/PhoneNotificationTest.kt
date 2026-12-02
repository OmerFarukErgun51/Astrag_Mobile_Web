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

    @Test fun notificationContentShowsSiteAboveProjectAndKeepsTheMessage() {
        val content = phoneNotificationText(payload + mapOf("kind" to "task_message", "workspaceName" to "Halkalı Metro",
            "projectName" to "SCADA", "taskTitle" to "Pano", "body" to "Ali: Kontrol edin.", "title" to "Görev mesajı · Pano"))
        assertEquals("Şantiye: Halkalı Metro", content.title)
        assertEquals("Proje: SCADA\nGörev: Pano\nAli: Kontrol edin.", content.body)
        val leave = phoneNotificationText(payload + mapOf("category" to "leave", "kind" to "leave_decision", "title" to "İzin onaylandı", "body" to "Sonuç hazır."))
        assertEquals("İzin onaylandı\nSonuç hazır.", leave.body)
    }

    @Test fun repeatedTaskIdsAreResolvedWithinTheNotificationProjectAndCategory() {
        val first = com.astrag.mobile.web.domain.model.Task(id = "pano", title = "İlk", projectId = "p1", categoryId = "c1",
            description = "", assigneeEmail = "", assigneeName = "", priority = "medium", status = "pending", deadline = "", creatorEmail = "", creatorName = "")
        val second = first.copy(title = "İkinci", projectId = "p2")
        val third = second.copy(title = "Üçüncü", categoryId = "c2")
        assertEquals(third, findNotificationTask(listOf(first, second, third), "pano", "p2", "c2"))
        assertNull(findNotificationTask(listOf(first, second, third), "pano", "", ""))
        assertNull(findNotificationTask(listOf(first), "pano", "p2", "c2"))
        val route = phoneNotificationTarget(payload + mapOf("kind" to "task_message", "projectId" to "p2", "categoryId" to "c2"), "foreman@test.com", "foreman@test.com")!!
        assertEquals("p2", route.projectId)
        assertEquals("c2", route.categoryId)
    }
}
