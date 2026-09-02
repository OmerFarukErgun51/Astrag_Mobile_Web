package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.Workspace

class WorkspaceRepository(
    val createWorkspace: (name: String, creatorEmail: String, onDone: (Workspace?, String?) -> Unit) -> Unit,
    val getWorkspaceByInviteCode: (code: String, onResult: (Workspace?, String?) -> Unit) -> Unit,
    val getWorkspaceById: (id: String, onResult: (Workspace?, String?) -> Unit) -> Unit,
    val observeWorkspaces: (onUpdate: (List<Workspace>) -> Unit) -> Unit,
    val deleteWorkspace: (id: String, name: String, onDone: (Boolean, String) -> Unit) -> Unit,
    // Şantiye adı ve/veya davet kodunu günceller. Storage klasörü de yeni isimle taşınır.
    val updateWorkspace: (id: String, name: String, inviteCode: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    // Şantiye bazlı bakım modunu açar/kapatır (global bakımdan bağımsız). Workspace dokümanına
    // maintenanceActive/maintenanceMessage/maintenanceUntil alanlarını merge ile yazar + admin audit
    // log kaydı düşer. until epoch ms; 0 = süresiz (elle kapatılana kadar).
    val setWorkspaceMaintenance: (workspaceId: String, active: Boolean, message: String, until: Long, adminEmail: String, onDone: (Boolean, String?) -> Unit) -> Unit
)

@Composable
expect fun rememberWorkspaceRepository(): WorkspaceRepository
