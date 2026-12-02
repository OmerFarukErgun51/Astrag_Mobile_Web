package com.astrag.mobile.web

import com.astrag.mobile.web.domain.isEntityNameTaken
import com.astrag.mobile.web.domain.normalizeEntityName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TaskNamingTest {
    private val existing = listOf("p1" to "Kat 1", "p2" to "İstinat Duvarı")

    @Test
    fun normalizesCaseSpacingAndTurkishI() {
        assertEquals("kat 1", normalizeEntityName("  KAT   1 "))
        assertEquals(normalizeEntityName("istinat duvari"), normalizeEntityName("İSTİNAT DUVARI"))
    }

    @Test
    fun detectsDuplicateRegardlessOfCase() {
        assertTrue(isEntityNameTaken("kat 1", existing))
        assertTrue(isEntityNameTaken("istinat duvarı", existing))
    }

    @Test
    fun allowsNewNames() {
        assertFalse(isEntityNameTaken("Kat 2", existing))
        assertFalse(isEntityNameTaken("   ", existing))
    }

    @Test
    fun renameIgnoresTheRecordItself() {
        assertFalse(isEntityNameTaken("kat 1", existing, exceptId = "p1"))
        assertTrue(isEntityNameTaken("Kat 1", existing, exceptId = "p2"))
    }
}
