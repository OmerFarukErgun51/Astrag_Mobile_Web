package com.astrag.mobile.web.presentation.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.ActivityEvent
import com.astrag.mobile.web.domain.canManageWorkers
import com.astrag.mobile.web.domain.roleDisplayName
import com.astrag.mobile.web.presentation.components.AppCard
import com.astrag.mobile.web.presentation.navigation.Localization
import com.astrag.mobile.web.presentation.navigation.ScreenTab
import com.astrag.mobile.web.presentation.dashboard.components.ActivityFeedCard
import com.astrag.mobile.web.presentation.dashboard.components.WeeklyTaskStatsCard
import com.astrag.mobile.web.presentation.dashboard.components.ManagerPanel
import com.astrag.mobile.web.presentation.dashboard.components.WorkerPanel
import com.astrag.mobile.web.presentation.dashboard.components.ForemanPanel
import com.astrag.mobile.web.presentation.dashboard.components.EngineerPanel
import com.astrag.mobile.web.presentation.dashboard.components.HRPanel

import com.astrag.mobile.web.domain.model.Receipt
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.domain.model.Employee
import com.astrag.mobile.web.data.rememberPersonnelRepository
import com.astrag.mobile.web.domain.canReadPersonnel

@Composable
fun DashboardScreen(
    user: User,
    lang: String,
    activityEvents: List<ActivityEvent>,
    registeredUsers: List<User> = emptyList(),
    receipts: List<Receipt> = emptyList(),
    tasks: List<Task> = emptyList(),
    // Müdür gider panosu için:
    allWorkspaces: List<com.astrag.mobile.web.domain.model.Workspace> = emptyList(),
    bossReceiptsByWorkspace: Map<String, List<Receipt>> = emptyMap(),
    expenseYear: Int = 0,
    expenseMonth: Int = 1,
    onExpenseMonthChange: (Int, Int) -> Unit = { _, _ -> },
    onLogActivity: (String, String, String) -> Unit = { _, _, _ -> },
    onNavigateToTab: (ScreenTab) -> Unit = {},
    onSendHrMessage: (targetEmail: String, message: String) -> Unit = { _, _ -> }
) {
    val personnelRepository = rememberPersonnelRepository()
    var personnel by remember(user.email) { mutableStateOf(emptyList<Employee>()) }
    var personnelError by remember(user.email) { mutableStateOf<String?>(null) }
    var personnelLoaded by remember(user.email) { mutableStateOf(false) }
    DisposableEffect(user.email, user.role, user.isActive, user.approvedWorkspaceIds) {
        personnel = emptyList()
        personnelLoaded = false
        personnelError = null
        val stop = personnelRepository.observeEmployees(user, { records ->
            personnel = records.filter { canReadPersonnel(user, it) }
            personnelLoaded = true
        }, { personnelError = it; personnelLoaded = true })
        onDispose { stop() }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        // 1. Karşılama Kartı (Cam efekti + Turuncu Vurgu)
        AppCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "${Localization.t("Merhaba", lang)}, ${user.name}",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${Localization.t("Giriş Yetkisi", lang)}: ${roleDisplayName(user.role, lang)}",
                    fontSize = 12.sp,
                    color = Color(0xFFFFA726), // Premium Turuncu Vurgu
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        // 2. Hava Durumu Widget'ı — konum kapalı; "Konum Aç" ile o anki hava durumu
        WeatherWidget(lang = lang)

        if (user.role in setOf("boss", "manager", "hr", "engineer", "foreman")) {
            AppCard(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (user.role == "foreman") "Ekibimdeki Personel" else "Personel Kayıtları", fontWeight = FontWeight.Bold)
                    when {
                        personnelError != null -> Text("Personel sayısı alınamadı.", color = MaterialTheme.colorScheme.error)
                        !personnelLoaded -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        else -> Text("${personnel.count { !it.archived }} aktif · ${personnel.count { it.archived }} arşivde")
                    }
                    TextButton(onClick = { onNavigateToTab(ScreenTab.PERSONNEL) }) { Text(if (user.role == "foreman") "Ekibimi gör" else "Personel dosyalarını aç") }
                }
            }
        }

        // 3. Modüler Rol Yönlendirmesi
        when (user.role) {
            // Müdür: şantiye bazlı GİDER PANOSU (grafikler).
            "boss" -> BossExpenseDashboard(
                workspaces = allWorkspaces,
                receiptsByWorkspace = bossReceiptsByWorkspace,
                year = expenseYear,
                month = expenseMonth,
                onMonthChange = onExpenseMonthChange,
                lang = lang
            )
            // İK Paneli: Giriş yapan İK ise kendi paneline yönlendirilir
            "hr" -> HRPanel(
                lang = lang,
                registeredUsers = registeredUsers,
                currentUser = user,
                allWorkspaces = allWorkspaces,
                personnel = personnel,
                onNavigateToTab = onNavigateToTab,
                onSendHrMessage = onSendHrMessage
            )
            // Yönetim Paneli: yönetici + mühendis (her biri rütbesine göre sayıları görür).
            "manager", "engineer" -> ManagerPanel(
                lang = lang,
                viewerRole = user.role,
                registeredUsers = registeredUsers,
                receipts = receipts,
                tasks = tasks,
                currentUser = user,
                allWorkspaces = allWorkspaces,
                onLogActivity = onLogActivity
            )
            "foreman" -> ForemanPanel(user = user, lang = lang)
            else -> WorkerPanel(user = user, lang = lang)
        }

        // 4. Canlı Şantiye Akışı — yalnız yönetici / mühendis (İK'ya gösterilmez).
        //    Kişi KENDİ yaptığı olayı kendi akışında görmez (actorEmail == kendi e-postası ise elenir).
        if (canManageWorkers(user.role) && user.role != "hr") {
            Spacer(modifier = Modifier.height(16.dp))
            val feedEvents = activityEvents.filter { ev ->
                // Özel olay (targetEmail dolu) YALNIZ hedefe görünür (ör. Müdür'ün yönetici ataması,
                // ya da "worker_removed_by_other" — asıl onaylayana giden çakışan yetki bildirimi).
                // İSTİSNA: "worker_approved"da targetEmail YALNIZ join-cutoff hesaplaması için
                // dolduruluyor (bkz. App.kt targetEmail = person.email yorumu) — bu olay hem yeni
                // katılan kişiye ÖZEL bir bildirim, hem de yöneticiler için GENEL bir akış kaydı
                // olmalı; targetEmail'in varlığı onu diğerlerinden gizlememeli.
                val visibleToMe = ev.kind == "worker_approved" ||
                    ev.targetEmail.isBlank() || ev.targetEmail.equals(user.email, ignoreCase = true)
                // Kişi kendi yaptığı olayı kendi akışında görmez.
                val notMyOwnAction = !(ev.actorEmail.isNotBlank() && ev.actorEmail.equals(user.email, ignoreCase = true))
                visibleToMe && notMyOwnAction
            }
            ActivityFeedCard(events = feedEvents, lang = lang)

            // İK'nın görev/proje ile işi yok — bu kart yalnız yönetici/mühendise gösterilir.
            if (user.role != "hr") {
                Spacer(modifier = Modifier.height(16.dp))
                WeeklyTaskStatsCard(tasks = tasks, lang = lang)
            }
        }
    }
}

