package com.astrag.mobile.web.presentation.dashboard.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.presentation.navigation.Localization

private data class WeeklyTaskStatItem(
    val count: Int,
    val color: Color,
    val labelText: String
)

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
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = Localization.t("Haftalık Görev Raporu", lang),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            if (total == 0) {
                Text(
                    text = Localization.t("Henüz görev bulunmuyor.", lang),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                val maxVal = maxOf(completed, inProgress, blocked, reviewOrPending, 1)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Bottom
                ) {
                    val items = listOf(
                        WeeklyTaskStatItem(completed, Color(0xFF4CAF50), Localization.t("Tamamlanan", lang)),
                        WeeklyTaskStatItem(inProgress, Color(0xFF2196F3), Localization.t("Devam Eden", lang)),
                        WeeklyTaskStatItem(blocked, Color(0xFFD32F2F), Localization.t("Sorunlu", lang)),
                        WeeklyTaskStatItem(reviewOrPending, Color(0xFFFF9800), Localization.t("Bekleyen", lang))
                    )

                    items.forEach { item ->
                        val barHeight = ((item.count.toFloat() / maxVal) * 90).coerceAtLeast(4f).dp
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "${item.count}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = item.color
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .width(36.dp)
                                    .height(barHeight)
                                    .background(item.color, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = item.labelText,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
