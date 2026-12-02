package com.astrag.mobile.web

import com.astrag.mobile.web.domain.canApproveTask
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TaskApprovalTest {
    @Test
    fun foremanCannotApproveOwnWork() {
        assertFalse(canApproveTask("foreman", isCreator = true, isActiveAssignee = true))
    }

    @Test
    fun foremanCanApproveWorkItAssignedToOthers() {
        assertTrue(canApproveTask("foreman", isCreator = true, isActiveAssignee = false))
        assertFalse(canApproveTask("foreman", isCreator = false, isActiveAssignee = false))
    }

    @Test
    fun supervisorsCanAlwaysApprove() {
        listOf("engineer", "manager", "boss").forEach {
            assertTrue(canApproveTask(it, isCreator = false, isActiveAssignee = true))
        }
        assertFalse(canApproveTask("hr", isCreator = true, isActiveAssignee = false))
    }
}
