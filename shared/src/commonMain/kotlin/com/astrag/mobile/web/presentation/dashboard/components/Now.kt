package com.astrag.mobile.web.presentation.dashboard.components

expect fun nowMillis(): Long

/** Epoch zamanı formatlı tarih/saat metnine çevirir: "dd.MM.yyyy HH:mm" */
expect fun formatTimestamp(timeMillis: Long): String

/** Yerel tarih+saat alanlarını (cihazın saat dilimine göre) epoch ms'e çevirir. */
expect fun dateTimeToMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long
