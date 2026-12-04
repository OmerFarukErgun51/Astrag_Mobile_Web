package com.astrag.mobile.web

import com.astrag.mobile.web.domain.visibleReceiptHistory
import com.astrag.mobile.web.domain.model.Employee
import com.astrag.mobile.web.domain.model.Receipt
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.presentation.receipts.ReceiptsViewModel
import kotlin.test.*

class ReceiptVisibilityTest {
    private val july = Receipt("old", "meal", "13.07.2026", 100.0, "Eski çalışan",
        uploaderEmail = "former@test.com", vendor = "İşletme", createdAt = 1_000L)
    private val augustJoin = 1_000_000L
    private fun viewer(role: String) = User("viewer", "$role@test.com", "Test", role = role, hireDate = "",
        workspaceId = "a", workspaceIds = "a", approvedWorkspaceIds = "a", workspaceStatus = "approved",
        workspaceJoinedAt = mapOf("a" to augustJoin))

    @Test fun authorizedSupervisorsSeeJulyReceiptsDespiteJoiningInAugustAndUploaderLeaving() {
        for (role in listOf("boss", "manager", "hr", "engineer")) {
            assertEquals(listOf(july), visibleReceiptHistory(viewer(role), listOf(july)), role)
        }
    }

    @Test fun legacyRecordsWithoutCreationMetadataAndPaidReceiptsStayInTheArchive() {
        val archive = listOf(july.copy(createdAt = 0L), july.copy(id = "paid", paid = true))
        assertEquals(archive, visibleReceiptHistory(viewer("engineer"), archive))
    }

    @Test fun pendingInactiveAndOtherSiteAccountsCannotUseTheArchive() {
        val user = viewer("engineer")
        for (blocked in listOf(null, user.copy(isActive = false), user.copy(workspaceStatus = "pending"),
            user.copy(approvedWorkspaceIds = "b"), user.copy(workspaceId = ""), user.copy(role = "", isAdmin = true),
            user.copy(role = "worker", isAdmin = true))) {
            assertTrue(visibleReceiptHistory(blocked, listOf(july)).isEmpty())
        }
    }

    @Test fun foremanKeepsJoinDateAndPersonalReceiptRestrictionsEvenWithAdminFlag() {
        val user = viewer("foreman").copy(isAdmin = true)
        val ownOld = july.copy(uploaderEmail = user.email)
        val ownNew = ownOld.copy(id = "own", createdAt = augustJoin)
        val othersNew = july.copy(id = "other", createdAt = augustJoin)
        assertEquals(listOf(ownNew), visibleReceiptHistory(user, listOf(ownOld, ownNew, othersNew)))
    }

    @Test fun foremanCanSeeOnlyCurrentlyAssignedCrewReceiptsAfterJoining() {
        val user = viewer("foreman")
        val worker = Employee("worker", "Ali", "Yılmaz", workspaceId = "a", foremanEmail = user.email)
        val record = july.copy(employeeId = worker.id, createdAt = augustJoin)
        assertEquals(listOf(record), visibleReceiptHistory(user, listOf(record), listOf(worker)))
        assertTrue(visibleReceiptHistory(user, listOf(record), listOf(worker.copy(foremanEmail = "other@test.com"))).isEmpty())
        assertTrue(visibleReceiptHistory(user, listOf(record.copy(createdAt = july.createdAt)), listOf(worker)).isEmpty())
    }

    @Test fun receiptScreenStillSeparatesCategoryAndPaymentStatusForHistoricalRecords() {
        val user = viewer("engineer")
        val paid = july.copy(id = "paid", paid = true)
        val transport = july.copy(id = "transport", category = "transport")
        val model = ReceiptsViewModel(user)
        model.updateReceipts(visibleReceiptHistory(user, listOf(july, paid, transport)))
        model.selectCategory("meal")
        assertEquals(listOf(july), model.uiState.value.filteredReceipts)
        model.setShowPaid(true)
        assertEquals(listOf(paid), model.uiState.value.filteredReceipts)
        model.selectCategory("transport")
        model.setShowPaid(false)
        assertEquals(listOf(transport), model.uiState.value.filteredReceipts)
    }

    @Test fun allReceiptCategoriesAndPaymentStatesStillRespectTheForemansCrew() {
        val actor = viewer("foreman")
        val crew = listOf(
            Employee("own-worker", "Ali", "Yılmaz", workspaceId = "a", foremanEmail = actor.email),
            Employee("other-worker", "Veli", "Yılmaz", workspaceId = "a", foremanEmail = "other@test.com")
        )
        val meal = july.copy(id = "own-meal", category = "meal", employeeId = "own-worker", createdAt = augustJoin)
        val paidFuel = meal.copy(id = "own-paid-fuel", category = "fuel", paid = true)
        val foreign = meal.copy(id = "foreign", employeeId = "other-worker")
        val model = ReceiptsViewModel(actor)
        model.updateReceipts(listOf(meal, paidFuel, foreign), crew)
        assertEquals(setOf(meal.id, paidFuel.id), model.uiState.value.filteredReceipts.map { it.id }.toSet())
        model.selectCategory("meal")
        assertEquals(listOf(meal), model.uiState.value.filteredReceipts)
        model.setShowPaid(true)
        assertTrue(model.uiState.value.filteredReceipts.isEmpty())
        model.showAllReceipts()
        assertEquals(setOf(meal.id, paidFuel.id), model.uiState.value.filteredReceipts.map { it.id }.toSet())
    }
}
