package com.astrag.mobile.web.presentation.leaves

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.astrag.mobile.web.presentation.dashboard.components.currentDate
import com.astrag.mobile.web.presentation.navigation.Localization
import kotlinx.coroutines.launch
import kotlin.math.abs

// ---- Tarih yardımcıları ----

private fun getDaysInMonth(month: Int, year: Int): Int = when (month) {
    2 -> if ((year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)) 29 else 28
    4, 6, 9, 11 -> 30
    else -> 31
}

/** 2000'den bu yana toplam gün sayısı — iki tarih arasındaki farkı hesaplamak için. */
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

/** Bir tekerlek listesinin ortadaki (seçili) elemanının endeksi. */
private fun centerIndex(state: LazyListState, fallback: Int): Int {
    val info = state.layoutInfo
    if (info.visibleItemsInfo.isEmpty()) return fallback
    val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
    return info.visibleItemsInfo.minByOrNull { abs((it.offset + it.size / 2) - center) }?.index ?: fallback
}

@Composable
fun LeaveRequestDialog(
    user: User,
    lang: String,
    onDismiss: () -> Unit,
    onSend: (LeaveRequest) -> Unit,
    employeeName: String? = null,
    validationError: String? = null,
    existingWorkerLeaves: List<LeaveRequest> = emptyList()
) {
    val monthNames = if (lang == "en") {
        listOf("January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December")
    } else {
        listOf("Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran",
            "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık")
    }

    // İzin türleri (diğer şirketlerdeki gibi). Seçim zorunlu değil: hiçbiri seçilmezse
    // kullanıcı altta kendi gerekçesini yazar.
    val leaveTypes = listOf("Yıllık İzin", "Mazeret İzni", "Hastalık İzni", "Ücretsiz İzin")
    var selectedType by remember { mutableStateOf<String?>(null) }

    // Başlangıç ve bitiş tarihleri: varsayılan olarak BUGÜN (tek gün = 1 gün)
    val today = remember { currentDate() }
    var start by remember { mutableStateOf(today) } // (yıl, ay, gün)
    var end by remember { mutableStateOf(today) }

    // Tür seçilmediğinde kullanılan serbest gerekçe
    var reason by remember { mutableStateOf("") }

    // Toplam gün (başlangıç ve bitiş dahil, Pazar günleri hariç). Bitiş başlangıçtan önceyse geçersiz.
    val totalDays = calculateWorkingDays(start, end)
    val startAbs = absoluteDay(start.first, start.second, start.third)
    val endAbs = absoluteDay(end.first, end.second, end.third)
    val validRange = endAbs >= startAbs && totalDays >= 1
    // Bir tür seçilmişse (eski mantık) ya da serbest gerekçe yazılmışsa gönderilebilir
    val error = validationError ?: if (com.astrag.mobile.web.domain.overlapsWorkerLeave(existingWorkerLeaves,
        formatDate(start.first, start.second, start.third), formatDate(end.first, end.second, end.third))) "Bu işçinin seçili tarihlerde başka bir izni var." else null
    val canSend = validRange && (selectedType != null || reason.isNotBlank()) && error == null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (employeeName != null) "İşçi İzni Kaydet" else Localization.t("Yeni İzin Talebi", lang),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                employeeName?.let { Text("İşçi: $it", color = Color.Black, fontWeight = FontWeight.Bold) }
                error?.let { Text(it, color = Color(0xFFC62828)) }
                // 1. İZİN TÜRÜ (2x2 seçim)
                SectionLabel(Localization.t("İzin Türü", lang))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    leaveTypes.chunked(2).forEach { rowTypes ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            rowTypes.forEach { type ->
                                val isSel = type == selectedType
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(
                                            if (isSel) Color(0xFF1E88E5).copy(alpha = 0.12f) else Color(0xFFF5F5F5),
                                            RoundedCornerShape(8.dp)
                                        )
                                        .border(
                                            1.dp,
                                            if (isSel) Color(0xFF1E88E5) else Color(0xFFE0E0E0),
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable { selectedType = if (selectedType == type) null else type }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = Localization.t(type, lang),
                                        fontSize = 12.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSel) Color(0xFF1E88E5) else Color.DarkGray
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. TARİH ARALIĞI (dokunmatik takvim: başlangıca ve bitişe dokun)
                SectionLabel(Localization.t("Tarih Aralığı", lang))
                Text(
                    text = Localization.t("Başlangıca, sonra bitişe dokun (tek gün için aynı güne dokun).", lang),
                    fontSize = 11.sp,
                    color = Color.Gray
                )
                DateRangeCalendarPicker(
                    lang = lang,
                    start = start,
                    end = end,
                    onRangeChange = { s, e -> start = s; end = e }
                )

                // 4. TOPLAM GÜN ÖZETİ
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
                                else -> "$totalDays ${Localization.t("gün", lang)}"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (validRange) Color(0xFF2E7D32) else Color(0xFFC62828)
                        )
                    }
                }

                // 5. GEREKÇE — yalnızca yukarıdan bir tür seçilmediyse istenir
                if (selectedType == null) {
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(Localization.t("İzin Nedeni / Gerekçesi", lang)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.Black,
                            unfocusedTextColor = Color.Black
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (canSend) {
                        onSend(
                            LeaveRequest(
                                id = "", // benzersiz ID App.kt'de atanır (çakışmasız)
                                workerName = "${user.name} ${user.surname}".trim(),
                                workerEmail = user.email,
                                role = user.role,
                                startDate = formatDate(start.first, start.second, start.third),
                                endDate = formatDate(end.first, end.second, end.third),
                                reason = reason.trim(),
                                status = "pending",
                                leaveType = selectedType ?: "Diğer",
                                totalDays = totalDays
                            )
                        )
                    }
                },
                enabled = canSend
            ) {
                Text(if (employeeName != null) "İzni Kaydet" else Localization.t("Talebi Gönder", lang))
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

@Composable
private fun SectionLabel(text: String) {
    Text(text = text, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
}

/**
 * 3 sütunlu (gün / ay / yıl) tekerlek tarih seçici.
 * Ortadaki eleman seçili kabul edilir; değişince [onChanged] tetiklenir.
 */
@Composable
private fun DateWheelPicker(
    monthNames: List<String>,
    initialYear: Int,
    initialMonthIndex: Int,
    initialDay: Int,
    onChanged: (year: Int, monthIndex: Int, day: Int) -> Unit
) {
    val daysList = (1..31).toList()
    val yearsList = (2025..2030).toList()

    val dayState = rememberLazyListState(initialFirstVisibleItemIndex = (initialDay - 1).coerceIn(daysList.indices))
    val monthState = rememberLazyListState(initialFirstVisibleItemIndex = initialMonthIndex.coerceIn(monthNames.indices))
    val yearState = rememberLazyListState(
        initialFirstVisibleItemIndex = yearsList.indexOf(initialYear).coerceAtLeast(0)
    )
    val scope = rememberCoroutineScope()

    val dayIdx by remember { derivedStateOf { centerIndex(dayState, (initialDay - 1)) } }
    val monthIdx by remember { derivedStateOf { centerIndex(monthState, initialMonthIndex) } }
    val yearIdx by remember { derivedStateOf { centerIndex(yearState, yearsList.indexOf(initialYear).coerceAtLeast(0)) } }

    val day = daysList[dayIdx.coerceIn(daysList.indices)]
    val monthIndex = monthIdx.coerceIn(monthNames.indices)
    val year = yearsList[yearIdx.coerceIn(yearsList.indices)]

    LaunchedEffect(day, monthIndex, year) { onChanged(year, monthIndex, day) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(110.dp)
            .border(1.dp, Color(0xFFE0E0E0), RoundedCornerShape(8.dp))
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        // Seçim çizgileri
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = Color(0xFF1E88E5), thickness = 1.dp)
            Spacer(modifier = Modifier.height(30.dp))
            HorizontalDivider(color = Color(0xFF1E88E5), thickness = 1.dp)
        }

        Row(modifier = Modifier.fillMaxSize()) {
            WheelColumn(
                items = daysList.map { it.toString() },
                selectedIndex = dayIdx,
                weight = 1f,
                state = dayState,
                onItemClick = { idx -> scope.launch { dayState.animateScrollToItem(idx) } }
            )
            WheelColumn(
                items = monthNames,
                selectedIndex = monthIdx,
                weight = 1.5f,
                state = monthState,
                onItemClick = { idx -> scope.launch { monthState.animateScrollToItem(idx) } }
            )
            WheelColumn(
                items = yearsList.map { it.toString() },
                selectedIndex = yearIdx,
                weight = 1.2f,
                state = yearState,
                onItemClick = { idx -> scope.launch { yearState.animateScrollToItem(idx) } }
            )
        }
    }
}

@Composable
private fun RowScope.WheelColumn(
    items: List<String>,
    selectedIndex: Int,
    weight: Float,
    state: LazyListState,
    onItemClick: (Int) -> Unit
) {
    LazyColumn(
        state = state,
        modifier = Modifier.weight(weight).fillMaxHeight(),
        contentPadding = PaddingValues(vertical = 35.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        itemsIndexed(items) { index, label ->
            val isSelected = index == selectedIndex
            Text(
                text = label,
                fontSize = if (isSelected) 16.sp else 12.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                color = if (isSelected) Color(0xFF1E88E5) else Color.Gray,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onItemClick(index) }
                    .padding(vertical = 4.dp),
                textAlign = TextAlign.Center
            )
        }
    }
}
