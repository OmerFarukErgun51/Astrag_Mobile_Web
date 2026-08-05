package com.astrag.mobile.web.presentation.dashboard.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.ActivityEvent
import com.astrag.mobile.web.presentation.components.AppCard
import com.astrag.mobile.web.presentation.navigation.Localization

/**
 * İki zaman damgası arasındaki farkı kısa göreli metne çevirir (saf, test edilebilir).
 * "az önce" / "5 dk önce" / "2 sa önce" / "3 gün önce". Negatif fark güvenli → "az önce".
 */
fun relativeTime(nowMillis: Long, thenMillis: Long, lang: String): String {
    val diff = (nowMillis - thenMillis).coerceAtLeast(0)
    val minutes = diff / 60_000
    val hours = minutes / 60
    val days = hours / 24
    val en = lang == "en"
    return when {
        minutes < 1 -> if (en) "just now" else "az önce"
        hours < 1 -> if (en) "$minutes min ago" else "$minutes dk önce"
        days < 1 -> if (en) "$hours h ago" else "$hours sa önce"
        else -> if (en) "$days d ago" else "$days gün önce"
    }
}

private fun iconFor(kind: String): String = when (kind) {
    "receipt" -> "🧾"
    "leave_request" -> "🌴"
    "leave_approved" -> "✅"
    "leave_rejected" -> "❌"
    "worker_new" -> "👋"
    "worker_approved" -> "👷"
    else -> "•"
}

/**
 * Canlı Şantiye Akışı kartı — Dashboard'un en altında, yalnız yönetici/İK/mühendise gösterilir.
 * En yeni olay üstte; yaklaşık 5 satır görünür, gerisi kart içinde kaydırılarak görülür.
 * Boşsa bilgilendirme metni.
 */
@Composable
fun ActivityFeedCard(events: List<ActivityEvent>, lang: String) {
    val now = nowMillis()
    AppCard(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = Localization.t("Canlı Şantiye Akışı", lang),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            if (events.isEmpty()) {
                Text(
                    text = Localization.t("Henüz bir hareket yok.", lang),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                // ~5 satır görünür; fazlası kart içinde dikey kaydırılarak görülür.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    events.forEach { e ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(text = iconFor(e.kind), fontSize = 16.sp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = Localization.t(e.message, lang),
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = relativeTime(now, e.timeMillis, lang),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
