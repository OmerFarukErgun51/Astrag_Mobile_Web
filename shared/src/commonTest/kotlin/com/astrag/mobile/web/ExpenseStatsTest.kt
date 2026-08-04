package com.astrag.mobile.web

import com.astrag.mobile.web.domain.model.Receipt
import com.astrag.mobile.web.presentation.receipts.categorySlices
import com.astrag.mobile.web.presentation.receipts.distinctMonths
import com.astrag.mobile.web.presentation.receipts.formatTl
import com.astrag.mobile.web.presentation.receipts.monthKeyOf
import com.astrag.mobile.web.presentation.receipts.monthShortLabel
import com.astrag.mobile.web.presentation.receipts.monthlyBuckets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExpenseStatsTest {

    private fun r(cat: String, date: String, amount: Double, id: String = "x"): Receipt =
        Receipt(id = id, category = cat, date = date, amount = amount, uploadedBy = "u", vendor = "v")

    // --- monthKeyOf: "dd.MM.yyyy" -> "yyyy-MM" ---
    @Test fun monthKey_parsesStandardDate() { assertEquals("2026-08", monthKeyOf("04.08.2026")) }
    @Test fun monthKey_padsSingleDigits() { assertEquals("2025-01", monthKeyOf("1.1.2025")) }
    @Test fun monthKey_blankIsNull() { assertNull(monthKeyOf("")) }
    @Test fun monthKey_dashIsNull() { assertNull(monthKeyOf("-")) }
    @Test fun monthKey_invalidMonthIsNull() { assertNull(monthKeyOf("04.13.2026")) }
    @Test fun monthKey_nonNumericIsNull() { assertNull(monthKeyOf("aa.bb.cccc")) }

    // --- categorySlices: totals, fractions, sorting, month filter ---
    @Test
    fun categorySlices_sumsAndSortsDescending() {
        val slices = categorySlices(
            listOf(
                r("fuel", "01.08.2026", 100.0),
                r("meal", "02.08.2026", 300.0),
                r("fuel", "03.08.2026", 100.0)
            ),
            monthKey = null
        )
        // meal (300) > fuel (200), transport/material absent
        assertEquals(2, slices.size)
        assertEquals("meal", slices[0].categoryId)
        assertEquals(300.0, slices[0].total)
        assertEquals("fuel", slices[1].categoryId)
        assertEquals(200.0, slices[1].total)
        // fractions: 300/500 and 200/500
        assertTrue(kotlin.math.abs(slices[0].fraction - 0.6) < 1e-9)
        assertTrue(kotlin.math.abs(slices[1].fraction - 0.4) < 1e-9)
    }

    @Test
    fun categorySlices_filtersByMonth() {
        val slices = categorySlices(
            listOf(
                r("fuel", "01.08.2026", 100.0),
                r("meal", "10.07.2026", 500.0)
            ),
            monthKey = "2026-08"
        )
        assertEquals(1, slices.size)
        assertEquals("fuel", slices[0].categoryId)
        assertEquals(100.0, slices[0].total)
        assertTrue(kotlin.math.abs(slices[0].fraction - 1.0) < 1e-9)
    }

    @Test fun categorySlices_emptyWhenNoData() { assertTrue(categorySlices(emptyList(), null).isEmpty()) }

    // --- monthlyBuckets: grouped, chronological, skips unparseable dates ---
    @Test
    fun monthlyBuckets_groupsChronologicallyAndSkipsBadDates() {
        val buckets = monthlyBuckets(
            listOf(
                r("fuel", "05.08.2026", 100.0),
                r("meal", "20.07.2026", 200.0),
                r("fuel", "25.08.2026", 50.0),
                r("meal", "-", 999.0) // bozuk tarih -> hariç
            )
        )
        assertEquals(2, buckets.size)
        assertEquals("2026-07", buckets[0].key) // eski önce
        assertEquals(200.0, buckets[0].total)
        assertEquals("2026-08", buckets[1].key)
        assertEquals(150.0, buckets[1].total)
    }

    // --- distinctMonths: newest first ---
    @Test
    fun distinctMonths_newestFirst() {
        val months = distinctMonths(
            listOf(
                r("fuel", "05.07.2026", 1.0),
                r("meal", "05.08.2026", 1.0),
                r("fuel", "10.08.2026", 1.0),
                r("meal", "-", 1.0)
            )
        )
        assertEquals(listOf("2026-08", "2026-07"), months)
    }

    // --- monthShortLabel ---
    @Test fun monthLabel_turkish() { assertEquals("Ağu 2026", monthShortLabel("2026-08", "tr")) }
    @Test fun monthLabel_english() { assertEquals("Aug 2026", monthShortLabel("2026-08", "en")) }

    // --- formatTl: Turkish thousands grouping, rounded ---
    @Test fun formatTl_groupsThousands() { assertEquals("1.850", formatTl(1850.0)) }
    @Test fun formatTl_millions() { assertEquals("12.500", formatTl(12500.0)) }
    @Test fun formatTl_small() { assertEquals("999", formatTl(999.0)) }
    @Test fun formatTl_rounds() { assertEquals("46", formatTl(45.5)) }
    @Test fun formatTl_zero() { assertEquals("0", formatTl(0.0)) }
}
