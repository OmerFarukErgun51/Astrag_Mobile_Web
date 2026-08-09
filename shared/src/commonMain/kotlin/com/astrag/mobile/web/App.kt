package com.astrag.mobile.web

import com.astrag.mobile.web.presentation.workspace.WorkspacesScreen
import com.astrag.mobile.web.presentation.settings.SettingsScreen
import com.astrag.mobile.web.presentation.receipts.ReceiptsScreen
import com.astrag.mobile.web.presentation.receipts.nextReceiptId
import com.astrag.mobile.web.presentation.receipts.receiptMonthFolder
import com.astrag.mobile.web.presentation.leaves.nextLeaveId
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.ArrowDropDown
import com.astrag.mobile.web.presentation.network.rememberIsOnline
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
import com.astrag.mobile.web.data.rememberLeavesRepository
import com.astrag.mobile.web.data.rememberReceiptsRepository
import com.astrag.mobile.web.data.rememberActivityRepository
import com.astrag.mobile.web.data.rememberLocalStore
import com.astrag.mobile.web.data.rememberTasksRepository
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.presentation.tasks.TasksScreen
import com.astrag.mobile.web.domain.canManageWorkers
import com.astrag.mobile.web.domain.canApproveLeaveOf
import com.astrag.mobile.web.domain.roleDisplayName
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.LeaveRequest
import com.astrag.mobile.web.domain.model.Receipt
import com.astrag.mobile.web.domain.model.AppNotification
import com.astrag.mobile.web.domain.model.ActivityEvent
import com.astrag.mobile.web.presentation.dashboard.components.nowMillis
import com.astrag.mobile.web.presentation.dashboard.components.currentDate
import com.astrag.mobile.web.presentation.dashboard.components.formatTimestamp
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
import com.astrag.mobile.web.data.rememberWorkspaceRepository
import com.astrag.mobile.web.domain.model.Workspace

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    val isOnline = rememberIsOnline()
    var currentUser by remember { mutableStateOf<User?>(null) }
    // Kayıt olan tüm kişiler artık Firestore 'users' koleksiyonunda tutulur; canlı dinlenir.
    var registeredUsers by remember { mutableStateOf<List<User>>(emptyList()) }
    // Kullanıcı listesi buluttan İLK kez gelene kadar giriş/kayıt kararı verilmez.
    // "Henüz yüklenmedi" ile "gerçekten boş"u ayırır; boş pencere kaynaklı rol/giriş hatalarını önler.
    var usersLoaded by remember { mutableStateOf(false) }
    val usersRepo = rememberUsersRepository()
    val leavesRepo = rememberLeavesRepository()
    val receiptsRepo = rememberReceiptsRepository()
    val workspaceRepo = rememberWorkspaceRepository()
    val tasksRepo = rememberTasksRepository()
    // Canlı Şantiye Akışı olayları Firestore 'activity' koleksiyonunda tutulur (işlem anında yazılır).
    val activityRepo = rememberActivityRepository()
    var activityEventsRaw by remember { mutableStateOf<List<ActivityEvent>>(emptyList()) }
    var activityCounter by remember { mutableStateOf(0) }
    var currentWorkspace by remember { mutableStateOf<Workspace?>(null) }
    var workspaces by remember { mutableStateOf<List<Workspace>>(emptyList()) }

    var leaveRequests by remember { mutableStateOf<List<LeaveRequest>>(emptyList()) }
    var receipts by remember { mutableStateOf<List<Receipt>>(emptyList()) }
    var tasks by remember { mutableStateOf<List<Task>>(emptyList()) }
    // Müdür gider panosu: şantiyeId → o şantiyenin seçili aydaki fişleri.
    var bossReceiptsByWs by remember { mutableStateOf<Map<String, List<Receipt>>>(emptyMap()) }

    // Fişler AY bazlı dinlenir (receipts/{kategori}/{Ay_Yıl}/...). Seçili ay değişince yeniden dinlenir.
    val initialDate = remember { currentDate() } // (yıl, ay, gün)
    var selReceiptYear by remember { mutableStateOf(initialDate.first) }
    var selReceiptMonth by remember { mutableStateOf(initialDate.second) }
    val selReceiptMonthFolder = receiptMonthFolder(selReceiptYear, selReceiptMonth)

    // Global dinleyiciler: giriş / kurucu tespiti / şantiye listesi.
    LaunchedEffect(Unit) {
        usersRepo.observeGlobalUsers { registeredUsers = it; usersLoaded = true }
        workspaceRepo.observeWorkspaces { workspaces = it }
    }

    // Aktif şantiyeye göre veriler: üyeler, izinler, canlı akış, şantiye bilgisi, görevler.
    // GÜVENLİK: yalnız ONAYLI (approved) kullanıcı şantiye verisini dinler; pending'ken hiçbir
    // veri cihaza inmez (kurallar da sunucuda reddediyor — bu, gereksiz hata/gürültüyü önler).
    LaunchedEffect(currentUser?.workspaceId, currentUser?.workspaceStatus) {
        val wsId = currentUser?.workspaceId ?: ""
        val approved = currentUser?.workspaceStatus == "approved"
        // NOT: registeredUsers artık YALNIZ global observeGlobalUsers'tan gelir (çakışma yok).
        // Aktif şantiyenin üyeleri global listeden registeredUsersFiltered ile türetilir.
        if (wsId.isNotBlank() && approved) {
            leavesRepo.observeLeaves(wsId) { leaveRequests = it }
            activityRepo.observeActivity(wsId) { activityEventsRaw = it }
            tasksRepo.observeTasks(wsId) { tasks = it }
            workspaceRepo.getWorkspaceById(wsId) { ws, _ ->
                currentWorkspace = ws
            }
        } else {
            currentWorkspace = null
            leaveRequests = emptyList()
            activityEventsRaw = emptyList()
            tasks = emptyList()
        }
    }

    // Aktif şantiye + seçili ay değişince fişleri dinle (yalnız ONAYLI kullanıcı).
    LaunchedEffect(currentUser?.workspaceId, currentUser?.workspaceStatus, selReceiptMonthFolder) {
        val wsId = currentUser?.workspaceId ?: ""
        val approved = currentUser?.workspaceStatus == "approved"
        if (wsId.isNotBlank() && approved) {
            receiptsRepo.observeReceiptsForMonth(wsId, selReceiptMonthFolder) { receipts = it }
        } else {
            receipts = emptyList()
        }
    }

    // Müdür gider panosu: TÜM şantiyelerin seçili aydaki fişlerini topla (tek seferlik).
    val bossWsIdsKey = workspaces.joinToString(",") { it.id }
    LaunchedEffect(currentUser?.role, bossWsIdsKey, selReceiptMonthFolder) {
        if (currentUser?.role == "boss" && workspaces.isNotEmpty()) {
            receiptsRepo.fetchReceiptsForWorkspacesMonth(workspaces.map { it.id }, selReceiptMonthFolder) {
                bossReceiptsByWs = it
            }
        } else if (currentUser?.role == "boss") {
            bossReceiptsByWs = emptyMap()
        }
    }

    // Onaylanınca/rol atanınca oturumdaki kullanıcı canlı güncellensin (pending → approved otomatik geçer)
    LaunchedEffect(registeredUsers, currentUser?.email) {
        val cu = currentUser ?: return@LaunchedEffect
        val fresh = registeredUsers.firstOrNull { it.email.equals(cu.email, ignoreCase = true) } ?: return@LaunchedEffect
        if (fresh.workspaceStatus != cu.workspaceStatus || fresh.role != cu.role || fresh.workspaceId != cu.workspaceId) {
            currentUser = cu.copy(workspaceStatus = fresh.workspaceStatus, role = fresh.role, workspaceId = fresh.workspaceId)
        }
    }
    var activeTab by remember { mutableStateOf(ScreenTab.DASHBOARD) }
    var currentLanguage by remember { mutableStateOf("tr") }

    // Cihazda yerel kalıcı depo (tema + akış)
    val localStore = rememberLocalStore()

    // Aydınlık / Karanlık tema tercihi (kalıcı). Üst bardaki ampul ikonuyla değişir.
    var darkTheme by remember { mutableStateOf(localStore.loadDarkTheme()) }
    LaunchedEffect(darkTheme) { localStore.saveDarkTheme(darkTheme) }

    var readNotificationIds by remember { mutableStateOf(setOf<String>()) }
    var deletedNotificationIds by remember { mutableStateOf(setOf<String>()) }
    var showNotifications by remember { mutableStateOf(false) }
    // Bildirim okundu/silindi durumu HESABA ÖZELdir. Aynı telefonda hesap değişince sıfırla:
    // A hesabında bir bildirimi okusan/silse bile B hesabında o bildirim yeniden görünsün.
    LaunchedEffect(currentUser?.email) {
        readNotificationIds = emptySet()
        deletedNotificationIds = emptySet()
    }

    // Bugünün yerel gün anahtarı ("yyyy-M-d"). currentDate() cihazın yerel tarihini verir.
    val todayKey = run { val (y, m, d) = currentDate(); "$y-$m-$d" }

    // Canlı akışa olay yazar: zaman = İŞLEM ANI (saat/dakika/tarih), gün anahtarı = bugün.
    // targetEmail BOŞ → akışı gören herkese; DOLU → yalnız o kişiye özel (ör. Müdür'ün yönetici ataması).
    fun logActivity(kind: String, message: String, actorEmail: String, targetEmail: String = "") {
        val wsId = currentUser?.workspaceId ?: ""
        if (wsId.isNotBlank()) {
            activityCounter += 1
            val ts = nowMillis()
            val ev = ActivityEvent(
                id = "act_${ts}_$activityCounter",
                kind = kind,
                message = message,
                timeMillis = ts,
                actorEmail = actorEmail,
                dayKey = todayKey,
                stamp = formatTimestamp(ts), // olay ANINDAKİ yerel tarih+saat "dd.MM.yyyy HH:mm"
                targetEmail = targetEmail
            )
            activityRepo.logActivity(wsId, ev) { _, _ -> }
        }
    }

    val myWorkspaceId = currentUser?.workspaceId

    // Aktif şantiyenin ÜYELERİ (aktif workspaceId'si farklı olsa da üyeyse dahil).
    // Böylece yönetici, o şantiyedeki formen/işçi vb. herkesin iznini görüp onaylayabilir.
    val registeredUsersFiltered = remember(registeredUsers, myWorkspaceId) {
        if (myWorkspaceId.isNullOrBlank()) emptyList()
        else registeredUsers.filter { it.workspaceIds.split(",").contains(myWorkspaceId) }
    }

    val leaveRequestsFiltered = remember(leaveRequests, registeredUsersFiltered, currentUser) {
        val emails = registeredUsersFiltered.map { it.email.lowercase() }.toSet()
        val curMail = currentUser?.email?.lowercase()
        leaveRequests.filter { req ->
            val m = req.workerEmail.lowercase()
            m in emails || (curMail != null && m == curMail)
        }
    }

    val receiptsFiltered = remember(receipts, registeredUsersFiltered, currentUser) {
        val emails = registeredUsersFiltered.map { it.email.lowercase() }.toSet()
        val curMail = currentUser?.email?.lowercase()
        receipts.filter { r ->
            val m = r.uploaderEmail.lowercase()
            m in emails || (curMail != null && m == curMail)
        }
    }

    // Gün değişince (veya açılışta) bugüne ait olmayan eski olayları temizle → veri birikmez.
    LaunchedEffect(todayKey, currentUser?.workspaceId) {
        val wsId = currentUser?.workspaceId ?: ""
        if (wsId.isNotBlank()) activityRepo.purgeOldEvents(wsId, todayKey)
    }

    // Canlı Şantiye Akışı olayları Firestore 'canli_akis' koleksiyonundan gelir (her olay İŞLEM ANINDA yazılır).
    // Yalnız BUGÜNÜN olayları gösterilir (dayKey == bugün), en yeni üstte. Eski günler purge ile silinir.
    val activityEvents = remember(activityEventsRaw, registeredUsersFiltered, currentUser, todayKey) {
        val emails = registeredUsersFiltered.map { it.email.lowercase() }.toSet()
        val curMail = currentUser?.email?.lowercase()
        activityEventsRaw
            .filter { it.dayKey == todayKey }
            .filter { ev ->
                val m = ev.actorEmail.lowercase()
                m in emails || m.isBlank() || (curMail != null && m == curMail)
            }
            .sortedByDescending { it.timeMillis }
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
                if (!usersLoaded) {
                    // Bulut kullanıcı listesi İLK kez gelene kadar bekle. Aksi halde boş liste,
                    // kayıtlı kullanıcıyı yanlışlıkla kayıt/kurucu akışına düşürür (rol kayması).
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else LoginScreen(
                    registeredUsers = registeredUsers,
                    // Girişte bulut doğrulaması: bellekteki liste bayat olabilir (ör. kendi hesabını
                    // silen kullanıcı). Kaydı gerçekten silinmişse eşleşme bulunmasın → onay bekler.
                    lookupUser = { email, onResult -> usersRepo.getUser(email, onResult) },
                    onRegister = { user ->
                        // İLK giren = kurucu (onaylı yönetici); SONRAKİLER onay bekler (pending → Standby).
                        // Karar bellekteki (bayat olabilen) listeye değil, BULUTA göre verilir:
                        // sistemde en az bir yönetici varsa ASLA otomatik yönetici atanmaz.
                        val alreadyRegistered = registeredUsers.any { it.email.equals(user.email, ignoreCase = true) }
                        usersRepo.bossExists { bossExists ->
                            val isFounder = !bossExists && !alreadyRegistered
                            val toSave = if (isFounder)
                                user.copy(role = "boss", workspaceStatus = "approved") // İlk kayıt = Müdür
                            else
                                user.copy(role = "", workspaceStatus = "pending")
                            usersRepo.saveUser(toSave) { _, _ -> }
                            // Anında görünsün diye iyimser ekleme; dinleyici sonra buluttan senkronlar.
                            registeredUsers = registeredUsers.filterNot { it.email.equals(user.email, ignoreCase = true) } + toSave
                            currentUser = toSave
                        }
                    },
                    onLoginSuccess = { user ->
                        // Firestore'daki gerçek durumu koru: pending ise onay ekranı görünür.
                        currentUser = user
                    }
                )
            } else if (currentUser!!.workspaceId.isBlank() && currentUser!!.role != "manager" && currentUser!!.role != "boss") {
                // Yönetici ilk girişte şantiye kurmaya ZORLANMAZ; doğrudan uygulamaya girer
                // ve şantiyeyi "Şantiyeler → Yeni şantiye ekle" bölümünden oluşturur.
                // Aktif şantiyesi olmayan diğer roller (katılmak için) bu ekranı görür.
                WorkspaceSetupScreen(
                    user = currentUser!!,
                    workspaceCode = createdWorkspaceCode,
                    onWorkspaceCreated = { name ->
                        workspaceRepo.createWorkspace(name, currentUser!!.email) { ws, error ->
                            if (ws != null) {
                                createdWorkspaceName = ws.name
                                createdWorkspaceCode = ws.inviteCode
                                currentWorkspace = ws
                            }
                        }
                    },
                    onWorkspaceConfirmed = {
                        val ws = currentWorkspace
                        if (ws != null) {
                            usersRepo.updateUserWorkspace(currentUser!!.email, ws.id, "approved") { ok, _ ->
                                if (ok) {
                                    logActivity("workspace_created", "${currentUser!!.name} ${currentUser!!.surname} yeni bir şantiye grubu kurdu: ${ws.name}", currentUser!!.email)
                                    currentUser = currentUser!!.copy(workspaceId = ws.id, workspaceStatus = "approved")
                                }
                            }
                        }
                    },
                    onJoinRequest = { code, onResult ->
                        workspaceRepo.getWorkspaceByInviteCode(code) { ws, error ->
                            if (ws != null) {
                                usersRepo.updateUserWorkspace(currentUser!!.email, ws.id, "pending") { ok, _ ->
                                    if (ok) {
                                        logActivity("worker_new", "${currentUser!!.name} ${currentUser!!.surname} sisteme kaydoldu (onay bekliyor)", currentUser!!.email)
                                        currentUser = currentUser!!.copy(workspaceId = ws.id, workspaceStatus = "pending")
                                        onResult(true)
                                    } else {
                                        onResult(false)
                                    }
                                }
                            } else {
                                onResult(false)
                            }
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
                val visibleTabs = remember(currentUser!!.role) {
                    val r = currentUser!!.role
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

                val myNotifications = remember(leaveRequestsFiltered, registeredUsersFiltered, tasks, currentUser, readNotificationIds, deletedNotificationIds) {
                    val cu = currentUser ?: return@remember emptyList<AppNotification>()
                    // Müdür (boss) alt-rütbe işlem bildirimleri ALMAZ; işleri Dashboard/akıştan izler.
                    if (cu.role == "boss") return@remember emptyList<AppNotification>()
                    val list = mutableListOf<AppNotification>()

                    // 1. Pending Workers -> "worker_new"
                    // O ŞANTİYEYE ÖZEL pending (kartın rozetiyle birebir): üye ama bu şantiyede onaysız.
                    val myWs = cu.workspaceId
                    if (canManageWorkers(cu.role) && !myWs.isNullOrBlank()) {
                        registeredUsersFiltered.forEach { u ->
                            val pendingHere = u.workspaceIds.split(",").contains(myWs) &&
                                !u.approvedWorkspaceIds.split(",").contains(myWs)
                            if (pendingHere) {
                                list.add(
                                    AppNotification(
                                        id = "worker_new_${u.email}",
                                        leaveId = u.email.lowercase(),
                                        kind = "worker_new",
                                        recipientName = "",
                                        workerName = "${u.name} ${u.surname}".trim(),
                                        workerRole = "",
                                        dateRange = u.shortId,
                                        message = "",
                                        category = "worker",
                                        actorEmail = u.email,
                                        read = "worker_new_${u.email}" in readNotificationIds
                                    )
                                )
                            }
                        }
                    }

                    // 2. Approved Workers -> "worker_approved"
                    registeredUsersFiltered.forEach { u ->
                        if (u.workspaceStatus == "approved" && u.email.equals(cu.email, ignoreCase = true) && u.role != "manager" && u.role != "boss") {
                            list.add(
                                AppNotification(
                                    id = "worker_approved_${u.email}",
                                    leaveId = u.email.lowercase(),
                                    kind = "worker_approved",
                                    recipientName = "",
                                    workerName = "${u.name} ${u.surname}".trim(),
                                    workerRole = u.role,
                                    dateRange = u.shortId,
                                    message = "",
                                    category = "worker",
                                    actorName = "Yönetici",
                                    actorEmail = "",
                                    read = "worker_approved_${u.email}" in readNotificationIds
                                )
                            )
                        }
                    }

                    // 3. Leaves -> "request", "approved", "rejected"
                    leaveRequestsFiltered.forEach { req ->
                        if (req.status == "pending") {
                            if (canApproveLeaveOf(cu.role, req.role) && !req.workerEmail.equals(cu.email, ignoreCase = true)) {
                                list.add(
                                    AppNotification(
                                        id = "leave_req_${req.id}",
                                        leaveId = req.id,
                                        kind = "request",
                                        recipientName = "",
                                        workerName = req.workerName,
                                        workerRole = req.role,
                                        dateRange = "${req.startDate} → ${req.endDate}",
                                        message = req.reason,
                                        actorEmail = req.workerEmail,
                                        read = "leave_req_${req.id}" in readNotificationIds
                                    )
                                )
                            }
                        } else {
                            val isActor = req.decidedByEmail.equals(cu.email, ignoreCase = true)
                            val isRecipient = req.workerEmail.equals(cu.email, ignoreCase = true)
                            val showToMe = isRecipient || (canApproveLeaveOf(cu.role, req.role) && !isActor)

                            if (showToMe) {
                                list.add(
                                    AppNotification(
                                        id = "leave_decided_${req.id}_${req.status}",
                                        leaveId = req.id,
                                        kind = req.status,
                                        recipientName = req.workerName,
                                        recipientEmail = req.workerEmail,
                                        workerName = req.workerName,
                                        workerRole = req.role,
                                        dateRange = "${req.startDate} → ${req.endDate}",
                                        message = req.rejectionReason.ifBlank { req.reason },
                                        actorName = req.decidedBy,
                                        actorEmail = req.decidedByEmail,
                                        actorRole = req.decidedByRole,
                                        read = "leave_decided_${req.id}_${req.status}" in readNotificationIds
                                    )
                                )
                            }
                        }
                    }

                    // 4. Tasks -> "task_new", "task_review", "task_blocked"
                    tasks.forEach { task ->
                        if (task.assigneeEmail.equals(cu.email, ignoreCase = true)) {
                            if (task.status == "pending") {
                                list.add(
                                    AppNotification(
                                        id = "task_new_${task.id}",
                                        leaveId = task.id,
                                        kind = "task_new",
                                        recipientName = task.assigneeName,
                                        recipientEmail = task.assigneeEmail,
                                        workerName = task.creatorName,
                                        dateRange = task.deadline,
                                        message = task.title,
                                        category = "task",
                                        read = "task_new_${task.id}" in readNotificationIds
                                    )
                                )
                            }
                        }
                        if (task.status == "review" || task.status == "blocked" || task.status == "in_progress") {
                            val isAssigner = cu.role == "manager" || cu.role == "engineer" || cu.role == "foreman"
                            if (isAssigner && cu.email.equals(task.creatorEmail, ignoreCase = true)) {
                                val statusMsg = when (task.status) {
                                    "blocked" -> "🔴 Sorun Bildirildi: ${task.blockedReason}"
                                    "in_progress" -> "🟡 Görev Devam Ediyor: ${task.title}"
                                    else -> "🟢 Görev Bitti: ${task.title} (Onay Bekliyor)"
                                }
                                list.add(
                                    AppNotification(
                                        id = "task_${task.status}_${task.id}",
                                        leaveId = task.id,
                                        kind = "task_${task.status}",
                                        recipientName = task.creatorName,
                                        recipientEmail = task.creatorEmail,
                                        workerName = task.assigneeName,
                                        dateRange = task.deadline,
                                        message = statusMsg,
                                        category = "task",
                                        read = "task_${task.status}_${task.id}" in readNotificationIds
                                    )
                                )
                            }
                        }
                    }

                    list.filter { it.id !in deletedNotificationIds }.sortedByDescending { it.id }
                }

                val unreadCount = remember(myNotifications) { myNotifications.count { !it.read } }

                val markMyNotificationsRead = {
                    val myIds = myNotifications.map { it.id }.toSet()
                    readNotificationIds = readNotificationIds + myIds
                }

                // Yeni izin talebi → veritabanına kaydet + yönetici/İK'ya bildirim üret
                val submitLeave: (LeaveRequest) -> Unit = { raw ->
                    val newId = nextLeaveId(leaveRequests)
                    val req = raw.copy(id = newId)
                    leavesRepo.saveLeave(currentUser?.workspaceId ?: "", req) { _, _ -> }
                    logActivity("leave_request", "${req.workerName} ${req.totalDays} günlük ${req.leaveType} talep etti", req.workerEmail)
                }

                // İzin güncelleme (düzenleme) → veritabanına kaydet + yetkiliye bildirim üret
                val updateLeave: (LeaveRequest, Int) -> Unit = { req, originalDays ->
                    val isLengthened = req.totalDays > originalDays
                    val updatedReq = req.copy(
                        status = "pending",
                        decidedBy = "",
                        decidedByEmail = "",
                        decidedByRole = ""
                    )
                    leavesRepo.saveLeave(currentUser?.workspaceId ?: "", updatedReq) { _, _ -> }

                    val activityMsg = if (isLengthened) {
                        "${req.workerName} iznini ${req.totalDays} güne uzattı (Onay Bekliyor)"
                    } else {
                        "${req.workerName} iznini ${req.totalDays} güne kısalttı (Onay Bekliyor)"
                    }
                    logActivity("leave_request", activityMsg, req.workerEmail)
                }

                // Onay / Ret kararı → talebi güncelle, talep bildirimini kaldır, talep sahibine sonuç bildir
                val decideLeave: (LeaveRequest, String, String) -> Unit = { req, status, reason ->
                    val decider = currentUser!!.name
                    val deciderRole = currentUser!!.role
                    val deciderEmail = currentUser!!.email
                    val updatedReq = req.copy(
                        status = status,
                        rejectionReason = reason,
                        decidedBy = decider,
                        decidedByEmail = deciderEmail,
                        decidedByRole = deciderRole
                    )
                    leavesRepo.saveLeave(currentUser?.workspaceId ?: "", updatedReq) { _, _ -> }
                    if (status == "approved") {
                        logActivity("leave_approved", "$decider, ${req.workerName} adlı çalışanın iznini onayladı", deciderEmail)
                    } else {
                        logActivity("leave_rejected", "$decider, ${req.workerName} adlı çalışanın iznini reddetti", deciderEmail)
                    }
                }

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
                                     val ids = currentUser?.approvedWorkspaceIds?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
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
                                             .padding(vertical = 4.dp),
                                         verticalAlignment = Alignment.CenterVertically
                                     ) {
                                         Column(modifier = Modifier.weight(1f)) {
                                             Text(
                                                 text = currentWorkspace?.name ?: Localization.t("AstraG Şirketi", currentLanguage),
                                                 fontSize = 20.sp,
                                                 fontWeight = FontWeight.Bold,
                                                 color = MaterialTheme.colorScheme.primary
                                             )
                                             if (currentWorkspace != null) {
                                                 Text(
                                                     text = "${Localization.t("Davet Kodu", currentLanguage)}: ${currentWorkspace!!.inviteCode}",
                                                     fontSize = 11.sp,
                                                     fontWeight = FontWeight.Bold,
                                                     color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                     modifier = Modifier.padding(top = 2.dp)
                                                 )
                                             }
                                         }
                                         if (myApprovedWorkspaces.size > 1) {
                                             Icon(
                                                 imageVector = Icons.Default.ArrowDropDown,
                                                 contentDescription = "Switch Workspace",
                                                 tint = MaterialTheme.colorScheme.primary
                                             )
                                         }
                                     }

                                     DropdownMenu(
                                         expanded = showWorkspaceSwitcher,
                                         onDismissRequest = { showWorkspaceSwitcher = false }
                                     ) {
                                         myApprovedWorkspaces.forEach { ws ->
                                             DropdownMenuItem(
                                                 text = { Text(ws.name, fontWeight = if (ws.id == currentWorkspace?.id) FontWeight.Bold else FontWeight.Normal) },
                                                 onClick = {
                                                     showWorkspaceSwitcher = false
                                                     usersRepo.updateUserWorkspace(currentUser!!.email, ws.id, "approved") { ok, _ ->
                                                         if (ok) {
                                                             currentUser = currentUser!!.copy(workspaceId = ws.id, workspaceStatus = "approved")
                                                         }
                                                     }
                                                 }
                                             )
                                         }
                                     }
                                 }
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
                                            ScreenTab.WORKSPACES -> Localization.t("Şantiyeler", currentLanguage)
                                            ScreenTab.TASKS -> Localization.t("Görevler", currentLanguage)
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
                                        ScreenTab.WORKSPACES -> Localization.t("Şantiyeler", currentLanguage)
                                         ScreenTab.TASKS -> Localization.t("Görevler", currentLanguage)
                                        ScreenTab.SETTINGS -> Localization.t("Ayarlar", currentLanguage)
                                    }
                                    // Başlık = sekme adı + SAĞINDA şantiye seçici (mavi, her ekranda görünür).
                                    var showTopWsSwitcher by remember { mutableStateOf(false) }
                                    val cu = currentUser!!
                                    // Yönetici TÜM şantiyeler arasından seçer (seçince o şantiyeye kaydolur);
                                    // diğer roller yalnız kendine kayıtlı (onaylı) şantiyelerini seçer.
                                    val selectableWorkspaces = if (cu.role == "manager" || cu.role == "boss") {
                                        workspaces
                                    } else {
                                        val ids = cu.approvedWorkspaceIds.split(",").filter { it.isNotBlank() }
                                        workspaces.filter { ids.contains(it.id) }
                                    }
                                    val activeWs = workspaces.firstOrNull { it.id == cu.workspaceId }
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
                                                    text = activeWs?.name ?: Localization.t("Şantiye Seç", currentLanguage),
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = blue,
                                                    maxLines = 1,
                                                    modifier = Modifier.widthIn(max = 150.dp)
                                                )
                                                // Seçilecek şantiye varken (veya henüz seçilmemişken) değiştirme oku.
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
                                                        text = {
                                                            Text(
                                                                ws.name,
                                                                fontWeight = if (ws.id == cu.workspaceId) FontWeight.Bold else FontWeight.Normal
                                                            )
                                                        },
                                                        onClick = {
                                                            showTopWsSwitcher = false
                                                            usersRepo.updateUserWorkspace(cu.email, ws.id, "approved") { ok, _ ->
                                                                if (ok) {
                                                                    currentUser = cu.copy(workspaceId = ws.id, workspaceStatus = "approved")
                                                                }
                                                            }
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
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
                                OfflineBanner(currentLanguage)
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
                                    user = currentUser!!,
                                    lang = currentLanguage,
                                    activityEvents = activityEvents,
                                    registeredUsers = registeredUsersFiltered,
                                    receipts = receiptsFiltered,
                                    allWorkspaces = workspaces,
                                    bossReceiptsByWorkspace = bossReceiptsByWs,
                                    expenseYear = selReceiptYear,
                                    expenseMonth = selReceiptMonth,
                                    onExpenseMonthChange = { y, m -> selReceiptYear = y; selReceiptMonth = m }
                                )
                                ScreenTab.LEAVES -> LeavesScreen(
                                    user = currentUser!!,
                                    lang = currentLanguage,
                                    requests = leaveRequestsFiltered,
                                    onSubmit = submitLeave,
                                    onApprove = { req -> decideLeave(req, "approved", "") },
                                    onReject = { req, reason -> decideLeave(req, "rejected", reason) },
                                    onUpdate = updateLeave
                                )
                                ScreenTab.RECEIPTS -> ReceiptsScreen(
                                    user = currentUser!!,
                                    lang = currentLanguage,
                                    receipts = receiptsFiltered,
                                    // Benzersiz, kategoriden bağımsız artan ID mevcut listeye göre atanır.
                                    onAddReceipt = { r ->
                                        val toSave = r.copy(id = nextReceiptId(receipts))
                                        receipts = (listOf(toSave) + receipts).distinctBy { it.id }.sortedByDescending { it.date }
                                        receiptsRepo.saveReceipt(currentUser?.workspaceId ?: "", toSave) { _, _ -> }
                                        logActivity("receipt", "${toSave.uploadedBy} yeni bir fiş yükledi (${formatTl(toSave.amount)} TL)", toSave.uploaderEmail)
                                    },
                                    onUpdateReceipt = { u ->
                                        val original = receipts.firstOrNull { it.id == u.id }
                                        receipts = receipts.map { if (it.id == u.id) u else it }
                                        
                                        if (original != null) {
                                            val oldFolder = receiptMonthFolder(original.date)
                                            val newFolder = receiptMonthFolder(u.date)
                                            if (original.category != u.category || oldFolder != newFolder) {
                                                // Kategori veya tarih klasörü değişti! Eski dökümanı sil (Storage dosyası korunur).
                                                receiptsRepo.deleteReceipt(currentUser?.workspaceId ?: "", original.id, original.category, oldFolder, false) { _, _ -> }
                                                
                                                // Eğer yeni tarih o an dinlediğimiz ay klasörünün dışındaysa yerel listeden çıkar
                                                if (newFolder != selReceiptMonthFolder) {
                                                    receipts = receipts.filterNot { it.id == u.id }
                                                }
                                            }
                                        }
                                        receiptsRepo.saveReceipt(currentUser?.workspaceId ?: "", u) { _, _ -> }
                                    },
                                    onDeleteReceipt = { r ->
                                        receipts = receipts.filterNot { it.id == r.id }
                                        receiptsRepo.deleteReceipt(currentUser?.workspaceId ?: "", r.id, r.category, receiptMonthFolder(r.date), true) { _, _ -> }
                                        logActivity("receipt", "${currentUser!!.name} bir fişi sildi (${formatTl(r.amount)} TL)", currentUser!!.email)
                                    },
                                    // Öde: anında uygulamada "Ödendi" yap (foto yolu temizlenir), arka planda Storage foto silinir + Firestore paid=true.
                                    onPayReceipt = { r ->
                                        receipts = receipts.map { if (it.id == r.id) it.copy(paid = true, photoPath = "") else it }
                                        receiptsRepo.payReceipt(currentUser?.workspaceId ?: "", r.id, r.category, receiptMonthFolder(r.date)) { _, _ -> }
                                        logActivity("receipt", "${currentUser!!.name} bir fişi ödedi (${formatTl(r.amount)} TL)", currentUser!!.email)
                                    },
                                    year = selReceiptYear,
                                    month = selReceiptMonth,
                                    onMonthChange = { y, m -> selReceiptYear = y; selReceiptMonth = m }
                                )
                                ScreenTab.WORKSPACES -> WorkspacesScreen(
                                    user = currentUser!!,
                                    lang = currentLanguage,
                                    workspaces = workspaces,
                                    allUsers = registeredUsers,
                                    onCreateWorkspace = { name ->
                                        workspaceRepo.createWorkspace(name, currentUser!!.email) { ws, _ ->
                                            // Oluşturan yönetici bu şantiyeye otomatik KAYDOLUR (onaylı üye).
                                            // Böylece üst-bar seçicide ve kendi dashboard'unda görünür.
                                            if (ws != null) {
                                                usersRepo.updateUserWorkspace(currentUser!!.email, ws.id, "approved") { ok, _ ->
                                                    if (ok) {
                                                        currentUser = currentUser!!.copy(workspaceId = ws.id, workspaceStatus = "approved")
                                                        logActivity("workspace_created", "${currentUser!!.name} ${currentUser!!.surname} yeni bir şantiye kurdu: ${ws.name}", currentUser!!.email)
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    onDeleteWorkspace = { id ->
                                        workspaceRepo.deleteWorkspace(id) { ok, _ ->
                                            if (ok) {
                                                if (currentUser!!.workspaceId == id) {
                                                    currentUser = currentUser!!.copy(workspaceId = "", workspaceStatus = "pending")
                                                }
                                                registeredUsers.filter { it.workspaceIds.split(",").contains(id) }.forEach { u ->
                                                    usersRepo.removeUserFromWorkspace(u.email, id) { _, _ -> }
                                                }
                                            }
                                        }
                                    },
                                    onAddUserToWorkspace = { person, workspaceId, role ->
                                        usersRepo.updateUserWorkspace(person.email, workspaceId, "approved") { ok, _ ->
                                            if (ok) {
                                                usersRepo.approveUser(person.email, role) { _, _ -> }
                                                // Yönetici ataması → olay YALNIZ o yöneticiye görünür (targetEmail).
                                                if (role == "manager") {
                                                    logActivity("manager_assigned", "${currentWorkspace?.name ?: "Şantiye"} şantiyesine Yönetici olarak atandınız", currentUser!!.email, person.email)
                                                } else {
                                                    logActivity("worker_approved", "${person.name} ${person.surname} şantiyeye eklendi (${roleDisplayName(role, "tr")})", currentUser!!.email)
                                                }
                                            }
                                        }
                                    },
                                    onRemoveUserFromWorkspace = { person, workspaceId ->
                                        usersRepo.removeUserFromWorkspace(person.email, workspaceId) { ok, _ ->
                                            if (ok) {
                                                logActivity("worker_removed", "${person.name} ${person.surname} şantiyeden çıkarıldı", currentUser!!.email)
                                            }
                                        }
                                    },
                                    onApproveUser = { person, role ->
                                        usersRepo.approveUser(person.email, role) { ok, _ ->
                                            if (ok) {
                                                // Yönetici ataması → olay YALNIZ o yöneticiye görünür (targetEmail).
                                                if (role == "manager") {
                                                    logActivity("manager_assigned", "${currentWorkspace?.name ?: "Şantiye"} şantiyesine Yönetici olarak atandınız", currentUser!!.email, person.email)
                                                } else {
                                                    logActivity("worker_approved", "${person.name} ${person.surname} onaylandı (${roleDisplayName(role, "tr")})", currentUser!!.email)
                                                }
                                            }
                                        }
                                    },
                                    onUpdateWorkspace = { id, name, inviteCode ->
                                        workspaceRepo.updateWorkspace(id, name, inviteCode) { ok, _ ->
                                            if (ok) {
                                                // Aktif şantiye buysa üst-bar/başlık anında güncellensin.
                                                if (currentWorkspace?.id == id) {
                                                    currentWorkspace = currentWorkspace!!.copy(name = name.trim(), inviteCode = inviteCode.trim())
                                                }
                                            }
                                        }
                                    }
                                )
                                ScreenTab.TASKS -> TasksScreen(
                                user = currentUser!!,
                                lang = currentLanguage,
                                tasks = tasks,
                                workspaceUsers = registeredUsers,
                                onSaveTask = { raw ->
                                    val toSave = if (raw.creatorEmail.isBlank()) {
                                        raw.copy(creatorEmail = currentUser!!.email, creatorName = "${currentUser!!.name} ${currentUser!!.surname}".trim())
                                    } else raw
                                    tasksRepo.saveTask(currentUser!!.workspaceId, toSave) { _, _ -> }
                                    logActivity("task_update", "${currentUser!!.name} bir görev güncelledi/oluşturdu: ${raw.title}", currentUser!!.email)
                                },
                                onDeleteTask = { id ->
                                    tasksRepo.deleteTask(currentUser!!.workspaceId, id) { _, _ -> }
                                },
                                onUploadEvidence = { taskId, path, callback ->
                                    tasksRepo.uploadEvidencePhoto(currentUser!!.workspaceId, taskId, path) { url, _ ->
                                        callback(url)
                                    }
                                }
                            )
                            ScreenTab.SETTINGS -> SettingsScreen(
                                    user = currentUser!!,
                                    currentLanguage = currentLanguage,
                                    onLanguageChange = { currentLanguage = it },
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
                                    },
                                    onDeleteAccount = { onResult ->
                                        val cu = currentUser
                                        val managerCount = registeredUsers.count { it.role == "manager" }
                                        if (cu == null) {
                                            onResult(false, "Oturum açık değil.")
                                        } else if (cu.role == "manager" && managerCount <= 1) {
                                            // Tek yönetici kendini silemez: sistem yöneticisiz kalmasın.
                                            // Önce başka birine yöneticilik verilmeli.
                                            onResult(false, "Sistemdeki tek yöneticisin; hesabını silemezsin. Önce başka bir kullanıcıya yöneticilik ver.")
                                        } else {
                                            usersRepo.deleteUser(cu.email) { ok, msg ->
                                                if (ok) {
                                                    // Bellekteki listeden de çıkar: bayat kayıtla tekrar
                                                    // giriş yapıp onaysız içeri girmeyi önler.
                                                    registeredUsers = registeredUsers
                                                        .filterNot { it.email.equals(cu.email, ignoreCase = true) }
                                                    currentUser = null
                                                    activeTab = ScreenTab.DASHBOARD
                                                }
                                                onResult(ok, msg)
                                            }
                                        }
                                    }
                                )
                            }
                            }
                            }
                        }
                    }

                    // BİLDİRİM YAN PANELİ (sağdan kayar, tüm ekranı kaplar)
                    NotificationsPanel(
                        visible = showNotifications,
                        notifications = myNotifications,
                        isAdmin = canManageWorkers(currentUser!!.role),
                        lang = currentLanguage,
                        onNotificationClick = { n ->
                            activeTab = when (n.category) {
                                "worker" -> ScreenTab.WORKSPACES
                                "task" -> ScreenTab.TASKS
                                else -> ScreenTab.LEAVES
                            }
                            markMyNotificationsRead()
                            showNotifications = false
                        },
                        onDelete = { target ->
                            deletedNotificationIds = deletedNotificationIds + target.id
                        },
                        onClearAll = {
                            val myIds = myNotifications.map { it.id }.toSet()
                            deletedNotificationIds = deletedNotificationIds + myIds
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