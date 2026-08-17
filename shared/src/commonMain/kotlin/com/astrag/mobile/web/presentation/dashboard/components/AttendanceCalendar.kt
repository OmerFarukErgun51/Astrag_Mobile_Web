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
import com.astrag.mobile.web.data.rememberLocalStore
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
fun AttendanceCalendar(lang: String, email: String) {
    val localStore = rememberLocalStore()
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

    // Cihazın gerçek bugünkü tarihi (yıl, ay [1-12], gün)
    val (todayYear, todayMonth, todayDay) = remember { currentDate() }

    var currentMonth by remember { mutableStateOf(todayMonth) }
    var currentYear by remember { mutableStateOf(todayYear) }

    // Takvim Izgarasının Görünürlüğü (Tıklayınca açılır/kapanır)
    var isGridVisible by remember { mutableStateOf(false) }

    // Ay ve Yıl Seçme Penceresinin Görünürlüğü (Jumper)
    var showJumpDialog by remember { mutableStateOf(false) }

    // Başlangıçta bugünün günü seçili gelir
    var selectedDay by remember { mutableStateOf(todayDay) }

    // Notlar telefon hafızasında (hesaba özel) kalıcı — silinene kadar uygulama kapansa/açılsa da korunur.
    var notesMap by remember(email) { mutableStateOf(localStore.loadCalendarNotes(email)) }

    var showNoteDialog by remember { mutableStateOf(false) }
    var noteInputText by remember { mutableStateOf("") }

    val firstDayOffset = getFirstDayOfWeek(currentMonth, currentYear)
    val totalDaysInMonth = getDaysInMonth(currentMonth, currentYear)

    val selectedDateKey = "$currentYear-${if(currentMonth < 10) "0$currentMonth" else currentMonth}-${if(selectedDay < 10) "0$selectedDay" else selectedDay}"
    val activeNoteForSelectedDay = notesMap[selectedDateKey]

    // Seçili günün notu — iki yönlü çeviri (bkz. Localization.t), her iki dil için de önbellekten
    val translatedNote = activeNoteForSelectedDay?.let { Localization.t(it, lang) } ?: ""

    // Google Translate sadece Dil Değişince veya Yeni Not Eklenince arka planda çalışır.
    // lang="tr" dahil — notlar İngilizce yazılmışsa Türkçe moda geçince de çevrilsin diye
    // artık yalnız "en" değil, HER dil için tetiklenir (bkz. Localization.t iki yönlü çeviri).
    LaunchedEffect(lang, notesMap) {
        notesMap.values.forEach { note ->
            val cached = Localization.t(note, lang)
            if (cached == note) { // Henüz çevrilmemişse
                val translated = translateText(note, lang)
                Localization.cacheTranslation(note, lang, translated)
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
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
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
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    // Seçili güne ait not var mı? (gerçek veriye dayalı tek gösterge)
                    Text(
                        text = if (activeNoteForSelectedDay != null) {
                            if (lang == "en") "● Has a note" else "● Notu var"
                        } else {
                            if (lang == "en") "● No note" else "● Not yok"
                        },
                        fontSize = 13.sp,
                        color = if (activeNoteForSelectedDay != null) Color(0xFFE91E63) else MaterialTheme.colorScheme.onSurfaceVariant,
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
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
                            Icon(Icons.Default.ArrowBack, contentDescription = Localization.t("Geri", lang), tint = MaterialTheme.colorScheme.onSurface)
                        }

                        // BAŞLIĞA TIKLAYINCA AY/YIL SEÇİM PENCERESİ AÇILIR
                        Text(
                            text = "${monthNames[currentMonth - 1]} $currentYear",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .clickable { showJumpDialog = true } // Yıl/Ay atlama tetikleyicisi
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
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
                            Icon(Icons.Default.ArrowForward, contentDescription = Localization.t("İleri", lang), tint = MaterialTheme.colorScheme.onSurface)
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
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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

                                            // Bugün hafif vurgulanır; sahte çalıştı/izin renkleri kaldırıldı
                                            val bgColor = if (isToday) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent
                                            val textColor = MaterialTheme.colorScheme.onSurface

                                            Column(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .background(bgColor, CircleShape)
                                                    .clickable { selectedDay = dayNumber }
                                                    .border(
                                                        width = if (isSelected) 2.dp else 0.dp,
                                                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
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
                        horizontalArrangement = Arrangement.Center
                    ) {
                        LegendItem(if (lang == "en") "Has note" else "Notu var", Color(0xFFE91E63))
                    }
                }
            }
        }

        // 3. SEÇİLİ GÜNÜN DETAYLI NOT KARTI (Her zaman görünür)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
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
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    IconButton(
                        onClick = {
                            noteInputText = activeNoteForSelectedDay ?: ""
                            showNoteDialog = true
                        },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = Localization.t("Düzenle", lang), tint = MaterialTheme.colorScheme.primary)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (translatedNote.isNotEmpty()) {
                    Text(
                        text = translatedNote,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = if (lang == "en") "No planned note for this date." else "Bu tarihe ait planlanmış bir not bulunmuyor.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                        localStore.saveCalendarNotes(email, updated)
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
        Text(text = text, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}