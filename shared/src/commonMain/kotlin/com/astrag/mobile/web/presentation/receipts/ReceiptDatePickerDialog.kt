package com.astrag.mobile.web.presentation.receipts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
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
import com.astrag.mobile.web.presentation.navigation.Localization

private val ACCENT = Color(0xFF1E88E5)

/**
 * Beyaz zeminli, dokunmatik tek-tarih seçici takvim (fiş tarihi için).
 * Yıl ve ay okları ile gezinilir (yıl [minYear..maxYear] aralığında kısıtlı),
 * bir güne dokununca tarih (yıl, ay[1-12], gün) [onPick] ile bildirilir ve kapanır.
 * Böylece kullanıcı tarihi elle yazmaz; hiç okunmayan/yanlış okunan tarih de buradan seçilir.
 */
@Composable
fun ReceiptDatePickerDialog(
    lang: String,
    initial: Triple<Int, Int, Int>,
    minYear: Int,
    maxYear: Int,
    onPick: (Triple<Int, Int, Int>) -> Unit,
    onDismiss: () -> Unit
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
    var year by remember { mutableStateOf(initial.first.coerceIn(minYear, maxYear)) }
    var month by remember { mutableStateOf(initial.second.coerceIn(1, 12)) }

    val daysInMonth = getDaysInMonth(month, year)
    val offset = getFirstDayOfWeek(month, year)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (lang == "en") "Select date" else "Tarih Seç",
                fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Black,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Yıl gezinme (aralıkla kısıtlı)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { if (year > minYear) year -= 1 }, enabled = year > minYear) {
                        Text("‹", fontSize = 22.sp, color = if (year > minYear) ACCENT else Color(0xFFBDBDBD))
                    }
                    Text("$year", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                    TextButton(onClick = { if (year < maxYear) year += 1 }, enabled = year < maxYear) {
                        Text("›", fontSize = 22.sp, color = if (year < maxYear) ACCENT else Color(0xFFBDBDBD))
                    }
                }

                // Ay gezinme (yıl sınırındaysa taşmaz)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val canPrev = month > 1 || year > minYear
                    val canNext = month < 12 || year < maxYear
                    TextButton(
                        onClick = { if (month == 1) { if (year > minYear) { month = 12; year -= 1 } } else month -= 1 },
                        enabled = canPrev
                    ) { Text("‹", fontSize = 22.sp, color = if (canPrev) ACCENT else Color(0xFFBDBDBD)) }
                    Text(monthNames[month - 1], fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                    TextButton(
                        onClick = { if (month == 12) { if (year < maxYear) { month = 1; year += 1 } } else month += 1 },
                        enabled = canNext
                    ) { Text("›", fontSize = 22.sp, color = if (canNext) ACCENT else Color(0xFFBDBDBD)) }
                }

                // Hafta günleri
                Row(modifier = Modifier.fillMaxWidth()) {
                    weekDays.forEach { d ->
                        Text(
                            text = d, modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                            fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.Gray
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
                                    val isSelected = day == initial.third && month == initial.second && year == initial.first
                                    val isToday = day == todayD && month == todayM && year == todayY
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                if (isSelected) ACCENT else Color.Transparent,
                                                RoundedCornerShape(8.dp)
                                            )
                                            .border(
                                                1.dp,
                                                if (isToday && !isSelected) ACCENT.copy(alpha = 0.6f) else Color.Transparent,
                                                RoundedCornerShape(8.dp)
                                            )
                                            .clickable { onPick(Triple(year, month, day)) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "$day",
                                            fontSize = 13.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) Color.White else Color(0xFF212121)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(Localization.t("İptal", lang), color = Color.Gray)
            }
        },
        containerColor = Color.White
    )
}
