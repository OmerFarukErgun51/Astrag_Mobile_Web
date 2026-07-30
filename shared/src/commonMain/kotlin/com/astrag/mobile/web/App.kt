package com.astrag.mobile.web

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.presentation.navigation.ScreenTab
import com.astrag.mobile.web.presentation.login.LoginScreen
import com.astrag.mobile.web.presentation.dashboard.DashboardScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    var currentUser by remember { mutableStateOf<User?>(null) }
    var activeTab by remember { mutableStateOf(ScreenTab.DASHBOARD) }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF1E88E5), // AstraG Mavi
            onPrimary = Color.White,
            surface = Color(0xFF262626), // Kart Arka Planı
            onSurface = Color.White,
            background = Color(0xFF1E1E1E),
            onBackground = Color.White,
            error = Color(0xFFD32F2F)
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            if (currentUser == null) {
                // 1. AŞAMA: Giriş Ekranını Göster
                LoginScreen(onLoginSuccess = { user ->
                    currentUser = user
                })
            } else {
                // 2. AŞAMA: Giriş Yapıldıysa Ana Arayüzü ve Menüleri Göster
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = {
                                Text(
                                    text = "AstraG Şirketi",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = Color.White
                                )
                            },
                            actions = {
                                IconButton(onClick = {
                                    currentUser = null
                                    activeTab = ScreenTab.DASHBOARD
                                }) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Çıkış Yap",
                                        tint = Color.Red
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = Color(0xFF1A1A1A)
                            )
                        )
                    },
                    bottomBar = {
                        NavigationBar(
                            containerColor = Color(0xFF1A1A1A)
                        ) {
                            // ROL YETKİLENDİRME: Giriş yapanın rolüne göre menüleri filtrele
                            val visibleTabs = ScreenTab.entries.filter { tab ->
                                when (tab) {
                                    ScreenTab.WORKERS -> currentUser!!.role == "manager" || currentUser!!.role == "hr"
                                    ScreenTab.FINANCES -> currentUser!!.role == "manager"
                                    else -> true
                                }
                            }

                            visibleTabs.forEach { tab ->
                                NavigationBarItem(
                                    selected = activeTab == tab,
                                    onClick = { activeTab = tab },
                                    label = { Text(tab.title, fontSize = 10.sp) },
                                    icon = { Icon(tab.icon, contentDescription = tab.title) }
                                )
                            }
                        }
                    }
                ) { paddingValues ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(paddingValues)
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        // SEKME YÖNLENDİRİCİSİ (Hangi sayfadaysak onu çizdirir)
                        when (activeTab) {
                            ScreenTab.DASHBOARD -> DashboardScreen(user = currentUser!!)
                            ScreenTab.LEAVES -> PlaceholderView("İzinler Sekmesi (Çok Yakında)")
                            ScreenTab.RECEIPTS -> PlaceholderView("Fiş Ödemeleri Sekmesi (Çok Yakında)")
                            ScreenTab.WORKERS -> PlaceholderView("Çalışan Listesi & Puantaj Sekmesi (Çok Yakında)")
                            ScreenTab.FINANCES -> PlaceholderView("Kasa Sekmesi (Çok Yakında)")
                            ScreenTab.SETTINGS -> PlaceholderView("Ayarlar Sekmesi (Çok Yakında)")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlaceholderView(title: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(text = title, fontSize = 16.sp, color = Color.Gray)
    }
}