package com.astrag.mobile.web

import com.astrag.mobile.web.presentation.workers.WorkersScreen
import com.astrag.mobile.web.presentation.settings.SettingsScreen
import com.astrag.mobile.web.presentation.receipts.ReceiptsScreen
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
import com.astrag.mobile.web.presentation.navigation.Localization
import com.astrag.mobile.web.presentation.login.LoginScreen
import com.astrag.mobile.web.presentation.dashboard.DashboardScreen
import com.astrag.mobile.web.presentation.workspace.WorkspaceSetupScreen
import com.astrag.mobile.web.presentation.standby.StandbyScreen
import com.astrag.mobile.web.presentation.leaves.LeavesScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    var currentUser by remember { mutableStateOf<User?>(null) }
    var activeTab by remember { mutableStateOf(ScreenTab.DASHBOARD) }
    var currentLanguage by remember { mutableStateOf("tr") }

    var createdWorkspaceName by remember { mutableStateOf<String?>(null) }
    var createdWorkspaceCode by remember { mutableStateOf<String?>(null) }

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
                LoginScreen(onLoginSuccess = { user ->
                    // Şimdilik davet kodu kapısını kapatıp herkesi doğrudan onaylı olarak içeri alıyoruz
                    currentUser = user.copy(workspaceId = "w_astrag", workspaceStatus = "approved")
                })
            } else if (currentUser!!.workspaceId == null) {
                WorkspaceSetupScreen(
                    user = currentUser!!,
                    workspaceCode = createdWorkspaceCode,
                    onWorkspaceCreated = { name, code ->
                        createdWorkspaceName = name
                        createdWorkspaceCode = code
                        currentUser = currentUser!!.copy(workspaceId = "w_astrag", workspaceStatus = "approved")
                    },
                    onJoinRequest = { code ->
                        if (code == "CNST-100G" || code == createdWorkspaceCode) {
                            currentUser = currentUser!!.copy(workspaceId = "w_astrag", workspaceStatus = "pending")
                        }
                    },
                    onLogout = { currentUser = null }
                )
            } else if (currentUser!!.workspaceStatus == "pending") {
                StandbyScreen(
                    workspaceName = createdWorkspaceName ?: "AstraG Şantiyesi",
                    onCancelRequest = {
                        currentUser = currentUser!!.copy(workspaceId = null, workspaceStatus = null)
                    },
                    onSimulateApproval = {
                        currentUser = currentUser!!.copy(workspaceStatus = "approved")
                    },
                    onLogout = { currentUser = null }
                )
            } else {
                val visibleTabs = ScreenTab.entries.filter { tab ->
                    when (tab) {
                        ScreenTab.WORKERS -> currentUser!!.role == "manager" || currentUser!!.role == "hr"
                        else -> true
                    }
                }

                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        ModalDrawerSheet(
                            drawerContainerColor = Color(0xFF1A1A1A),
                            modifier = Modifier.width(300.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(24.dp)) {
                                Text(
                                    text = Localization.t("AstraG Şirketi", currentLanguage),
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

                            visibleTabs.forEach { tab ->
                                NavigationDrawerItem(
                                    label = {
                                        val tabTitle = when (tab) {
                                            ScreenTab.DASHBOARD -> Localization.t("Ana Menü", currentLanguage)
                                            ScreenTab.LEAVES -> Localization.t("İzinler", currentLanguage)
                                            ScreenTab.RECEIPTS -> Localization.t("Fişler", currentLanguage)
                                            ScreenTab.WORKERS -> Localization.t("Çalışanlar", currentLanguage)
                                            ScreenTab.SETTINGS -> Localization.t("Ayarlar", currentLanguage)
                                        }
                                        Text(tabTitle, fontWeight = FontWeight.Medium)
                                    },
                                    selected = activeTab == tab,
                                    onClick = {
                                        activeTab = tab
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

                            Button(
                                onClick = {
                                    currentUser = null
                                    activeTab = ScreenTab.DASHBOARD
                                    coroutineScope.launch { drawerState.close() }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(Localization.t("Oturumu Kapat", currentLanguage), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                ) {
                    Scaffold(
                        topBar = {
                            TopAppBar(
                                title = {
                                    val tabTitle = when (activeTab) {
                                        ScreenTab.DASHBOARD -> Localization.t("Ana Menü", currentLanguage)
                                        ScreenTab.LEAVES -> Localization.t("İzinler", currentLanguage)
                                        ScreenTab.RECEIPTS -> Localization.t("Fişler", currentLanguage)
                                        ScreenTab.WORKERS -> Localization.t("Çalışanlar", currentLanguage)
                                        ScreenTab.SETTINGS -> Localization.t("Ayarlar", currentLanguage)
                                    }
                                    Text(
                                        text = tabTitle,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp,
                                        color = Color.White
                                    )
                                },
                                navigationIcon = {
                                    IconButton(onClick = {
                                        coroutineScope.launch { drawerState.open() }
                                    }) {
                                        Icon(Icons.Default.Menu, contentDescription = "Menü", tint = Color.White)
                                    }
                                },
                                actions = {
                                    IconButton(onClick = { /* Bildirimler */ }) {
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
                                ScreenTab.DASHBOARD -> DashboardScreen(user = currentUser!!, lang = currentLanguage)
                                ScreenTab.LEAVES -> LeavesScreen(user = currentUser!!, lang = currentLanguage)
                                ScreenTab.RECEIPTS -> ReceiptsScreen(user = currentUser!!, lang = currentLanguage)
                                ScreenTab.WORKERS -> WorkersScreen(user = currentUser!!, lang = currentLanguage)
                                ScreenTab.SETTINGS -> SettingsScreen(
                                    user = currentUser!!,
                                    currentLanguage = currentLanguage,
                                    onLanguageChange = { currentLanguage = it }
                                )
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