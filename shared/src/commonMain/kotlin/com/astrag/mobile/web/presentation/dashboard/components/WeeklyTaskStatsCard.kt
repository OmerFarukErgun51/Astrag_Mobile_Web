package com.astrag.mobile.web.presentation.dashboard.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.presentation.navigation.Localization

private data class WeeklyTaskStatItem(
    val count: Int,
    val color: Color,
    val labelText: String,
    val captionText: String
)

private const val CHART_HEIGHT_DP = 110

/** Şantiye genelinde (proje ayrımı olmadan) haftalık görev durum dağılımı. */
@Composable
fun WeeklyTaskStatsCard(tasks: List<Task>, lang: String) {
    val total = tasks.size
    val completed = tasks.count { it.status == "completed" }
    val inProgress = tasks.count { it.status == "in_progress" }
    val blocked = tasks.count { it.status == "blocked" }
    val reviewOrPending = tasks.count { it.status == "review" || it.status == "pending" || it.status == "revision" }

    Card(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Localization.t("Haftalık Görev Raporu", lang),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (total > 0) {
                    Box(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${Localization.t("Toplam", lang)}: $total",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))

            if (total == 0) {
                Text(
                    text = Localization.t("Henüz görev bulunmuyor.", lang),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                val maxVal = maxOf(completed, inProgress, blocked, reviewOrPending, 1)

                val items = remember(completed, inProgress, blocked, reviewOrPending, lang) {
                    listOf(
                        WeeklyTaskStatItem(
                            completed, Color(0xFF4CAF50),
                            Localization.t("Tamamlanan", lang),
                            Localization.t("Onaylanıp kapatılan görevler", lang)
                        ),
                        WeeklyTaskStatItem(
                            inProgress, Color(0xFF2196F3),
                            Localization.t("Devam Eden", lang),
                            Localization.t("Şu an üzerinde çalışılan görevler", lang)
                        ),
                        WeeklyTaskStatItem(
                            blocked, Color(0xFFD32F2F),
                            Localization.t("Sorunlu", lang),
                            Localization.t("Engel bildirilip çözüm bekleyen görevler", lang)
                        ),
                        WeeklyTaskStatItem(
                            reviewOrPending, Color(0xFFFF9800),
                            Localization.t("Bekleyen", lang),
                            Localization.t("Onay ya da başlama bekleyen görevler", lang)
                        )
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(CHART_HEIGHT_DP.dp)
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Bottom
                ) {
                    items.forEach { item ->
                        val targetHeight = ((item.count.toFloat() / maxVal) * (CHART_HEIGHT_DP - 26)).coerceAtLeast(6f).dp
                        val animatedHeight by animateDpAsState(
                            targetValue = targetHeight,
                            animationSpec = tween(durationMillis = 500)
                        )
                        val percent = if (total > 0) (item.count * 100 / total) else 0

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        ) {
                            Text(
                                text = "${item.count}",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = item.color
                            )
                            Text(
                                text = "%$percent",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Medium,
                                color = item.color.copy(alpha = 0.65f)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            // Track: bar'ın oturduğu, hafif renkli tam yükseklikte zemin — düz/tekdüze
                            // görünmesin diye bardan biraz geniş, yuvarlatılmış bir "kanal" hissi verir.
                            Box(
                                modifier = Modifier
                                    .width(40.dp)
                                    .height(CHART_HEIGHT_DP.dp - 46.dp)
                                    .background(item.color.copy(alpha = 0.08f), RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(30.dp)
                                        .height(animatedHeight)
                                        .background(
                                            brush = Brush.verticalGradient(
                                                colors = listOf(item.color, item.color.copy(alpha = 0.65f))
                                            ),
                                            shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
                                        )
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .background(item.color.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = item.labelText,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = item.color,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    items.forEach { item ->
                        Text(
                            text = item.captionText,
                            fontSize = 8.sp,
                            lineHeight = 10.sp,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f).padding(horizontal = 2.dp)
                        )
                    }
                }
            }
        }
    }
}
