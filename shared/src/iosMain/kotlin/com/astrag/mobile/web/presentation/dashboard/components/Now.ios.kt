package com.astrag.mobile.web.presentation.dashboard.components

import platform.Foundation.NSCalendar
import platform.Foundation.NSDate
import platform.Foundation.NSDateComponents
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

actual fun dateTimeToMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
    val components = NSDateComponents().apply {
        this.year = year.toLong()
        this.month = month.toLong()
        this.day = day.toLong()
        this.hour = hour.toLong()
        this.minute = minute.toLong()
        this.second = 0
    }
    val date = NSCalendar.currentCalendar.dateFromComponents(components) ?: NSDate()
    return (date.timeIntervalSince1970 * 1000).toLong()
}
