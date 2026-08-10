package com.astrag.mobile.web

import com.astrag.mobile.web.domain.addWorkspaceReference
import com.astrag.mobile.web.domain.applyWorkspaceBan
import com.astrag.mobile.web.domain.banReasonFor
import com.astrag.mobile.web.domain.removeWorkspaceReference
import com.astrag.mobile.web.domain.model.User
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WorkspaceMembershipTest {

    private fun u(
        workspaceId: String = "",
        workspaceIds: String = "",
        approvedWorkspaceIds: String = ""
    ): User = User(
        username = "u", email = "u@test.com", name = "U", role = "worker", hireDate = "",
        workspaceId = workspaceId, workspaceIds = workspaceIds, approvedWorkspaceIds = approvedWorkspaceIds
    )

    @Test
    fun addWorkspaceReference_pendingJoin_addsToWorkspaceIdsOnly() {
        val result = addWorkspaceReference(u(), "ws1", "pending")
        assertEquals("ws1", result.workspaceId)
        assertEquals("ws1", result.workspaceIds)
        assertEquals("", result.approvedWorkspaceIds)
    }

    @Test
    fun addWorkspaceReference_approved_addsToBothLists() {
        val result = addWorkspaceReference(u(workspaceIds = "ws0", approvedWorkspaceIds = "ws0"), "ws1", "approved")
        assertEquals("ws1", result.workspaceId)
        assertEquals("ws0,ws1", result.workspaceIds)
        assertEquals("ws0,ws1", result.approvedWorkspaceIds)
    }

    @Test
    fun addWorkspaceReference_isIdempotent() {
        val existing = u(workspaceId = "ws1", workspaceIds = "ws1", approvedWorkspaceIds = "ws1")
        val result = addWorkspaceReference(existing, "ws1", "approved")
        assertEquals("ws1", result.workspaceIds)
        assertEquals("ws1", result.approvedWorkspaceIds)
    }

    @Test
    fun removeWorkspaceReference_notActiveWorkspace_keepsActiveIdUnchanged() {
        val existing = u(workspaceId = "ws1", workspaceIds = "ws1,ws2", approvedWorkspaceIds = "ws1,ws2")
        val result = removeWorkspaceReference(existing, "ws2")
        assertEquals("ws1", result.workspaceId)
        assertEquals("ws1", result.workspaceIds)
        assertEquals("ws1", result.approvedWorkspaceIds)
    }

    @Test
    fun removeWorkspaceReference_activeWorkspace_fallsBackToNextApproved() {
        val existing = u(workspaceId = "ws1", workspaceIds = "ws1,ws2", approvedWorkspaceIds = "ws1,ws2")
        val result = removeWorkspaceReference(existing, "ws1")
        assertEquals("ws2", result.workspaceId)
        assertEquals("ws2", result.workspaceIds)
        assertEquals("ws2", result.approvedWorkspaceIds)
    }

    @Test
    fun removeWorkspaceReference_lastWorkspace_activeIdBecomesBlank() {
        val existing = u(workspaceId = "ws1", workspaceIds = "ws1", approvedWorkspaceIds = "ws1")
        val result = removeWorkspaceReference(existing, "ws1")
        assertEquals("", result.workspaceId)
        assertEquals("", result.workspaceIds)
        assertEquals("", result.approvedWorkspaceIds)
    }

    @Test
    fun applyWorkspaceBan_addsReasonForWorkspace() {
        val result = applyWorkspaceBan(u(), "ws1", "Devamsızlık")
        assertEquals("Devamsızlık", banReasonFor(result, "ws1"))
    }

    @Test
    fun applyWorkspaceBan_overwritesPreviousReasonForSameWorkspace() {
        val banned = applyWorkspaceBan(u(), "ws1", "İlk sebep")
        val rebanned = applyWorkspaceBan(banned, "ws1", "İkinci sebep")
        assertEquals("İkinci sebep", banReasonFor(rebanned, "ws1"))
    }

    @Test
    fun banReasonFor_notBanned_returnsNull() {
        assertNull(banReasonFor(u(), "ws1"))
    }
}
