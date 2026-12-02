package com.astrag.mobile.web

import com.astrag.mobile.web.data.changedTaskFields
import com.astrag.mobile.web.data.mergeContribution
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.domain.model.TaskAssignee
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TaskFieldsTest {
    private val base = Task(
        id = "t1", title = "Kablo çekimi", description = "", assigneeEmail = "a@x.com", assigneeName = "A",
        priority = "medium", status = "in_progress", deadline = "", creatorEmail = "m@x.com", creatorName = "M",
        isNumerical = true, targetValue = 100.0, currentValue = 30.0,
        assignees = listOf(
            TaskAssignee("a@x.com", "A", contributedValue = 10.0),
            TaskAssignee("b@x.com", "B", contributedValue = 20.0)
        )
    )

    @Test
    fun onlyChangedFieldsAreReported() {
        val changes = changedTaskFields(base, base.copy(note = "bitti", status = "review"))
        assertEquals(setOf("note", "status"), changes.keys)
    }

    @Test
    fun unchangedTaskHasNoChanges() {
        assertTrue(changedTaskFields(base, base.copy()).isEmpty())
    }

    @Test
    fun assigneeChangeAlsoUpdatesActiveEmails() {
        val updated = base.copy(assignees = base.assignees.map { if (it.email == "b@x.com") it.copy(isActive = false) else it })
        val changes = changedTaskFields(base, updated)
        assertEquals(setOf("assignees", "activeAssigneeEmails"), changes.keys)
        assertEquals(listOf("a@x.com"), changes["activeAssigneeEmails"])
    }

    @Test
    fun concurrentContributionsAreBothKept() {
        // B, A'nın 5 birimlik kaydından habersiz 15 birim giriyor.
        val serverAfterA = base.copy(
            currentValue = 35.0,
            assignees = listOf(base.assignees[0].copy(contributedValue = 15.0), base.assignees[1])
        )
        val bUpdate = base.copy(
            currentValue = 45.0,
            assignees = listOf(base.assignees[0], base.assignees[1].copy(contributedValue = 35.0))
        )
        val merged = mergeContribution(serverAfterA, base, bUpdate)
        assertEquals(50.0, merged.currentValue)
        assertEquals(listOf(15.0, 35.0), merged.assignees.map { it.contributedValue })
        assertEquals("in_progress", merged.status)
    }

    @Test
    fun mergedTotalReachingTargetMovesToReview() {
        val server = base.copy(currentValue = 90.0, assignees = listOf(base.assignees[0].copy(contributedValue = 70.0), base.assignees[1]))
        val update = base.copy(currentValue = 40.0, assignees = listOf(base.assignees[0], base.assignees[1].copy(contributedValue = 30.0)))
        val merged = mergeContribution(server, base, update)
        assertEquals(100.0, merged.currentValue)
        assertEquals("review", merged.status)
    }
}
