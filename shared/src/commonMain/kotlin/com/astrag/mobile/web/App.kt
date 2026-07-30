package com.astrag.mobile.web

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.presentation.navigation.ScreenTab
import com.astrag.mobile.web.presentation.login.LoginScreen
import com.astrag.mobile.web.presentation.dashboard.DashboardScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    var currentUser by remember { mutableStateOf<User?>(null) }
    var activeTab by remember { mutableStateOf(ScreenTab.DASHBOARD) }

    // Yan menüyü (Drawer) kontrol etmek için durumlar
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF1E88E5), // AstraG Mavi
            onPrimary = Color.White,
            surface = Color(0xFF262626), // Kart Rengi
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
                // Giriş Ekranı
                LoginScreen(onLoginSuccess = { user ->
                    currentUser = user
                })
            } else {
                // Rol Bazlı Yetkili Menü Filtreleme
                val visibleTabs = ScreenTab.entries.filter { tab ->
                    when (tab) {
                        ScreenTab.WORKERS -> currentUser!!.role == "manager" || currentUser!!.role == "hr"
                        ScreenTab.FINANCES -> currentUser!!.role == "manager"
                        else -> true
                    }
                }

                // SOLDAN AÇILIR YAN MENÜ (ModalNavigationDrawer)
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        ModalDrawerSheet(
                            drawerContainerColor = Color(0xFF1A1A1A),
                            modifier = Modifier.width(300.dp)
                        ) {
                            // Şirket Başlığı ve Profil Kısmı
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp)
                            ) {
                                Text(
                                    text = "AstraG Şirketi",
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = currentUser!!.name,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    modifier = Modifier.padding(top = 12.dp)
                                )
                                Text(
                                    text = currentUser!!.email,
                                    fontSize = 12.sp,
                                    color = Color.Gray
                                )
                                Divider(modifier = Modifier.padding(top = 16.dp), color = Color.DarkGray)
                            }

                            // Yan Menü Seçenekleri
                            visibleTabs.forEach { tab ->
                                NavigationDrawerItem(
                                    label = { Text(tab.title, fontWeight = FontWeight.Medium) },
                                    selected = activeTab == tab,
                                    onClick = {
                                        activeTab = tab
                                        // Tıklanınca menüyü otomatik kapat
                                        coroutineScope.launch { drawerState.close() }
                                    },
                                    icon = { Icon(tab.icon, contentDescription = tab.title) },
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = NavigationDrawerItemDefaults.colors(
                                        selectedContainerColor = Color(0xFF1E88E5),
                                        selectedIconColor = Color.White,
                                        selectedTextColor = Color.White,
                                        unselectedIconColor = Color.Gray,
                                        unselectedTextColor = Color.LightGray
                                    )
                                )
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            // Çıkış Yap Butonu (Menünün En Altında)
                            Button(
                                onClick = {
                                    currentUser = null
                                    activeTab = ScreenTab.DASHBOARD
                                    coroutineScope.launch { drawerState.close() }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Oturumu Kapat", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                ) {
                    // ÜST BAR VE EKRAN İÇERİĞİ
                    Scaffold(
                        topBar = {
                            TopAppBar(
                                title = {
                                    Text(
                                        text = activeTab.title, // Seçili sekmenin başlığı üst barda yazar
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp,
                                        color = Color.White
                                    )
                                },
                                navigationIcon = {
                                    // Sol Üst Hamburger Menü Butonu (Çekmeceyi açar)
                                    IconButton(onClick = {
                                        coroutineScope.launch { drawerState.open() }
                                    }) {
                                        Icon(Icons.Default.Menu, contentDescription = "Menü", tint = Color.White)
                                    }
                                },
                                actions = {
                                    // Sağ Üst Bildirim Çanı
                                    IconButton(onClick = { /* Bildirimler tetiklenecek */ }) {
                                        Icon(Icons.Default.Notifications, contentDescription = "Bildirimler", tint = Color.White)
                                    }
                                },
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = Color(0xFF1A1A1A)
                                )
                            )
                        }
                    ) { paddingValues ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(paddingValues)
                                .background(MaterialTheme.colorScheme.background)
                        ) {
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