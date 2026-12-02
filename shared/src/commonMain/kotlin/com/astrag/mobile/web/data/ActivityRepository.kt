package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.ActivityEvent

class ActivityRepository(
    val logActivity: (workspaceId: String, event: ActivityEvent, onDone: (Boolean, String?) -> Unit) -> Unit,
    val observeActivity: (workspaceId: String, onEvents: (List<ActivityEvent>) -> Unit) -> Unit,
    val purgeOldEvents: (workspaceId: String, todayKey: String) -> Unit,
    // Şantiye bırakılınca / oturum kapanınca canlı akış dinleyicisini durdurur.
    val stopObservingActivity: () -> Unit = {}
)

@Composable
expect fun rememberActivityRepository(): ActivityRepository
