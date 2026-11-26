package com.astrag.mobile.web

import com.astrag.mobile.web.domain.*
import com.astrag.mobile.web.domain.model.*
import com.astrag.mobile.web.presentation.leaves.LeavesViewModel
import com.astrag.mobile.web.presentation.receipts.ReceiptsViewModel
import kotlin.test.*

class CrewRecordsTest {
    private fun account(role: String) = User(role, "$role@test.com", "Test", role = role, hireDate = "", workspaceId = "a", approvedWorkspaceIds = "a", workspaceStatus = "approved")
    private val worker = Employee("w1", "Ali", "Yılmaz", workspaceId = "a", foremanEmail = "foreman@test.com")
    private fun draft() = LeaveRequest("leave", "Test", "foreman@test.com", "foreman", "2099-11-26", "2099-11-27", "İzin", "pending")

    @Test fun foremanEngineerAndHrCanGrantOnlyWorkersInTheirAuthorizedSite() {
        for (role in listOf("foreman", "engineer", "hr")) {
            val actor = account(role)
            assertTrue(canRecordForEmployee(actor, worker))
            assertFalse(canRecordForEmployee(actor, worker.copy(archived = true)))
            assertFalse(canRecordForEmployee(actor, worker.copy(workspaceId = "b")))
            val granted = approvedCrewLeave(actor, worker, draft(), 123)
            assertEquals("w1", granted.employeeId)
            assertEquals("Ali Yılmaz", granted.workerName)
            assertEquals("", granted.workerEmail)
            assertEquals("worker", granted.role)
            assertEquals("approved", granted.status)
            assertEquals(actor.email, leaveContactEmail(granted))
            assertEquals(role, granted.decidedByRole)
            assertFalse(isPersonalLeave(actor, granted))
        }
        assertFalse(canRecordForEmployee(account("foreman"), worker.copy(foremanEmail = "other@test.com")))
        for (role in listOf("manager", "boss", "worker", "")) assertFalse(canRecordForEmployee(account(role), worker))
    }

    @Test fun personalAndWorkerLeavesStaySeparateAndCrewChangesRefreshVisibility() {
        val actor = account("foreman")
        val granted = approvedCrewLeave(actor, worker, draft().copy(id = "crew"), 123)
        val personal = draft()
        val model = LeavesViewModel(actor)
        model.updateRequests(listOf(granted), listOf(worker))
        assertFalse(model.uiState.value.hasActiveLeave)
        assertTrue(model.uiState.value.myRequests.isEmpty())
        assertEquals(listOf(granted), model.uiState.value.teamRequests)
        model.updateRequests(listOf(granted, personal), listOf(worker))
        assertEquals(listOf(personal), model.uiState.value.myRequests)
        assertTrue(model.uiState.value.hasActiveLeave)
        model.updateRequests(listOf(granted, personal), listOf(worker.copy(foremanEmail = "other@test.com")))
        assertEquals(listOf(personal), model.uiState.value.visibleRequests)
    }

    @Test fun foremanCannotOverrideASupervisorsWorkerDecision() {
        val granted = approvedCrewLeave(account("hr"), worker, draft(), 123)
        assertFalse(canEditCrewLeave(account("foreman"), granted, listOf(worker)))
        assertFalse(canDecideCrewLeave(account("engineer"), granted, listOf(worker)))
        assertTrue(canEditCrewLeave(account("hr"), granted, listOf(worker)))
        val foremanGrant = granted.copy(decidedByRole = "foreman")
        assertTrue(canEditCrewLeave(account("engineer"), foremanGrant, listOf(worker)))
    }

    @Test fun workerReceiptVisibilityUsesStableWorkerIdentityAndKeepsItsUploader() {
        val actor = account("foreman")
        val receipt = Receipt("r1", "fuel", "26.11.2026", 100.0, "Test Formen", actor.email, "foreman", "İşletme", employeeId = worker.id, employeeName = worker.fullName)
        val model = ReceiptsViewModel(actor)
        model.updateReceipts(listOf(receipt), listOf(worker))
        assertEquals(listOf(receipt), model.uiState.value.filteredReceipts)
        assertTrue(canEditCrewReceipt(actor, receipt, listOf(worker)))
        model.updateSearchQuery("Ali")
        assertEquals(listOf(receipt), model.uiState.value.filteredReceipts)
        model.updateReceipts(listOf(receipt), listOf(worker.copy(foremanEmail = "other@test.com")))
        assertTrue(model.uiState.value.filteredReceipts.isEmpty())
        assertFalse(canEditCrewReceipt(actor, receipt.copy(paid = true), listOf(worker)))
        assertFalse(canEditCrewReceipt(account("engineer"), receipt, listOf(worker)))
    }

    @Test fun overlappingGrantedAndPendingDatesAreDetectedButRejectedDatesAreReusable() {
        assertTrue(overlapsWorkerLeave(listOf(draft()), "2099-11-27", "2099-11-28"))
        assertFalse(overlapsWorkerLeave(listOf(draft()), "2099-11-28", "2099-11-29"))
        assertFalse(overlapsWorkerLeave(listOf(draft().copy(status = "rejected")), "2099-11-26", "2099-11-27"))
    }
}
