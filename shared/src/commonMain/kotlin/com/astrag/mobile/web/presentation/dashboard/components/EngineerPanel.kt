package com.astrag.mobile.web.presentation.dashboard.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.DisposableEffect

import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.domain.model.Workspace
import com.astrag.mobile.web.domain.model.TaskCategory
import com.astrag.mobile.web.data.rememberTasksRepository
import com.astrag.mobile.web.presentation.navigation.Localization

@Composable
fun EngineerPanel(
    user: User,
    lang: String,
    tasks: List<Task> = emptyList(),
    currentUser: User? = null,
    allWorkspaces: List<Workspace> = emptyList(),
    onLogActivity: (String, String, String) -> Unit = { _, _, _ -> }
) {
    Column {
        val viewerRole = user.role
        val resolvedCurrentUser = currentUser ?: user
        val workspaceId = resolvedCurrentUser.workspaceId ?: ""
        val activeWs = allWorkspaces.firstOrNull { it.id == workspaceId }
        val workspaceName = activeWs?.name ?: workspaceId
        
        val repo = rememberTasksRepository()

        var observedCategories by remember { mutableStateOf<List<TaskCategory>>(emptyList()) }
        DisposableEffect(workspaceId) {
            val dispose = repo.observeCategories(workspaceId) { cats -> observedCategories = cats }
            onDispose { dispose() }
        }

        ProjectTaskBoard(
            lang = lang,
            categories = observedCategories,
            tasks = tasks,
            currentUser = resolvedCurrentUser,
            repo = repo,
            workspaceId = workspaceId,
            workspaceName = workspaceName,
            canAssign = viewerRole == "manager" || viewerRole == "engineer",
            workspaceUsers = emptyList(),
            onLogActivity = onLogActivity
        )

        // Çalışma Takvimi Bileşeni
        AttendanceCalendar(lang = lang)
    }
}

