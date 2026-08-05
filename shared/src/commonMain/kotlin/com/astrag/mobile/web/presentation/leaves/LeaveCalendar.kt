package com.astrag.mobile.web.presentation.leaves

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import com.astrag.mobile.web.presentation.components.AppCard
import com.astrag.mobile.web.presentation.dashboard.components.currentDate
import com.astrag.mobile.web.presentation.dashboard.components.getDaysInMonth
import com.astrag.mobile.web.presentation.dashboard.components.getFirstDayOfWeek

private val PENDING = Color(0xFFFFA726)

private fun roleNameTr(role: String): String = when (role) {
    "manager" -> "Yönetici"
    "hr" -> "İK"
    "engineer" -> "Mühendis"
    "foreman" -> "Formen"
    "worker" -> "İşçi"
    else -> "Atanmadı"
}

/**
 * İzin takvimi: onaylı/bekleyen izinleri aylık grid üzerinde gösterir.
 * Bir güne dokununca o gün izinli olanların listesi açılır.
 * Tarihler "YYYY-AA-GG" formatında olduğu için string karşılaştırması kronolojiktir.
 */
@Composable
fun LeaveCalendar(requests: List<LeaveRequest>, lang: String) {
    // Reddedilenler takvimi etkilemez.
    val active = requests.filter { it.status == "approved" || it.status == "pending" }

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
    var year by remember { mutableStateOf(todayY) }
    var month by remember { mutableStateOf(todayM) }
    var selectedDay by remember { mutableStateOf<Int?>(null) }

    fun pad(n: Int) = if (n < 10) "0$n" else "$n"
    fun dayStr(d: Int) = "$year-${pad(month)}-${pad(d)}"
    fun leavesOn(d: Int): List<LeaveRequest> {
        val s = dayStr(d)
        return active.filter { it.startDate <= s && s <= it.endDate }
    }

    val daysInMonth = getDaysInMonth(month, year)
    val offset = getFirstDayOfWeek(month, year) // 0 = Pazartesi

    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Ay başlığı + gezinme
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = {
                    if (month == 1) { month = 12; year -= 1 } else month -= 1
                }) { Text("‹", fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurface) }

                Text(
                    text = "${monthNames[month - 1]} $year",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                TextButton(onClick = {
                    if (month == 12) { month = 1; year += 1 } else month += 1
                }) { Text("›", fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurface) }
            }

            Spacer(Modifier.height(8.dp))

            // Hafta günleri başlığı
            Row(modifier = Modifier.fillMaxWidth()) {
                weekDays.forEach { d ->
                    Text(
                        text = d,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            // Gün ızgarası
            val totalCells = daysInMonth + offset
            val rows = (totalCells + 6) / 7
            for (r in 0 until rows) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (c in 0 until 7) {
                        val cellIndex = r * 7 + c
                        val day = cellIndex - offset + 1
                        Box(
                            modifier = Modifier.weight(1f).height(46.dp).padding(2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (day in 1..daysInMonth) {
                                val leaves = leavesOn(day)
                                val approved = leaves.count { it.status == "approved" }
                                val pending = leaves.count { it.status == "pending" }
                                val isToday = day == todayD && month == todayM && year == todayY

                                val cellBg = when {
                                    approved > 0 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                    else -> Color.Transparent
                                }
                                val cellBorder = when {
                                    approved > 0 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                    pending > 0 -> PENDING.copy(alpha = 0.6f)
                                    isToday -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
                                    else -> Color.Transparent
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(cellBg, RoundedCornerShape(8.dp))
                                        .border(1.dp, cellBorder, RoundedCornerShape(8.dp))
                                        .let { m -> if (leaves.isNotEmpty()) m.clickable { selectedDay = day } else m }
                                        .padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "$day",
                                        fontSize = 13.sp,
                                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                    val total = approved + pending
                                    if (total > 0) {
                                        Spacer(Modifier.height(2.dp))
                                        Box(
                                            modifier = Modifier
                                                .background(
                                                    if (approved > 0) MaterialTheme.colorScheme.primary else PENDING,
                                                    RoundedCornerShape(6.dp)
                                                )
                                                .padding(horizontal = 5.dp)
                                        ) {
                                            Text(
                                                text = "$total",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (approved > 0) Color.White else Color.Black
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Açıklama (legend)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(12.dp).background(
                        MaterialTheme.colorScheme.primary, RoundedCornerShape(3.dp)
                    )
                )
                Spacer(Modifier.width(6.dp))
                Text(if (lang == "en") "Approved" else "Onaylı", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(16.dp))
                Box(
                    Modifier.size(12.dp).border(1.dp, PENDING, RoundedCornerShape(3.dp))
                )
                Spacer(Modifier.width(6.dp))
                Text(if (lang == "en") "Pending" else "Bekliyor", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    // Gün detay penceresi
    selectedDay?.let { d ->
        val dayLeaves = leavesOn(d)
        AlertDialog(
            onDismissRequest = { selectedDay = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "$d ${monthNames[month - 1]} — ${if (lang == "en") "On leave" else "İzinliler"} (${dayLeaves.size})",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column {
                    dayLeaves.forEach { req ->
                        val statusTr = when (req.status) {
                            "approved" -> if (lang == "en") "Approved" else "Onaylı"
                            else -> if (lang == "en") "Pending" else "Bekliyor"
                        }
                        val statusColor = if (req.status == "approved")
                            MaterialTheme.colorScheme.primary else PENDING
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${req.workerName} · ${roleNameTr(req.role)}",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = req.leaveType,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .background(statusColor.copy(alpha = 0.18f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(statusTr, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = statusColor)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedDay = null }) {
                    Text(if (lang == "en") "Close" else "Kapat")
                }
            }
        )
    }
}
