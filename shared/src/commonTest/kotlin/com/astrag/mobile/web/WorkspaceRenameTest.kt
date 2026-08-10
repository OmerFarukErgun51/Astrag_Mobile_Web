package com.astrag.mobile.web

import com.astrag.mobile.web.domain.model.Workspace
import com.astrag.mobile.web.presentation.workspace.applyWorkspaceRename
import kotlin.test.Test
import kotlin.test.assertEquals

class WorkspaceRenameTest {

    private val ws = Workspace(
        id = "atlas-santiye", name = "Atlas Şantiye", inviteCode = "CNST-1111A",
        creatorEmail = "a@a.com", createdAt = 100L
    )

    @Test
    fun rename_keepsIdUnchanged_updatesNameAndCode() {
        val result = applyWorkspaceRename(ws, "atlas-santiye", "Yeni İsim", "CNST-2222B")
        assertEquals("atlas-santiye", result.id)
        assertEquals("Yeni İsim", result.name)
        assertEquals("CNST-2222B", result.inviteCode)
        assertEquals(100L, result.createdAt)
    }

    @Test
    fun rename_differentWorkspaceId_returnsUnchanged() {
        val result = applyWorkspaceRename(ws, "other-id", "Yeni İsim", "CNST-2222B")
        assertEquals(ws, result)
    }

    @Test
    fun rename_trimsWhitespace() {
        val result = applyWorkspaceRename(ws, "atlas-santiye", "  Boşluklu İsim  ", "  CNST-3333C  ")
        assertEquals("Boşluklu İsim", result.name)
        assertEquals("CNST-3333C", result.inviteCode)
    }
}
