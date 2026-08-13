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
    // Bir şantiyenin GÜNCEL davet kodunu okur (Gizli/kod alt dokümanından — bkz. firestore.rules,
    // yalnız boss/manager okuyabilir). Yetkisiz/okunamayan durumda "" döner.
    val getInviteCode: (workspaceId: String, onResult: (String) -> Unit) -> Unit
)

@Composable
expect fun rememberWorkspaceRepository(): WorkspaceRepository
