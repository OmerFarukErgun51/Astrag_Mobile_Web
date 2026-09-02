package com.astrag.mobile.web.presentation.admin

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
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
import com.astrag.mobile.web.presentation.dashboard.components.formatTimestamp
import com.astrag.mobile.web.presentation.dashboard.components.nowMillis
import com.astrag.mobile.web.presentation.navigation.Localization

private val ACCENT = Color(0xFF1E88E5)
private const val HOUR_MS = 60L * 60L * 1000L
private const val MAX_HOURS = 240 // 10 gün üst sınır

/**
 * Bakım SÜRESİ seçici (saat bazlı). Admin kaç saat bakım istediğini seçer; bakımın biteceği an,
 * dialog açıldığı andaki TELEFON saati baz alınarak (now + saat) hesaplanır. Tarih seçme veya
 * "geçmiş zaman" kontrolü YOKTUR — süre her zaman şu andan ileriye sayılır, gün/ay sınırlarını
 * kendiliğinden aşar (ör. 17:00'de 24 saat → ertesi gün 17:00). [onConfirm] mutlak bitiş epoch ms verir.
 */
@Composable
fun MaintenanceEndTimePickerDialog(
    lang: String,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    // Bitiş, dialogun açıldığı ana göre hesaplanır — önizleme ile onaylanan değer birebir aynı olsun.
    val baseNow = remember { nowMillis() }
    var hours by remember { mutableStateOf(1) }
    val presets = listOf(1, 3, 6, 12, 24, 48)
    val endMillis = baseNow + hours * HOUR_MS

    val saatWord = if (lang == "en") "h" else "saat"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (lang == "en") "Maintenance duration" else "Bakım Süresi",
                fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Black,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Hazır süre seçenekleri (yatay kaydırılabilir)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    presets.forEach { p ->
                        val selected = hours == p
                        if (selected) {
                            Button(
                                onClick = { hours = p },
                                colors = ButtonDefaults.buttonColors(containerColor = ACCENT, contentColor = Color.White),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) { Text("$p $saatWord", fontSize = 12.sp, maxLines = 1) }
                        } else {
                            OutlinedButton(
                                onClick = { hours = p },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) { Text("$p $saatWord", fontSize = 12.sp, maxLines = 1, color = ACCENT) }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // İnce ayar için +/- sayaç
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { if (hours > 1) hours -= 1 }, enabled = hours > 1) {
                        Text("−", fontSize = 26.sp, fontWeight = FontWeight.Bold,
                            color = if (hours > 1) ACCENT else Color(0xFFBDBDBD))
                    }
                    Text(
                        text = "$hours $saatWord",
                        fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.Black,
                        modifier = Modifier.widthIn(min = 90.dp), textAlign = TextAlign.Center
                    )
                    TextButton(onClick = { if (hours < MAX_HOURS) hours += 1 }, enabled = hours < MAX_HOURS) {
                        Text("+", fontSize = 26.sp, fontWeight = FontWeight.Bold,
                            color = if (hours < MAX_HOURS) ACCENT else Color(0xFFBDBDBD))
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = (if (lang == "en") "Ends at: " else "Bitiş: ") + formatTimestamp(endMillis),
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = ACCENT,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
                )
                Text(
                    text = if (lang == "en") "(based on current phone time)" else "(telefonun anlık saatine göre)",
                    fontSize = 10.sp, color = Color.Gray,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(endMillis) }) {
                Text(Localization.t("Onayla", lang), color = ACCENT, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(Localization.t("İptal", lang), color = Color.Gray)
            }
        },
        containerColor = Color.White
    )
}
