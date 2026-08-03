package com.astrag.mobile.web.presentation.dashboard.components

import java.util.Calendar

actual fun currentDate(): Triple<Int, Int, Int> {
    val c = Calendar.getInstance()
    return Triple(
        c.get(Calendar.YEAR),
        c.get(Calendar.MONTH) + 1, // Calendar.MONTH 0 tabanlı
        c.get(Calendar.DAY_OF_MONTH)
    )
}