/**
 * Hava durumu widget'ı: varsayılan olarak konum kapalı ("Konum Aç" butonu).
 * Butona basınca konum izni istenir, cihazın konumundan o anki hava durumu getirilir.
 */
@Composable
private fun WeatherWidget(lang: String) {
    var weather by remember { mutableStateOf<WeatherInfo?>(null) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    val fetchWeather = rememberWeatherFetcher { result ->
        loading = false
        if (result != null) {
            weather = result
            failed = false
        } else {
            failed = true
        }
    }

    val locationOn = rememberDeviceLocationOn()
    val openLocationSettings = rememberOpenLocationSettings()
    // Konum kapanınca temizle; açıldığında (ayarlardan dönünce) otomatik hava durumu getir.
    LaunchedEffect(locationOn) {
        if (!locationOn) {
            weather = null
            loading = false
            failed = false
        } else if (weather == null && !loading) {
            loading = true
            failed = false
            fetchWeather()
        }
    }

    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(Color(0xFFFFA726).copy(alpha = 0.1f), RoundedCornerShape(8.dp))
                    .border(1.dp, Color(0xFFFFA726).copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = Localization.t("Hava Durumu", lang),
                    modifier = Modifier.size(20.dp),
                    tint = Color(0xFFFFA726)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                when {
                    !locationOn -> Text(
                        text = Localization.t("Konum kapalı. Hava durumu için telefonun konumunu açın.", lang),
                        fontSize = 13.sp,
                        color = Color(0xFFEF9A9A)
                    )
                    loading -> Text(
                        text = Localization.t("Konum ve hava durumu alınıyor…", lang),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    weather != null -> {
                        Text(
                            text = weather!!.city,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp
                        )
                        Text(
                            text = "${weather!!.temperatureC.roundToInt()}°C · ${Localization.t(weather!!.description, lang)}",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    failed -> Text(
                        text = Localization.t("Konum alınamadı. Lütfen konumu açıp tekrar deneyin.", lang),
                        fontSize = 13.sp,
                        color = Color(0xFFEF9A9A)
                    )
                    else -> Text(
                        text = Localization.t("Hava durumu için konumu açın.", lang),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!locationOn) {
                // Konum kapalı → telefonun konum ayarlarına yönlendir
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { openLocationSettings() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFA726)),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text(
                        text = Localization.t("Konum Aç", lang),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Black,
                        maxLines = 1
                    )
                }
            } else if (!loading) {
                // Konum açık → hava durumunu getir / yenile
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        loading = true
                        failed = false
                        fetchWeather()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFA726)),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text(
                        text = if (weather == null) Localization.t("Getir", lang) else Localization.t("Yenile", lang),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Black,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
