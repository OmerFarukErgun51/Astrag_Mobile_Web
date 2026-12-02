package com.astrag.mobile.web

import com.astrag.mobile.web.domain.isPendingInWorkspace
import com.astrag.mobile.web.domain.model.User
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PendingMembershipTest {
    private fun user(ids: String, approved: String, status: String) = User(
        username = "a", email = "a@x.com", name = "A", role = "foreman", hireDate = "",
        workspaceId = "A", workspaceStatus = status, workspaceIds = ids, approvedWorkspaceIds = approved
    )

    @Test
    fun pendingIsJudgedPerWorkspace() {
        // A'da onaylı ve aktif, B'ye başvurmuş.
        val u = user(ids = "A,B", approved = "A", status = "approved")
        assertFalse(isPendingInWorkspace(u, "A"))
        assertTrue(isPendingInWorkspace(u, "B"))
    }

    @Test
    fun notPendingWhereTheUserNeverApplied() {
        assertFalse(isPendingInWorkspace(user(ids = "A", approved = "", status = "pending"), "C"))
    }
}
