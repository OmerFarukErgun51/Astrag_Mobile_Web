package com.astrag.mobile.web.presentation.dashboard.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.astrag.mobile.web.presentation.navigation.Localization
import com.astrag.mobile.web.presentation.navigation.translateText

fun getDaysInMonth(month: Int, year: Int): Int {
    return when (month) {
        2 -> if ((year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)) 29 else 28
        4, 6, 9, 11 -> 30
        else -> 31
    }
}

fun getFirstDayOfWeek(month: Int, year: Int): Int {
    var m = month
    var y = year
    if (m < 3) {
        m += 12
        y -= 1
    }
    val k = y % 100
    val j = y / 100
    val h = (1 + (13 * (m + 1)) / 5 + k + k / 4 + j / 4 + 5 * j) % 7
    return when (h) {
        0 -> 5
        1 -> 6
        2 -> 0
        3 -> 1
        4 -> 2
        5 -> 3
        6 -> 4
        else -> 0
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttendanceCalendar(lang: String) {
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

    var currentMonth by remember { mutableStateOf(7) } // Temmuz
    var currentYear by remember { mutableStateOf(2026) }

    // Takvim Izgarasının Görünürlüğü (Tıklayınca açılır/kapanır)
    var isGridVisible by remember { mutableStateOf(false) }

    // Ay ve Yıl Seçme Penceresinin Görünürlüğü (Jumper)
    var showJumpDialog by remember { mutableStateOf(false) }

    val todayDay = 15
    val todayMonth = 7
    val todayYear = 2026

    var selectedDay by remember { mutableStateOf(15) }

    var notesMap by remember { mutableStateOf(mutableMapOf<String, String>(
        "2026-07-15" to "Beton kalıplarının teslim alınması kontrol edilecek.",
        "2026-07-22" to "İSG ekipman denetimi yapılacak."
    )) }

    var showNoteDialog by remember { mutableStateOf(false) }
    var noteInputText by remember { mutableStateOf("") }

    val workedDays = setOf(1, 2, 3, 6, 7, 8, 9, 10, 13, 14, 15, 16, 17, 20, 21, 22, 23, 24)
    val leaveDays = setOf(27, 28, 29)
    val weekendDays = setOf(4, 5, 11, 12, 18, 19, 25, 26)

    val firstDayOffset = getFirstDayOfWeek(currentMonth, currentYear)
    val totalDaysInMonth = getDaysInMonth(currentMonth, currentYear)

    val selectedDateKey = "$currentYear-${if(currentMonth < 10) "0$currentMonth" else currentMonth}-${if(selectedDay < 10) "0$selectedDay" else selectedDay}"
    val activeNoteForSelectedDay = notesMap[selectedDateKey]

    // Seçili günün notu (İngilizce ise önbellekten getir, yoksa direkt göster)
    val translatedNote = if (lang == "en" && activeNoteForSelectedDay != null) {
        Localization.t(activeNoteForSelectedDay, "en")
    } else {
        activeNoteForSelectedDay ?: ""
    }

    // Google Translate sadece Dil Değişince veya Yeni Not Eklenince arka planda çalışır
    LaunchedEffect(lang, notesMap) {
        if (lang == "en") {
            notesMap.values.forEach { note ->
                val cached = Localization.t(note, "en")
                if (cached == note) { // Henüz çevrilmemişse
                    val translated = translateText(note, "en")
                    Localization.cacheTranslation(note, translated)
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {

        // 1. ÜST KART: SEÇİLİ GÜN VE DURUMU (Izgarayı açan tetikleyici)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .clickable { isGridVisible = !isGridVisible } // Tıklanınca 30 gün açılır
                .border(1.dp, Color(0xFFE0E0E0), RoundedCornerShape(12.dp)),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "$selectedDay ${monthNames[currentMonth - 1]} $currentYear",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.Black
                    )

                    // Durum Metni
                    val statusText = if (currentMonth == 7 && currentYear == 2026) {
                        when {
                            workedDays.contains(selectedDay) -> if (lang == "en") "● Worked Today" else "● Bugün Çalıştı"
                            leaveDays.contains(selectedDay) -> if (lang == "en") "● On Leave Today" else "● Bugün İzinli"
                            weekendDays.contains(selectedDay) -> if (lang == "en") "● Weekend / Holiday" else "● Hafta Sonu / Tatil"
                            else -> if (lang == "en") "● Future Day / Pending" else "● Belirsiz / Gelecek Gün"
                        }
                    } else {
                        if (lang == "en") "● Future Day / Pending" else "● Belirsiz / Gelecek Gün"
                    }

                    val statusColor = if (currentMonth == 7 && currentYear == 2026) {
                        when {
                            workedDays.contains(selectedDay) -> Color(0xFF2E7D32)
                            leaveDays.contains(selectedDay) -> Color(0xFFE65100)
                            weekendDays.contains(selectedDay) -> Color(0xFF1565C0)
                            else -> Color.Gray
                        }
                    } else {
                        Color.Gray
                    }

                    Text(
                        text = statusText,
                        fontSize = 13.sp,
                        color = statusColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                // Kullanıcıya rehberlik eden ipucu
                Text(
                    text = if (isGridVisible) {
                        if (lang == "en") "Hide Calendar ▲" else "Takvimi Kapat ▲"
                    } else {
                        if (lang == "en") "Show Calendar ▼" else "Takvimi Göster ▼"
                    },
                    fontSize = 11.sp,
                    color = Color.Gray,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // 2. 30 GÜNLÜK TAKVİM IZGARASI (Üstteki karta basınca görünür hale gelir)
        AnimatedVisibility(visible = isGridVisible) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .border(1.dp, Color(0xFFE0E0E0), RoundedCornerShape(12.dp)),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {

                    // AY/YIL GEZİNTİ VE JUMP BUTONU
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (currentMonth == 1) {
                                    currentMonth = 12
                                    currentYear -= 1
                                } else {
                                    currentMonth -= 1
                                }
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Geri", tint = Color.Black)
                        }

                        // BAŞLIĞA TIKLAYINCA AY/YIL SEÇİM PENCERESİ AÇILIR
                        Text(
                            text = "${monthNames[currentMonth - 1]} $currentYear",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1E1E1E),
                            modifier = Modifier
                                .clickable { showJumpDialog = true } // Yıl/Ay atlama tetikleyicisi
                                .border(1.dp, Color(0xFFEEEEEE), RoundedCornerShape(4.dp))
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        )

                        IconButton(
                            onClick = {
                                if (currentMonth == 12) {
                                    currentMonth = 1
                                    currentYear += 1
                                } else {
                                    currentMonth += 1
                                }
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.ArrowForward, contentDescription = "İleri", tint = Color.Black)
                        }
                    }

                    // HAFTANIN GÜNLERİ
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val weekdays = if (lang == "en") {
                            listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")
                        } else {
                            listOf("Pt", "Sa", "Ça", "Pe", "Cu", "Ct", "Pz")
                        }
                        weekdays.forEach { day ->
                            Text(
                                text = day,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF9E9E9E),
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    // IZGARA GÜNLERİ
                    val totalCells = totalDaysInMonth + firstDayOffset
                    val totalRows = (totalCells + 6) / 7

                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        for (row in 0 until totalRows) {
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
                                            val dateKey = "$currentYear-${if(currentMonth < 10) "0$currentMonth" else currentMonth}-${if(dayNumber < 10) "0$dayNumber" else dayNumber}"
                                            val hasNote = notesMap.containsKey(dateKey)

                                            val isToday = dayNumber == todayDay && currentMonth == todayMonth && currentYear == todayYear
                                            val isSelected = dayNumber == selectedDay

                                            val (bgColor, textColor) = if (currentMonth == 7 && currentYear == 2026) {
                                                when {
                                                    workedDays.contains(dayNumber) -> Color(0xFFE8F5E9) to Color(0xFF2E7D32)
                                                    leaveDays.contains(dayNumber) -> Color(0xFFFFE0B2) to Color(0xFFE65100)
                                                    weekendDays.contains(dayNumber) -> Color(0xFFE3F2FD) to Color(0xFF1565C0)
                                                    else -> Color.Transparent to Color(0xFF333333)
                                                }
                                            } else {
                                                Color.Transparent to Color(0xFF333333)
                                            }

                                            Column(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .background(bgColor, CircleShape)
                                                    .clickable { selectedDay = dayNumber }
                                                    .border(
                                                        width = if (isSelected) 2.dp else 0.dp,
                                                        color = if (isSelected) Color(0xFF1E88E5) else Color.Transparent,
                                                        shape = CircleShape
                                                    ),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Text(
                                                    text = dayNumber.toString(),
                                                    fontSize = 11.sp,
                                                    fontWeight = if (isSelected || isToday) FontWeight.ExtraBold else FontWeight.Bold,
                                                    color = textColor
                                                )
                                                if (hasNote) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(3.dp)
                                                            .background(Color(0xFFE91E63), CircleShape)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        LegendItem(if (lang == "en") "Worked" else "Çalıştı", Color(0xFF2E7D32))
                        LegendItem(if (lang == "en") "Leave" else "İzinli", Color(0xFFE65100))
                        LegendItem(if (lang == "en") "Holiday" else "Tatil", Color(0xFF1565C0))
                    }
                }
            }
        }

        // 3. SEÇİLİ GÜNÜN DETAYLI NOT KARTI (Her zaman görünür)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .border(1.dp, Color(0xFF333333), RoundedCornerShape(12.dp)),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF262626))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (lang == "en") "Note for $selectedDay ${monthNames[currentMonth - 1]}" else "$selectedDay ${monthNames[currentMonth - 1]} Notu",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )

                    IconButton(
                        onClick = {
                            noteInputText = activeNoteForSelectedDay ?: ""
                            showNoteDialog = true
                        },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Düzenle", tint = MaterialTheme.colorScheme.primary)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (translatedNote.isNotEmpty()) {
                    Text(
                        text = translatedNote,
                        fontSize = 13.sp,
                        color = Color.LightGray
                    )
                } else {
                    Text(
                        text = if (lang == "en") "No planned note for this date." else "Bu tarihe ait planlanmış bir not bulunmuyor.",
                        fontSize = 12.sp,
                        color = Color.Gray
                    )
                }
            }
        }
    }

    // PENCERE 1: GÜNE NOT DÜZENLEME PENCERESİ
    if (showNoteDialog) {
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            title = {
                Text(
                    text = if (lang == "en") "Edit Plan ($selectedDay ${monthNames[currentMonth - 1]})" else "Planı Düzenle ($selectedDay ${monthNames[currentMonth - 1]})",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black
                )
            },
            text = {
                Column {
                    Text(
                        text = if (lang == "en") "The note you set will notify you on the home screen when that day arrives." else "Belirlediğiniz not o gün geldiğinde ana ekranda üst bildirim olarak uyaracaktır.",
                        fontSize = 11.sp,
                        color = Color.Gray,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    OutlinedTextField(
                        value = noteInputText,
                        onValueChange = { noteInputText = it },
                        label = { Text(if (lang == "en") "Note / Reminder" else "Not / Hatırlatıcı") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.Black,
                            unfocusedTextColor = Color.Black,
                            focusedLabelColor = Color(0xFF1E88E5),
                            unfocusedLabelColor = Color.Gray,
                            focusedBorderColor = Color(0xFF1E88E5),
                            unfocusedBorderColor = Color.LightGray
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val updated = notesMap.toMutableMap()
                        if (noteInputText.isNotEmpty()) {
                            updated[selectedDateKey] = noteInputText
                        } else {
                            updated.remove(selectedDateKey)
                        }
                        notesMap = updated
                        showNoteDialog = false
                    }
                ) {
                    Text(Localization.t("Kaydet", lang))
                }
            },
            dismissButton = {
                TextButton(onClick = { showNoteDialog = false }) {
                    Text(Localization.t("Vazgeç", lang), color = Color.Red)
                }
            },
            containerColor = Color.White
        )
    }

    // PENCERE 2: YATAY/DİKEY SCROLL SEÇİCİ (WHEEL STYLE DIALOG)
    if (showJumpDialog) {
        val years = (2020..2030).toList()

        var tempMonthIndex by remember { mutableStateOf(currentMonth - 1) }
        var tempYear by remember { mutableStateOf(currentYear) }

        val monthListState = rememberLazyListState(initialFirstVisibleItemIndex = tempMonthIndex)
        val yearListState = rememberLazyListState(initialFirstVisibleItemIndex = years.indexOf(tempYear).coerceAtLeast(0))

        val coroutineScope = rememberCoroutineScope()

        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            title = {
                Text(
                    text = if (lang == "en") "Go to Date" else "Tarihe Git",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Seçim Bölgesini Gösteren İki Yatay Çizgi (IOS Wheel görünümü)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Divider(color = Color(0xFF1E88E5), thickness = 1.dp)
                        Spacer(modifier = Modifier.height(40.dp))
                        Divider(color = Color(0xFF1E88E5), thickness = 1.dp)
                    }

                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        
                        // SOL SÜTUN: AY KAYDIRICI
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        ) {
                            Text(if (lang == "en") "Month" else "Ay", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.Gray, modifier = Modifier.padding(bottom = 4.dp))
                            LazyColumn(
                                state = monthListState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(vertical = 50.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                itemsIndexed(monthNames) { index, name ->
                                    val isSelected = index == tempMonthIndex
                                    Text(
                                        text = name,
                                        fontSize = if (isSelected) 18.sp else 14.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) Color(0xFF1E88E5) else Color.LightGray,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                tempMonthIndex = index
                                                coroutineScope.launch { monthListState.animateScrollToItem(index) }
                                            }
                                            .padding(vertical = 8.dp),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        // SAĞ SÜTUN: YIL KAYDIRICI
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        ) {
                            Text(if (lang == "en") "Year" else "Yıl", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.Gray, modifier = Modifier.padding(bottom = 4.dp))
                            LazyColumn(
                                state = yearListState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(vertical = 50.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                itemsIndexed(years) { index, yr ->
                                    val isSelected = yr == tempYear
                                    Text(
                                        text = yr.toString(),
                                        fontSize = if (isSelected) 18.sp else 14.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) Color(0xFF1E88E5) else Color.LightGray,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                tempYear = yr
                                                coroutineScope.launch { yearListState.animateScrollToItem(index) }
                                            }
                                            .padding(vertical = 8.dp),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        currentMonth = tempMonthIndex + 1
                        currentYear = tempYear
                        selectedDay = 1
                        showJumpDialog = false
                    }
                ) {
                    Text(if (lang == "en") "Go to Date" else "Tarihe Git")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) {
                    Text(Localization.t("Vazgeç", lang), color = Color.Red)
                }
            },
            containerColor = Color.White
        )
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
        Text(text = text, fontSize = 11.sp, color = Color.DarkGray)
    }
}