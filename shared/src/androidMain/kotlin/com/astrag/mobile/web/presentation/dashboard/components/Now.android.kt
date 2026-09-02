package com.astrag.mobile.web.presentation.dashboard.components

actual fun nowMillis(): Long = System.currentTimeMillis()

actual fun formatTimestamp(timeMillis: Long): String {
    val sdf = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.getDefault())
    return sdf.format(java.util.Date(timeMillis))
}

actual fun dateTimeToMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
    val cal = java.util.Calendar.getInstance()
    cal.set(year, month - 1, day, hour, minute, 0)
    cal.set(java.util.Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}
