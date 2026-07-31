package com.astrag.mobile.web.presentation.leaves

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.LeaveRequest
import com.astrag.mobile.web.presentation.navigation.Localization
import kotlinx.coroutines.launch
import kotlin.math.abs

// Platform bağımsız artık yıl ve ay günü bulucu
private fun getDaysInMonth(month: Int, year: Int): Int {
    return when (month) {
        2 -> if ((year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)) 29 else 28
        4, 6, 9, 11 -> 30
        else -> 31
    }
}

// Seçilen gün ve süreye göre bitiş tarihini otomatik hesaplayan helper
private fun calculateEndDate(startYear: Int, startMonth: Int, startDay: Int, durationDays: Int): String {
    var d = startDay + durationDays - 1
    var m = startMonth
    var y = startYear

    while (true) {
        val maxDays = getDaysInMonth(m, y)
        if (d <= maxDays) break
        d -= maxDays
        m += 1
        if (m > 12) {
            m = 1
            y += 1
        }
    }

    val dayStr = if (d < 10) "0$d" else "$d"
    val monthStr = if (m < 10) "0$m" else "$m"
    return "$y-$monthStr-$dayStr"
}

@Composable
fun LeaveRequestDialog(
    user: User,
    lang: String,
    onDismiss: () -> Unit,
    onSend: (LeaveRequest) -> Unit
) {
    val monthNames = if (lang == "en") {
        listOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
        )
    } else {
        listOf(
            "Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran",
            "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık"
        )
    }

    // Kaydırma listeleri verileri
    val daysList = (1..31).toList()
    val yearsList = (2025..2028).toList()

    // Başlangıç durumları (Varsayılan 1 Ağustos 2026)
    val dayListState = rememberLazyListState(initialFirstVisibleItemIndex = daysList.indexOf(1))
    val monthListState = rememberLazyListState(initialFirstVisibleItemIndex = 7) // Ağustos
    val yearListState = rememberLazyListState(initialFirstVisibleItemIndex = yearsList.indexOf(2026))

    val coroutineScope = rememberCoroutineScope()
    var durationDays by remember { mutableStateOf(3) }
    var tempReason by remember { mutableStateOf("") }

    // ====================================================================
    // MİLİMETRİK MERKEZ ELEMAN HESAPLAMA ALGORİTMASI (derivedStateOf)
    // ====================================================================

    val currentSelectedDayIndex by remember {
        derivedStateOf {
            val layoutInfo = dayListState.layoutInfo
            if (layoutInfo.visibleItemsInfo.isEmpty()) daysList.indexOf(1)
            else {
                // Seçim çizgilerinin tam ortası (Viewport Center)
                val containerCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                // Ortaya en yakın olan elemanın endeksini bul
                layoutInfo.visibleItemsInfo.minByOrNull {
                    abs((it.offset + it.size / 2) - containerCenter)
                }?.index ?: 0
            }
        }
    }

    val currentSelectedMonthIndex by remember {
        derivedStateOf {
            val layoutInfo = monthListState.layoutInfo
            if (layoutInfo.visibleItemsInfo.isEmpty()) 7
            else {
                val containerCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                layoutInfo.visibleItemsInfo.minByOrNull {
                    abs((it.offset + it.size / 2) - containerCenter)
                }?.index ?: 0
            }
        }
    }

    val currentSelectedYearIndex by remember {
        derivedStateOf {
            val layoutInfo = yearListState.layoutInfo
            if (layoutInfo.visibleItemsInfo.isEmpty()) yearsList.indexOf(2026)
            else {
                val containerCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                layoutInfo.visibleItemsInfo.minByOrNull {
                    abs((it.offset + it.size / 2) - containerCenter)
                }?.index ?: 0
            }
        }
    }

    // Seçilen net değerler (Merkez eleman hesaplamasından beslenir)
    val selectedDay = daysList[currentSelectedDayIndex.coerceIn(daysList.indices)]
    val selectedMonthIndex = currentSelectedMonthIndex.coerceIn(monthNames.indices)
    val selectedYear = yearsList[currentSelectedYearIndex.coerceIn(yearsList.indices)]

    // Bitiş tarihi otomatik hesaplama
    val calculatedEndDate = calculateEndDate(selectedYear, selectedMonthIndex + 1, selectedDay, durationDays)
    val startDateStr = "$selectedYear-${if(selectedMonthIndex + 1 < 10) "0${selectedMonthIndex + 1}" else selectedMonthIndex + 1}-${if(selectedDay < 10) "0$selectedDay" else selectedDay}"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = Localization.t("Yeni İzin Talebi", lang),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {

                Text(
                    text = Localization.t("İzin Başlangıç Tarihi", lang),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Gray
                )

                // 3 SÜTUNLU DİKEY TEKERLEKLİ SEÇİCİ (WHEEL PICKER)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .border(1.dp, Color(0xFFE0E0E0), RoundedCornerShape(8.dp))
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Seçim çizgileri (Mavi Çizgiler)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Divider(color = Color(0xFF1E88E5), thickness = 1.dp)
                        Spacer(modifier = Modifier.height(30.dp))
                        Divider(color = Color(0xFF1E88E5), thickness = 1.dp)
                    }

                    Row(modifier = Modifier.fillMaxSize()) {
                        // GÜN SEÇİCİ
                        LazyColumn(
                            state = dayListState,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            contentPadding = PaddingValues(vertical = 35.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            itemsIndexed(daysList) { index, day ->
                                val isSelected = index == currentSelectedDayIndex
                                Text(
                                    text = day.toString(),
                                    fontSize = if (isSelected) 16.sp else 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) Color(0xFF1E88E5) else Color.Gray,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            coroutineScope.launch { dayListState.animateScrollToItem(index) }
                                        }
                                        .padding(vertical = 4.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        // AY SEÇİCİ
                        LazyColumn(
                            state = monthListState,
                            modifier = Modifier.weight(1.5f).fillMaxHeight(),
                            contentPadding = PaddingValues(vertical = 35.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            itemsIndexed(monthNames) { index, name ->
                                val isSelected = index == currentSelectedMonthIndex
                                Text(
                                    text = name,
                                    fontSize = if (isSelected) 15.sp else 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) Color(0xFF1E88E5) else Color.Gray,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            coroutineScope.launch { monthListState.animateScrollToItem(index) }
                                        }
                                        .padding(vertical = 4.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        // YIL SEÇİCİ
                        LazyColumn(
                            state = yearListState,
                            modifier = Modifier.weight(1.2f).fillMaxHeight(),
                            contentPadding = PaddingValues(vertical = 35.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            itemsIndexed(yearsList) { index, yr ->
                                val isSelected = index == currentSelectedYearIndex
                                Text(
                                    text = yr.toString(),
                                    fontSize = if (isSelected) 16.sp else 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) Color(0xFF1E88E5) else Color.Gray,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            coroutineScope.launch { yearListState.animateScrollToItem(index) }
                                        }
                                        .padding(vertical = 4.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // 2. İZİN SÜRESİ SEÇİCİ
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Localization.t("İzin Süresi (Gün)", lang),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Gray
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { if (durationDays > 1) durationDays -= 1 }) {
                            Text("-", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = "$durationDays ${Localization.t("day", lang)}",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.Black,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                        TextButton(onClick = { durationDays += 1 }) {
                            Text("+", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // 3. HESAPLANAN DÖNÜŞ TARİHİ GÖSTERGESİ
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF5F5F5), RoundedCornerShape(6.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(Localization.t("İşe Dönüş Tarihi:", lang), fontSize = 12.sp, color = Color.Gray)
                        Text(
                            text = calculatedEndDate,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF2E7D32)
                        )
                    }
                }

                // 4. İZİN GEREKÇESİ (YAZI KUTUSU)
                OutlinedTextField(
                    value = tempReason,
                    onValueChange = { tempReason = it },
                    label = { Text(Localization.t("İzin Nedeni / Gerekçesi", lang)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.Black,
                        unfocusedTextColor = Color.Black
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (tempReason.isNotEmpty()) {
                        onSend(
                            LeaveRequest(
                                id = "lv_${(1000..9999).random()}",
                                workerName = user.name,
                                role = user.role,
                                startDate = startDateStr,
                                endDate = calculatedEndDate,
                                reason = tempReason,
                                status = "pending"
                            )
                        )
                    }
                }
            ) {
                Text(Localization.t("Talebi Gönder", lang))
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