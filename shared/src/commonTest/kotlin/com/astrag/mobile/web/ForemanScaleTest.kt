package com.astrag.mobile.web

import com.astrag.mobile.web.domain.*
import com.astrag.mobile.web.domain.model.*
import com.astrag.mobile.web.presentation.leaves.LeavesViewModel
import com.astrag.mobile.web.presentation.receipts.ReceiptsViewModel
import kotlin.test.*

class ForemanScaleTest {
    private val site = "test-3-formen-30-isci"
    private val foremen = (1..3).map { n -> User("formen$n", "formen$n@example.invalid", "Test", "Formen $n",
        role = "foreman", hireDate = "", workspaceId = site, approvedWorkspaceIds = site, workspaceStatus = "approved") }
    private val workers = (1..30).map { n -> Employee("test-isci-$n", "Test", "İşçi $n", jobTitle = "Elektrikçi",
        workspaceId = site, foremanEmail = foremen[(n - 1) / 10].email) }
    private fun leave(actor: User, worker: Employee) = approvedCrewLeave(actor, worker,
        LeaveRequest("izin-${worker.id}", "", role = "worker", startDate = "2099-12-07", endDate = "2099-12-08",
            reason = "Test izni", status = "pending"), 1000)
    private fun receipt(actor: User, worker: Employee) = Receipt("fis-${worker.id}", "meal", "04.12.2026", 150.0,
        "${actor.name} ${actor.surname}", actor.email, "foreman", "Test Lokantası", createdAt = 1000,
        employeeId = worker.id, employeeName = worker.fullName)
    private val leaves get() = workers.map { worker -> leave(foremen.single { it.email == worker.foremanEmail }, worker) }
    private val receipts get() = workers.map { worker -> receipt(foremen.single { it.email == worker.foremanEmail }, worker) }

    @Test fun threeForemenEachSeeExactlyTenWorkersAndTheirLeaveAndReceipts() {
        for (actor in foremen) {
            val expected = workers.filter { it.foremanEmail == actor.email }.map { it.id }.toSet()
            assertEquals(10, expected.size)
            assertEquals(expected, groupPersonnelByWorkspace(workers, listOf(Workspace(site, "Test")), actor).flatMap { it.employees }.map { it.id }.toSet())
            val leaveModel = LeavesViewModel(actor)
            leaveModel.updateRequests(leaves, workers)
            assertEquals(expected, leaveModel.uiState.value.teamRequests.map { it.employeeId }.toSet())
            assertTrue(leaveModel.uiState.value.myRequests.isEmpty())
            assertFalse(leaveModel.uiState.value.hasActiveLeave)
            val receiptModel = ReceiptsViewModel(actor)
            receiptModel.selectCategory("meal")
            receiptModel.updateReceipts(visibleReceiptHistory(actor, receipts, workers), workers)
            assertEquals(expected, receiptModel.uiState.value.filteredReceipts.map { it.employeeId }.toSet())
            for (worker in workers) {
                if (worker.id in expected) {
                    assertTrue(canRecordForEmployee(actor, worker))
                    assertEquals("approved", leave(actor, worker).status)
                } else {
                    assertFalse(canRecordForEmployee(actor, worker))
                    assertFailsWith<IllegalArgumentException> { leave(actor, worker) }
                }
            }
        }
    }

    @Test fun crewTransferRefreshesBothScreensWithoutKeepingFormerCrewRecords() {
        val actor = foremen.first()
        val originalLeaves = leaves
        val originalReceipts = receipts
        val changed = workers.map { if (it.id == workers.first().id) it.copy(foremanEmail = foremen[1].email) else it }
        val leaveModel = LeavesViewModel(actor)
        val receiptModel = ReceiptsViewModel(actor)
        receiptModel.selectCategory("meal")
        leaveModel.updateRequests(originalLeaves, workers)
        receiptModel.updateReceipts(originalReceipts, workers)
        assertEquals(10, leaveModel.uiState.value.teamRequests.size)
        assertEquals(10, receiptModel.uiState.value.filteredReceipts.size)
        leaveModel.updateRequests(originalLeaves, changed)
        receiptModel.updateReceipts(originalReceipts, changed)
        assertEquals(9, leaveModel.uiState.value.teamRequests.size)
        assertEquals(9, receiptModel.uiState.value.filteredReceipts.size)
        val next = LeavesViewModel(foremen[1])
        next.updateRequests(originalLeaves, changed)
        assertEquals(11, next.uiState.value.teamRequests.size)
        assertFalse(canEditCrewReceipt(actor, originalReceipts.first(), changed))
    }

    @Test fun foremenCannotUseArchivedWorkersOrEditPaidReceiptsOrOverrideHigherLeaveDecisions() {
        for (actor in foremen) {
            val worker = workers.first { it.foremanEmail == actor.email }
            assertFalse(canRecordForEmployee(actor, worker.copy(archived = true)))
            assertFalse(canEditCrewReceipt(actor, receipt(actor, worker).copy(paid = true), workers))
            assertFalse(canEditCrewLeave(actor, leave(actor, worker).copy(decidedByRole = "hr"), workers))
            assertFalse(canReadPersonnelDocuments(actor, worker))
        }
    }
}
