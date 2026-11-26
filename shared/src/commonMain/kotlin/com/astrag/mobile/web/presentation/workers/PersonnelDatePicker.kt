package com.astrag.mobile.web.presentation.workers

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.astrag.mobile.web.domain.displayPersonnelDate
import com.astrag.mobile.web.domain.personnelDateKey
import com.astrag.mobile.web.domain.personnelDateValue
import com.astrag.mobile.web.presentation.dashboard.components.currentDate
import com.astrag.mobile.web.presentation.dashboard.components.getDaysInMonth
import com.astrag.mobile.web.presentation.dashboard.components.getFirstDayOfWeek

@Composable
internal fun PersonnelDateField(label: String, value: String, enabled: Boolean, birthDate: Boolean = false, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = { open = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
            Text(if (value.isBlank()) "Takvimden seç" else displayPersonnelDate(value), modifier = Modifier.weight(1f))
            Text("▦")
        }
    }
    if (open) PersonnelDatePicker(label, value, birthDate, onDismiss = { open = false }, onPick = {
        onChange(it)
        open = false
    })
}

@Composable
private fun PersonnelDatePicker(title: String, value: String, birthDate: Boolean, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val today = remember { currentDate() }
    val initial = remember(value) { personnelDateValue(value) ?: if (birthDate) Triple(today.first - 30, 1, 1) else today }
    val maxYear = if (birthDate) today.first else maxOf(today.first + 5, initial.first).coerceAtMost(2200)
    var year by remember { mutableStateOf(initial.first.coerceIn(1900, maxYear)) }
    var month by remember { mutableStateOf(initial.second) }
    var yearMenu by remember { mutableStateOf(false) }
    var monthMenu by remember { mutableStateOf(false) }
    val months = listOf("Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık")
    val days = getDaysInMonth(month, year)
    val offset = getFirstDayOfWeek(month, year)
    val todayKey = personnelDateKey(today)

    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) {
                    OutlinedButton(onClick = { yearMenu = true }, modifier = Modifier.fillMaxWidth()) { Text("$year ▾") }
                    DropdownMenu(yearMenu, { yearMenu = false }, modifier = Modifier.heightIn(max = 280.dp)) {
                        for (candidate in maxYear downTo 1900) DropdownMenuItem(text = { Text(candidate.toString()) }, onClick = { year = candidate; yearMenu = false })
                    }
                }
                Box(Modifier.weight(1f)) {
                    OutlinedButton(onClick = { monthMenu = true }, modifier = Modifier.fillMaxWidth()) { Text("${months[month - 1]} ▾") }
                    DropdownMenu(monthMenu, { monthMenu = false }, modifier = Modifier.heightIn(max = 280.dp)) {
                        months.forEachIndexed { index, name -> DropdownMenuItem(text = { Text(name) }, onClick = { month = index + 1; monthMenu = false }) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(enabled = year > 1900 || month > 1, onClick = { if (month == 1) { year--; month = 12 } else month-- }) { Text("‹") }
                Text("${months[month - 1]} $year", fontWeight = FontWeight.Bold)
                TextButton(enabled = year < maxYear || month < 12, onClick = { if (month == 12) { year++; month = 1 } else month++ }) { Text("›") }
            }
            Row { listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz").forEach { name ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text(name, style = MaterialTheme.typography.labelSmall) }
            } }
            for (week in 0 until (offset + days + 6) / 7) Row {
                for (weekday in 0..6) {
                    val day = week * 7 + weekday - offset + 1
                    val key = if (day in 1..days) personnelDateKey(Triple(year, month, day)) else ""
                    val selectable = key.isNotEmpty() && (!birthDate || key <= todayKey)
                    val chosen = key.isNotEmpty() && key == value
                    Surface(
                        modifier = Modifier.weight(1f).height(38.dp).padding(1.dp).clickable(enabled = selectable) { onPick(key) },
                        color = if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (day in 1..days) Text(day.toString(), color = if (selectable) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f))
                        }
                    }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
        dismissButton = { if (value.isNotBlank()) TextButton(onClick = { onPick("") }) { Text("Tarihi temizle") } })
}
