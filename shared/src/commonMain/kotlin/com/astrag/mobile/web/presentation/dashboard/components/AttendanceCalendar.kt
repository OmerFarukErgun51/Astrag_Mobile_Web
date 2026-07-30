package com.astrag.mobile.web.presentation.dashboard.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AttendanceCalendar() {
    // Temmuz 2026 için örnek puantaj verisi
    val workedDays = setOf(1, 2, 3, 6, 7, 8, 9, 10, 13, 14, 15, 16, 17, 20, 21, 22, 23, 24)
    val leaveDays = setOf(27, 28, 29)
    val weekendDays = setOf(4, 5, 11, 12, 18, 19, 25, 26)

    // Temmuz 2026 Çarşamba günü başlıyor (Öncesindeki boşluk sayısı = 2 gün)
    val firstDayOffset = 2
    val totalDaysInMonth = 31
    val daysList = (1..totalDaysInMonth).toList()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .border(1.dp, Color(0xFF333333), RoundedCornerShape(12.dp)),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF262626))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Takvim Başlığı
            Text(
                text = "Temmuz 2026 - Çalışma Takvimi",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            // Haftanın Günleri Başlıkları
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val weekdays = listOf("Pt", "Sa", "Ça", "Pe", "Cu", "Ct", "Pz")
                weekdays.forEach { day ->
                    Text(
                        text = day,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.Gray,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Takvim Izgarası (Grid)
            val totalCells = totalDaysInMonth + firstDayOffset
            val rows = (totalCells + 6) / 7

            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                for (row in 0 until rows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        for (col in 0 until 7) {
                            val cellIndex = row * 7 + col
                            val dayNumber = cellIndex - firstDayOffset + 1

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                if (cellIndex >= firstDayOffset && dayNumber <= totalDaysInMonth) {
                                    // Gün Hücresi Durum Renkleri
                                    val (bgColor, textColor) = when {
                                        workedDays.contains(dayNumber) -> Color(0xFF2E7D32) to Color.White   // Çalıştı (Yeşil)
                                        leaveDays.contains(dayNumber) -> Color(0xFFEF6C00) to Color.White    // İzinli (Turuncu)
                                        weekendDays.contains(dayNumber) -> Color(0xFF1565C0) to Color.White  // Hafta Sonu (Mavi)
                                        else -> Color.Transparent to Color.LightGray                         // Gelecek / Belirsiz
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .background(bgColor, CircleShape)
                                            .border(
                                                width = if (bgColor == Color.Transparent) 1.dp else 0.dp,
                                                color = Color.DarkGray,
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = dayNumber.toString(),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = textColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Takvim Açıklama Renkleri (Legend)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                LegendItem("Çalıştı", Color(0xFF2E7D32))
                LegendItem("İzinli", Color(0xFFEF6C00))
                LegendItem("Tatil", Color(0xFF1565C0))
            }
        }
    }
}

@Composable
fun LegendItem(text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color, CircleShape)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = text, fontSize = 11.sp, color = Color.LightGray)
    }
}