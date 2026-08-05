package com.astrag.mobile.web.presentation.navigation
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector

enum class ScreenTab(val title: String, val icon: ImageVector) {
    DASHBOARD("Ana Menü", Icons.Default.Home),
    LEAVES("İzinler", Icons.Default.DateRange),
    RECEIPTS("Fişler", Icons.Default.ShoppingCart),
    WORKERS("Çalışanlar", Icons.Default.Person),
    SETTINGS("Ayarlar", Icons.Default.Settings)
}