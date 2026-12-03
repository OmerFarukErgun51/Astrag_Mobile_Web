
package com.astrag.mobile.web

import com.astrag.mobile.web.presentation.workspace.WorkspacesScreen
import com.astrag.mobile.web.presentation.settings.SettingsScreen
import com.astrag.mobile.web.presentation.receipts.ReceiptsScreen
import com.astrag.mobile.web.presentation.receipts.receiptMonthFolder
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
import androidx.compose.material.icons.filled.Build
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.astrag.mobile.web.data.rememberUsersRepository
import com.astrag.mobile.web.data.rememberLeavesRepository
import com.astrag.mobile.web.data.rememberReceiptsRepository
import com.astrag.mobile.web.data.rememberActivityRepository
import com.astrag.mobile.web.data.rememberLocalStore
import com.astrag.mobile.web.data.rememberTasksRepository
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.presentation.tasks.TasksScreen
import com.astrag.mobile.web.presentation.auth.signOutFromFirebase
import com.astrag.mobile.web.presentation.auth.signedInAuthEmail
import com.astrag.mobile.web.domain.canManageWorkers
import com.astrag.mobile.web.domain.isMaintenanceEffectivelyActive
import com.astrag.mobile.web.domain.canApproveLeaveOf
import com.astrag.mobile.web.domain.roleDisplayName
import com.astrag.mobile.web.domain.workspaceJoinCutoff
import com.astrag.mobile.web.domain.leaveContactEmail
import com.astrag.mobile.web.domain.isCurrentCrewMember
import com.astrag.mobile.web.presentation.workers.rememberWorkerRecords
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.LeaveRequest
import com.astrag.mobile.web.domain.model.Receipt
import com.astrag.mobile.web.domain.model.AppNotification
import com.astrag.mobile.web.domain.model.ActivityEvent
import com.astrag.mobile.web.domain.model.Announcement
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
import com.astrag.mobile.web.presentation.workspace.applyWorkspaceRename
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
    var recordError by remember { mutableStateOf<String?>(null) }
    // Kayıt olan tüm kişiler artık Firestore 'users' koleksiyonunda tutulur; canlı dinlenir.
    var registeredUsers by remember { mutableStateOf<List<User>>(emptyList()) }
    var adminAuditLog by remember { mutableStateOf<List<com.astrag.mobile.web.domain.model.AdminAuditEntry>>(emptyList()) }
    // Rol değişikliği/admin ver-al Firestore transaction'ı başarısız olursa buraya yazılır ve
    // Admin ekranında bir hata banner'ı olarak gösterilir (bkz. spec "Hata Yönetimi" — sessiz
    // başarısızlık yok).
    var adminActionError by remember { mutableStateOf<String?>(null) }
    // Kullanıcı listesi buluttan İLK kez gelene kadar giriş/kayıt kararı verilmez.
    // "Henüz yüklenmedi" ile "gerçekten boş"u ayırır; boş pencere kaynaklı rol/giriş hatalarını önler.
    var usersLoaded by remember { mutableStateOf(false) }
    val usersRepo = rememberUsersRepository()
    var pushSessionBound by remember { mutableStateOf(false) }
    // Çıkış: Firebase oturumu da kapatılır (eskiden yalnız ekran sıfırlanıyor, ortak kullanılan
    // telefonda önceki kişinin oturumu arka planda açık kalıyordu). Telefon bildirim kaydının
    // silinmesi oturum gerektirdiğinden önce o kaldırılır, bitince oturum kapanır.
    fun logout() {
        pushSessionBound = false
        currentUser = null
        usersRepo.releasePushDevice { signOutFromFirebase() }
    }
    val phonePushRoute by com.astrag.mobile.web.domain.PhoneNotificationRouter.route.collectAsState()
    var pendingPhonePush by remember { mutableStateOf<com.astrag.mobile.web.domain.PhoneNotificationRoute?>(null) }
    // A verified notification tap can restore the still-authenticated account
    // after a cold start, before switching workspace and opening its destination.
    LaunchedEffect(phonePushRoute?.eventId) {
        val target = phonePushRoute ?: return@LaunchedEffect
        // Yalnız Firebase'de bildirimin alıcısıyla AYNI hesap hâlâ açıksa geri yüklenir; çıkış
        // yapılmış telefonda bildirime dokunmak kimseyi yeniden içeri almaz.
        if (currentUser == null && signedInAuthEmail() == target.recipientEmail.lowercase()) {
            usersRepo.getUser(target.recipientEmail) { account, error ->
                if (error == null && account != null && account.isActive && account.role in setOf("boss", "manager", "engineer", "hr", "foreman") &&
                    currentUser == null && com.astrag.mobile.web.domain.PhoneNotificationRouter.route.value?.eventId == target.eventId) {
                    currentUser = account
                }
            }
        }
    }
    LaunchedEffect(currentUser?.email, currentUser?.role, currentUser?.isActive) {
        val account = currentUser
        if (account != null && account.isActive && account.role in setOf("boss", "manager", "engineer", "hr", "foreman")) {
            usersRepo.syncFcmToken(account.email)
            pushSessionBound = true
        } else if (pushSessionBound) {
            usersRepo.syncFcmToken("")
            pushSessionBound = false
        }
    }
    LaunchedEffect(phonePushRoute, currentUser?.email, currentUser?.workspaceId, currentUser?.approvedWorkspaceIds) {
        val target = phonePushRoute ?: return@LaunchedEffect
        val account = currentUser ?: return@LaunchedEffect
        if (!target.recipientEmail.equals(account.email, true) || !account.isActive ||
            (account.role != "boss" && target.workspaceId !in account.approvedWorkspaceIds.split(','))) {
            com.astrag.mobile.web.domain.PhoneNotificationRouter.consume(target.eventId)
        } else if (target.workspaceId == account.workspaceId) {
            pendingPhonePush = target
            com.astrag.mobile.web.domain.PhoneNotificationRouter.consume(target.eventId)
        } else {
            usersRepo.updateUserWorkspace(account.email, target.workspaceId, "approved") { ok, _ ->
                if (ok && currentUser?.email == account.email) currentUser = currentUser?.copy(workspaceId = target.workspaceId, workspaceStatus = "approved")
                else {
                    recordError = "Bildirimin şantiyesine geçilemedi. Şantiye erişiminizi kontrol edin."
                    com.astrag.mobile.web.domain.PhoneNotificationRouter.consume(target.eventId)
                }
            }
        }
    }
    val leavesRepo = rememberLeavesRepository()
    val receiptsRepo = rememberReceiptsRepository()
    val workspaceRepo = rememberWorkspaceRepository()
    val tasksRepo = rememberTasksRepository()
    // Canlı Şantiye Akışı olayları Firestore 'activity' koleksiyonunda tutulur (işlem anında yazılır).
    val activityRepo = rememberActivityRepository()
    var isMaintenanceActive by remember { mutableStateOf(false) }
    var maintenanceMessage by remember { mutableStateOf("") }
    // Bakımın otomatik biteceği an (epoch ms); 0 = süresiz. Sunucu tarafı zamanlayıcı olmadığından
    // (Cloud Functions kapsam dışı) süre dolunca istemciler bunu kendi saatiyle tespit eder.
    var maintenanceUntilMillis by remember { mutableStateOf(0L) }
    // Ana admin = isPrimaryAdmin=true olan kullanıcı (canlı global listeden türetilir). Devir
    // esnasında birden fazla işaretli olursa en YENİ primaryAdminSince'e sahip olan kazanır
    // (kaydı yoksa "en yeni" sayılır → yeni işaretlenen kazanır). Hiç işaretli yoksa yedek e-posta.
    val primaryAdminEmail = run {
        val flagged = registeredUsers.filter { it.isPrimaryAdmin }
        flagged.maxWithOrNull(
            compareBy(
                { if (it.primaryAdminSince == 0L) Long.MAX_VALUE else it.primaryAdminSince },
                { it.email.lowercase() }
            )
        )?.email ?: "omer.f.ergun51@gmail.com"
    }
    var showLoginDuringMaintenance by remember { mutableStateOf(false) }
    var globalAnnouncements by remember { mutableStateOf<List<Announcement>>(emptyList()) }
    var activityEventsRaw by remember { mutableStateOf<List<ActivityEvent>>(emptyList()) }
    var activityCounter by remember { mutableStateOf(0) }
    var currentWorkspace by remember { mutableStateOf<Workspace?>(null) }
    var workspaces by remember { mutableStateOf<List<Workspace>>(emptyList()) }

    var leaveRequests by remember { mutableStateOf<List<LeaveRequest>>(emptyList()) }
    var receipts by remember { mutableStateOf<List<Receipt>>(emptyList()) }
    // Ödenmemiş TÜM fişler (ay sınırı yok) — Yönetim Paneli'ndeki "Onay Bekleyen Gider Fişi" sayacı için.
    var pendingReceiptsAllTime by remember { mutableStateOf<List<Receipt>>(emptyList()) }
    var tasks by remember { mutableStateOf<List<Task>>(emptyList()) }
    // Müdür gider panosu: şantiyeId → o şantiyenin seçili aydaki fişleri.
    var bossReceiptsByWs by remember { mutableStateOf<Map<String, List<Receipt>>>(emptyMap()) }

    // Fişler AY bazlı dinlenir (receipts/{kategori}/{Ay_Yıl}/...). Seçili ay değişince yeniden dinlenir.
    val initialDate = remember { currentDate() } // (yıl, ay, gün)
    var selReceiptYear by remember { mutableStateOf(initialDate.first) }
    var selReceiptMonth by remember { mutableStateOf(initialDate.second) }
    val selReceiptMonthFolder = receiptMonthFolder(selReceiptYear, selReceiptMonth)

    // Aşağı çekip yenileme (pull-to-refresh) tetikleyicisi: her artışta bu değişkeni anahtar
    // olarak kullanan LaunchedEffect'ler İPTAL edilip YENİDEN başlar — Firestore dinleyicileri
    // koparılıp taze bir bağlantıyla yeniden kurulur (sahte bekleme değil, gerçek yeniden bağlanma).
    var refreshTrigger by remember { mutableStateOf(0) }

    // Global dinleyiciler: giriş / kurucu tespiti / şantiye listesi.
    LaunchedEffect(refreshTrigger, currentUser?.email) {
        usersRepo.observeGlobalUsers { registeredUsers = it; usersLoaded = true }
        workspaceRepo.observeWorkspaces { workspaces = it }
        usersRepo.observeMaintenanceMode { active, msg, _, bitisZamani ->
            // Ana admin artık isPrimaryAdmin bayrağından türetilir; buradaki primary alanı yok sayılır.
            isMaintenanceActive = active
            maintenanceMessage = msg
            maintenanceUntilMillis = bitisZamani
        }
        usersRepo.observeAnnouncements { announcements ->
            globalAnnouncements = announcements
        }
    }

    LaunchedEffect(currentUser?.email, currentUser?.isAdmin) {
        if (currentUser?.isAdmin == true) {
            usersRepo.observeAuditLog(50) { adminAuditLog = it }
        }
    }

    // Ana admin devri (isPrimaryAdmin bayrağı tabanlı): Firestore'da birine isPrimaryAdmin=true
    // verilince, herhangi bir admin istemcisi kazananı (en yeni) sağlamlaştırır ve devirle geçersiz
    // kalan eski ana admin(ler)in yetkisini otomatik alır. İdempotent — iş bittiğinde tekrar tetiklenmez.
    LaunchedEffect(registeredUsers, currentUser?.email) {
        val me = currentUser ?: return@LaunchedEffect
        val flagged = registeredUsers.filter { it.isPrimaryAdmin }
        if (flagged.isEmpty()) return@LaunchedEffect
        val winner = flagged.maxWithOrNull(
            compareBy(
                { if (it.primaryAdminSince == 0L) Long.MAX_VALUE else it.primaryAdminSince },
                { it.email.lowercase() }
            )
        ) ?: return@LaunchedEffect
        // Devir yazımlarını YALNIZ kazananın (yeni ana admin) istemcisi yapar: güvenlik kuralları
        // eski ana adminin kendi isAdmin'ini kapatmasına izin vermez, ama kazanan kaybedeni düşürebilir.
        if (!winner.email.equals(me.email, ignoreCase = true)) return@LaunchedEffect
        val losers = flagged.filter { !it.email.equals(winner.email, ignoreCase = true) }.map { it.email }
        val needsStamp = winner.primaryAdminSince == 0L
        // Yapılacak bir şey yoksa (tek işaretli ve damgalı) tetikleme.
        if (losers.isNotEmpty() || needsStamp) {
            usersRepo.reconcilePrimaryAdmin(winner.email, needsStamp, losers, me.email) { _, _ -> }
        }
    }

    // Bakım bitiş zamanı geçince ekranların kendiliğinden güncellenmesi için periyodik tetikleyici
    // (ağ çağrısı yapmaz, yalnız aşağıdaki hesaplamaları tazeler).
    var maintenanceNowTick by remember { mutableStateOf(nowMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            maintenanceNowTick = nowMillis()
        }
    }

    // Süresi dolmuş bakımı Firestore'da da kapatır (öz-onarım, ana admin devrindeki desenin aynısı):
    // oturumda bir sistem admini varsa ve süresi geçmiş global/şantiye bakımı görürse otomatik kapatır,
    // audit log'a "otomatik-sistem" aktörüyle işlenir. İdempotent — bayrak kapanınca tekrar tetiklenmez.
    LaunchedEffect(currentUser?.isAdmin, isMaintenanceActive, maintenanceUntilMillis, workspaces, maintenanceNowTick) {
        if (currentUser?.isAdmin != true) return@LaunchedEffect
        val now = nowMillis()
        if (isMaintenanceActive && maintenanceUntilMillis > 0L && now >= maintenanceUntilMillis) {
            usersRepo.setMaintenanceMode(false, "", 0L, "otomatik-sistem") { _, _ -> }
        }
        workspaces.forEach { ws ->
            if (ws.maintenanceActive && ws.maintenanceUntil > 0L && now >= ws.maintenanceUntil) {
                workspaceRepo.setWorkspaceMaintenance(ws.id, false, "", 0L, "otomatik-sistem") { _, _ -> }
            }
        }
    }

    // Aktif şantiye bakıma alınırsa: kullanıcı ONAYLI olduğu, bakımda OLMAYAN başka bir şantiyeye
    // otomatik geçirilir. Böyle bir şantiye yoksa (tek şantiyesi bakımda) blok ekranında kalır.
    // Bypass edenler (admin/boss/manager) zaten bloklanmadığından burada ele alınmaz.
    LaunchedEffect(currentUser?.workspaceId, currentUser?.approvedWorkspaceIds, workspaces) {
        val cu = currentUser ?: return@LaunchedEffect
        val bypass = cu.isAdmin || cu.role == "boss" || cu.role == "manager"
        if (bypass) return@LaunchedEffect
        val activeWs = workspaces.firstOrNull { it.id == cu.workspaceId }
        if (activeWs?.maintenanceActive != true) return@LaunchedEffect
        val approvedIds = cu.approvedWorkspaceIds.split(",").map { it.trim() }.filter { it.isNotBlank() }
        val alternative = approvedIds.firstOrNull { id ->
            id != cu.workspaceId && workspaces.any { it.id == id && !it.maintenanceActive }
        }
        if (alternative != null) {
            usersRepo.updateUserWorkspace(cu.email, alternative, "approved") { ok, _ ->
                if (ok) currentUser = currentUser?.copy(workspaceId = alternative, workspaceStatus = "approved")
            }
        }
    }

    // İK üyeliğini de yetkili atar; oturum açan kullanıcı kendine yeni şantiye erişimi vermez.
    // Yeni şantiyede İK ataması, aşağıdaki onCreateWorkspace akışında kurucu tarafından yapılır.

    // Aktif şantiyeye göre veriler: üyeler, izinler, canlı akış, şantiye bilgisi, görevler.
    // GÜVENLİK: yalnız ONAYLI (approved) kullanıcı şantiye verisini dinler; pending'ken hiçbir
    // veri cihaza inmez (kurallar da sunucuda reddediyor — bu, gereksiz hata/gürültüyü önler).
    LaunchedEffect(currentUser?.workspaceId, currentUser?.workspaceStatus, refreshTrigger) {
        val wsId = currentUser?.workspaceId ?: ""
        val approved = currentUser?.workspaceStatus == "approved"
        // NOT: registeredUsers artık YALNIZ global observeGlobalUsers'tan gelir (çakışma yok).
        // Aktif şantiyenin üyeleri global listeden registeredUsersFiltered ile türetilir.
        if (wsId.isNotBlank() && approved) {
            leavesRepo.observeLeaves(wsId) { leaveRequests = it }
            activityRepo.observeActivity(wsId) { activityEventsRaw = it }
            tasksRepo.observeAllTasks(wsId) { tasks = it }
            receiptsRepo.observePendingReceipts(wsId) { pendingReceiptsAllTime = it }
            workspaceRepo.getWorkspaceById(wsId) { ws, _ ->
                currentWorkspace = ws
            }
        } else {
            // Şantiye bırakıldı / onay kalktı / oturum kapandı: eski şantiyenin dinleyicileri
            // DURDURULUR (eskiden açık kalıp boşaltılan listeleri yeniden dolduruyordu).
            leavesRepo.stopObservingLeaves()
            activityRepo.stopObservingActivity()
            tasksRepo.stopObservingAllTasks()
            receiptsRepo.stopObservingPendingReceipts()
            currentWorkspace = null
            leaveRequests = emptyList()
            activityEventsRaw = emptyList()
            tasks = emptyList()
            pendingReceiptsAllTime = emptyList()
        }
    }

    // Onay bekleyen fiş aynasının (BekleyenFisler) tüm geçmiş aylardaki eksik kayıtlarını
    // tek seferlik onarır — yalnız ödeme/onay işini takip eden roller için (her kullanıcıda
    // tetiklemeye gerek yok), her workspaceId için bir kez.
    LaunchedEffect(currentUser?.workspaceId, currentUser?.workspaceStatus, currentUser?.role) {
        val wsId = currentUser?.workspaceId ?: ""
        val approved = currentUser?.workspaceStatus == "approved"
        val role = currentUser?.role
        if (wsId.isNotBlank() && approved && (role == "manager" || role == "hr" || role == "engineer")) {
            receiptsRepo.repairAllPendingReceiptMirrors(wsId) { _ -> }
        }
    }

    // Aktif şantiye + seçili ay değişince fişleri dinle (yalnız ONAYLI kullanıcı).
    LaunchedEffect(currentUser?.workspaceId, currentUser?.workspaceStatus, selReceiptMonthFolder, refreshTrigger) {
        val wsId = currentUser?.workspaceId ?: ""
        val approved = currentUser?.workspaceStatus == "approved"
        if (wsId.isNotBlank() && approved) {
            receiptsRepo.observeReceiptsForMonth(wsId, selReceiptMonthFolder) { receipts = it }
        } else {
            receipts = emptyList()
        }
    }

    // Müdür gider panosu: TÜM şantiyelerin seçili aydaki fişlerini topla (tek seferlik).
    // refreshTrigger dahil: aşağı çekip yenilemede bu panonun da tazelenmesi için.
    val bossWsIdsKey = workspaces.joinToString(",") { it.id }
    LaunchedEffect(currentUser?.role, bossWsIdsKey, selReceiptMonthFolder, refreshTrigger) {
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
        // Şantiye üyeliği (approvedWorkspaceIds/workspaceIds) de senkronlanır → yeni kurulan/katılınan
        // şantiye listede HEMEN görünür (aksi halde filtre eski üyeliğe göre dışlıyordu).
        // workspaceJoinedAt/bannedWorkspaces da senkronlanmalı — aksi halde şantiyeye yeni eklenen
        // kişinin cihazındaki oturum eski (boş) haritayı taşımaya devam eder ve Canlı Akış'taki
        // "katılmadan önceki olayları gizle" filtresi hiç uygulanmamış gibi davranır.
        if (fresh.workspaceStatus != cu.workspaceStatus || fresh.role != cu.role || fresh.workspaceId != cu.workspaceId ||
            fresh.approvedWorkspaceIds != cu.approvedWorkspaceIds || fresh.workspaceIds != cu.workspaceIds ||
            fresh.workspaceJoinedAt != cu.workspaceJoinedAt || fresh.bannedWorkspaces != cu.bannedWorkspaces ||
            fresh.isAdmin != cu.isAdmin || fresh.isPrimaryAdmin != cu.isPrimaryAdmin ||
            fresh.primaryAdminSince != cu.primaryAdminSince) {
            currentUser = cu.copy(
                workspaceStatus = fresh.workspaceStatus,
                role = fresh.role,
                workspaceId = fresh.workspaceId,
                approvedWorkspaceIds = fresh.approvedWorkspaceIds,
                workspaceIds = fresh.workspaceIds,
                workspaceJoinedAt = fresh.workspaceJoinedAt,
                bannedWorkspaces = fresh.bannedWorkspaces,
                // Admin yetkisi CANLI senkronlanır: yetki alınınca oturumdaki kullanıcının admin
                // sekmesi/paneli anında kaybolur (aksi halde uygulamada kalan kişi görmeye devam ederdi).
                isAdmin = fresh.isAdmin,
                // Ana admin bayrağı/damgası da senkronlanır (tam-doküman set() akışları bunları korusun
                // ve ana adminlik değişince UI anında güncellensin).
                isPrimaryAdmin = fresh.isPrimaryAdmin,
                primaryAdminSince = fresh.primaryAdminSince
            )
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
    // Bildirim okundu/silindi durumu HESABA ÖZELdir ve cihazda yerel olarak saklanır.
    LaunchedEffect(currentUser?.email) {
        val email = currentUser?.email ?: ""
        if (email.isNotBlank()) {
            readNotificationIds = localStore.loadReadNotifications(email)
            deletedNotificationIds = localStore.loadDeletedNotifications(email)
        } else {
            readNotificationIds = emptySet()
            deletedNotificationIds = emptySet()
        }
    }

    // Bugünün yerel gün anahtarı ("yyyy-M-d"). currentDate() cihazın yerel tarihini verir.
    val todayKey = run { val (y, m, d) = currentDate(); "$y-$m-$d" }

    // Canlı akışa olay yazar: zaman = İŞLEM ANI (saat/dakika/tarih), gün anahtarı = bugün.
    // targetEmail BOŞ → akışı gören herkese; DOLU → yalnız o kişiye özel (ör. Müdür'ün yönetici ataması).
    // workspaceIdOverride: olay currentUser'ın AKTİF şantiyesine değil, BAŞKA (ör. yönetilen ama
    // aktif olmayan) bir şantiyeye ait olduğunda kullanılır — örn. Şantiyeler ekranından, aktif
    // şantiyesi A olan bir yönetici B şantiyesini yeniden adlandırırsa olay B'nin akışına yazılmalı.
    fun logActivity(kind: String, message: String, actorEmail: String, targetEmail: String = "", workspaceIdOverride: String = "") {
        val wsId = workspaceIdOverride.ifBlank { currentUser?.workspaceId ?: "" }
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

    // Bu şantiyeye EN SON onaylandığı andan ÖNCEKİ verileri gizler (bkz. workspaceJoinCutoff) —
    // bir çalışan atılıp tekrar katılınca, atılmadan önceki izin/fiş/görev geçmişi (kendi izni
    // dahil) kendi ekranında görünmez; sistemde silinmez, eskiden beri üye olan diğer yetkililer
    // (kendi katılım tarihleri daha eski olduğu için) görmeye devam eder.
    val joinCutoffMillis = remember(currentUser?.workspaceId, currentUser?.role, currentUser?.workspaceJoinedAt) {
        workspaceJoinCutoff(currentUser)
    }

    val notificationCrew = if (currentUser?.role == "foreman") rememberWorkerRecords(currentUser!!).employees else emptyList()
    val leaveRequestsFiltered = remember(leaveRequests, registeredUsersFiltered, currentUser, joinCutoffMillis, notificationCrew) {
        val emails = registeredUsersFiltered.map { it.email.lowercase() }.toSet()
        val curMail = currentUser?.email?.lowercase()
        leaveRequests.filter { req ->
            val m = leaveContactEmail(req).lowercase()
            val linkedVisible = req.employeeId.isNotBlank() && (currentUser?.role != "foreman" || notificationCrew.any { it.id == req.employeeId && isCurrentCrewMember(currentUser!!, it) })
            (linkedVisible || (req.employeeId.isBlank() && (m in emails || (curMail != null && m == curMail)))) && req.createdAt >= joinCutoffMillis
        }
    }

    val receiptsFiltered = remember(receipts, registeredUsersFiltered, currentUser, joinCutoffMillis, notificationCrew) {
        val emails = registeredUsersFiltered.map { it.email.lowercase() }.toSet()
        val curMail = currentUser?.email?.lowercase()
        receipts.filter { r ->
            val m = r.uploaderEmail.lowercase()
            val linkedVisible = r.employeeId.isNotBlank() && (currentUser?.role != "foreman" || notificationCrew.any { it.id == r.employeeId && isCurrentCrewMember(currentUser!!, it) })
            (linkedVisible || (r.employeeId.isBlank() && (m in emails || (curMail != null && m == curMail)))) && r.createdAt >= joinCutoffMillis
        }
    }

    // Görevler: aynı kesim kuralı — MainLayout'a bu filtrelenmiş liste geçilir (bkz. aşağıdaki
    // MainLayout çağrısı). Ham 'tasks' state'i bildirim üretimi gibi iç hesaplamalarda değişmeden kalır.
    val tasksFiltered = remember(tasks, joinCutoffMillis) {
        if (joinCutoffMillis <= 0L) tasks else tasks.filter { it.createdAt >= joinCutoffMillis }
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
        // Bu şantiyeye onaylandığı andan ÖNCEKİ olayları görmesin — Müdür hariç TÜM roller için geçerli.
        // İki sinyalden en YENİSİ (en kısıtlayıcısı) kullanılır:
        //  1) User.workspaceJoinedAt alanı (onay anında damgalanır, günler arası kalıcıdır),
        //  2) bugünün akışında kişinin KENDİ "şantiyeye eklendi" kaydı (targetEmail = kendi e-postası)
        //     — aynı gün içinde, eklenmeden HEMEN önceki olayları da güvenle gizler.
        val joinedAtMillis = if (currentUser?.role == "boss") 0L else {
            val fieldStamp = workspaceJoinCutoff(currentUser)
            val feedStamp = if (curMail != null) {
                activityEventsRaw
                    .filter { it.dayKey == todayKey && it.kind == "worker_approved" && it.targetEmail.lowercase() == curMail }
                    .maxOfOrNull { it.timeMillis } ?: 0L
            } else 0L
            maxOf(fieldStamp, feedStamp)
        }
        activityEventsRaw
            .filter { it.dayKey == todayKey }
            .filter { it.timeMillis >= joinedAtMillis }
            .filter { ev ->
                val m = ev.actorEmail.lowercase()
                m in emails || m.isBlank() || (curMail != null && m == curMail)
            }
            .sortedByDescending { it.timeMillis }
            // Aynı olay (tür+mesaj+kişi) yakın anlarda iki ayrı dokümana yazılmışsa (çift tetikleme),
            // en yenisi kalır — akışta aynı kayıt iki kez görünmesin.
            .distinctBy { "${it.kind}|${it.message}|${it.actorEmail}" }
    }

    var createdWorkspaceName by remember { mutableStateOf<String?>(null) }
    var createdWorkspaceCode by remember { mutableStateOf<String?>(null) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()

    MaterialTheme(
        colorScheme = if (darkTheme) AstragDarkColors else AstragLightColors
    ) {
        recordError?.let { message -> AlertDialog(onDismissRequest = { recordError = null }, title = { Text("İşlem tamamlanamadı") },
            text = { Text(message) }, confirmButton = { TextButton(onClick = { recordError = null }) { Text("Tamam") } }) }
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            val isPrimaryAdmin = currentUser?.email.equals(primaryAdminEmail, ignoreCase = true)
            // Şantiye bazlı bakım: kullanıcının AKTİF şantiyesi bakımdaysa blok gösterilir.
            // Bypass: sistem admini (isAdmin) + o şantiyenin boss/manager'ı (global bakımdan bağımsız).
            // Bitiş zamanı geçmişse (maintenanceNowTick periyodik tazelenir), Firestore bayrağı hâlâ
            // true olsa bile bu cihaz bakımı fiilen bitmiş sayar — sunucu zamanlayıcısı yok.
            val effectiveMaintenanceActive = isMaintenanceEffectivelyActive(isMaintenanceActive, maintenanceUntilMillis, maintenanceNowTick)
            val activeWsMaintenance = currentUser?.let { u ->
                workspaces.firstOrNull {
                    it.id == u.workspaceId && isMaintenanceEffectivelyActive(it.maintenanceActive, it.maintenanceUntil, maintenanceNowTick)
                }
            }
            val wsMaintenanceBypass = currentUser?.let { it.isAdmin || it.role == "boss" || it.role == "manager" } ?: true
            if (effectiveMaintenanceActive && currentUser != null && !isPrimaryAdmin) {
                MaintenanceBlockScreen(
                    message = maintenanceMessage,
                    untilMillis = maintenanceUntilMillis,
                    lang = currentLanguage,
                    onLogout = { logout() }
                )
            } else if (activeWsMaintenance != null && currentUser != null && !wsMaintenanceBypass) {
                MaintenanceBlockScreen(
                    message = activeWsMaintenance.maintenanceMessage,
                    untilMillis = activeWsMaintenance.maintenanceUntil,
                    lang = currentLanguage,
                    onLogout = { logout() }
                )
            } else {
            if (currentUser == null) {
                if (!usersLoaded) {
                    // Bulut kullanıcı listesi İLK kez gelene kadar bekle. Aksi halde boş liste,
                    // kayıtlı kullanıcıyı yanlışlıkla kayıt/kurucu akışına düşürür (rol kayması).
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else LoginScreen(
                    // Girişte bulut doğrulaması: bellekteki liste bayat olabilir (ör. kendi hesabını
                    // silen kullanıcı). Kaydı gerçekten silinmişse eşleşme bulunmasın → onay bekler.
                    lookupUser = { email, onResult -> usersRepo.getUser(email, onResult) },
                    onRegister = { user ->
                        // Güvenlik: Tüm yeni kayıtlar daima role="" ve workspaceStatus="pending" olarak başlar.
                        // Yetkilendirme şantiye yöneticisi veya sistem admini tarafından yapılır.
                        val toSave = user.copy(role = "", workspaceStatus = "pending")
                        usersRepo.saveUser(toSave) { ok, error ->
                            if (ok) {
                                registeredUsers = registeredUsers.filterNot { it.email.equals(toSave.email, ignoreCase = true) } + toSave
                                currentUser = toSave
                            } else {
                                recordError = error ?: "Kullanıcı kaydı kaydedilemedi."
                            }
                        }
                    },
                    onLoginSuccess = { user ->
                        // Firestore'daki gerçek durumu koru: pending ise onay ekranı görünür.
                        currentUser = user
                    }
                )
            } else if (currentUser!!.role == "worker") {
                Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Çalışan kayıtları artık İK ve yetkili mühendis tarafından yönetiliyor.")
                    Text("Çalışan hesabıyla uygulamaya giriş kapatılmıştır.")
                    Button(onClick = { logout() }) { Text("Oturumu kapat") }
                }
            } else if (currentUser!!.workspaceId.isBlank() && currentUser!!.role != "manager" && currentUser!!.role != "boss") {
                // Yönetici ilk girişte şantiye kurmaya ZORLANMAZ; doğrudan uygulamaya girer
                // ve şantiyeyi "Şantiyeler → Yeni şantiye ekle" bölümünden oluşturur.
                // Aktif şantiyesi olmayan diğer roller (katılmak için) bu ekranı görür.
                WorkspaceSetupScreen(
                    user = currentUser!!,
                    workspaceCode = createdWorkspaceCode,
                    onWorkspaceCreated = { name ->
                        workspaceRepo.createWorkspace(name, currentUser!!.email) { ws, error ->
                            if (ws == null) recordError = error ?: "Şantiye oluşturulamadı."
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
                                    val newApproved = (currentUser!!.approvedWorkspaceIds.split(",") + ws.id).filter { it.isNotBlank() }.distinct().joinToString(",")
                                    val newWorkspaceIds = (currentUser!!.workspaceIds.split(",") + ws.id).filter { it.isNotBlank() }.distinct().joinToString(",")
                                    currentUser = currentUser!!.copy(
                                        workspaceId = ws.id,
                                        workspaceStatus = "approved",
                                        workspaceIds = newWorkspaceIds,
                                        approvedWorkspaceIds = newApproved
                                    )
                                    // currentUser.workspaceId artık YENİ şantiyeye işaret ediyor; logActivity
                                    // bunu okuduğu için olay doğru (yeni) şantiyenin akışına yazılır.
                                    logActivity("workspace_created", "${currentUser!!.name} ${currentUser!!.surname} yeni bir şantiye grubu kurdu: ${ws.name}", currentUser!!.email)
                                }
                            }
                        }
                    },
                    onJoinRequest = { code, onResult ->
                        val applicant = currentUser!!
                        workspaceRepo.getWorkspaceByInviteCode(code) { ws, lookupError ->
                            if (ws == null) {
                                onResult(lookupError ?: "Bu kodla eşleşen şantiye bulunamadı.")
                            } else {
                                usersRepo.updateUserWorkspace(applicant.email, ws.id, "pending") { ok, error ->
                                    if (ok && currentUser?.email == applicant.email) {
                                        currentUser = applicant.copy(workspaceId = ws.id, workspaceStatus = "pending")
                                    }
                                    onResult(if (ok) null else error ?: "Şantiye başvurusu kaydedilemedi.")
                                }
                            }
                        }
                    },
                    onLogout = { logout() }
                )
            } else if (currentUser!!.workspaceStatus == "pending") {
                StandbyScreen(
                    userName = currentUser!!.name,
                    shortId = currentUser!!.shortId,
                    onLogout = { logout() }
                )
            } else {
                val visibleTabs = remember(currentUser!!.role) {
                    val r = currentUser!!.role
                    ScreenTab.entries.filter { tab ->
                        when (tab) {
                            ScreenTab.WORKSPACES -> canManageWorkers(r)
                            // Çalışanlar: Yönetici/İK/Mühendis (tüm şantiyeleri) + Formen (kendi şantiyesi).
                            // İşçi ve Müdür görmez.
                            ScreenTab.PERSONNEL -> r in setOf("boss", "manager", "hr", "engineer", "foreman")
                            ScreenTab.WORKERS -> canManageWorkers(r)
                            // Müdür menüsü sade: yalnız Ana Menü + Şantiyeler + Ayarlar. Fiş/İzin/Görev sekmesi yok.
                            ScreenTab.LEAVES -> r != "boss"
                            ScreenTab.RECEIPTS -> r != "boss"
                            ScreenTab.TASKS -> r != "boss" && r != "hr"
                            else -> true // DASHBOARD, SETTINGS
                        }
                    }
                }

                val myNotifications = remember(leaveRequestsFiltered, registeredUsersFiltered, tasksFiltered, currentUser, readNotificationIds, deletedNotificationIds, activityEventsRaw, globalAnnouncements) {
                    val cu = currentUser ?: return@remember emptyList<AppNotification>()
                    val list = mutableListOf<AppNotification>()

                    // 0. Global System Announcements (received by everyone, even boss)
                    globalAnnouncements.forEach { ann ->
                        val notifId = "broadcast_${ann.id}"
                        if (notifId !in deletedNotificationIds) {
                            list.add(
                                AppNotification(
                                    id = notifId,
                                    leaveId = ann.id,
                                    kind = "broadcast",
                                    recipientName = cu.name,
                                    recipientEmail = cu.email,
                                    workerName = ann.title,
                                    message = ann.message,
                                    category = "system",
                                    actorName = ann.senderEmail,
                                    actorEmail = ann.senderEmail,
                                    dateRange = "",
                                    read = notifId in readNotificationIds
                                )
                            )
                        }
                    }

                    // Müdür (boss) alt-rütbe işlem bildirimleri ALMAZ; işleri Dashboard/akıştan izler.
                    if (cu.role == "boss") return@remember list

                    // 1. Pending Workers -> "worker_new"
                    // O ŞANTİYEYE ÖZEL pending (kartın rozetiyle birebir): üye ama bu şantiyede onaysız.
                    val myWs = cu.workspaceId
                    if (canManageWorkers(cu.role) && !myWs.isNullOrBlank()) {
                        registeredUsersFiltered.forEach { u ->
                            val pendingHere = u.workspaceIds.split(",").contains(myWs) &&
                                !u.approvedWorkspaceIds.split(",").contains(myWs)
                            if (pendingHere) {
                                // pendingSinceMillis dahil: aynı e-posta daha önce çıkarılıp bu
                                // bildirimi silinmişse, yeniden katılım isteği YENİ bir ID üretir —
                                // eski silinen ID'ye takılıp sessizce kaybolmaz.
                                val notifId = "worker_new_${u.email}_${u.pendingSinceMillis[myWs] ?: 0}"
                                list.add(
                                    AppNotification(
                                        id = notifId,
                                        leaveId = u.email.lowercase(),
                                        kind = "worker_new",
                                        recipientName = "",
                                        workerName = "${u.name} ${u.surname}".trim(),
                                        workerRole = "",
                                        dateRange = u.shortId,
                                        message = "",
                                        category = "worker",
                                        actorEmail = u.email,
                                        read = notifId in readNotificationIds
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

                    // 2b. Conflicting-authority removal -> "worker_removed_by_other" (ADIM 8/2)
                    activityEventsRaw.forEach { ev ->
                        if (ev.kind == "worker_removed_by_other" && ev.targetEmail.equals(cu.email, ignoreCase = true)) {
                            list.add(
                                AppNotification(
                                    id = "worker_removed_by_other_${ev.id}",
                                    leaveId = ev.id,
                                    kind = "worker_removed_by_other",
                                    recipientName = "",
                                    workerName = "",
                                    dateRange = ev.stamp,
                                    message = ev.message,
                                    category = "worker",
                                    actorEmail = ev.actorEmail,
                                    read = "worker_removed_by_other_${ev.id}" in readNotificationIds
                                )
                            )
                        }
                    }

                    // 2c. HR Direct Message -> "hr_direct_message"
                    activityEventsRaw.forEach { ev ->
                        if (ev.kind == "hr_direct_message" && ev.targetEmail.equals(cu.email, ignoreCase = true)) {
                            val notifId = "hr_direct_message_${ev.id}"
                            val hrUser = registeredUsersFiltered.firstOrNull { it.email.equals(ev.actorEmail, ignoreCase = true) }
                            val senderName = if (hrUser != null) "${hrUser.name} ${hrUser.surname}".trim() else "İK Sorumlusu"
                            list.add(
                                AppNotification(
                                    id = notifId,
                                    leaveId = ev.id,
                                    kind = "hr_direct_message",
                                    recipientName = cu.name,
                                    workerName = senderName,
                                    workerRole = "hr",
                                    dateRange = ev.stamp,
                                    message = ev.message,
                                    category = "worker",
                                    actorEmail = ev.actorEmail,
                                    actorName = senderName,
                                    read = notifId in readNotificationIds
                                )
                            )
                        }
                    }

                    // 3. Leaves -> "request", "approved", "rejected"
                    leaveRequestsFiltered.forEach { req ->
                        if (req.status == "pending") {
                            if (canApproveLeaveOf(cu.role, req.role) && !leaveContactEmail(req).equals(cu.email, ignoreCase = true)) {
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
                                        actorEmail = leaveContactEmail(req),
                                        read = "leave_req_${req.id}" in readNotificationIds
                                    )
                                )
                            }
                        } else {
                            val isActor = req.decidedByEmail.equals(cu.email, ignoreCase = true)
                            val isRecipient = leaveContactEmail(req).equals(cu.email, ignoreCase = true)
                            val showToMe = isRecipient || (canApproveLeaveOf(cu.role, req.role) && !isActor)

                            if (showToMe) {
                                // Karar anı ID'ye dahil: aynı talep birden fazla kez karara bağlanırsa
                                // (düzenlenip yeniden onaya düşme, ret sonrası tekrar onay vb.) her
                                // karar kendi benzersiz bildirimini üretir — önceki kararın bildirimi
                                // okunmuş/silinmiş olsa bile yenisi sessizce gizli kalmaz.
                                val notifId = "leave_decided_${req.id}_${req.status}_${req.decidedAt}"
                                list.add(
                                    AppNotification(
                                        id = notifId,
                                        leaveId = req.id,
                                        kind = req.status,
                                        recipientName = req.workerName,
                                        recipientEmail = leaveContactEmail(req),
                                        workerName = req.workerName,
                                        workerRole = req.role,
                                        dateRange = "${req.startDate} → ${req.endDate}",
                                        message = req.rejectionReason.ifBlank { req.reason },
                                        actorName = req.decidedBy,
                                        actorEmail = req.decidedByEmail,
                                        actorRole = req.decidedByRole,
                                        read = notifId in readNotificationIds
                                    )
                                )
                            }
                        }
                    }

                    // 4. Tasks -> "task_new", "task_review", "task_blocked"
                    tasksFiltered.forEach { task ->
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
                        val isAssigner = cu.role == "manager" || cu.role == "engineer" || cu.role == "foreman"
                        if (task.status == "blocked") {
                            // Sorun bildirimi TÜM yetkili rollere (manager/engineer/foreman) gider —
                            // yalnız görevi o an oluşturmuş kişiye değil (o kişi ayrılmış/meşgul olabilir).
                            if (isAssigner) {
                                list.add(
                                    AppNotification(
                                        id = "task_blocked_${task.id}",
                                        leaveId = task.id,
                                        kind = "task_blocked",
                                        recipientName = task.creatorName,
                                        recipientEmail = task.creatorEmail,
                                        workerName = task.assigneeName,
                                        dateRange = task.deadline,
                                        message = "🔴 Sorun Bildirildi: ${task.blockedReason}",
                                        category = "task",
                                        read = "task_blocked_${task.id}" in readNotificationIds
                                    )
                                )
                            }
                        } else if (task.status == "review" || task.status == "in_progress") {
                            if (isAssigner && cu.email.equals(task.creatorEmail, ignoreCase = true)) {
                                val statusMsg = if (task.status == "in_progress")
                                    "🟡 Görev Devam Ediyor: ${task.title}"
                                else
                                    "🟢 Görev Bitti: ${task.title} (Onay Bekliyor)"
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
                        if (task.assigneeEmail.equals(cu.email, ignoreCase = true) && task.resolvedByName.isNotBlank() && task.status != "blocked") {
                            list.add(
                                AppNotification(
                                    id = "task_resolved_${task.id}",
                                    leaveId = task.id,
                                    kind = "task_resolved",
                                    recipientName = task.assigneeName,
                                    recipientEmail = task.assigneeEmail,
                                    workerName = task.resolvedByName,
                                    dateRange = task.resolvedAt,
                                    message = "🟢 Sorun Çözüldü: '${task.title}' görevindeki sorun ${task.resolvedByName} tarafından çözüldü.",
                                    category = "task",
                                    read = "task_resolved_${task.id}" in readNotificationIds
                                )
                            )
                        }
                        // 5. Task chat message from an elevated-tier sender -> "task_message" (ADIM 8/5)
                        if (task.lastMessageAt > 0L &&
                            !task.lastMessageByEmail.equals(cu.email, ignoreCase = true) &&
                            (task.lastMessageByRole in setOf("boss", "manager", "engineer", "foreman"))
                        ) {
                            val isActiveAssignee = task.assignees.any { it.isActive && it.email.equals(cu.email, ignoreCase = true) } ||
                                (task.assignees.none { it.isActive } && task.assigneeEmail.equals(cu.email, ignoreCase = true))
                            val inConversation = task.creatorEmail.equals(cu.email, ignoreCase = true) || task.conversationEmails.any { it.equals(cu.email, ignoreCase = true) }
                            if (isActiveAssignee || inConversation) {
                                val notifId = "task_message_${task.id}_${task.lastMessageAt}"
                                list.add(
                                    AppNotification(
                                        id = notifId,
                                        leaveId = task.id,
                                        kind = "task_message",
                                        recipientName = task.assigneeName,
                                        recipientEmail = cu.email,
                                        workerName = task.lastMessageByName,
                                        workerRole = task.lastMessageByRole,
                                        dateRange = task.deadline,
                                        message = "💬 '${task.title}' görevinde yeni mesaj var",
                                        category = "task",
                                        read = notifId in readNotificationIds
                                    )
                                )
                            }
                        }
                    }

                    list.filter { it.id !in deletedNotificationIds }.sortedByDescending { it.id }
                }

                val unreadCount = remember(myNotifications) { myNotifications.count { !it.read } }

                com.astrag.mobile.web.presentation.navigation.MainLayout(
                    phonePushTarget = pendingPhonePush,
                    onPhonePushHandled = { pendingPhonePush = null },
                    currentUser = currentUser!!,
                    lang = currentLanguage,
                    workspaces = workspaces,
                    registeredUsers = registeredUsers,
                    tasks = tasksFiltered,
                    leaveRequestsFiltered = leaveRequestsFiltered,
                    receiptsFiltered = receiptsFiltered,
                    receiptErrors = receiptsRepo.receiptErrors,
                    pendingReceiptsAllTime = pendingReceiptsAllTime,
                    activityEvents = activityEvents,
                    myNotifications = myNotifications,
                    unreadCount = unreadCount,
                    isOnline = isOnline,
                    darkTheme = darkTheme,
                    onDarkThemeChange = { darkTheme = it },
                    onLogout = { logout() },
                    onSwitchWorkspace = { wsId ->
                        usersRepo.updateUserWorkspace(currentUser!!.email, wsId, "approved") { ok, _ ->
                            if (ok) {
                                currentUser = currentUser!!.copy(workspaceId = wsId, workspaceStatus = "approved")
                            }
                        }
                    },
                    onLanguageChange = { currentLanguage = it },
                    onSubmitLeave = { raw ->
                        val wsId = currentUser?.workspaceId ?: ""
                        leavesRepo.getNextLeaveId(wsId) { newId ->
                            val req = raw.copy(id = newId)
                            leavesRepo.saveLeave(wsId, req) { ok, error ->
                                if (ok) logActivity(if (req.employeeId.isBlank()) "leave_request" else "leave_approved",
                                    if (req.employeeId.isBlank()) "${req.workerName} ${req.totalDays} günlük ${req.leaveType} talep etti" else "${req.recordedByName}, ${req.workerName} için ${req.totalDays} günlük ${req.leaveType} kaydetti", leaveContactEmail(req))
                                else recordError = error ?: "İzin kaydedilemedi. Şantiye yetkinizi kontrol edin."
                            }
                        }
                    },
                    onUpdateLeave = { req, _ ->
                        val actor = currentUser!!
                        val workerLeave = req.employeeId.isNotBlank()
                        val updatedReq = req.copy(
                            status = if (workerLeave) "approved" else "pending",
                            decidedBy = if (workerLeave) "${actor.name} ${actor.surname}".trim() else "",
                            decidedByEmail = if (workerLeave) actor.email else "",
                            decidedByRole = if (workerLeave) actor.role else "",
                            rejectionReason = "",
                            decidedAt = if (workerLeave) nowMillis() else 0L
                        )
                        leavesRepo.saveLeave(actor.workspaceId, updatedReq) { ok, _ ->
                            if (!ok) recordError = "İzin güncellenemedi. İşçi atamasını ve karar yetkinizi kontrol edin."
                            else logActivity(if (workerLeave) "leave_approved" else "leave_request", "${req.workerName} için izin tarihleri güncellendi (${if (workerLeave) "Onaylandı" else "Onay Bekliyor"})", actor.email)
                        }
                    },
                    onDecideLeave = { req, status, reason ->
                        val decider = currentUser!!.name
                        val deciderRole = currentUser!!.role
                        val deciderEmail = currentUser!!.email
                        val updatedReq = req.copy(
                            status = status,
                            rejectionReason = reason,
                            decidedBy = decider,
                            decidedByEmail = deciderEmail,
                            decidedByRole = deciderRole,
                            decidedAt = nowMillis()
                        )
                        leavesRepo.saveLeave(currentUser?.workspaceId ?: "", updatedReq) { ok, _ ->
                            if (!ok) recordError = "İzin kararı kaydedilemedi. İşçi atamasını ve karar yetkinizi kontrol edin."
                            else if (status == "approved") {
                                logActivity("leave_approved", "$decider, ${req.workerName} adlı çalışanın iznini onayladı", deciderEmail)
                            } else {
                                logActivity("leave_rejected", "$decider, ${req.workerName} adlı çalışanın iznini reddetti", deciderEmail)
                            }
                        }
                    },
                    onAddReceipt = { r ->
                        val wsId = currentUser?.workspaceId ?: ""
                        receiptsRepo.getNextReceiptId(wsId) { newId ->
                            val toSave = r.copy(id = newId)
                            receipts = (listOf(toSave) + receipts).distinctBy { it.id }.sortedByDescending { it.date }
                            receiptsRepo.saveReceipt(wsId, currentWorkspace?.name ?: wsId, toSave) { ok, error ->
                                if (!ok) recordError = error ?: "Fiş kaydedilemedi."
                            }
                        }
                    },
                    onUpdateReceipt = { u ->
                        val original = receipts.firstOrNull { it.id == u.id }
                        receipts = receipts.map { if (it.id == u.id) u else it }
                        val oldFolder = original?.let { receiptMonthFolder(it.date) }
                        val newFolder = receiptMonthFolder(u.date)
                        if (original != null && (original.category != u.category || oldFolder != newFolder)) {
                            if (newFolder != selReceiptMonthFolder) {
                                receipts = receipts.filterNot { it.id == u.id }
                            }
                            val workspaceId = currentUser?.workspaceId ?: ""
                            // Preserve the source receipt until its photo has been copied and authorized for deletion.
                            val relocatingPhoto = u.photoPath == original.photoPath && u.photoPath.startsWith("http")
                            receiptsRepo.saveReceipt(workspaceId, currentWorkspace?.name ?: workspaceId, u) { saved, _ ->
                                if (saved && !relocatingPhoto) {
                                    receiptsRepo.deleteReceipt(workspaceId, original.id, original.category, oldFolder ?: "", true) { _, _ -> }
                                }
                            }
                        } else {
                            receiptsRepo.saveReceipt(currentUser?.workspaceId ?: "", currentWorkspace?.name ?: currentUser?.workspaceId ?: "", u) { _, _ -> }
                        }
                    },
                    onDeleteReceipt = { r ->
                        receipts = receipts.filterNot { it.id == r.id }
                        receiptsRepo.deleteReceipt(currentUser?.workspaceId ?: "", r.id, r.category, receiptMonthFolder(r.date), true) { _, _ -> }
                        logActivity("receipt", "${currentUser!!.name} bir fişi sildi (${formatTl(r.amount)} TL)", currentUser!!.email)
                    },
                    onPayReceipt = { r ->
                        receipts = receipts.map { if (it.id == r.id) it.copy(paid = true) else it }
                        receiptsRepo.payReceipt(currentUser?.workspaceId ?: "", r.id, r.category, receiptMonthFolder(r.date)) { _, _ -> }
                        logActivity("receipt", "${currentUser!!.name} bir fişi ödedi (${formatTl(r.amount)} TL)", currentUser!!.email)
                    },
                    onBulkDeleteReceipts = { toDelete ->
                        val ids = toDelete.map { it.id }.toSet()
                        receipts = receipts.filterNot { it.id in ids }
                        receiptsRepo.deleteReceiptsBulk(currentUser?.workspaceId ?: "", toDelete) { _, _ -> }
                        logActivity("receipt", "${currentUser!!.name} ${toDelete.size} fişi toplu sildi", currentUser!!.email)
                    },
                    onFetchAllReceipts = { onResult ->
                        // Aynı katılım-tarihi kesimi (joinCutoffMillis) burada da uygulanır — "Genel"
                        // dışa aktarma, aylık görünümü besleyen receiptsFiltered'ı DEĞİL, doğrudan
                        // Firestore'dan TÜM zamanların ham listesini çektiği için bu koruma olmadan
                        // katılım tarihinden önceki fişler de dışa aktarılabiliyordu.
                        receiptsRepo.fetchAllReceiptsAllTime(currentUser?.workspaceId ?: "") { all ->
                            onResult(all.filter { it.createdAt >= joinCutoffMillis })
                        }
                    },
                    onAddUserToWorkspace = { person, workspaceId, role, note ->
                        usersRepo.updateUserWorkspace(person.email, workspaceId, "approved") { ok, _ ->
                            if (ok) {
                                usersRepo.approveUserInWorkspace(person.email, role, currentUser!!.email, workspaceId) { ok, err ->
                                    if (!ok) recordError = err ?: "Onay kaydedilemedi."
                                }
                                val noteSuffix = if (note.isNotBlank()) " — Not: $note" else ""
                                if (role == "manager") {
                                    logActivity("manager_assigned", "${currentWorkspace?.name ?: "Şantiye"} şantiyesine Yönetici olarak atandınız$noteSuffix", currentUser!!.email, person.email)
                                } else {
                                    // targetEmail = person.email: bu kişinin KENDİ "eklendi" kaydı — Canlı
                                    // Akış'ta bu kişinin görebileceği en eski olayı belirlemek için kullanılır.
                                    logActivity("worker_approved", "${person.name} ${person.surname} şantiyeye eklendi (${roleDisplayName(role, "tr")})$noteSuffix", currentUser!!.email, person.email)
                                }
                            }
                        }
                    },
                    onRemoveUserFromWorkspace = { person, workspaceId, reason ->
                        // Çakışan Yetki Bildirimi (ADIM 8/2): bu işçiyi bu şantiyeye onaylayan yetkili
                        // BAŞKA biriyse (şimdi çıkaran kişi değilse), asıl onaylayana bildirim git sin.
                        val approverEmail = person.approvedByEmail[workspaceId]
                        if (!approverEmail.isNullOrBlank() && !approverEmail.equals(currentUser!!.email, ignoreCase = true)) {
                            val removerLabel = "${currentUser!!.name} ${currentUser!!.surname} (${roleDisplayName(currentUser!!.role, "tr")})"
                            logActivity(
                                "worker_removed_by_other",
                                "$removerLabel aldığınız işçiyi (${person.name} ${person.surname}) şantiyeden attı",
                                currentUser!!.email,
                                targetEmail = approverEmail
                            )
                        }
                        // Önce bu şantiyedeki aktif görevlerinden çıkar (kimse kalmazsa görev
                        // "bekliyor"a düşer, sahipsiz kalmaz) — sonra şantiye üyeliğini sil.
                        tasksRepo.unassignUserFromActiveTasks(workspaceId, person.email) { unassignedCount, _ ->
                            usersRepo.removeUserFromWorkspace(person.email, workspaceId, reason) { ok, _ ->
                                if (ok) {
                                    val taskNote = if (unassignedCount > 0) " ($unassignedCount aktif görevi atanmamış duruma düştü)" else ""
                                    val msg = if (reason.isNotBlank())
                                        "${person.name} ${person.surname} şantiyeden çıkarıldı (Sebep: $reason)$taskNote"
                                    else
                                        "${person.name} ${person.surname} şantiyeden çıkarıldı$taskNote"
                                    logActivity("worker_removed", msg, currentUser!!.email)
                                }
                            }
                        }
                    },
                    getRemovalReason = { email, onResult -> usersRepo.getRemovalReason(email, onResult) },
                    onRemoveUserFromAllWorkspaces = { person, reason ->
                        val workspaceIds = person.workspaceIds.split(",").filter { it.isNotBlank() }
                        fun proceedWithRemoval() {
                            usersRepo.removeUserFromAllWorkspaces(person.email, reason) { ok, _ ->
                                if (ok) {
                                    val msg = if (reason.isNotBlank())
                                        "${person.name} ${person.surname} sistemden tamamen silindi (Sebep: $reason)"
                                    else
                                        "${person.name} ${person.surname} sistemden tamamen silindi"
                                    logActivity("worker_removed", msg, currentUser!!.email)
                                }
                            }
                        }
                        if (workspaceIds.isEmpty()) {
                            proceedWithRemoval()
                        } else {
                            // Üye olduğu HER şantiyedeki aktif görevlerinden çıkar, hepsi bitince sil.
                            var remaining = workspaceIds.size
                            workspaceIds.forEach { wsId ->
                                tasksRepo.unassignUserFromActiveTasks(wsId, person.email) { _, _ ->
                                    remaining -= 1
                                    if (remaining <= 0) proceedWithRemoval()
                                }
                            }
                        }
                    },
                    onApproveUser = { person, role, workspaceId ->
                        usersRepo.approveUserInWorkspace(person.email, role, currentUser!!.email, workspaceId) { ok, err ->
                            if (!ok) recordError = err ?: "Onay kaydedilemedi."
                            if (ok) {
                                if (role == "manager") {
                                    logActivity("manager_assigned", "${currentWorkspace?.name ?: "Şantiye"} şantiyesine Yönetici olarak atandınız", currentUser!!.email, person.email)
                                } else {
                                    logActivity("worker_approved", "${person.name} ${person.surname} onaylandı (${roleDisplayName(role, "tr")})", currentUser!!.email, person.email)
                                }
                            }
                        }
                    },
                    onCreateWorkspace = { name ->
                        workspaceRepo.createWorkspace(name, currentUser!!.email) { ws, error ->
                            if (ws == null) recordError = error ?: "Şantiye oluşturulamadı."
                            if (ws != null) {
                                usersRepo.updateUserWorkspace(currentUser!!.email, ws.id, "approved") { ok, _ ->
                                    if (ok) {
                                        val NewApproved = (currentUser!!.approvedWorkspaceIds.split(",") + ws.id).filter { it.isNotBlank() }.distinct().joinToString(",")
                                        val newWorkspaceIds = (currentUser!!.workspaceIds.split(",") + ws.id).filter { it.isNotBlank() }.distinct().joinToString(",")
                                        currentUser = currentUser!!.copy(
                                            workspaceId = ws.id,
                                            workspaceStatus = "approved",
                                            workspaceIds = newWorkspaceIds,
                                            approvedWorkspaceIds = NewApproved
                                        )
                                        // currentUser.workspaceId artık YENİ şantiyeye işaret ediyor; logActivity
                                        // bunu okuduğu için olay yanlışlıkla eski (önceki aktif) şantiyenin
                                        // akışına değil, doğru (yeni) şantiyenin akışına yazılır.
                                        logActivity("workspace_created", "Yönetici yeni bir şantiye grubu kurdu: ${ws.name}", currentUser!!.email)
                                    }
                                }
                                // İK her yeni şantiyeye otomatik ve onaylı olarak eklenir — sanki biri
                                // "çalışan ekle" demiş gibi (approveUser ile aynı updateUserWorkspace yolu).
                                registeredUsers.filter { it.role == "hr" }.forEach { hrUser ->
                                    usersRepo.updateUserWorkspace(hrUser.email, ws.id, "approved") { _, _ -> }
                                }
                            }
                        }
                    },
                    onDeleteWorkspace = { id ->
                        workspaceRepo.deleteWorkspace(id, workspaces.firstOrNull { it.id == id }?.name ?: id) { ok, _ ->
                            if (ok) {
                                // Şantiye tamamen siliniyor; olayı YAZACAK geçerli bir akış (kendi akışı
                                // artık yok) kalmıyor. Aktif şantiyenin akışına yazmak yanlış olurdu
                                // (o şantiyenin üyelerini ilgilendirmeyen, alakasız bir bildirim) —
                                // bu yüzden silme olayı hiçbir Canlı Akış'a yazılmaz.
                                if (currentUser?.workspaceId == id) {
                                    currentUser = currentUser!!.copy(workspaceId = "", workspaceStatus = "")
                                }
                            }
                        }
                    },
                    onUpdateWorkspace = { id, name, inviteCode ->
                        workspaceRepo.updateWorkspace(id, name, inviteCode) { ok, _ ->
                            if (ok) {
                                // Firestore doküman ID'si asla değişmez; currentUser.workspaceId'ye
                                // dokunulmaz. Yalnız görünen ad/davet kodu güncellenir.
                                currentWorkspace = currentWorkspace?.let { applyWorkspaceRename(it, id, name, inviteCode) }
                                // workspaceIdOverride = id: yeniden adlandırılan şantiye, yöneticinin
                                // O ANDA aktif olduğu şantiye olmayabilir (Şantiyeler ekranından başka
                                // bir şantiyeyi düzenliyor olabilir) — olay HER ZAMAN düzenlenen şantiyenin
                                // kendi akışına yazılmalı, currentUser'ın aktif şantiyesine değil.
                                logActivity(
                                    "workspace_updated",
                                    "Yönetici şantiye adını değiştirdi: ${name.trim()}",
                                    currentUser?.email ?: "",
                                    workspaceIdOverride = id
                                )
                            }
                        }
                    },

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
                            onResult(false, "Sistemdeki tek yöneticisin; hesabını silemezsin. Önce başka bir kullanıcıya yöneticilik ver.")
                        } else {
                            usersRepo.deleteUser(cu.email) { ok, msg ->
                                if (ok) {
                                    registeredUsers = registeredUsers
                                        .filterNot { it.email.equals(cu.email, ignoreCase = true) }
                                    currentUser = null
                                }
                                onResult(ok, msg)
                            }
                        }
                    },
                    onUpdateUserRole = { email, newRole ->
                        usersRepo.updateUserRole(email, newRole, currentUser?.email ?: "") { ok, err ->
                            if (!ok) adminActionError = err ?: "Rol değiştirilemedi"
                        }
                    },
                    onSetAdminStatus = { email, isAdminValue ->
                        usersRepo.setAdminStatus(email, isAdminValue, currentUser?.email ?: "") { ok, err ->
                            if (!ok) adminActionError = err ?: "Admin yetkisi güncellenemedi"
                        }
                    },
                    isMaintenanceActive = isMaintenanceActive,
                    maintenanceMessage = maintenanceMessage,
                    maintenanceUntilMillis = maintenanceUntilMillis,
                    onSetMaintenanceMode = { active, msg, until ->
                        usersRepo.setMaintenanceMode(active, msg, until, currentUser?.email ?: "") { ok, err ->
                            if (!ok) adminActionError = err ?: "Bakım modu güncellenemedi"
                        }
                    },
                    onSetWorkspaceMaintenance = { wsId, active, msg, until ->
                        workspaceRepo.setWorkspaceMaintenance(wsId, active, msg, until, currentUser?.email ?: "") { ok, err ->
                            if (!ok) adminActionError = err ?: "Şantiye bakım modu güncellenemedi"
                        }
                    },
                    primaryAdminEmail = primaryAdminEmail,
                    onSendAnnouncement = { title, message ->
                        usersRepo.sendAnnouncement(title, message, currentUser?.email ?: "") { ok, err ->
                            if (!ok) adminActionError = err ?: "Duyuru gönderilemedi"
                        }
                    },
                    onUnbanUser = { email, wsId ->
                        usersRepo.unbanUser(email, wsId, currentUser?.email ?: "") { ok, err ->
                            if (!ok) adminActionError = err ?: "Engel kaldırılamadı"
                        }
                    },
                    onAssignWorkspaceManager = { email, wsId ->
                        usersRepo.assignWorkspaceManager(email, wsId, currentUser?.email ?: "") { ok, err ->
                            if (!ok) adminActionError = err ?: "Yönetici atanamadı"
                        }
                    },
                    adminAuditLog = adminAuditLog,
                    adminActionError = adminActionError,
                    onDismissAdminActionError = { adminActionError = null },
                    readNotificationIds = readNotificationIds,
                    onReadNotifications = { ids ->
                        val updated = readNotificationIds + ids
                        readNotificationIds = updated
                        currentUser?.email?.let { email ->
                            localStore.saveReadNotifications(email, updated)
                        }
                    },
                    deletedNotificationIds = deletedNotificationIds,
                    onDeleteNotification = { id ->
                        val updated = deletedNotificationIds + id
                        deletedNotificationIds = updated
                        currentUser?.email?.let { email ->
                            localStore.saveDeletedNotifications(email, updated)
                        }
                    },
                    onClearAllNotifications = { ids ->
                        val updated = deletedNotificationIds + ids
                        deletedNotificationIds = updated
                        currentUser?.email?.let { email ->
                            localStore.saveDeletedNotifications(email, updated)
                        }
                    },
                    expenseYear = selReceiptYear,
                    expenseMonth = selReceiptMonth,
                    onExpenseMonthChange = { y, m -> selReceiptYear = y; selReceiptMonth = m },
                    currentWorkspace = currentWorkspace,
                    bossReceiptsByWorkspace = bossReceiptsByWs,
                    onLogActivity = { kind, msg, actor -> logActivity(kind, msg, actor) },
                    onSendHrMessage = { targetEmail, text ->
                        // ActivityEvent, İK'nın kendi aktif şantiyesine değil, ALICININ aktif
                        // şantiyesine yazılır — aksi halde alıcı farklı bir şantiyede aktifse
                        // (İK artık tüm şantiyelere üye olduğu için bunlar farklı olabilir) kendi
                        // observeActivity dinleyicisi bu olayı hiç görmez, bildirim düşmez.
                        val targetWsId = registeredUsers.firstOrNull { it.email.equals(targetEmail, ignoreCase = true) }
                            ?.workspaceId?.ifBlank { null } ?: (currentUser?.workspaceId ?: "")
                        logActivity("hr_direct_message", text, currentUser!!.email, targetEmail, targetWsId)
                    },
                    onRefresh = { refreshTrigger++ },
                    refreshTrigger = refreshTrigger
                )
            }
            } // Close the else block
        }
    }
}

@Composable
fun MaintenanceBlockScreen(
    message: String,
    onLogout: () -> Unit,
    untilMillis: Long = 0L,
    lang: String = "tr"
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF121212))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Build,
            contentDescription = null,
            tint = Color(0xFFFFC107),
            modifier = Modifier.size(72.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Sistem Bakımdadır",
            color = Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = message.ifBlank { "Şu anda sistemde bakım çalışması yapılmaktadır. Lütfen daha sonra tekrar deneyiniz." },
            color = Color.LightGray,
            fontSize = 14.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        if (untilMillis > 0L) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (lang == "en")
                    "Ends automatically at ${formatTimestamp(untilMillis)}"
                else
                    "${formatTimestamp(untilMillis)} tarihinde otomatik olarak sona erecek",
                color = Color(0xFFFFC107),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = onLogout,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFFFFC107),
                contentColor = Color.Black
            ),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("Çıkış Yap / Giriş Ekranına Dön", fontWeight = FontWeight.Bold)
        }
    }
}
