package com.astrag.mobile.web.presentation.dashboard.components

expect fun nowMillis(): Long

/** Epoch zamanı formatlı tarih/saat metnine çevirir: "dd.MM.yyyy HH:mm" */
expect fun formatTimestamp(timeMillis: Long): String
