package com.astrag.mobile.web

import com.astrag.mobile.web.domain.*
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.Workspace
import kotlin.test.*

class AccountOnboardingTest {
    private val draft = User(username = "new", email = "new@test.com", name = "Yeni", surname = "Kişi",
        phone = "05551234567", role = "", hireDate = "")
    private val site = Workspace("a", "Şantiye", "CNST-1234A", "manager@test.com", 0)

    @Test fun incompleteExistingAccountStillNeedsTheRegistrationForm() {
        assertTrue(needsRegistrationDetails(draft.copy(phone = "")))
        assertTrue(needsRegistrationDetails(draft.copy(surname = "")))
        assertFalse(needsRegistrationDetails(draft))
    }

    @Test fun registrationDoesNotAdvanceBeforeCloudWriteSucceeds() {
        var finishSave: ((Boolean, String?) -> Unit)? = null
        var completed = false
        submitRegistration(draft, { _, cb -> cb(null, null) }, { _, cb -> finishSave = cb }) { _, _ -> completed = true }
        assertFalse(completed)
        finishSave!!(true, null)
        assertTrue(completed)
    }

    @Test fun failedRegistrationReturnsNoLoggedInUserAndCanBeRetried() {
        var result: User? = draft
        var error: String? = null
        submitRegistration(draft, { _, cb -> cb(null, null) }, { _, cb -> cb(false, "permission-denied") }) { user, message -> result = user; error = message }
        assertNull(result)
        assertEquals("permission-denied", error)
        submitRegistration(draft, { _, cb -> cb(null, null) }, { _, cb -> cb(true, null) }) { user, _ -> result = user }
        assertEquals("pending", result?.workspaceStatus)
    }

    @Test fun completingExistingProfilePreservesRoleMembershipsAndOriginalIdentity() {
        val existing = draft.copy(role = "engineer", workspaceIds = "a,b", approvedWorkspaceIds = "a",
            workspaceId = "a", workspaceStatus = "approved", uid = "uid", createdAt = "old", shortId = "ABC123", phone = "")
        var saved: User? = null
        submitRegistration(draft, { _, cb -> cb(existing, null) }, { user, cb -> saved = user; cb(true, null) }) { _, _ -> }
        assertEquals(existing.copy(phone = draft.phone), saved)
    }

    @Test fun profileReadFailureDoesNotCreateOrOverwriteAnAccount() {
        var wrote = false
        submitRegistration(draft, { _, cb -> cb(null, "offline") }, { _, _ -> wrote = true }) { user, error ->
            assertNull(user); assertTrue(error!!.contains("offline"))
        }
        assertFalse(wrote)
    }

    @Test fun copiedInviteCodeNormalizesWhitespaceAndUnicodeHyphen() {
        requestWorkspaceJoin(" cnst‑1234a\u00a0", { code, cb -> assertEquals("CNST-1234A", code); cb(site, null) },
            { _, cb -> cb(true, null) }) { joined, error -> assertEquals(site, joined); assertNull(error) }
        assertEquals("INV-1234", normalizeWorkspaceInviteCode("inv-1234"))
    }

    @Test fun inviteLookupFailureIsNotReportedAsMissingWorkspace() {
        requestWorkspaceJoin("code", { _, cb -> cb(null, "permission-denied") }, { _, _ -> fail("Must not join") }) { _, error ->
            assertTrue(error!!.contains("permission-denied")); assertFalse(error.contains("bulunamadı"))
        }
    }

    @Test fun validInviteWithFailedMembershipWriteIsNotReportedAsBadCode() {
        requestWorkspaceJoin("code", { _, cb -> cb(site, null) }, { _, cb -> cb(false, "permission-denied") }) { joined, error ->
            assertNull(joined); assertTrue(error!!.contains("katılım talebi")); assertTrue(error.contains("permission-denied"))
        }
    }

    @Test fun missingInviteAndEmptyInputDoNotAttemptMembershipWrite() {
        requestWorkspaceJoin("missing", { _, cb -> cb(null, null) }, { _, _ -> fail("Must not join") }) { _, error ->
            assertTrue(error!!.contains("şantiye bulunamadı"))
        }
        requestWorkspaceJoin(" ", { _, _ -> fail("Must not query") }, { _, _ -> fail("Must not join") }) { _, error ->
            assertNotNull(error)
        }
    }
}
