package com.astrag.mobile.web

import com.astrag.mobile.web.presentation.receipts.normalizeReceiptDate
import com.astrag.mobile.web.presentation.receipts.parseReceiptText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReceiptOcrTest {

    private val year = 2026

    // --- normalizeReceiptDate: geçerli tarihler ---
    @Test fun date_dayFirst() { assertEquals("13.05.2026", normalizeReceiptDate("13.05.2026", year)) }
    @Test fun date_slashSeparator() { assertEquals("04.08.2026", normalizeReceiptDate("04/08/2026", year)) }
    @Test fun date_padsAndTwoDigitYear() { assertEquals("01.01.2026", normalizeReceiptDate("1.1.26", year)) }
    @Test fun date_yearFirst() { assertEquals("04.08.2026", normalizeReceiptDate("2026-08-04", year)) }
    @Test fun date_lastYearAllowed() { assertEquals("15.12.2025", normalizeReceiptDate("15.12.2025", year)) }

    // --- normalizeReceiptDate: geçersiz / makul olmayan → null ---
    @Test fun date_invalidMonth13() { assertNull(normalizeReceiptDate("13.13.2026", year)) }
    @Test fun date_invalidMonthSecondPos() { assertNull(normalizeReceiptDate("05.13.2026", year)) }
    @Test fun date_yearTooOld() { assertNull(normalizeReceiptDate("01.01.2020", year)) }
    @Test fun date_yearTooFar() { assertNull(normalizeReceiptDate("01.01.2030", year)) }
    @Test fun date_blank() { assertNull(normalizeReceiptDate("", year)) }
    @Test fun date_noDate() { assertNull(normalizeReceiptDate("SATIS FISI", year)) }

    // Boşlukla ayrılmış alakasız rakamlar tarih SANILMAMALI (sahte tarih üretimi engeli)
    @Test fun date_whitespaceNotStitched() { assertNull(normalizeReceiptDate("13 05 2026", year)) }
    @Test fun date_scatteredNumbers() { assertNull(normalizeReceiptDate("FIS NO 13 KASA 05 SAAT 2026", year)) }

    // --- parseReceiptText: makul tarihi bulur, tutarı tarih sanmaz ---
    @Test
    fun parse_readsPlausibleDateAndAmount() {
        val raw = """
            MARKET A.S.
            TARIH: 04.08.2026
            GENEL TOPLAM 1.850,00
        """.trimIndent()
        val res = parseReceiptText(raw, year)
        assertEquals("04.08.2026", res.date)
        assertEquals(1850.0, res.amount)
    }

    @Test
    fun parse_amountIsNotMistakenForDate() {
        // Tarih yok; büyük para benzeri sayı var → tarih null olmalı, amount okunmalı.
        val raw = """
            AKARYAKIT
            GENEL TOPLAM 1.850,00
        """.trimIndent()
        val res = parseReceiptText(raw, year)
        assertNull(res.date)
        assertEquals(1850.0, res.amount)
    }
}
