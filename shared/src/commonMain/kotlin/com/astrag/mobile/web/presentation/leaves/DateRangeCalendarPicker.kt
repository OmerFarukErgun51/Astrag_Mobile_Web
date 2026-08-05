package com.astrag.mobile.web.presentation.leaves

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.presentation.dashboard.components.currentDate
import com.astrag.mobile.web.presentation.dashboard.components.getDaysInMonth
import com.astrag.mobile.web.presentation.dashboard.components.getFirstDayOfWeek

private val ACCENT = Color(0xFF1E88E5)

private fun keyOf(y: Int, m: Int, d: Int): String {
    val mm = if (m < 10) "0$m" else "$m"
    val dd = if (d < 10) "0$d" else "$d"
    return "$y-$mm-$dd"
}

/**
 * Dokunmatik tarih aralığı seçici (açık temalı — beyaz izin penceresi içinde kullanılır).
 * Başlangıca dokun → bitişe dokun; aradaki günler işaretlenir. Aynı güne iki kez = tek gün.
 * Tarihler (yıl, ay[1-12], gün) Triple olarak dışarı bildirilir.
 */
@Composable
fun DateRangeCalendarPicker(
    lang: String,
    start: Triple<Int, Int, Int>,
    end: Triple<Int, Int, Int>,
    onRangeChange: (start: Triple<Int, Int, Int>, end: Triple<Int, Int, Int>) -> Unit,
    isStartDateLocked: Boolean = false
) {
    val monthNames = if (lang == "en")
        listOf("January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December")
    else
        listOf("Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran",
            "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık")

    val weekDays = if (lang == "en")
        listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    else
        listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz")

    val (todayY, todayM, todayD) = remember { currentDate() }
    var year by remember { mutableStateOf(start.first) }
    var month by remember { mutableStateOf(start.second) }
    // Aralık seçimi için sabit uç: null ise bir sonraki dokunuş yeni aralık başlatır.
    var anchor by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }

    val startKey = keyOf(start.first, start.second, start.third)
    val endKey = keyOf(end.first, end.second, end.third)

    val daysInMonth = getDaysInMonth(month, year)
    val offset = getFirstDayOfWeek(month, year)

    Column(modifier = Modifier.fillMaxWidth()) {
        // Ay başlığı + gezinme
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { if (month == 1) { month = 12; year -= 1 } else month -= 1 }) {
                Text("‹", fontSize = 22.sp, color = ACCENT)
            }
            Text("${monthNames[month - 1]} $year", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.Black)
            TextButton(onClick = { if (month == 12) { month = 1; year += 1 } else month += 1 }) {
                Text("›", fontSize = 22.sp, color = ACCENT)
            }
        }

        // Hafta günleri
        Row(modifier = Modifier.fillMaxWidth()) {
            weekDays.forEach { d ->
                Text(
                    text = d,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.Gray
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        val totalCells = daysInMonth + offset
        val rows = (totalCells + 6) / 7
        for (r in 0 until rows) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (c in 0 until 7) {
                    val cellIndex = r * 7 + c
                    val day = cellIndex - offset + 1
                    Box(
                        modifier = Modifier.weight(1f).height(40.dp).padding(2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (day in 1..daysInMonth) {
                            val dayKey = keyOf(year, month, day)
                            val isEndpoint = dayKey == startKey || dayKey == endKey
                            val inRange = dayKey in startKey..endKey
                            val isToday = day == todayD && month == todayM && year == todayY

                            val bg = when {
                                isEndpoint -> ACCENT
                                inRange -> ACCENT.copy(alpha = 0.15f)
                                else -> Color.Transparent
                            }
                            val txtColor = when {
                                isEndpoint -> Color.White
                                else -> Color(0xFF212121)
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(bg, RoundedCornerShape(8.dp))
                                    .border(
                                        1.dp,
                                        if (isToday && !isEndpoint) ACCENT.copy(alpha = 0.6f) else Color.Transparent,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable {
                                        val picked = Triple(year, month, day)
                                        if (isStartDateLocked) {
                                            val startKey = keyOf(start.first, start.second, start.third)
                                            if (dayKey >= startKey) {
                                                onRangeChange(start, picked)
                                            }
                                        } else {
                                            val a = anchor
                                            if (a == null) {
                                                anchor = picked
                                                onRangeChange(picked, picked)
                                            } else {
                                                val aKey = keyOf(a.first, a.second, a.third)
                                                if (dayKey >= aKey) onRangeChange(a, picked) else onRangeChange(picked, a)
                                                anchor = null
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$day",
                                    fontSize = 13.sp,
                                    fontWeight = if (isEndpoint) FontWeight.Bold else FontWeight.Normal,
                                    color = txtColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
