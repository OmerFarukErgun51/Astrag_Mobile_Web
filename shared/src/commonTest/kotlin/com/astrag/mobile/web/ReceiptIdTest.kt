package com.astrag.mobile.web

import com.astrag.mobile.web.domain.model.Receipt
import com.astrag.mobile.web.presentation.receipts.nextReceiptId
import kotlin.test.Test
import kotlin.test.assertEquals

class ReceiptIdTest {

    private fun r(id: String, cat: String): Receipt =
        Receipt(id = id, category = cat, date = "01.08.2026", amount = 1.0, uploadedBy = "u", vendor = "v")

    @Test fun firstIdWhenEmpty() { assertEquals("FIS-00001", nextReceiptId(emptyList())) }

    @Test
    fun incrementsFromMaxAcrossCategories() {
        // Kategori önemli değil; ID kategoriden bağımsız artar.
        val existing = listOf(r("FIS-00001", "meal"), r("FIS-00002", "fuel"))
        assertEquals("FIS-00003", nextReceiptId(existing))
    }

    @Test
    fun usesMaxNotCount() {
        // Aradan silinmiş olsa bile en büyük numaradan devam eder (tekrar üretmez).
        val existing = listOf(r("FIS-00001", "meal"), r("FIS-00007", "transport"))
        assertEquals("FIS-00008", nextReceiptId(existing))
    }

    @Test
    fun ignoresMalformedIds() {
        val existing = listOf(r("", "meal"), r("FIS-00005", "fuel"), r("weird", "material"))
        assertEquals("FIS-00006", nextReceiptId(existing))
    }
}
