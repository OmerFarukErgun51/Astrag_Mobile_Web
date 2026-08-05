package com.astrag.mobile.web.presentation.leaves

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.LeaveRequest
import com.astrag.mobile.web.presentation.navigation.Localization

// ---- Tarih yardımcıları ----

private fun getDaysInMonth(month: Int, year: Int): Int = when (month) {
    2 -> if ((year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)) 29 else 28
    4, 6, 9, 11 -> 30
    else -> 31
}

private fun absoluteDay(year: Int, month: Int, day: Int): Int {
    var total = 0
    for (y in 2000 until year) total += if ((y % 4 == 0 && y % 100 != 0) || (y % 400 == 0)) 366 else 365
    for (m in 1 until month) total += getDaysInMonth(m, year)
    return total + day
}

private fun formatDate(year: Int, month: Int, day: Int): String {
    val d = if (day < 10) "0$day" else "$day"
    val m = if (month < 10) "0$month" else "$month"
    return "$year-$m-$d"
}

private fun isSunday(year: Int, month: Int, day: Int): Boolean {
    var m = month
    var y = year
    if (m < 3) {
        m += 12
        y -= 1
    }
    val k = y % 100
    val j = y / 100
    val h = (day + (13 * (m + 1)) / 5 + k + k / 4 + j / 4 + 5 * j) % 7
    return h == 1
}

private fun calculateWorkingDays(start: Triple<Int, Int, Int>, end: Triple<Int, Int, Int>): Int {
    val startAbs = absoluteDay(start.first, start.second, start.third)
    val endAbs = absoluteDay(end.first, end.second, end.third)
    if (endAbs < startAbs) return 0
    
    var count = 0
    var currY = start.first
    var currM = start.second
    var currD = start.third
    
    val totalSteps = endAbs - startAbs + 1
    for (i in 0 until totalSteps) {
        if (!isSunday(currY, currM, currD)) {
            count++
        }
        val maxDays = getDaysInMonth(currM, currY)
        if (currD < maxDays) {
            currD++
        } else {
            currD = 1
            if (currM < 12) {
                currM++
            } else {
                currM = 1
                currY++
            }
        }
    }
    return count
}

private fun parseDateString(dateStr: String): Triple<Int, Int, Int> {
    val parts = dateStr.split("-")
    if (parts.size == 3) {
        val y = parts[0].toIntOrNull() ?: 2026
        val m = parts[1].toIntOrNull() ?: 1
        val d = parts[2].toIntOrNull() ?: 1
        return Triple(y, m, d)
    }
    return Triple(2026, 1, 1)
}

@Composable
fun LeaveEditDialog(
    request: LeaveRequest,
    lang: String,
    todayStr: String,
    onDismiss: () -> Unit,
    onConfirm: (startDate: String, endDate: String, totalDays: Int) -> Unit
) {
    var start by remember { mutableStateOf(parseDateString(request.startDate)) }
    var end by remember { mutableStateOf(parseDateString(request.endDate)) }

    val totalDays = calculateWorkingDays(start, end)
    val startAbs = absoluteDay(start.first, start.second, start.third)
    val endAbs = absoluteDay(end.first, end.second, end.third)
    val validRange = endAbs >= startAbs && totalDays >= 1

    val isStartDateLocked = request.startDate < todayStr

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = Localization.t("İzin Tarihlerini Düzenle", lang),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                val instructionText = if (isStartDateLocked) {
                    if (lang == "en") "Start date has passed and is locked. Tap to select the new end date."
                    else "Başlangıç tarihi geçmişte kaldığı için kilitlidir. Sadece yeni bitiş tarihini değiştirebilirsiniz."
                } else {
                    Localization.t("Başlangıca, sonra bitişe dokun (tek gün için aynı güne dokun).", lang)
                }
                Text(
                    text = instructionText,
                    fontSize = 11.sp,
                    color = Color.Gray
                )
                DateRangeCalendarPicker(
                    lang = lang,
                    start = start,
                    end = end,
                    onRangeChange = { s, e -> start = s; end = e },
                    isStartDateLocked = isStartDateLocked
                )

                // TOPLAM GÜN ÖZETİ
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (validRange) Color(0xFFF5F5F5) else Color(0xFFFFEBEE),
                            RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(Localization.t("Toplam İzin", lang), fontSize = 12.sp, color = Color.Gray)
                        Text(
                            text = when {
                                endAbs < startAbs -> Localization.t("Bitiş, başlangıçtan önce olamaz", lang)
                                totalDays == 0 -> Localization.t("Seçili tarihlerde çalışma günü bulunmamaktadır (Pazar günleri hariç)", lang)
                                else -> "$totalDays ${Localization.t("gün", lang)} (Eski: ${request.totalDays} gün)"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (validRange) Color(0xFF2E7D32) else Color(0xFFC62828)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (validRange) {
                        onConfirm(
                            formatDate(start.first, start.second, start.third),
                            formatDate(end.first, end.second, end.third),
                            totalDays
                        )
                    }
                },
                enabled = validRange
            ) {
                Text(Localization.t("Kaydet", lang))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(Localization.t("Vazgeç", lang), color = Color.Red)
            }
        },
        containerColor = Color.White
    )
}
