package com.astrag.mobile.web.presentation.admin

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector

enum class AdminTab(val titleTr: String, val titleEn: String, val icon: ImageVector) {
    PERMISSIONS("Yetki Yönetimi", "Permissions", Icons.Default.Person),
    MAINTENANCE("Bakım Modu", "Maintenance Mode", Icons.Default.Build),
    BROADCAST("Global Duyurular", "Global Broadcasts", Icons.Default.Send),
    UNBAN("Engeli Kaldır", "Unban Management", Icons.Default.Refresh),
    RECOVERY("Şantiye Kurtarma", "Workspace Recovery", Icons.Default.LocationOn),
    AUDIT_LOGS("Sistem Günlükleri", "System Logs", Icons.Default.List)
}
