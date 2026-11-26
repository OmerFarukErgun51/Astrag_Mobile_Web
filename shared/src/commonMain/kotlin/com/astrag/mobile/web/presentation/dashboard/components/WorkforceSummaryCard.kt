package com.astrag.mobile.web.presentation.dashboard.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.astrag.mobile.web.domain.*
import com.astrag.mobile.web.domain.model.*

@Composable
fun WorkforceSummaryCard(viewer: User, sites: List<Workspace>, users: List<User>, employees: List<Employee>, loaded: Boolean, error: String?, lang: String, pendingReceipts: Int? = null) {
    val groups = workforceByWorkspace(viewer, sites, users, employees)
    val workerCountsAvailable = loaded && error == null
    Card(Modifier.fillMaxWidth().padding(bottom = 12.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Şantiyelere Göre Çalışanlar", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("Yetkiniz kapsamındaki aktif çalışanlar. Ortak çalışanlar her ilgili şantiyede sayılır.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            error?.let { Text("İşçi sayıları alınamadı. $it", color = MaterialTheme.colorScheme.error) }
            if (!loaded && error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (groups.isEmpty()) Text("Görebileceğiniz şantiye bulunmuyor.")
            else groups.forEach { group ->
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(group.name, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        Text(if (workerCountsAvailable) "${group.total} kişi" else "Toplam: —", color = MaterialTheme.colorScheme.primary)
                    }
                    group.counts.entries.toList().chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { (role, count) ->
                                Surface(Modifier.weight(1f), shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
                                    Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(roleDisplayName(role, lang), style = MaterialTheme.typography.bodySmall)
                                        Text(if (role == "worker" && !workerCountsAvailable) "—" else count.toString(), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
            }
            pendingReceipts?.let { HorizontalDivider(); Text("Onay Bekleyen Gider Fişi: $it", color = MaterialTheme.colorScheme.primary) }
        }
    }
}
