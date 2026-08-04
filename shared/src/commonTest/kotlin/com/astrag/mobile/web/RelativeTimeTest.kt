package com.astrag.mobile.web

import com.astrag.mobile.web.presentation.dashboard.components.relativeTime
import kotlin.test.Test
import kotlin.test.assertEquals

class RelativeTimeTest {

    private val now = 1_000_000_000_000L
    private fun ago(ms: Long) = now - ms

    private val sec = 1000L
    private val min = 60 * sec
    private val hour = 60 * min
    private val day = 24 * hour

    @Test fun justNow_underAMinute() { assertEquals("az önce", relativeTime(now, ago(5 * sec), "tr")) }
    @Test fun justNow_en() { assertEquals("just now", relativeTime(now, ago(5 * sec), "en")) }

    @Test fun minutes() { assertEquals("5 dk önce", relativeTime(now, ago(5 * min), "tr")) }
    @Test fun minutes_en() { assertEquals("5 min ago", relativeTime(now, ago(5 * min), "en")) }

    @Test fun hours() { assertEquals("2 sa önce", relativeTime(now, ago(2 * hour), "tr")) }
    @Test fun hours_en() { assertEquals("2 h ago", relativeTime(now, ago(2 * hour), "en")) }

    @Test fun days() { assertEquals("3 gün önce", relativeTime(now, ago(3 * day), "tr")) }
    @Test fun days_en() { assertEquals("3 d ago", relativeTime(now, ago(3 * day), "en")) }

    @Test fun oneMinuteBoundary() { assertEquals("1 dk önce", relativeTime(now, ago(min), "tr")) }
    @Test fun oneHourBoundary() { assertEquals("1 sa önce", relativeTime(now, ago(hour), "tr")) }
    @Test fun oneDayBoundary() { assertEquals("1 gün önce", relativeTime(now, ago(day), "tr")) }

    // Gelecekteki / negatif fark güvenli: "az önce"
    @Test fun futureIsJustNow() { assertEquals("az önce", relativeTime(now, now + 10_000, "tr")) }
}
