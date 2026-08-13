package com.astrag.mobile.web.presentation.dashboard.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.data.rememberTasksRepository
import com.astrag.mobile.web.domain.model.Project
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.domain.model.TaskCategory
import com.astrag.mobile.web.domain.model.parseProjectCategory
import com.astrag.mobile.web.presentation.components.DropdownSelectorButton
import com.astrag.mobile.web.presentation.navigation.Localization

/**
 * Proje bazlı görev takip özeti — Canlı Şantiye Akışı'nın altında gösterilir. Proje seçilir,
 * o projenin görevleri: tamamlanan / yapılmayan / sorunlu (bloklu) / süresi geçen olarak
 * özetlenir. Salt görüntüleme — buradan hiçbir şey oluşturulamaz/silinemez.
 */
@Composable
fun ProjectTaskStatsCard(
    lang: String,
    workspaceId: String,
    tasks: List<Task>
) {
    val repo = rememberTasksRepository()

    var categories by remember { mutableStateOf<List<TaskCategory>>(emptyList()) }
    DisposableEffect(workspaceId) {
        val dispose = repo.observeCategories(workspaceId) { categories = it }
        onDispose { dispose() }
    }

    var projectDocs by remember { mutableStateOf<List<Project>>(emptyList()) }
    DisposableEffect(workspaceId) {
        val dispose = repo.observeProjects(workspaceId) { projectDocs = it }
        onDispose { dispose() }
    }

    val projects = remember(projectDocs, categories) {
        (projectDocs.map { it.name } + categories.map { parseProjectCategory(it.name).first }).distinct().sorted()
    }
    if (projects.isEmpty()) return

    var selectedProject by remember { mutableStateOf("") }
    LaunchedEffect(projects) {
        if (selectedProject.isBlank() || selectedProject !in projects) {
            selectedProject = projects.firstOrNull() ?: ""
        }
    }

    val catIdsInProject = remember(categories, selectedProject) {
        categories.filter { parseProjectCategory(it.name).first == selectedProject }.map { it.id }.toSet()
    }
    val projectTasks = remember(tasks, catIdsInProject) {
        tasks.filter { it.categoryId in catIdsInProject }
    }

    val todayNum = remember {
        val (y, m, d) = currentDate()
        y * 10000 + m * 100 + d
    }

    val completed = projectTasks.count { it.status == "completed" }
    val notDone = projectTasks.count { it.status != "completed" }
    val blocked = projectTasks.count { it.status == "blocked" }
    val overdue = projectTasks.count { t ->
        t.status != "completed" && t.deadline.isNotBlank() && (deadlineToComparable(t.deadline)?.let { it < todayNum } == true)
    }

    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = Localization.t("Proje Görev Takibi", lang),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 10.dp)
            )

            DropdownSelectorButton(
                placeholder = Localization.t("Proje Seç", lang),
                options     = projects,
                selected    = selectedProject,
                onSelect    = { selectedProject = it }
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ProjectStatCell(Localization.t("Tamamlanan", lang), completed, Color(0xFF4CAF50), Modifier.weight(1f))
                ProjectStatCell(Localization.t("Yapılmayan", lang), notDone, Color(0xFF2196F3), Modifier.weight(1f))
                ProjectStatCell(Localization.t("Sorunlu", lang), blocked, Color(0xFFD32F2F), Modifier.weight(1f))
                ProjectStatCell(Localization.t("Süresi Geçen", lang), overdue, Color(0xFFFF9800), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ProjectStatCell(label: String, count: Int, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(accent.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "$count",
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            color = accent
        )
    }
}

/** "gg.AA.yyyy" -> yyyyMMdd biçiminde karşılaştırılabilir Int; ayrıştırılamazsa null. */
private fun deadlineToComparable(deadline: String): Int? {
    val p = deadline.split(".")
    if (p.size != 3) return null
    val d = p[0].toIntOrNull() ?: return null
    val m = p[1].toIntOrNull() ?: return null
    val y = p[2].toIntOrNull() ?: return null
    return y * 10000 + m * 100 + d
}
