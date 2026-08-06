package com.astrag.mobile.web

import com.astrag.mobile.web.presentation.workers.WorkersScreen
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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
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

    var leaveRequests by remember { mutableStateOf<List<LeaveRequest>>(emptyList()) }
    var receipts by remember { mutableStateOf<List<Receipt>>(emptyList()) }

    // Fişler AY bazlı dinlenir (receipts/{kategori}/{Ay_Yıl}/...). Seçili ay değişince yeniden dinlenir.
    val initialDate = remember { currentDate() } // (yıl, ay, gün)
    var selReceiptYear by remember { mutableStateOf(initialDate.first) }
    var selReceiptMonth by remember { mutableStateOf(initialDate.second) }
    val selReceiptMonthFolder = receiptMonthFolder(selReceiptYear, selReceiptMonth)

    LaunchedEffect(Unit) {
        usersRepo.observeUsers { registeredUsers = it; usersLoaded = true }
        leavesRepo.observeLeaves { leaveRequests = it }
    }
    LaunchedEffect(selReceiptMonthFolder) {
        receiptsRepo.observeReceiptsForMonth(selReceiptMonthFolder) { receipts = it }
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

    // Cihazda yerel kalıcı depo (tema + akış)
    val localStore = rememberLocalStore()

    // Aydınlık / Karanlık tema tercihi (kalıcı). Üst bardaki ampul ikonuyla değişir.
    var darkTheme by remember { mutableStateOf(localStore.loadDarkTheme()) }
    LaunchedEffect(darkTheme) { localStore.saveDarkTheme(darkTheme) }

    var notifications by remember { mutableStateOf(listOf<AppNotification>()) }
    var showNotifications by remember { mutableStateOf(false) }
    var notifCounter by remember { mutableStateOf(0) }

    // Bugünün yerel gün anahtarı ("yyyy-M-d"). currentDate() cihazın yerel tarihini verir.
    val todayKey = run { val (y, m, d) = currentDate(); "$y-$m-$d" }

    // Canlı Şantiye Akışı (activityEvents) fişler, izinler ve çalışanlardan dinamik olarak üretilir (en yeni üstte)
    val activityEvents = remember(receipts, leaveRequests, registeredUsers, todayKey) {
        val list = mutableListOf<ActivityEvent>()

        fun parseDateTimeToMillis(dateTimeStr: String): Long {
            return try {
                val clean = dateTimeStr.trim()
                val parts = clean.split(" ")
                val datePart = parts.getOrNull(0) ?: ""
                val timePart = parts.getOrNull(1) ?: "00:00"
                
                val dateParts = if (datePart.contains("-")) datePart.split("-") else datePart.split(".", "/")
                val isYmd = datePart.contains("-")
                val y = (if (isYmd) dateParts.getOrNull(0) else dateParts.getOrNull(2))?.toIntOrNull() ?: 1970
                val m = (if (isYmd) dateParts.getOrNull(1) else dateParts.getOrNull(1))?.toIntOrNull() ?: 1
                val d = (if (isYmd) dateParts.getOrNull(2) else dateParts.getOrNull(0))?.toIntOrNull() ?: 1
                
                val timeParts = timePart.split(":")
                val hr = timeParts.getOrNull(0)?.toIntOrNull() ?: 0
                val min = timeParts.getOrNull(1)?.toIntOrNull() ?: 0
                
                val yearDiff = (y - 1970).toLong()
                val monthDiff = (m - 1).toLong()
                val dayDiff = (d - 1).toLong()
                ((yearDiff * 365 + monthDiff * 30 + dayDiff) * 24 + hr) * 60 * 60 * 1000L + min * 60 * 1000L
            } catch (e: Exception) {
                0L
            }
        }

        fun parseDateToMillis(dateStr: String): Long {
            return parseDateTimeToMillis("$dateStr 00:00")
        }

        fun formatFallbackDate(dateStr: String): String {
            val clean = dateStr.trim()
            return try {
                if (clean.contains("-")) {
                    val parts = clean.split("-")
                    val y = parts.getOrNull(0) ?: ""
                    val m = parts.getOrNull(1)?.padStart(2, '0') ?: ""
                    val d = parts.getOrNull(2)?.padStart(2, '0') ?: ""
                    if (y.isNotBlank() && m.isNotBlank() && d.isNotBlank()) "$d.$m.$y" else dateStr
                } else {
                    dateStr
                }
            } catch (e: Exception) {
                dateStr
            }
        }

        fun parseIdNumber(idStr: String): Int {
            return idStr.filter { it.isDigit() }.toIntOrNull() ?: 0
        }

        val (curYr, curMo, curDy) = currentDate()
        val todayStartMillis = parseDateTimeToMillis("$curDy.$curMo.$curYr 00:00")
        val todayEndMillis = todayStartMillis + 24 * 60 * 60 * 1000L

        val todayDateFormatted = run {
            val dd = curDy.toString().padStart(2, '0')
            val mm = curMo.toString().padStart(2, '0')
            "$dd.$mm.$curYr"
        }

        // Fişler (Ödenmiş olanlar hariç)
        receipts.forEach { r ->
            if (!r.paid) {
                val time = if (r.createdAt > 0L) r.createdAt else parseDateToMillis(r.date)
                if (time >= todayStartMillis && time < todayEndMillis) {
                    list.add(
                        ActivityEvent(
                            id = "receipt_${r.id}",
                            kind = "receipt",
                            message = "${r.uploadedBy} yeni bir fiş yükledi (${formatTl(r.amount)} TL)",
                            timeMillis = time,
                            actorEmail = r.uploaderEmail,
                            dayKey = if (r.createdAt > 0L) formatTimestamp(r.createdAt) else "${r.date} 00:00"
                        )
                    )
                }
            }
        }

        // İzin Talepleri
        leaveRequests.forEach { req ->
            val kind = when (req.status) {
                "approved" -> "leave_approved"
                "rejected" -> "leave_rejected"
                else -> "leave_request"
            }
            val message = when (req.status) {
                "approved" -> "${req.decidedBy.ifBlank { "Yetkili" }}, ${req.workerName} adlı çalışanın iznini onayladı"
                "rejected" -> "${req.decidedBy.ifBlank { "Yetkili" }}, ${req.workerName} adlı çalışanın iznini reddetti"
                else -> "${req.workerName} ${req.totalDays} günlük ${req.leaveType} talep etti"
            }
            val time = if (req.createdAt > 0L) req.createdAt else parseDateToMillis(req.startDate)
            if (time >= todayStartMillis && time < todayEndMillis) {
                val fallbackFormatted = formatFallbackDate(req.startDate)
                list.add(
                    ActivityEvent(
                        id = "leave_${req.id}",
                        kind = kind,
                        message = message,
                        timeMillis = time,
                        actorEmail = if (req.status == "pending") req.workerEmail else req.decidedByEmail,
                        dayKey = if (req.createdAt > 0L) formatTimestamp(req.createdAt) else "$fallbackFormatted 00:00"
                    )
                )
            }
        }

        // Kayıtlı Çalışanlar
        registeredUsers.forEach { u ->
            if (u.workspaceStatus == "pending") {
                val time = if (u.createdAt.isNotBlank()) parseDateTimeToMillis(u.createdAt) else todayStartMillis
                if (time >= todayStartMillis && time < todayEndMillis) {
                    list.add(
                        ActivityEvent(
                            id = "worker_new_${u.email}",
                            kind = "worker_new",
                            message = "${u.name} ${u.surname} sisteme kaydoldu (onay bekliyor)",
                            timeMillis = time,
                            actorEmail = u.email,
                            dayKey = if (u.createdAt.isNotBlank()) u.createdAt else "$todayDateFormatted 00:00"
                        )
                    )
                }
            } else if (u.workspaceStatus == "approved" && u.role != "manager") {
                val time = if (u.approvedAt.isNotBlank()) parseDateTimeToMillis(u.approvedAt) else todayStartMillis + 1L
                if (time >= todayStartMillis && time < todayEndMillis) {
                    list.add(
                        ActivityEvent(
                            id = "worker_approved_${u.email}",
                            kind = "worker_approved",
                            message = "${u.name} ${u.surname} onaylandı (${roleDisplayName(u.role, "tr")})",
                            timeMillis = time,
                            actorEmail = "",
                            dayKey = if (u.approvedAt.isNotBlank()) u.approvedAt else "$todayDateFormatted 00:00"
                        )
                    )
                }
            }
        }

        list.sortedWith(
            compareByDescending<ActivityEvent> { it.timeMillis }
                .thenByDescending { parseIdNumber(it.id) }
        )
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
                        // İlk kaydolan kişi kurucu = otomatik onaylı yönetici; sonrakiler onay bekler.
                        // Güvenlik: zaten kayıtlı bir e-posta veya sistemde bir yönetici varsa
                        // ASLA kurucu (yönetici) atama — bu, rol kaymasını (İK→yönetici) engeller.
                        val alreadyRegistered = registeredUsers.any { it.email.equals(user.email, ignoreCase = true) }
                        val hasManager = registeredUsers.any { it.role == "manager" }
                        val isFounder = registeredUsers.isEmpty() && !alreadyRegistered && !hasManager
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
                val visibleTabs = remember(currentUser!!.role) {
                    ScreenTab.entries.filter { tab ->
                        when (tab) {
                            ScreenTab.WORKERS -> canManageWorkers(currentUser!!.role)
                            else -> true
                        }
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
                val myNotifications = remember(notifications, currentUser!!.role, myEmail) {
                    notifications.filter { n ->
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
                }
                val unreadCount = remember(myNotifications) { myNotifications.count { !it.read } }

                // Panel açılınca kullanıcının bildirimleri okundu sayılır (rozet temizlenir)
                val markMyNotificationsRead = {
                    val myIds = myNotifications.map { it.id }.toSet()
                    notifications = notifications.map { n ->
                        if (n.id in myIds && !n.read) n.copy(read = true) else n
                    }
                }

                // Yeni izin talebi → veritabanına kaydet + yönetici/İK'ya bildirim üret
                val submitLeave: (LeaveRequest) -> Unit = { raw ->
                    val newId = nextLeaveId(leaveRequests)
                    val req = raw.copy(id = newId)
                    leavesRepo.saveLeave(req) { _, _ -> }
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

                // İzin güncelleme (düzenleme) → veritabanına kaydet + yetkiliye bildirim üret
                val updateLeave: (LeaveRequest, Int) -> Unit = { req, originalDays ->
                    val isLengthened = req.totalDays > originalDays
                    val updatedReq = req.copy(
                        status = "pending",
                        decidedBy = "",
                        decidedByEmail = "",
                        decidedByRole = ""
                    )
                    leavesRepo.saveLeave(updatedReq) { _, _ -> }

                    val activityMsg = if (isLengthened) {
                        "${req.workerName} iznini ${req.totalDays} güne uzattı (Onay Bekliyor)"
                    } else {
                        "${req.workerName} iznini ${req.totalDays} güne kısalttı (Onay Bekliyor)"
                    }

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
                            message = activityMsg,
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

                    val updatedReq = req.copy(
                        status = status,
                        rejectionReason = reason,
                        decidedBy = decider,
                        decidedByEmail = deciderEmail,
                        decidedByRole = deciderRole
                    )
                    leavesRepo.saveLeave(updatedReq) { _, _ -> }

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
                                    registeredUsers = registeredUsers,
                                    receipts = receipts
                                )
                                ScreenTab.LEAVES -> LeavesScreen(
                                    user = currentUser!!,
                                    lang = currentLanguage,
                                    requests = leaveRequests,
                                    onSubmit = submitLeave,
                                    onApprove = { req -> decideLeave(req, "approved", "") },
                                    onReject = { req, reason -> decideLeave(req, "rejected", reason) },
                                    onUpdate = updateLeave
                                )
                                ScreenTab.RECEIPTS -> ReceiptsScreen(
                                    user = currentUser!!,
                                    lang = currentLanguage,
                                    receipts = receipts,
                                    // Benzersiz, kategoriden bağımsız artan ID mevcut listeye göre atanır.
                                    onAddReceipt = { r ->
                                        val toSave = r.copy(id = nextReceiptId(receipts))
                                        receipts = (listOf(toSave) + receipts).distinctBy { it.id }.sortedByDescending { it.date }
                                        receiptsRepo.saveReceipt(toSave) { _, _ -> }
                                    },
                                    onUpdateReceipt = { u ->
                                        val original = receipts.firstOrNull { it.id == u.id }
                                        receipts = receipts.map { if (it.id == u.id) u else it }
                                        
                                        if (original != null) {
                                            val oldFolder = receiptMonthFolder(original.date)
                                            val newFolder = receiptMonthFolder(u.date)
                                            if (original.category != u.category || oldFolder != newFolder) {
                                                // Kategori veya tarih klasörü değişti! Eski dökümanı sil (Storage dosyası korunur).
                                                receiptsRepo.deleteReceipt(original.id, original.category, oldFolder, false) { _, _ -> }
                                                
                                                // Eğer yeni tarih o an dinlediğimiz ay klasörünün dışındaysa yerel listeden çıkar
                                                if (newFolder != selReceiptMonthFolder) {
                                                    receipts = receipts.filterNot { it.id == u.id }
                                                }
                                            }
                                        }
                                        receiptsRepo.saveReceipt(u) { _, _ -> }
                                    },
                                    onDeleteReceipt = { r ->
                                        receipts = receipts.filterNot { it.id == r.id }
                                        receiptsRepo.deleteReceipt(r.id, r.category, receiptMonthFolder(r.date), true) { _, _ -> }
                                    },
                                    // Öde: anında uygulamada "Ödendi" yap (foto yolu temizlenir), arka planda Storage foto silinir + Firestore paid=true.
                                    onPayReceipt = { r ->
                                        receipts = receipts.map { if (it.id == r.id) it.copy(paid = true, photoPath = "") else it }
                                        receiptsRepo.payReceipt(r.id, r.category, receiptMonthFolder(r.date)) { _, _ -> }
                                    },
                                    year = selReceiptYear,
                                    month = selReceiptMonth,
                                    onMonthChange = { y, m -> selReceiptYear = y; selReceiptMonth = m }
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