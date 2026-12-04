package com.astrag.mobile.web

import com.astrag.mobile.web.domain.ALL_ROLES
import com.astrag.mobile.web.domain.canGiveAdminTo
import com.astrag.mobile.web.domain.canRevokeAdminOf
import com.astrag.mobile.web.domain.isMaintenanceEffectivelyActive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AdminPermissionsTest {

    private val primary = "primary@astrag.com"

    @Test
    fun allRoles_containsOnlyStaffRolesInRankOrder() {
        assertEquals(listOf("foreman", "engineer", "hr", "manager", "boss"), ALL_ROLES)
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

    @Test
    fun canGiveAdminTo_unassignedAndUnknownRoles_returnFalse() {
        for (role in listOf("", "unknown", "admin", "Engineer", " engineer ")) assertFalse(canGiveAdminTo(role))
    }

    // isMaintenanceEffectivelyActive(active, untilMillis, nowMillis): bitiş zamanı geçince
    // bakım, Firestore bayrağı hâlâ true olsa bile istemci tarafında pasif sayılmalı.

    @Test
    fun isMaintenanceEffectivelyActive_flagOff_alwaysFalse() {
        assertFalse(isMaintenanceEffectivelyActive(active = false, untilMillis = 0L, nowMillis = 1_000L))
        assertFalse(isMaintenanceEffectivelyActive(active = false, untilMillis = 5_000L, nowMillis = 1_000L))
    }

    @Test
    fun isMaintenanceEffectivelyActive_noTimer_alwaysTrueWhileFlagOn() {
        assertTrue(isMaintenanceEffectivelyActive(active = true, untilMillis = 0L, nowMillis = 999_999_999L))
    }

    @Test
    fun isMaintenanceEffectivelyActive_timerInFuture_returnsTrue() {
        assertTrue(isMaintenanceEffectivelyActive(active = true, untilMillis = 2_000L, nowMillis = 1_000L))
    }

    @Test
    fun isMaintenanceEffectivelyActive_timerInPast_returnsFalse() {
        assertFalse(isMaintenanceEffectivelyActive(active = true, untilMillis = 1_000L, nowMillis = 2_000L))
    }

    @Test
    fun isMaintenanceEffectivelyActive_timerExactlyNow_returnsFalse() {
        assertFalse(isMaintenanceEffectivelyActive(active = true, untilMillis = 1_000L, nowMillis = 1_000L))
    }
}
