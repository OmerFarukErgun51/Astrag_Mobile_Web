package com.astrag.mobile.web

import com.astrag.mobile.web.domain.*
import com.astrag.mobile.web.domain.model.Employee
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.Workspace
import kotlin.test.*

class PersonnelPermissionsTest {
    private fun user(role: String, scopes: String = "a") = User(
        username = "test", email = "foreman@test.com", name = "Test", role = role,
        hireDate = "", approvedWorkspaceIds = scopes, workspaceId = "a", workspaceStatus = "approved"
    )
    private val employee = Employee(id = "stable-id", name = "Ali", surname = "Yılmaz", workspaceId = "a", foremanEmail = "foreman@test.com")

    @Test fun foremanSeesOnlyAssignedCrewAndNeverPersonnelDocuments() {
        val foreman = user("foreman")
        assertTrue(canReadPersonnel(foreman, employee))
        assertFalse(canReadPersonnel(foreman, employee.copy(foremanEmail = "other@test.com")))
        assertFalse(canReadPersonnel(foreman, employee.copy(workspaceId = "b")))
        assertFalse(canReadPersonnelDocuments(foreman, employee))
        assertFalse(canEditPersonnel(foreman, "a"))
    }

    @Test fun managersHrAndEngineersEditOnlyTheirApprovedWorkspaces() {
        for (role in listOf("manager", "hr", "engineer")) {
            assertTrue(canEditPersonnel(user(role), "a"))
            assertFalse(canEditPersonnel(user(role), "b"))
            assertTrue(canReadPersonnelDocuments(user(role), employee))
        }
        for (role in listOf("foreman", "worker", "")) assertFalse(canEditPersonnel(user(role), "a"))
        assertTrue(canEditPersonnel(user("boss", ""), "b"))
        assertFalse(canEditPersonnel(user("boss", "").copy(isActive = false), "b"))
    }

    @Test fun directorReadsAllButWorkerAndInactiveAccountsReadNothing() {
        assertTrue(canReadPersonnelDocuments(user("boss", ""), employee.copy(workspaceId = "b")))
        assertFalse(canReadPersonnel(user("worker"), employee))
        assertFalse(canReadPersonnel(user("engineer").copy(isActive = false), employee))
        assertFalse(canReadPersonnel(user("manager"), employee.copy(workspaceId = "b")))
    }

    @Test fun membershipUsesExactIdentifiersAndApprovedState() {
        assertFalse(canEditPersonnel(user("hr", "aa,ab"), "a"))
        assertFalse(canEditPersonnel(user("hr", ""), "a"))
        assertTrue(canEditPersonnel(user("hr", " a, b "), "b"))
    }

    @Test fun onlyApprovedActiveForemenCanBeAssigned() {
        assertTrue(canAssignForeman(user("foreman"), "a"))
        assertFalse(canAssignForeman(user("engineer"), "a"))
        assertFalse(canAssignForeman(user("foreman", ""), "a"))
        assertFalse(canAssignForeman(user("foreman").copy(isActive = false), "a"))
    }

    @Test fun validationRejectsInvalidCalendarDatesAndMissingIdentity() {
        assertTrue(validPersonnelDate("2024-02-29"))
        assertFalse(validPersonnelDate("2026-02-29"))
        assertFalse(validPersonnelDate("2026-04-31"))
        assertFalse(validPersonnelDate("26-1-1"))
        assertNotNull(employeeValidationError(employee.copy(name = " ")))
        assertNotNull(employeeValidationError(employee.copy(workspaceId = "")))
        assertNull(employeeValidationError(employee.copy(hireDate = "2026-11-26")))
    }

    @Test fun workerIsNoLongerAnAssignableLoginRole() {
        for (role in listOf("boss", "manager", "hr", "engineer", "foreman")) assertFalse("worker" in assignableRolesFor(role))
        assertEquals(listOf("foreman"), assignableRolesFor("engineer"))
    }

