package com.astrag.mobile.web.presentation.dashboard.components

actual fun nowMillis(): Long = System.currentTimeMillis()

actual fun formatTimestamp(timeMillis: Long): String {
    val sdf = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.getDefault())
    return sdf.format(java.util.Date(timeMillis))
}
