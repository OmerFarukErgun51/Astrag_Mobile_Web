package com.astrag.mobile.web

import com.astrag.mobile.web.domain.*
import com.astrag.mobile.web.domain.model.*
import kotlin.test.*

class WorkforceSummaryTest {
    private fun account(email: String, role: String, sites: String = "a,b") = User(email, email, email, role = role, hireDate = "", workspaceId = "a", approvedWorkspaceIds = sites)
    private val sites = listOf(Workspace("a", "A"), Workspace("b", "B"), Workspace("c", "C"))
    private val shared = Employee("w1", "Ali", "Yılmaz", workspaceId = "a", workspaceIds = listOf("a", "b"), foremanEmail = "foreman@test.com")

    @Test fun perSiteCountsUseApprovedMembershipsAndDoNotDoubleCountLegacyWorkerAccounts() {
        val foreman = account("foreman@test.com", "foreman")
        val users = listOf(foreman, foreman, account("pending@test.com", "foreman", ""), account("old-worker@test.com", "worker"), account("inactive@test.com", "engineer").copy(isActive = false))
        val result = workforceByWorkspace(account("manager@test.com", "manager"), sites, users, listOf(shared, shared, shared.copy(id = "archived", archived = true)))
        assertEquals(listOf("a", "b"), result.map { it.workspaceId })
        for (group in result) {
            assertEquals(1, group.counts["foreman"])
            assertEquals(1, group.counts["worker"])
            assertEquals(0, group.counts["engineer"])
            assertEquals(2, group.total)
            assertFalse("manager" in group.counts)
        }
    }

    @Test fun rankAndWorkspaceBoundariesApplyToEachDashboard() {
        val other = shared.copy(id = "other", foremanEmail = "another@test.com")
        val foreman = workforceByWorkspace(account("foreman@test.com", "foreman"), sites, emptyList(), listOf(shared, other))
        assertTrue(foreman.all { it.counts == mapOf("worker" to 1) })
        val engineer = workforceByWorkspace(account("engineer@test.com", "engineer", "b"), sites, emptyList(), listOf(shared))
        assertEquals(listOf("b"), engineer.map { it.workspaceId })
        assertEquals(setOf("foreman", "worker"), engineer.single().counts.keys)
        val director = workforceByWorkspace(account("boss@test.com", "boss", ""), sites, emptyList(), listOf(shared))
        assertEquals(3, director.size)
        assertTrue("manager" in director.first().counts)
    }

    @Test fun selectedSiteUpdatesCountsWithoutIncludingOtherSites() {
        val manager = account("manager@test.com", "manager")
        val firstOnly = shared.copy(id = "first-only", workspaceIds = emptyList())
        val foreman = account("foreman@test.com", "foreman", "a")
        val workers = listOf(shared, firstOnly)
        val first = selectedWorkspaceWorkforce(manager, sites, listOf(foreman), workers)!!
        assertEquals("a", first.workspaceId)
        assertEquals(2, first.counts["worker"])
        assertEquals(1, first.counts["foreman"])
        val second = selectedWorkspaceWorkforce(manager.copy(workspaceId = "b"), sites, listOf(foreman), workers)!!
        assertEquals("b", second.workspaceId)
        assertEquals(1, second.counts["worker"])
        assertEquals(0, second.counts["foreman"])
        assertNull(selectedWorkspaceWorkforce(manager.copy(workspaceId = "c"), sites, listOf(foreman), workers))
        assertNull(selectedWorkspaceWorkforce(manager.copy(workspaceId = ""), sites, listOf(foreman), workers))
        assertNull(selectedWorkspaceWorkforce(manager.copy(workspaceId = "missing"), sites, listOf(foreman), workers))
    }
}
