package com.astrag.mobile.web.presentation.navigation

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.astrag.mobile.web.domain.model.*
import com.astrag.mobile.web.presentation.dashboard.DashboardScreen
import com.astrag.mobile.web.presentation.leaves.LeavesScreen
import com.astrag.mobile.web.presentation.receipts.ReceiptsScreen
import com.astrag.mobile.web.presentation.workspace.WorkspacesScreen
import com.astrag.mobile.web.presentation.tasks.TasksScreen
import com.astrag.mobile.web.presentation.settings.SettingsScreen
import com.astrag.mobile.web.presentation.notifications.NotificationsPanel
import com.astrag.mobile.web.domain.canManageWorkers
import com.astrag.mobile.web.presentation.navigation.Localization
import androidx.compose.ui.input.pointer.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainLayout(
    currentUser: User,
    lang: String,
    workspaces: List<Workspace>,
    registeredUsers: List<User>,
    leaveRequestsFiltered: List<LeaveRequest>,
    receiptsFiltered: List<Receipt>,
    tasks: List<Task>,
    activityEvents: List<ActivityEvent>,
    myNotifications: List<AppNotification>,
    unreadCount: Int,
    isOnline: Boolean,
    darkTheme: Boolean,
    onDarkThemeChange: (Boolean) -> Unit,
    onLogout: () -> Unit,
    onSwitchWorkspace: (String) -> Unit,
    onLanguageChange: (String) -> Unit,
    
    // Callbacks from App.kt
    onSubmitLeave: (LeaveRequest) -> Unit,
    onUpdateLeave: (LeaveRequest, Int) -> Unit,
    onDecideLeave: (LeaveRequest, String, String) -> Unit,
    onAddReceipt: (Receipt) -> Unit,
    onUpdateReceipt: (Receipt) -> Unit,
    onDeleteReceipt: (Receipt) -> Unit,
    onPayReceipt: (Receipt) -> Unit,
    onAddUserToWorkspace: (User, String, String) -> Unit,
    onRemoveUserFromWorkspace: (User, String) -> Unit,
    onApproveUser: (User, String) -> Unit,
    onCreateWorkspace: (String) -> Unit,
    onDeleteWorkspace: (String) -> Unit,
    onUpdateWorkspace: (String, String, String) -> Unit,
    onSaveTask: (Task) -> Unit,
    onDeleteTask: (String) -> Unit,
    onUploadEvidence: (String, String, (String?) -> Unit) -> Unit,
    onSwitchAccount: (String, String, (Boolean, String?) -> Unit) -> Unit,
    onDeleteAccount: ((Boolean, String?) -> Unit) -> Unit,
    
    // Notifications Callbacks
    readNotificationIds: Set<String>,
    onReadNotifications: (Set<String>) -> Unit,
    deletedNotificationIds: Set<String>,
    onDeleteNotification: (String) -> Unit,
    onClearAllNotifications: () -> Unit,
    
    // Receipt Month Navigation
    expenseYear: Int,
    expenseMonth: Int,
    onExpenseMonthChange: (Int, Int) -> Unit,
    
    // Selected Workspace updates (boss or manager)
    currentWorkspace: Workspace?,
    bossReceiptsByWorkspace: Map<String, List<Receipt>>
) {
    var activeTab by remember { mutableStateOf(ScreenTab.DASHBOARD) }
    var showNotifications by remember { mutableStateOf(false) }
    
    val visibleTabs = remember(currentUser.role) {
        val r = currentUser.role
        ScreenTab.entries.filter { tab ->
            when (tab) {
                ScreenTab.WORKSPACES -> canManageWorkers(r)
                // Müdür menüsü sade: yalnız Ana Menü + Şantiyeler + Ayarlar. Fiş/İzin/Görev sekmesi yok.
                ScreenTab.LEAVES -> r != "boss"
                ScreenTab.RECEIPTS -> r != "boss"
                ScreenTab.TASKS -> r != "boss" && r != "hr"
                else -> true // DASHBOARD, SETTINGS
            }
        }
    }
    
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.width(300.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(24.dp)) {
                    var showWorkspaceSwitcher by remember { mutableStateOf(false) }
                    val myApprovedWorkspaces = remember(workspaces, currentUser) {
                        val ids = currentUser.approvedWorkspaceIds.split(",").filter { it.isNotBlank() }
                        workspaces.filter { ids.contains(it.id) }
                    }

                    Box {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = myApprovedWorkspaces.size > 1) {
                                    showWorkspaceSwitcher = true
                                }
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.5f))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentWorkspace?.name ?: Localization.t("Şantiye Seç", lang),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = currentUser.email,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (myApprovedWorkspaces.size > 1) {
                                Icon(Icons.Default.ArrowDropDown, contentDescription = "Switch workspace")
                            }
                        }

                        DropdownMenu(
                            expanded = showWorkspaceSwitcher,
                            onDismissRequest = { showWorkspaceSwitcher = false }
                        ) {
                            myApprovedWorkspaces.forEach { ws ->
                                DropdownMenuItem(
                                    text = { Text(ws.name) },
                                    onClick = {
                                        onSwitchWorkspace(ws.id)
                                        showWorkspaceSwitcher = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    // Menu navigation items
                    visibleTabs.forEach { tab ->
                        val isSelected = activeTab == tab
                        NavigationDrawerItem(
                            label = { Text(Localization.t(tab.title, lang), fontSize = 14.sp) },
                            selected = isSelected,
                            icon = { Icon(tab.icon, contentDescription = tab.title) },
                            onClick = {
                                activeTab = tab
                                coroutineScope.launch { drawerState.close() }
                            },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = NavigationDrawerItemDefaults.colors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedIconColor = Color.White,
                                selectedTextColor = Color.White,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Button(
                        onClick = {
                            onLogout()
                            activeTab = ScreenTab.DASHBOARD
                            coroutineScope.launch { drawerState.close() }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(Localization.t("Oturumu Kapat", lang), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(showNotifications) {
                    val edgePx = 40.dp.toPx()
                    val triggerPx = 55.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (down.position.x < size.width - edgePx) return@awaitEachGesture
                        var total = 0f
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            total += change.position.x - change.previousPosition.x
                            if (!change.pressed) break
                            if (total < -triggerPx && !showNotifications) {
                                showNotifications = true
                                change.consume()
                                break
                            }
                        }
                    }
                }
        ) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            val tabTitle = when (activeTab) {
                                ScreenTab.DASHBOARD -> Localization.t("Ana Menü", lang)
                                ScreenTab.LEAVES -> Localization.t("İzinler", lang)
                                ScreenTab.RECEIPTS -> Localization.t("Fişler", lang)
                                ScreenTab.WORKSPACES -> Localization.t("Şantiyeler", lang)
                                ScreenTab.TASKS -> Localization.t("Görevler", lang)
                                ScreenTab.SETTINGS -> Localization.t("Ayarlar", lang)
                            }
                            var showTopWsSwitcher by remember { mutableStateOf(false) }
                            val selectableWorkspaces = if (currentUser.role == "manager" || currentUser.role == "boss") {
                                workspaces
                            } else {
                                val ids = currentUser.approvedWorkspaceIds.split(",").filter { it.isNotBlank() }
                                workspaces.filter { ids.contains(it.id) }
                            }
                            val activeWs = workspaces.firstOrNull { it.id == currentUser.workspaceId }
                            val blue = Color(0xFF2196F3)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = tabTitle,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Box {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable(enabled = selectableWorkspaces.isNotEmpty()) {
                                                showTopWsSwitcher = true
                                            }
                                            .padding(horizontal = 6.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = activeWs?.name ?: Localization.t("Şantiye Seç", lang),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = blue,
                                            maxLines = 1,
                                            modifier = Modifier.widthIn(max = 150.dp)
                                        )
                                        if (selectableWorkspaces.size > 1 || activeWs == null) {
                                            Icon(
                                                imageVector = Icons.Default.ArrowDropDown,
                                                contentDescription = "Şantiye seç",
                                                tint = blue
                                            )
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = showTopWsSwitcher,
                                        onDismissRequest = { showTopWsSwitcher = false }
                                    ) {
                                        selectableWorkspaces.forEach { ws ->
                                            DropdownMenuItem(
                                                text = { Text(ws.name) },
                                                onClick = {
                                                    onSwitchWorkspace(ws.id)
                                                    showTopWsSwitcher = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = { coroutineScope.launch { drawerState.open() } }) {
                                Icon(Icons.Default.Menu, contentDescription = "Menu")
                            }
                        },
                        actions = {
                            // Dark Theme Switcher Button
                            IconButton(onClick = { onDarkThemeChange(!darkTheme) }) {
                                Icon(
                                    imageVector = if (darkTheme) Icons.Default.Star else Icons.Default.Star,
                                    contentDescription = "Theme Toggle",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            
                            // Notification bell
                            IconButton(onClick = { showNotifications = true }) {
                                Box {
                                    Icon(Icons.Default.Notifications, contentDescription = "Notifications", tint = MaterialTheme.colorScheme.onSurface)
                                    if (unreadCount > 0) {
                                        Badge(
                                            containerColor = Color(0xFFD32F2F),
                                            contentColor = Color.White,
                                            modifier = Modifier.align(Alignment.TopEnd)
                                        ) {
                                            Text(unreadCount.toString(), fontSize = 8.sp)
                                        }
                                    }
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    )
                },
                bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
                        visibleTabs.forEach { tab ->
                            NavigationBarItem(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.title) },
                                label = { Text(Localization.t(tab.title, lang), fontSize = 10.sp) }
                            )
                        }
                    }
                }
            ) { paddingValues ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    AnimatedVisibility(
                        visible = !isOnline,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        OfflineBanner(lang)
                    }
                    Box(modifier = Modifier.fillMaxSize().weight(1f)) {
                        AnimatedContent(
                            targetState = activeTab,
                            transitionSpec = {
                                (fadeIn(tween(260)) + slideInHorizontally(tween(260)) { it / 12 })
                                    .togetherWith(fadeOut(tween(180)) + slideOutHorizontally(tween(180)) { -it / 12 })
                            },
                            label = "tabTransition"
                        ) { tab ->
                            when (tab) {
                                ScreenTab.DASHBOARD -> DashboardScreen(
                                    user = currentUser,
                                    lang = lang,
                                    activityEvents = activityEvents,
                                    registeredUsers = registeredUsers,
                                    receipts = receiptsFiltered,
                                    allWorkspaces = workspaces,
                                    bossReceiptsByWorkspace = bossReceiptsByWorkspace,
                                    expenseYear = expenseYear,
                                    expenseMonth = expenseMonth,
                                    onExpenseMonthChange = onExpenseMonthChange
                                )
                                ScreenTab.LEAVES -> LeavesScreen(
                                    user = currentUser,
                                    lang = lang,
                                    requests = leaveRequestsFiltered,
                                    onSubmit = onSubmitLeave,
                                    onApprove = { req -> onDecideLeave(req, "approved", "") },
                                    onReject = { req, reason -> onDecideLeave(req, "rejected", reason) },
                                    onUpdate = onUpdateLeave
                                )
                                ScreenTab.RECEIPTS -> ReceiptsScreen(
                                    user = currentUser,
                                    lang = lang,
                                    receipts = receiptsFiltered,
                                    onAddReceipt = onAddReceipt,
                                    onUpdateReceipt = onUpdateReceipt,
                                    onDeleteReceipt = onDeleteReceipt,
                                    onPayReceipt = onPayReceipt,
                                    year = expenseYear,
                                    month = expenseMonth,
                                    onMonthChange = onExpenseMonthChange
                                )
                                ScreenTab.WORKSPACES -> WorkspacesScreen(
                                    user = currentUser,
                                    lang = lang,
                                    workspaces = workspaces,
                                    allUsers = registeredUsers,
                                    onAddUserToWorkspace = onAddUserToWorkspace,
                                    onRemoveUserFromWorkspace = onRemoveUserFromWorkspace,
                                    onApproveUser = onApproveUser,
                                    onCreateWorkspace = onCreateWorkspace,
                                    onDeleteWorkspace = onDeleteWorkspace,
                                    onUpdateWorkspace = onUpdateWorkspace
                                )
                                ScreenTab.TASKS -> TasksScreen(
                                    user = currentUser,
                                    lang = lang,
                                    tasks = tasks,
                                    workspaceUsers = registeredUsers,
                                    onSaveTask = onSaveTask,
                                    onDeleteTask = onDeleteTask,
                                    onUploadEvidence = onUploadEvidence
                                )
                                ScreenTab.SETTINGS -> SettingsScreen(
                                    user = currentUser,
                                    currentLanguage = lang,
                                    onLanguageChange = onLanguageChange,
                                    onSwitchAccount = onSwitchAccount,
                                    onDeleteAccount = onDeleteAccount
                                )
                            }
                        }
                    }
                }
            }
            
            NotificationsPanel(
                visible = showNotifications,
                notifications = myNotifications,
                isAdmin = canManageWorkers(currentUser.role),
                lang = lang,
                onNotificationClick = { n ->
                    activeTab = when (n.category) {
                        "worker" -> ScreenTab.WORKSPACES
                        "task" -> ScreenTab.TASKS
                        else -> ScreenTab.LEAVES
                    }
                    onReadNotifications(setOf(n.id))
                    showNotifications = false
                },
                onDelete = { target ->
                    onDeleteNotification(target.id)
                },
                onClearAll = {
                    onClearAllNotifications()
                },
                onDismiss = {
                    val myIds = myNotifications.map { it.id }.toSet()
                    onReadNotifications(myIds)
                    showNotifications = false
                }
            )
        }
    }
}

@Composable
fun OfflineBanner(lang: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFFFF3E0))
            .padding(vertical = 8.dp, horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = "Offline",
                tint = Color(0xFFE65100),
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (lang == "en") "Working offline (saving locally)" else "Çevrimdışı çalışılıyor (veriler yerel kaydediliyor)",
                color = Color(0xFFE65100),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
