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
    onSend: (LeaveRequest) -> Unit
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

    // Başlangıç ve bitiş tarihleri kullanıcı tarafından belirlenir (varsayılan: aynı gün = 1 gün)
    var start by remember { mutableStateOf(Triple(2026, 8, 1)) } // (yıl, ay, gün)
    var end by remember { mutableStateOf(Triple(2026, 8, 1)) }

    // Tür seçilmediğinde kullanılan serbest gerekçe
    var reason by remember { mutableStateOf("") }

    // Toplam gün (başlangıç ve bitiş dahil). Bitiş başlangıçtan önceyse geçersiz.
    val totalDays = absoluteDay(end.first, end.second, end.third) -
            absoluteDay(start.first, start.second, start.third) + 1
    val validRange = totalDays >= 1
    // Bir tür seçilmişse (eski mantık) ya da serbest gerekçe yazılmışsa gönderilebilir
    val canSend = validRange && (selectedType != null || reason.isNotBlank())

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
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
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

                // 2. BAŞLANGIÇ TARİHİ
                SectionLabel(Localization.t("Başlangıç Tarihi", lang))
                DateWheelPicker(
                    monthNames = monthNames,
                    initialYear = start.first,
                    initialMonthIndex = start.second - 1,
                    initialDay = start.third,
                    onChanged = { y, mi, d -> start = Triple(y, mi + 1, d) }
                )

                // 3. BİTİŞ TARİHİ
                SectionLabel(Localization.t("Bitiş Tarihi", lang))
                DateWheelPicker(
                    monthNames = monthNames,
                    initialYear = end.first,
                    initialMonthIndex = end.second - 1,
                    initialDay = end.third,
                    onChanged = { y, mi, d -> end = Triple(y, mi + 1, d) }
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
                            text = if (validRange) "$totalDays ${Localization.t("gün", lang)}"
                            else Localization.t("Bitiş, başlangıçtan önce olamaz", lang),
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
                                id = "lv_${(1000..9999).random()}",
                                workerName = user.name,
                                role = user.role,
                                startDate = formatDate(start.first, start.second, start.third),
                                endDate = formatDate(end.first, end.second, end.third),
                                reason = selectedType ?: reason.trim(),
                                status = "pending",
                                leaveType = selectedType ?: "Diğer",
                                totalDays = totalDays
                            )
                        )
                    }
                },
                enabled = canSend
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
