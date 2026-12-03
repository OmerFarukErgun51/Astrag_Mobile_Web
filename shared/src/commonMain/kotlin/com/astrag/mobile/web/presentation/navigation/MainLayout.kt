package com.astrag.mobile.web.presentation.navigation

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.astrag.mobile.web.domain.model.*
import com.astrag.mobile.web.presentation.admin.AdminTab
import com.astrag.mobile.web.presentation.dashboard.DashboardScreen
import com.astrag.mobile.web.presentation.leaves.LeavesScreen
import com.astrag.mobile.web.presentation.receipts.ReceiptsScreen
import com.astrag.mobile.web.presentation.workspace.WorkspacesScreen
import com.astrag.mobile.web.presentation.workers.WorkersScreen
import com.astrag.mobile.web.presentation.workers.PersonnelScreen
import com.astrag.mobile.web.presentation.tasks.TasksScreen
import com.astrag.mobile.web.presentation.settings.SettingsScreen
import com.astrag.mobile.web.presentation.notifications.NotificationsPanel
import com.astrag.mobile.web.domain.canManageWorkers
import com.astrag.mobile.web.domain.roleDisplayName
import com.astrag.mobile.web.presentation.navigation.Localization
import androidx.compose.ui.input.pointer.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import kotlinx.coroutines.launch

/** Sekme etiketi — rol bazlı istisna: Yönetici/Mühendis'te "Görevler" yerine "Projeler" görünür
 *  (Görevlendirmeler ekranına artık proje katmanı eklendiği için); İşçi/Formen'de değişmez. */
