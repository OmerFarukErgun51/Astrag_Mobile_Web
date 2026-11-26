package com.astrag.mobile.web.presentation.navigation
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector

enum class ScreenTab(val title: String, val icon: ImageVector) {
    DASHBOARD("Ana Menü", Icons.Default.Home),
    LEAVES("İzinler", Icons.Default.DateRange),
    RECEIPTS("Fişler", Icons.Default.ShoppingCart),
    WORKSPACES("Şantiyeler", Icons.Default.LocationOn),
    PERSONNEL("İşçiler", Icons.Default.Person),
    WORKERS("Çalışanlar", Icons.Default.Person),
    TASKS("Görevler", Icons.Default.List),
    SETTINGS("Ayarlar", Icons.Default.Settings),
    ADMIN("Admin", Icons.Default.Lock)
}
