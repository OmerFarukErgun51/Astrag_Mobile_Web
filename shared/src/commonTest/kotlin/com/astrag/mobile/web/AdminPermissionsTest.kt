package com.astrag.mobile.web

import com.astrag.mobile.web.domain.ALL_ROLES
import com.astrag.mobile.web.domain.canGiveAdminTo
import com.astrag.mobile.web.domain.canRevokeAdminOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AdminPermissionsTest {

    private val primary = "primary@astrag.com"

    @Test
    fun allRoles_containsExactlySixRolesInRankOrder() {
        assertEquals(listOf("worker", "foreman", "engineer", "hr", "manager", "boss"), ALL_ROLES)
    }

    // canRevokeAdminOf(actor, target, primaryAdmin): yalnız PRIMARY admin başkasının admin
    // yetkisini kaldırabilir; primary admin'in kendisi hariç.

    @Test
    fun canRevokeAdminOf_primaryRevokingOther_returnsTrue() {
        assertTrue(canRevokeAdminOf(primary, "other@astrag.com", primary))
    }

    @Test
    fun canRevokeAdminOf_primaryRevokingSelf_returnsFalse() {
        assertFalse(canRevokeAdminOf(primary, primary, primary))
    }

    @Test
    fun canRevokeAdminOf_nonPrimaryActor_returnsFalse() {
        // primary olmayan bir admin, başkasının yetkisini kaldıramaz.
        assertFalse(canRevokeAdminOf("someadmin@astrag.com", "other@astrag.com", primary))
    }

    @Test
    fun canRevokeAdminOf_isCaseInsensitiveOnBothEmails() {
        assertTrue(canRevokeAdminOf("Primary@Astrag.com", "other@astrag.com", primary))
        assertFalse(canRevokeAdminOf(primary, "PRIMARY@astrag.com", primary))
    }

    // canGiveAdminTo(role): admin yetkisi yalnız Müdür/Yönetici/İK/Mühendis'e verilebilir;
    // Formen ve İşçi'ye verilemez.

    @Test
    fun canGiveAdminTo_foremanAndWorker_returnFalse() {
        assertFalse(canGiveAdminTo("foreman"))
        assertFalse(canGiveAdminTo("worker"))
    }

    @Test
    fun canGiveAdminTo_managerialRoles_returnTrue() {
        assertTrue(canGiveAdminTo("engineer"))
        assertTrue(canGiveAdminTo("hr"))
        assertTrue(canGiveAdminTo("manager"))
        assertTrue(canGiveAdminTo("boss"))
    }
}
