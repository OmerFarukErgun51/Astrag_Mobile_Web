package com.astrag.mobile.web.presentation.admin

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
import com.astrag.mobile.web.presentation.dashboard.components.dateTimeToMillis
import com.astrag.mobile.web.presentation.dashboard.components.getDaysInMonth
import com.astrag.mobile.web.presentation.dashboard.components.getFirstDayOfWeek
import com.astrag.mobile.web.presentation.navigation.Localization

private val ACCENT = Color(0xFF1E88E5)

/**
 * Bakım modu bitiş zamanı seçici: gün takvimi + saat/dakika step düğmeleriyle tek dokunmatik
 * ekranda tarih VE saat birlikte seçilir, "Onayla" ile epoch ms olarak bildirilir. Her açılışta
 * "şimdi"den (+1 saat) başlar — önceki seçim geri okunmaz, sadeliği korumak için.
 */
@Composable
fun MaintenanceEndTimePickerDialog(
    lang: String,
    onConfirm: (Long) -> Unit,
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
    val minYear = todayY
    val maxYear = todayY + 2

    var year by remember { mutableStateOf(todayY) }
    var month by remember { mutableStateOf(todayM) }
    var day by remember { mutableStateOf(todayD) }
    var hour by remember { mutableStateOf(0) }
    var minute by remember { mutableStateOf(0) }

    val daysInMonth = getDaysInMonth(month, year)
    val offset = getFirstDayOfWeek(month, year)
    // Ay/yıl gezinmesi seçili günü geçersiz kılabilir (ör. 31'i seçip Şubat'a geçmek) —
    // her zaman geçerli aya sığdırılmış günü kullan (state'i geriye yazmadan, salt okunur klips).
    val effectiveDay = day.coerceAtMost(daysInMonth)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (lang == "en") "Select end date & time" else "Bitiş Tarihi ve Saati",
                fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Black,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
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
                            val d = cellIndex - offset + 1
                            Box(
                                modifier = Modifier.weight(1f).height(38.dp).padding(2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (d in 1..daysInMonth) {
                                    val isSelected = d == effectiveDay
                                    val isToday = d == todayD && month == todayM && year == todayY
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
                                            .clickable { day = d },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "$d",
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

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TimeStepper(
                        value = hour,
                        range = 0..23,
                        label = Localization.t("Saat", lang),
                        onChange = { hour = it }
                    )
                    Text(":", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.Black,
                        modifier = Modifier.padding(horizontal = 8.dp))
                    TimeStepper(
                        value = minute,
                        range = 0..59,
                        step = 5,
                        label = Localization.t("Dakika", lang),
                        onChange = { minute = it }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(dateTimeToMillis(year, month, effectiveDay, hour, minute))
            }) { Text(Localization.t("Onayla", lang), color = ACCENT, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(Localization.t("İptal", lang), color = Color.Gray)
            }
        },
        containerColor = Color.White
    )
}

/** [value] range içinde [step] adımıyla döngüsel (wrap-around) ilerler: max sonrası min'e, min öncesi max'a sarar. */
private fun IntRange.wrap(value: Int, delta: Int): Int {
    val span = last - first + 1
    return first + (((value - first + delta) % span) + span) % span
}

@Composable
private fun TimeStepper(
    value: Int,
    range: IntRange,
    label: String,
    onChange: (Int) -> Unit,
    step: Int = 1
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 10.sp, color = Color.Gray)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onChange(range.wrap(value, -step)) }) {
                Text("−", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = ACCENT)
            }
            Text(
                text = value.toString().padStart(2, '0'),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black,
                modifier = Modifier.width(32.dp),
                textAlign = TextAlign.Center
            )
            TextButton(onClick = { onChange(range.wrap(value, step)) }) {
                Text("+", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = ACCENT)
            }
        }
    }
}
