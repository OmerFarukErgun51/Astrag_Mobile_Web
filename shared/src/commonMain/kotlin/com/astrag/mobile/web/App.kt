package com.astrag.mobile.web

import com.astrag.mobile.web.presentation.workers.WorkersScreen
import com.astrag.mobile.web.presentation.settings.SettingsScreen
import com.astrag.mobile.web.presentation.receipts.ReceiptsScreen
import com.astrag.mobile.web.presentation.receipts.nextReceiptId
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import com.astrag.mobile.web.data.rememberUsersRepository
import com.astrag.mobile.web.data.rememberLocalStore
import com.astrag.mobile.web.domain.canManageWorkers
import com.astrag.mobile.web.domain.canApproveLeaveOf
import com.astrag.mobile.web.domain.roleDisplayName
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.LeaveRequest
import com.astrag.mobile.web.domain.model.Receipt
import com.astrag.mobile.web.domain.model.AppNotification
import com.astrag.mobile.web.domain.model.ActivityEvent
import com.astrag.mobile.web.presentation.dashboard.components.nowMillis
import com.astrag.mobile.web.presentation.receipts.formatTl
import com.astrag.mobile.web.presentation.navigation.ScreenTab
import com.astrag.mobile.web.presentation.navigation.Localization
import com.astrag.mobile.web.presentation.theme.AstragDarkColors
import com.astrag.mobile.web.presentation.theme.AstragLightColors
import com.astrag.mobile.web.presentation.login.LoginScreen
import com.astrag.mobile.web.presentation.dashboard.DashboardScreen
import com.astrag.mobile.web.presentation.workspace.WorkspaceSetupScreen
import com.astrag.mobile.web.presentation.standby.StandbyScreen
import com.astrag.mobile.web.presentation.leaves.LeavesScreen
import com.astrag.mobile.web.presentation.notifications.NotificationsPanel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    var currentUser by remember { mutableStateOf<User?>(null) }
    // Kayıt olan tüm kişiler artık Firestore 'users' koleksiyonunda tutulur; canlı dinlenir.
    var registeredUsers by remember { mutableStateOf<List<User>>(emptyList()) }
    val usersRepo = rememberUsersRepository()
    LaunchedEffect(Unit) {
        usersRepo.observeUsers { registeredUsers = it }
    }
    // Onaylanınca/rol atanınca oturumdaki kullanıcı canlı güncellensin (pending → approved otomatik geçer)
    LaunchedEffect(registeredUsers, currentUser?.email) {
        val cu = currentUser ?: return@LaunchedEffect
        val fresh = registeredUsers.firstOrNull { it.email.equals(cu.email, ignoreCase = true) } ?: return@LaunchedEffect
        if (fresh.workspaceStatus != cu.workspaceStatus || fresh.role != cu.role) {
            currentUser = cu.copy(workspaceStatus = fresh.workspaceStatus, role = fresh.role)
        }
    }
    var activeTab by remember { mutableStateOf(ScreenTab.DASHBOARD) }
    var currentLanguage by remember { mutableStateOf("tr") }

    // Cihazda yerel kalıcı depo (fiş + izin) — uygulama kapanıp açılınca veriler korunur.
    val localStore = rememberLocalStore()

    // Aydınlık / Karanlık tema tercihi (kalıcı). Üst bardaki ampul ikonuyla değişir.
    var darkTheme by remember { mutableStateOf(localStore.loadDarkTheme()) }
    LaunchedEffect(darkTheme) { localStore.saveDarkTheme(darkTheme) }

    // İzin talepleri ve bildirimler uygulama genelinde paylaşılır.
    // İzinler ve fişler yerel depodan yüklenir; değiştikçe geri yazılır.
    var leaveRequests by remember { mutableStateOf(localStore.loadLeaves()) }
    var receipts by remember { mutableStateOf(localStore.loadReceipts()) }
    var activityEvents by remember { mutableStateOf(localStore.loadActivity()) }
    var notifications by remember { mutableStateOf(listOf<AppNotification>()) }
    var showNotifications by remember { mutableStateOf(false) }
    var notifCounter by remember { mutableStateOf(0) }
    var activityCounter by remember { mutableStateOf(0) }

    // Değişiklikleri yerel depoya kaydet (bildirimler kalıcı değil; oturum içi kalır).
    LaunchedEffect(leaveRequests) { localStore.saveLeaves(leaveRequests) }
    LaunchedEffect(receipts) { localStore.saveReceipts(receipts) }
    LaunchedEffect(activityEvents) { localStore.saveActivity(activityEvents) }

    // Canlı Şantiye Akışı'na olay ekler (en yeni üstte, en fazla 50 olay tutulur).
    // actorEmail = olayı yapan kişi → kendi olayını kendi akışında GÖRMEZ (Dashboard'da elenir).
    val pushActivity: (String, String, String) -> Unit = { kind, message, actorEmail ->
        activityCounter += 1
        val ev = ActivityEvent("act_${nowMillis()}_$activityCounter", kind, message, nowMillis(), actorEmail)
        activityEvents = (listOf(ev) + activityEvents).take(50)
    }

    var createdWorkspaceName by remember { mutableStateOf<String?>(null) }
    var createdWorkspaceCode by remember { mutableStateOf<String?>(null) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()

    MaterialTheme(
        colorScheme = if (darkTheme) AstragDarkColors else AstragLightColors
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            if (currentUser == null) {
                LoginScreen(
                    registeredUsers = registeredUsers,
                    onRegister = { user ->
                        // İlk kaydolan kişi kurucu = otomatik onaylı yönetici; sonrakiler onay bekler.
                        val isFounder = registeredUsers.isEmpty()
                        val toSave = if (isFounder)
                            user.copy(role = "manager", workspaceStatus = "approved")
                        else
                            user.copy(workspaceStatus = "pending")
                        usersRepo.saveUser(toSave) { _, _ -> }
                        // Anında görünsün diye iyimser ekleme; dinleyici sonra buluttan senkronlar.
                        registeredUsers = registeredUsers.filterNot { it.email.equals(user.email, ignoreCase = true) } + toSave
                        // Kurucu değilse: onay bekleyen yeni çalışan → yetkililere bildirim düşür.
                        if (!isFounder) {
                            notifCounter += 1
                            notifications = listOf(
                                AppNotification(
                                    id = "ntf_$notifCounter",
                                    leaveId = user.email.lowercase(),
                                    kind = "worker_new",
                                    recipientName = "",
                                    workerName = "${user.name} ${user.surname}".trim(),
                                    workerRole = "",
                                    dateRange = user.shortId,
                                    message = "",
                                    category = "worker",
                                    actorEmail = user.email
                                )
                            ) + notifications
                            pushActivity("worker_new", "${"${user.name} ${user.surname}".trim()} sisteme kaydoldu (onay bekliyor)", user.email)
                        }
                        currentUser = toSave.copy(workspaceId = "w_astrag")
                    },
                    onLoginSuccess = { user ->
                        // Firestore'daki gerçek durumu koru: pending ise onay ekranı görünür.
                        currentUser = user.copy(workspaceId = "w_astrag")
                    }
                )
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
                    userName = currentUser!!.name,
                    shortId = currentUser!!.shortId,
                    onLogout = { currentUser = null }
                )
            } else {
                val visibleTabs = ScreenTab.entries.filter { tab ->
                    when (tab) {
                        ScreenTab.WORKERS -> canManageWorkers(currentUser!!.role)
                        else -> true
                    }
                }

                // Bildirim yönlendirmesi rol bazlı — TEMEL KURAL: işlemi YAPAN kişi kendi
                // işleminin bildirimini ALMAZ (actorName == kendi adı ise elenir).
                //  - Talep bildirimi ("request") o talebi ONAYLAYABİLEN role gider
                //    (işçi/formen → mühendis+İK+yönetici; mühendis → İK+yönetici; İK → yalnız yönetici).
                //  - Sonuç bildirimi (approved/rejected): (a) izni ALANA + (b) o izni onaylayabilecek
                //    DİĞER yetkililere (işlemi yapan hariç) gider — onaylayanın adıyla.
                //  - Çalışan bildirimi (worker_new/worker_approved): Çalışanlar'ı görebilen roller
                //    (yönetici/İK/mühendis), işlemi yapan hariç.
                val notifIsAdmin = canManageWorkers(currentUser!!.role) // panel bilgi amaçlı
                // Kimlik e-POSTA ile eşleştirilir (ad tekil değil — aynı adlı kişiler karışmasın).
                val myEmail = currentUser!!.email
                val myNotifications = notifications.filter { n ->
                    val isActor = n.actorEmail.isNotBlank() && n.actorEmail.equals(myEmail, ignoreCase = true)
                    val isRecipient = n.recipientEmail.isNotBlank() && n.recipientEmail.equals(myEmail, ignoreCase = true)
                    when (n.category) {
                        "worker" -> canManageWorkers(currentUser!!.role) && !isActor
                        else -> when (n.kind) {
                            "request" -> canApproveLeaveOf(currentUser!!.role, n.workerRole) && !isActor
                            "approved", "rejected" ->
                                isRecipient ||
                                    (canApproveLeaveOf(currentUser!!.role, n.workerRole) && !isActor)
                            else -> isRecipient // overturned → yalnız orijinal onaylayan
                        }
                    }
                }
                val unreadCount = myNotifications.count { !it.read }

                // Panel açılınca kullanıcının bildirimleri okundu sayılır (rozet temizlenir)
                val markMyNotificationsRead = {
                    val myIds = myNotifications.map { it.id }.toSet()
                    notifications = notifications.map { n ->
                        if (n.id in myIds && !n.read) n.copy(read = true) else n
                    }
                }

                // Yeni izin talebi → listeye ekle + yönetici/İK'ya bildirim üret
                val submitLeave: (LeaveRequest) -> Unit = { raw ->
                    // Benzersiz ID (zaman + sayaç) — random çakışması yok.
                    activityCounter += 1
                    val req = raw.copy(id = "lv_${nowMillis()}_$activityCounter")
                    leaveRequests = listOf(req) + leaveRequests
                    pushActivity("leave_request", "${req.workerName} ${req.totalDays} günlük ${req.leaveType} talep etti", req.workerEmail)
                    notifCounter += 1
                    notifications = listOf(
                        AppNotification(
                            id = "ntf_$notifCounter",
                            leaveId = req.id,
                            kind = "request",
                            recipientName = "",
                            workerName = req.workerName,
                            workerRole = req.role,
                            dateRange = "${req.startDate} → ${req.endDate}",
                            message = req.reason,
                            actorEmail = req.workerEmail
                        )
                    ) + notifications
                }

                // Onay / Ret kararı → talebi güncelle, talep bildirimini kaldır, talep sahibine sonuç bildir
                val decideLeave: (LeaveRequest, String, String) -> Unit = { req, status, reason ->
                    // Kararı veren kişinin adı/rolü kaydedilir (kartta "Onaylayan/Reddeden • rütbe").
                    val decider = currentUser!!.name
                    val deciderRole = currentUser!!.role
                    val deciderEmail = currentUser!!.email
                    // Onaylı bir izin reddediliyorsa bu bir ÜST-ONAY İPTALİ'dir; orijinal onaylayana haber ver.
                    val wasApproved = req.status == "approved"
                    val originalApproverEmail = req.decidedByEmail
                    val dateRange = "${req.startDate} → ${req.endDate}"

                    leaveRequests = leaveRequests.map { r ->
                        if (r.id == req.id)
                            r.copy(status = status, rejectionReason = reason, decidedBy = decider, decidedByEmail = deciderEmail, decidedByRole = deciderRole)
                        else r
                    }
                    val decisionWord = if (status == "approved") "onayladı" else "reddetti"
                    pushActivity(
                        if (status == "approved") "leave_approved" else "leave_rejected",
                        "$decider, ${req.workerName} adlı çalışanın iznini $decisionWord",
                        deciderEmail
                    )
                    val withoutRequest = notifications.filterNot { it.leaveId == req.id && it.kind == "request" }

                    val fresh = mutableListOf<AppNotification>()
                    // Sonuç bildirimi → izni ALANA + o izni onaylayabilen DİĞER yetkililere (filtre yönlendirir).
                    // Karar veren (actor) yazılır: hem "Onaylayan/Reddeden" gösterilir hem actor filtreyle elenir.
                    notifCounter += 1
                    fresh.add(
                        AppNotification(
                            id = "ntf_$notifCounter",
                            leaveId = req.id,
                            kind = status,
                            recipientName = req.workerName,
                            recipientEmail = req.workerEmail,
                            workerName = req.workerName,
                            workerRole = req.role,
                            dateRange = dateRange,
                            message = reason,
                            actorName = decider,
                            actorEmail = deciderEmail,
                            actorRole = deciderRole
                        )
                    )
                    // Üst-onay iptali → izni onaylayan kişiye bildirim (e-posta ile hedeflenir)
                    if (wasApproved && status == "rejected" && originalApproverEmail.isNotBlank() && !originalApproverEmail.equals(deciderEmail, ignoreCase = true)) {
                        notifCounter += 1
                        fresh.add(
                            AppNotification(
                                id = "ntf_$notifCounter",
                                leaveId = req.id,
                                kind = "overturned",
                                recipientName = req.decidedBy,
                                recipientEmail = originalApproverEmail,
                                workerName = req.workerName,
                                workerRole = req.role,
                                dateRange = dateRange,
                                message = reason
                            )
                        )
                    }
                    notifications = fresh + withoutRequest
                }

                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        ModalDrawerSheet(
                            drawerContainerColor = MaterialTheme.colorScheme.surfaceVariant,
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
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(top = 12.dp)
                                )
                                Text(
                                    text = currentUser!!.email,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Divider(modifier = Modifier.padding(top = 16.dp), color = MaterialTheme.colorScheme.outline)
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
                    Box(modifier = Modifier.fillMaxSize()) {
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
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                navigationIcon = {
                                    IconButton(onClick = {
                                        coroutineScope.launch { drawerState.open() }
                                    }) {
                                        Icon(Icons.Default.Menu, contentDescription = "Menü", tint = MaterialTheme.colorScheme.onSurface)
                                    }
                                },
                                actions = {
                                    // Ampul: aydınlık↔karanlık geçişi (zilin solunda).
                                    // Karanlıkta sönük ampul 🌙, aydınlıkta yanan ampul 💡 gösterilir.
                                    IconButton(onClick = { darkTheme = !darkTheme }) {
                                        Text(
                                            text = if (darkTheme) "💡" else "🌙",
                                            fontSize = 20.sp
                                        )
                                    }
                                    IconButton(onClick = { showNotifications = true }) {
                                        BadgedBox(
                                            badge = {
                                                if (unreadCount > 0) {
                                                    Badge(containerColor = Color(0xFFD32F2F), contentColor = Color.White) {
                                                        Text(unreadCount.toString(), fontSize = 10.sp)
                                                    }
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Default.Notifications, contentDescription = "Bildirimler", tint = MaterialTheme.colorScheme.onSurface)
                                        }
                                    }
                                },
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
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
                                    user = currentUser!!,
                                    lang = currentLanguage,
                                    activityEvents = activityEvents,
                                    registeredUsers = registeredUsers,
                                    receipts = receipts
                                )
                                ScreenTab.LEAVES -> LeavesScreen(
                                    user = currentUser!!,
                                    lang = currentLanguage,
                                    requests = leaveRequests,
                                    onSubmit = submitLeave,
                                    onApprove = { req -> decideLeave(req, "approved", "") },
                                    onReject = { req, reason -> decideLeave(req, "rejected", reason) }
                                )
                                ScreenTab.RECEIPTS -> ReceiptsScreen(
                                    user = currentUser!!,
                                    lang = currentLanguage,
                                    receipts = receipts,
                                    // Benzersiz, kategoriden bağımsız artan ID mevcut listeye göre atanır.
                                    onAddReceipt = { r ->
                                        receipts = listOf(r.copy(id = nextReceiptId(receipts))) + receipts
                                        pushActivity("receipt", "${r.uploadedBy} yeni bir fiş yükledi (${formatTl(r.amount)} TL)", currentUser!!.email)
                                    },
                                    onUpdateReceipt = { u -> receipts = receipts.map { if (it.id == u.id) u else it } },
                                    onDeleteReceipt = { r -> receipts = receipts.filterNot { it.id == r.id } }
                                )
                                ScreenTab.WORKERS -> WorkersScreen(
                                    user = currentUser!!,
                                    lang = currentLanguage,
                                    people = registeredUsers,
                                    onApprove = { person, role ->
                                        // Onayla + rol ata; canlı dinleyici listeyi güncelleyecek.
                                        usersRepo.approveUser(person.email, role) { _, _ -> }
                                        registeredUsers = registeredUsers.map {
                                            if (it.email.equals(person.email, ignoreCase = true))
                                                it.copy(role = role, workspaceStatus = "approved") else it
                                        }
                                        // Bekleyen "yeni çalışan" bildirimini kaldır, "onaylandı" bildirimi düşür.
                                        val emailKey = person.email.lowercase()
                                        val withoutNew = notifications.filterNot {
                                            it.category == "worker" && it.kind == "worker_new" && it.leaveId == emailKey
                                        }
                                        notifCounter += 1
                                        notifications = listOf(
                                            AppNotification(
                                                id = "ntf_$notifCounter",
                                                leaveId = emailKey,
                                                kind = "worker_approved",
                                                recipientName = "",
                                                workerName = "${person.name} ${person.surname}".trim(),
                                                workerRole = role,
                                                dateRange = person.shortId,
                                                message = "",
                                                category = "worker",
                                                actorName = currentUser!!.name,
                                                actorEmail = currentUser!!.email,
                                                actorRole = currentUser!!.role
                                            )
                                        ) + withoutNew
                                        pushActivity(
                                            "worker_approved",
                                            "${currentUser!!.name}, ${"${person.name} ${person.surname}".trim()} adlı çalışanı ${roleDisplayName(role, "tr")} olarak onayladı",
                                            currentUser!!.email
                                        )
                                    },
                                    onDelete = { person ->
                                        // Firestore'dan sil; canlı dinleyici listeyi güncelleyecek.
                                        usersRepo.deleteUser(person.email) { _, _ -> }
                                        registeredUsers = registeredUsers.filterNot { it.email.equals(person.email, ignoreCase = true) }
                                    }
                                )
                                ScreenTab.SETTINGS -> SettingsScreen(
                                    user = currentUser!!,
                                    currentLanguage = currentLanguage,
                                    onLanguageChange = { currentLanguage = it },
                                    // Test verilerini temizle: yerel fiş + izin kayıtlarını ve
                                    // oturum içi bildirimleri sıfırlar (kullanıcı hesapları etkilenmez).
                                    onClearTestData = {
                                        leaveRequests = emptyList()
                                        receipts = emptyList()
                                        activityEvents = emptyList()
                                        notifications = emptyList()
                                        localStore.clearAll()
                                    },
                                    // Hesap değiştir: oturumu kapatmadan profili yeni Google hesabına taşı.
                                    onSwitchAccount = { newEmail, newUid, onResult ->
                                        val cu = currentUser
                                        when {
                                            cu == null -> onResult(false, null)
                                            newEmail.equals(cu.email, ignoreCase = true) ->
                                                onResult(false, "Zaten bu hesaptasın.")
                                            registeredUsers.any { it.email.equals(newEmail, ignoreCase = true) } ->
                                                onResult(false, "Bu Google hesabı zaten sistemde kayıtlı. Farklı bir hesap seç.")
                                            else -> {
                                                val migrated = cu.copy(
                                                    username = newEmail.substringBefore("@"),
                                                    email = newEmail,
                                                    uid = newUid
                                                )
                                                usersRepo.migrateUser(cu.email, migrated) { ok, msg ->
                                                    if (ok) {
                                                        registeredUsers = registeredUsers
                                                            .filterNot { it.email.equals(cu.email, ignoreCase = true) } + migrated
                                                        currentUser = migrated
                                                    }
                                                    onResult(ok, msg)
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                            }
                        }
                    }

                    // BİLDİRİM YAN PANELİ (sağdan kayar, tüm ekranı kaplar)
                    NotificationsPanel(
                        visible = showNotifications,
                        notifications = myNotifications,
                        isAdmin = notifIsAdmin,
                        lang = currentLanguage,
                        onNotificationClick = { n ->
                            activeTab = if (n.category == "worker") ScreenTab.WORKERS else ScreenTab.LEAVES
                            markMyNotificationsRead()
                            showNotifications = false
                        },
                        onDelete = { target ->
                            notifications = notifications.filterNot { it.id == target.id }
                        },
                        onClearAll = {
                            val myIds = myNotifications.map { it.id }.toSet()
                            notifications = notifications.filterNot { it.id in myIds }
                        },
                        onDismiss = {
                            markMyNotificationsRead()
                            showNotifications = false
                        }
                    )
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