package com.astrag.mobile.web.presentation.dashboard.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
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
    "manager_assigned" -> "⭐"
    "task_given" -> "📋"
    "task_completed" -> "🏆"
    "task_blocked" -> "🚨"
    "task_resolved" -> "❇️"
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
            when {
                events.isEmpty() -> Text(
                    text = Localization.t("Henüz bir hareket yok.", lang),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // 5 veya daha az: hepsi doğrudan görünür (kendi kaydırması yok → sayfayla çakışmaz).
                events.size <= 5 -> Column(modifier = Modifier.fillMaxWidth()) {
                    events.forEach { FeedRow(it, now, lang) }
                }
                // 5'ten fazla: ~5 satır sabit yükseklikte, kendi içinde kaydırılır + sağda ince scrollbar.
                else -> {
                    val scrollState = rememberScrollState()
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(280.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(scrollState)
                                .padding(end = 10.dp)
                        ) {
                            events.forEach { FeedRow(it, now, lang) }
                        }
                        // Masaüstü tarzı kaydırma çubuğu (thumb): konumu ve boyu kaydırmaya göre.
                        val maxScroll = scrollState.maxValue
                        if (maxScroll > 0) {
                            val density = LocalDensity.current
                            val viewportPx = with(density) { maxHeight.toPx() }
                            val contentPx = viewportPx + maxScroll
                            val minThumb = with(density) { 28.dp.toPx() }
                            val thumbPx = (viewportPx * viewportPx / contentPx).coerceAtLeast(minThumb)
                            val travel = viewportPx - thumbPx
                            val offY = (scrollState.value.toFloat() / maxScroll) * travel
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(y = with(density) { offY.toDp() })
                                    .width(4.dp)
                                    .height(with(density) { thumbPx.toDp() })
                                    .background(
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                        RoundedCornerShape(2.dp)
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Canlı akış tek satırı: ikon + mesaj + göreli zaman. */
@Composable
private fun FeedRow(e: ActivityEvent, now: Long, lang: String) {
    // Tamamlanan görevler yeşil zeminle vurgulanır — akışta gözden kaçmasın.
    val bgColor = if (e.kind == "task_completed") Color(0xFF2E7D32).copy(alpha = 0.14f) else Color.Transparent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(text = iconFor(e.kind), fontSize = 16.sp)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            val textColor = if (e.kind == "task_blocked") Color(0xFFC62828) else MaterialTheme.colorScheme.onSurface
            Text(
                text = Localization.t(e.message, lang),
                fontSize = 13.sp,
                color = textColor
            )
            // Olayın YAPILDIĞI tam tarih+saat "dd.MM.yyyy HH:mm" — kişi ne zaman ne olduğunu görsün.
            Text(
                text = e.stamp.ifBlank { formatTimestamp(e.timeMillis) },
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}
