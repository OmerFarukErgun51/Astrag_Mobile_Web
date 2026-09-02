package com.astrag.mobile.web.presentation.dashboard.components

import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.currentLocale
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.dateWithTimeIntervalSince1970

actual fun nowMillis(): Long = (NSDate().timeIntervalSince1970 * 1000).toLong()

actual fun formatTimestamp(timeMillis: Long): String {
    val date = NSDate.dateWithTimeIntervalSince1970(timeMillis / 1000.0)
    val formatter = NSDateFormatter().apply {
        dateFormat = "dd.MM.yyyy HH:mm"
        locale = NSLocale.currentLocale
    }
    return formatter.stringFromDate(date)
}
