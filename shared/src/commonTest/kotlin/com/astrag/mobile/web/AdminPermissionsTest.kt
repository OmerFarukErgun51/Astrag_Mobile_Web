package com.astrag.mobile.web

import com.astrag.mobile.web.domain.ALL_ROLES
import com.astrag.mobile.web.domain.canRevokeAdminOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AdminPermissionsTest {

    @Test
    fun allRoles_containsExactlySixRolesInRankOrder() {
        assertEquals(listOf("worker", "foreman", "engineer", "hr", "manager", "boss"), ALL_ROLES)
    }

    @Test
    fun canRevokeAdminOf_differentUser_returnsTrue() {
        assertTrue(canRevokeAdminOf("admin@astrag.com", "other@astrag.com"))
    }

    @Test
    fun canRevokeAdminOf_sameUser_returnsFalse() {
        assertFalse(canRevokeAdminOf("admin@astrag.com", "admin@astrag.com"))
    }

    @Test
    fun canRevokeAdminOf_sameUserDifferentCase_returnsFalse() {
        assertFalse(canRevokeAdminOf("Admin@Astrag.com", "admin@astrag.com"))
    }
}