private fun tabDisplayTitle(tab: ScreenTab, role: String): String = when (tab) {
    ScreenTab.TASKS -> if (role == "manager" || role == "engineer") "Projeler" else tab.title
    else -> tab.title
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainLayout(
    currentUser: User,
    lang: String,
    workspaces: List<Workspace>,
    registeredUsers: List<User>,
    tasks: List<Task> = emptyList(),
    leaveRequestsFiltered: List<LeaveRequest>,
    receiptsFiltered: List<Receipt>,
    receiptErrors: Map<String, String>,
    pendingReceiptsAllTime: List<Receipt>,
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
    onBulkDeleteReceipts: (List<Receipt>) -> Unit,
    onFetchAllReceipts: (onResult: (List<Receipt>) -> Unit) -> Unit,
    onAddUserToWorkspace: (User, String, String, String) -> Unit,
    onRemoveUserFromWorkspace: (User, String, String) -> Unit,
    onRemoveUserFromAllWorkspaces: (User, String) -> Unit,
    // Bir e-postanın daha önce Çalışanlardan TAMAMEN silinip silinmediğini ve gerekçesini okur
    // (bkz. UsersRepository.getRemovalReason) — onay bekleyen bir başvuruda gösterilir.
    getRemovalReason: (String, (String?) -> Unit) -> Unit,
    onApproveUser: (User, String, String) -> Unit,
    onCreateWorkspace: (String) -> Unit,
    onDeleteWorkspace: (String) -> Unit,
    onUpdateWorkspace: (String, String, String) -> Unit,
    onSwitchAccount: (String, String, (Boolean, String?) -> Unit) -> Unit,
    onDeleteAccount: ((Boolean, String?) -> Unit) -> Unit,
    onUpdateUserRole: (String, String) -> Unit = { _, _ -> },
    onSetAdminStatus: (String, Boolean) -> Unit = { _, _ -> },
    adminAuditLog: List<com.astrag.mobile.web.domain.model.AdminAuditEntry> = emptyList(),
    adminActionError: String? = null,
    onDismissAdminActionError: () -> Unit = {},
    isMaintenanceActive: Boolean = false,
    maintenanceMessage: String = "",
    maintenanceUntilMillis: Long = 0L,
    onSetMaintenanceMode: (Boolean, String, Long) -> Unit = { _, _, _ -> },
    onSetWorkspaceMaintenance: (String, Boolean, String, Long) -> Unit = { _, _, _, _ -> },
    primaryAdminEmail: String = "omer.f.ergun51@gmail.com",
    onSendAnnouncement: (String, String) -> Unit = { _, _ -> },
    onUnbanUser: (String, String) -> Unit = { _, _ -> },
    onAssignWorkspaceManager: (String, String) -> Unit = { _, _ -> },

    // Notifications Callbacks
    readNotificationIds: Set<String>,
    onReadNotifications: (Set<String>) -> Unit,
    deletedNotificationIds: Set<String>,
    onDeleteNotification: (String) -> Unit,
    onClearAllNotifications: (Set<String>) -> Unit,
    
    // Receipt Month Navigation
    expenseYear: Int,
    expenseMonth: Int,
    onExpenseMonthChange: (Int, Int) -> Unit,
    
    // Selected Workspace updates (boss or manager)
    currentWorkspace: Workspace?,
    bossReceiptsByWorkspace: Map<String, List<Receipt>>,
    onLogActivity: (String, String, String) -> Unit = { _, _, _ -> },
    onSendHrMessage: (targetEmail: String, message: String) -> Unit = { _, _ -> },
    onRefresh: () -> Unit = {},
    // Aşağı çekip yenilemenin ham sayacı — App.kt'nin refreshTrigger'ı. Kendi Firestore
    // dinleyicilerini yöneten alt ekranlara (ör. TasksScreen) iletilir ki onlar da yenilensin.
    refreshTrigger: Int = 0,
    phonePushTarget: com.astrag.mobile.web.domain.PhoneNotificationRoute? = null,
    onPhonePushHandled: () -> Unit = {}
) {
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()

    var activeTab by remember { mutableStateOf(ScreenTab.DASHBOARD) }
    var activeAdminTab by remember { mutableStateOf(AdminTab.PERMISSIONS) }
    var isAdminMenuExpanded by remember { mutableStateOf(false) }
    var showNotifications by remember { mutableStateOf(false) }
    val visibleUnreadIds = myNotifications.filter { !it.read }.map { it.id }.toSet()
    LaunchedEffect(showNotifications, currentUser.email, visibleUnreadIds) {
        if (showNotifications && visibleUnreadIds.isNotEmpty()) onReadNotifications(visibleUnreadIds)
    }
    // Bildirim panelinden "bu görev cardına git" tıklamasıyla TasksScreen'e iletilecek hedef —
    // TasksScreen kendi içinde tükettiğinde onTargetTaskConsumed ile burası temizlenir.
    var pendingTaskDeepLinkId by remember { mutableStateOf<String?>(null) }
    // Yalnız gerçek bir sorun bildirimine (task_blocked) tıklanınca true — diğer görev
    // bildirimlerinde (yeni görev/onay bekliyor/vs.) karta gidilir ama hiçbir diyalog açılmaz.
    var pendingTaskAutoOpenSorun by remember { mutableStateOf(false) }
    var pendingTaskAutoOpenMessages by remember { mutableStateOf(false) }
    var pendingTaskProjectId by remember { mutableStateOf<String?>(null) }
    var pendingTaskCategoryId by remember { mutableStateOf<String?>(null) }
    var pendingTaskEventId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(phonePushTarget, currentUser.email, currentUser.workspaceId) {
        val target = phonePushTarget ?: return@LaunchedEffect
        if (target.recipientEmail.equals(currentUser.email, true) && target.workspaceId == currentUser.workspaceId) {
            if (target.category == "task" && currentUser.role !in setOf("boss", "hr")) {
                activeTab = ScreenTab.TASKS
                pendingTaskDeepLinkId = target.referenceId
                pendingTaskAutoOpenSorun = target.kind == "task_blocked"
                pendingTaskAutoOpenMessages = target.kind == "task_message"
                pendingTaskProjectId = target.projectId
                pendingTaskCategoryId = target.categoryId
                pendingTaskEventId = target.eventId
            } else if (target.category == "leave" && currentUser.role != "boss") activeTab = ScreenTab.LEAVES
            else showNotifications = true
            onPhonePushHandled()
        }
    }

    val isDrawerOpen = drawerState.isOpen
    LaunchedEffect(isDrawerOpen) {
        if (isDrawerOpen) {
            isAdminMenuExpanded = (activeTab == ScreenTab.ADMIN)
        }
    }
    
    val registeredUsersFiltered = remember(registeredUsers, currentUser.workspaceId) {
        val myWs = currentUser.workspaceId
        if (myWs.isBlank()) emptyList()
        else registeredUsers.filter { it.workspaceIds.split(",").contains(myWs) }
    }
    val activeWorkspace = workspaces.firstOrNull { it.id == currentUser.workspaceId }
        ?: currentWorkspace?.takeIf { it.id == currentUser.workspaceId }
    val activeWorkspaceName = activeWorkspace?.name?.takeIf { it.isNotBlank() }
        ?: if (currentUser.workspaceId.isBlank()) {
            if (lang == "en") "No site selected" else "Şantiye seçilmedi"
        } else {
            if (lang == "en") "Site information unavailable" else "Şantiye bilgisi bekleniyor"
        }
    
    val visibleTabs = remember(currentUser.role, currentUser.isAdmin) {
        val r = currentUser.role
        ScreenTab.entries.filter { tab ->
            when (tab) {
                ScreenTab.WORKSPACES -> canManageWorkers(r)
                // Çalışanlar: Müdür (TÜM şantiyeler, yöneticiler dahil) + Yönetici/İK/Mühendis
                // (kayıtlı şantiyeleri) + Formen (kendi şantiyesi). İşçi görmez.
                ScreenTab.PERSONNEL -> r in setOf("boss", "manager", "hr", "engineer", "foreman")
                ScreenTab.WORKERS -> canManageWorkers(r)
                // Müdür menüsü sade: yalnız Ana Menü + Şantiyeler + Ayarlar. Fiş/İzin/Görev sekmesi yok.
                ScreenTab.LEAVES -> r != "boss"
                ScreenTab.RECEIPTS -> r != "boss"
                ScreenTab.TASKS -> r != "boss" && r != "hr"
                ScreenTab.ADMIN -> currentUser.isAdmin
                else -> true // DASHBOARD, SETTINGS
            }
        }
    }

    // Aktif sekme artık görünür değilse (ör. admin yetkisi CANLI alınınca ADMIN sekmesi kaybolur)
    // içerik alanı hâlâ o ekranı çizmesin — kullanıcıyı Ana Menü'ye düşür ve alt-menüyü kapat.
    LaunchedEffect(visibleTabs) {
        if (activeTab !in visibleTabs) {
            activeTab = ScreenTab.DASHBOARD
            isAdminMenuExpanded = false
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        // Bildirim açıkken menü kaydırmayla açılamaz (üst üste binmesin; önce biri kapanmalı).
        gesturesEnabled = drawerState.isOpen || !showNotifications,
        drawerContent = {
            BoxWithConstraints {
                // Admin alt-menüsü açıkken drawer ekranı taşmasın diye genişliği ekranın %94'ü
                // (en çok 600dp) ile sınırlıyoruz; böylece sağdaki "Yönetim Paneli" sütunu ekran
                // içinde kalır ve gerçekten geniş görünür.
                val expandedWidth = minOf(maxWidth * 0.94f, 600.dp)
                val drawerWidth by animateDpAsState(targetValue = if (isAdminMenuExpanded) expandedWidth else 268.dp)
                // Açıkken sol sütunu biraz daraltıp kalan yeri sağ panele bırakıyoruz.
                val leftColumnWidth = if (isAdminMenuExpanded) 210.dp else 268.dp
                ModalDrawerSheet(
                    drawerContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.width(drawerWidth)
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                    // LEFT COLUMN (Main items)
                    Column(
                        modifier = Modifier
                            .width(leftColumnWidth)
                            .fillMaxHeight()
                            .padding(vertical = 16.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            BoxWithConstraints(Modifier.fillMaxWidth()) {
                                val badgeWidth = minOf(maxWidth * 0.46f, 120.dp)
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "${currentUser.name} ${currentUser.surname}".trim(),
                                        modifier = Modifier.weight(1f).alignByBaseline(),
                                        fontSize = 18.sp, fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis
                                    )
                                    Surface(
                                        modifier = Modifier.widthIn(max = badgeWidth).alignByBaseline(),
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ) {
                                        Text(activeWorkspaceName, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            Spacer(Modifier.height(5.dp))
                            Text(
                                text = roleDisplayName(currentUser.role, lang),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        Spacer(modifier = Modifier.height(8.dp))

                        // Navigation Items
                        visibleTabs.forEach { tab ->
                            val isSelected = activeTab == tab
                            NavigationDrawerItem(
                                label = { Text(Localization.t(tabDisplayTitle(tab, currentUser.role), lang), fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
                                selected = isSelected,
                                icon = { Icon(tab.icon, contentDescription = tab.title, modifier = Modifier.size(24.dp)) },
                                onClick = {
                                    activeTab = tab
                                    if (tab == ScreenTab.ADMIN) {
                                        isAdminMenuExpanded = !isAdminMenuExpanded
                                    } else {
                                        isAdminMenuExpanded = false
                                        coroutineScope.launch { drawerState.close() }
                                    }
                                },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
                                shape = RoundedCornerShape(10.dp),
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
                                isAdminMenuExpanded = false
                                coroutineScope.launch { drawerState.close() }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(Localization.t("Oturumu Kapat", lang), fontWeight = FontWeight.Bold)
                        }
                    }

                    // RIGHT COLUMN (Admin sub-items - only rendered when isAdminMenuExpanded is true)
                    if (isAdminMenuExpanded) {
                        VerticalDivider(
                            modifier = Modifier.fillMaxHeight(),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(vertical = 16.dp)
                        ) {
                            Text(
                                text = Localization.t("Yönetim Paneli", lang),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 20.dp, top = 6.dp, bottom = 12.dp)
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            Spacer(modifier = Modifier.height(16.dp))

                            AdminTab.entries.forEach { subTab ->
                                val isSubSelected = activeTab == ScreenTab.ADMIN && activeAdminTab == subTab
                                NavigationDrawerItem(
                                    label = { Text(if (lang == "en") subTab.titleEn else subTab.titleTr, fontSize = 14.sp, fontWeight = FontWeight.Bold) },
                                    selected = isSubSelected,
                                    icon = { Icon(subTab.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        activeTab = ScreenTab.ADMIN
                                        activeAdminTab = subTab
                                        coroutineScope.launch { drawerState.close() }
                                    },
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = NavigationDrawerItemDefaults.colors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                    )
                                )
                            }
                        }
                    }
                }
                }
            }
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(showNotifications, drawerState.isOpen) {
                    val edgePx = 40.dp.toPx()
                    val triggerPx = 20.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (down.position.x < size.width - edgePx) return@awaitEachGesture
                        var total = 0f
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            total += change.position.x - change.previousPosition.x
                            if (!change.pressed) break
                            // Menü açıkken ya da bildirim zaten açıkken açma (üst üste binmesin).
                            if (total < -triggerPx && !showNotifications && !drawerState.isOpen) {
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
                            var showTopWsSwitcher by remember { mutableStateOf(false) }
                            val selectableWorkspaces = if (currentUser.role == "manager" || currentUser.role == "boss") {
                                workspaces
                            } else {
                                val ids = currentUser.approvedWorkspaceIds.split(",").filter { it.isNotBlank() }
                                workspaces.filter { ids.contains(it.id) }
                            }
                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                    val workspaceMenuWidth = maxWidth
                                    FilledTonalButton(
                                        onClick = { showTopWsSwitcher = true },
                                        enabled = selectableWorkspaces.isNotEmpty(),
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = activeWorkspace?.name ?: Localization.t("Şantiye Seç", lang),
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.Default.ArrowDropDown,
                                                contentDescription = Localization.t("Şantiye Seç", lang)
                                            )
                                    }
                                    DropdownMenu(
                                        expanded = showTopWsSwitcher && selectableWorkspaces.isNotEmpty(),
                                        onDismissRequest = { showTopWsSwitcher = false },
                                        modifier = Modifier.width(workspaceMenuWidth),
                                        shape = RoundedCornerShape(12.dp),
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        tonalElevation = 0.dp
                                    ) {
                                        selectableWorkspaces.forEach { ws ->
                                            DropdownMenuItem(
                                                modifier = Modifier.padding(horizontal = 6.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(if (ws.id == currentUser.workspaceId) MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f) else Color.Transparent),
                                                text = { Text(ws.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                                colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.onSecondaryContainer, trailingIconColor = MaterialTheme.colorScheme.onSecondaryContainer),
                                                trailingIcon = if (ws.id == currentUser.workspaceId) ({ Icon(Icons.Default.Check, contentDescription = if (lang == "en") "Selected" else "Seçili") }) else null,
                                                onClick = {
                                                    onSwitchWorkspace(ws.id)
                                                    showTopWsSwitcher = false
                                                }
                                            )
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
                            IconButton(onClick = { onDarkThemeChange(!darkTheme) }) {
                                Text(
                                    text = if (darkTheme) "☀️" else "🌙",
                                    fontSize = 20.sp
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
                        var refreshing by remember { mutableStateOf(false) }
                        LaunchedEffect(refreshing) {
                            if (refreshing) {
                                // Gerçek yenileme: App.kt'deki Firestore dinleyicileri koparılıp
                                // yeniden kurulur (aşağıdaki onRefresh() çağrısı). Burada yalnızca
                                // dönen ikonun göze görünür kalması için kısa bir süre bekleniyor.
                                kotlinx.coroutines.delay(600)
                                refreshing = false
                            }
                        }
                        PullToRefreshBox(
                            isRefreshing = refreshing,
                            onRefresh = {
                                refreshing = true
                                onRefresh()
                            },
                            modifier = Modifier.fillMaxSize()
                        ) {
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
                                        receipts = pendingReceiptsAllTime,
                                        tasks = tasks,
                                        allWorkspaces = workspaces,
                                        bossReceiptsByWorkspace = bossReceiptsByWorkspace,
                                        expenseYear = expenseYear,
                                        expenseMonth = expenseMonth,
                                        onExpenseMonthChange = onExpenseMonthChange,
                                        onLogActivity = onLogActivity,
                                        onSendHrMessage = onSendHrMessage,
                                        onNavigateToTab = { activeTab = it }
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
                                        onBulkDeleteReceipts = onBulkDeleteReceipts,
                                        year = expenseYear,
                                        month = expenseMonth,
                                        onMonthChange = onExpenseMonthChange,
                                        receiptErrors = receiptErrors,
                                        onFetchAllReceipts = onFetchAllReceipts
                                    )
                                    ScreenTab.WORKSPACES -> WorkspacesScreen(
                                        user = currentUser,
                                        lang = lang,
                                        workspaces = workspaces,
                                        allUsers = registeredUsers,
                                        onAddUserToWorkspace = onAddUserToWorkspace,
                                        onRemoveUserFromWorkspace = onRemoveUserFromWorkspace,
                                        getRemovalReason = getRemovalReason,
                                        onApproveUser = onApproveUser,
                                        onCreateWorkspace = onCreateWorkspace,
                                        onDeleteWorkspace = onDeleteWorkspace,
                                        onUpdateWorkspace = onUpdateWorkspace
                                    )
                                    ScreenTab.PERSONNEL -> PersonnelScreen(
                                        user = currentUser,
                                        workspaces = workspaces,
                                        users = registeredUsers,
                                        refreshKey = refreshTrigger
                                    )
                                    ScreenTab.WORKERS -> WorkersScreen(
                                        user = currentUser,
                                        allUsers = registeredUsers,
                                        workspaces = workspaces,
                                        tasks = tasks,
                                        lang = lang,
                                        onRemoveUserFromAllWorkspaces = onRemoveUserFromAllWorkspaces
                                    )
                                    ScreenTab.TASKS -> TasksScreen(
                                        user = currentUser,
                                        lang = lang,
                                        workspaceUsers = registeredUsersFiltered,
                                        workspaceName = currentWorkspace?.name ?: currentUser.workspaceId,
                                        onLogActivity = onLogActivity,
                                        refreshKey = refreshTrigger,
                                        targetTaskId = pendingTaskDeepLinkId,
                                        targetTaskAutoOpenSorun = pendingTaskAutoOpenSorun,
                                        targetTaskAutoOpenMessages = pendingTaskAutoOpenMessages,
                                        targetTaskProjectId = pendingTaskProjectId,
                                        targetTaskCategoryId = pendingTaskCategoryId,
                                        targetTaskEventId = pendingTaskEventId,
                                        onTargetTaskConsumed = { pendingTaskDeepLinkId = null },
                                        workspaceTasks = tasks
                                    )
                                    ScreenTab.SETTINGS -> SettingsScreen(
                                        user = currentUser,
                                        currentLanguage = lang,
                                        onLanguageChange = onLanguageChange,
                                        onSwitchAccount = onSwitchAccount,
                                        onDeleteAccount = onDeleteAccount
                                    )
                                    ScreenTab.ADMIN -> com.astrag.mobile.web.presentation.admin.AdminScreen(
                                        currentUserEmail = currentUser.email,
                                        users = registeredUsers,
                                        auditLog = adminAuditLog,
                                        lang = lang,
                                        errorMessage = adminActionError,
                                        onDismissError = onDismissAdminActionError,
                                        onUpdateUserRole = onUpdateUserRole,
                                        onSetAdminStatus = onSetAdminStatus,
                                        isMaintenanceActive = isMaintenanceActive,
                                        maintenanceMessage = maintenanceMessage,
                                        maintenanceUntilMillis = maintenanceUntilMillis,
                                        onSetMaintenanceMode = onSetMaintenanceMode,
                                        onSetWorkspaceMaintenance = onSetWorkspaceMaintenance,
                                        primaryAdminEmail = primaryAdminEmail,
                                        onSendAnnouncement = onSendAnnouncement,
                                        activeTab = activeAdminTab,
                                        onTabChange = { activeAdminTab = it },
                                        onUnbanUser = onUnbanUser,
                                        workspaces = workspaces,
                                        onAssignWorkspaceManager = onAssignWorkspaceManager
                                    )
                                }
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
                    // KÖK NEDEN: İK'nın gönderdiği düz mesaj bildirimi (hr_direct_message) category="worker"
                    // taşıyor (AppNotification'da özel bir kategorisi yok) — bu yüzden aşağıdaki genel
                    // kategori haritalaması onu yanlışlıkla Şantiyeler sekmesine götürüyordu. Sadece bir
                    // mesaj gösterimi olduğu için, tıklanınca hiçbir sekmeye geçilmez — yalnız okundu
                    // işaretlenip panel kapanır.
                    if (n.kind != "hr_direct_message") {
                        activeTab = when (n.category) {
                            "worker" -> ScreenTab.WORKSPACES
                            "task" -> ScreenTab.TASKS
                            else -> ScreenTab.LEAVES
                        }
                        // Görev bildirimleri, ilgili görevin proje/kategori/sekmesine kadar götürür
                        // (bkz. TasksScreen'in targetTaskId/onTargetTaskConsumed parametreleri).
                        // leaveId, task bildirimleri için task.id taşır (App.kt myNotifications).
                        if (n.category == "task") {
                            pendingTaskDeepLinkId = n.leaveId
                            pendingTaskAutoOpenSorun = n.kind == "task_blocked"
                            pendingTaskAutoOpenMessages = n.kind == "task_message"
                            pendingTaskProjectId = null
                            pendingTaskCategoryId = null
                            pendingTaskEventId = n.id
                        }
                    }
                    onReadNotifications(setOf(n.id))
                    showNotifications = false
                },
                onDelete = { target ->
                    onDeleteNotification(target.id)
                },
                onClearAll = { ids ->
                    onClearAllNotifications(ids)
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