    @Test fun birthDatesAreOptionalButMustBeValidAndNotInTheFuture() {
        assertNull(employeeValidationError(employee, "2026-11-26"))
        assertNull(employeeValidationError(employee.copy(birthDate = "1996-02-29"), "2026-11-26"))
        assertNotNull(employeeValidationError(employee.copy(birthDate = "1995-02-29"), "2026-11-26"))
        assertNotNull(employeeValidationError(employee.copy(birthDate = "2026-11-27"), "2026-11-26"))
        assertNotNull(employeeValidationError(employee.copy(birthDate = "2001-05-01", hireDate = "2000-05-01"), "2026-11-26"))
        assertEquals("1996-02-29", personnelDateKey(Triple(1996, 2, 29)))
        assertEquals(Triple(1996, 2, 29), personnelDateValue("1996-02-29"))
        assertEquals("29.02.1996", displayPersonnelDate("1996-02-29"))
        assertNull(personnelDateValue("29.02.1996"))
    }

    @Test fun sdkFailureCodesProduceTurkishMessagesWithoutRawDiagnostics() {
        assertEquals("Bu işlem için erişim izni bulunamadı. Seçili şantiyedeki yetkinizi kontrol edin.", personnelErrorMessage("PERMISSION_DENIED", "İşlem başarısız."))
        assertEquals("Oturumunuz doğrulanamadı. Çıkış yapıp yeniden giriş yapın.", personnelErrorMessage("UNAUTHENTICATED", "İşlem başarısız."))
        assertEquals("İşlem başarısız.", personnelErrorMessage("UNKNOWN", "İşlem başarısız."))
        assertEquals("Sunucuya ulaşılamadı. İnternet bağlantınızı kontrol edip yeniden deneyin.", personnelErrorMessage("UNAVAILABLE", "İşlem başarısız."))
    }

    @Test fun sharedWorkersAppearOnceUnderEachAuthorizedWorkspace() {
        val shared = employee.copy(workspaceIds = listOf("a", "b"))
        val another = employee.copy(id = "second", name = "Veli")
        val sites = listOf(Workspace("a", "A Şantiyesi"), Workspace("b", "B Şantiyesi"))
        val groups = groupPersonnelByWorkspace(listOf(shared, shared, another), sites, user("hr", "a,b"))
        assertEquals(listOf("a", "b"), groups.map { it.workspaceId })
        assertEquals(listOf(shared.id, another.id), groups.first().employees.map { it.id })
        assertEquals(listOf(shared.id), groups.last().employees.map { it.id })
        assertEquals(listOf("b"), groupPersonnelByWorkspace(listOf(shared, another), sites, user("manager", "b")).map { it.workspaceId })
        assertEquals(listOf("a", "b"), groupPersonnelByWorkspace(listOf(shared), sites, user("boss", "")).map { it.workspaceId })
        assertTrue(groupPersonnelByWorkspace(listOf(shared), sites, user("worker", "a,b")).isEmpty())
    }

    @Test fun sharedPersonnelRequiresAllScopesToEditIdentityButOneScopeToUploadDocuments() {
        val shared = employee.copy(workspaceIds = listOf("a", "b"))
        assertTrue(canReadPersonnel(user("engineer", "b"), shared))
        assertTrue(canReadPersonnel(user("foreman", "b"), shared))
        assertFalse(canReadPersonnel(user("foreman", "b"), shared.copy(foremanEmail = "other@test.com")))
        assertTrue(canEditPersonnel(user("hr", "a,b"), shared))
        assertFalse(canEditPersonnel(user("hr", "a"), shared))
        assertTrue(canEditPersonnel(user("manager", "a,b"), shared))
        assertFalse(canEditPersonnel(user("manager", "a"), shared))
        assertTrue(canEditPersonnel(user("boss", ""), shared))
        assertTrue(canUploadPersonnelDocuments(user("engineer", "b"), shared))
        assertFalse(canUploadPersonnelDocuments(user("foreman", "a,b"), shared))
        assertFalse(canUploadPersonnelDocuments(user("engineer", "c"), shared))
    }

    @Test fun legacyWorkspaceFallbackAndMembershipValidationStayConsistent() {
        assertEquals(listOf("a"), employee.assignedWorkspaceIds)
        assertTrue(canEditPersonnel(user("hr"), employee))
        assertNotNull(employeeValidationError(employee.copy(workspaceIds = listOf("b"))))
        assertNotNull(employeeValidationError(employee.copy(workspaceIds = listOf("a", "a"))))
        assertNotNull(employeeValidationError(employee.copy(workspaceIds = listOf("a", ""))))
        assertNull(employeeValidationError(employee.copy(workspaceIds = listOf("a", "b"))))
    }
}
