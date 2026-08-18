package com.astrag.mobile.web.presentation.notifications

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.AppNotification
import com.astrag.mobile.web.presentation.navigation.Localization
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown

/** Bir bölümde (okunmamış/okunmuş) bu sayıdan fazla kart varsa kendi içinde sabit yükseklikte kaydırılır. */
private const val NOTIF_SCROLL_THRESHOLD = 5
private const val NOTIF_SCROLL_HEIGHT_DP = 280

private fun roleNameTr(role: String, lang: String): String = when (role) {
    "manager" -> if (lang == "en") "Manager" else "Yönetici"
    "hr" -> if (lang == "en") "HR" else "İK"
    "engineer" -> if (lang == "en") "Engineer" else "Mühendis"
    "foreman" -> if (lang == "en") "Foreman" else "Formen"
    "worker" -> if (lang == "en") "Worker" else "İşçi"
    else -> if (lang == "en") "Unassigned" else "Atanmadı"
}

/**
 * Sağdan açılan bildirim yan sekmesi (popup değil, kayan panel).
 * Okunmamışlar vurgulanır; panel açılınca okundu sayılır. Her bildirim tek tek silinebilir.
 */
@Composable
fun NotificationsPanel(
    visible: Boolean,
    notifications: List<AppNotification>,
    isAdmin: Boolean,
    lang: String,
    onNotificationClick: (AppNotification) -> Unit,
    onDelete: (AppNotification) -> Unit,
    onClearAll: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (visible) {
                    Modifier.pointerInput(Unit) {
                        val triggerPx = 20.dp.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var total = 0f
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull() ?: break
                                total += change.position.x - change.previousPosition.x
                                if (!change.pressed) break
                                if (total > triggerPx) {
                                    onDismiss()
                                    change.consume()
                                    break
                                }
                            }
                        }
                    }
                } else {
                    Modifier
                }
            )
    ) {
        // Arka plan karartma (scrim) — dokununca kapanır
        AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onDismiss() }
            )
        }

        // Sağdaki kayan panel
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(initialOffsetX = { it }),
            exit = slideOutHorizontally(targetOffsetX = { it }),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(320.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    // Panele dokunuş scrim'e geçmesin
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .padding(16.dp)
            ) {
                // Başlık
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Localization.t("Bildirimler", lang),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Kapat", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                val unreadNotifs = notifications.filter { !it.read }
                val readNotifs = notifications.filter { it.read }

                if (readNotifs.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFC62828).copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                            .border(1.dp, Color(0xFFC62828).copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .clickable { onClearAll(readNotifs.map { it.id }.toSet()) }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = null,
                            tint = Color(0xFFEF9A9A),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            // Yalnız OKUNMUŞ bildirimleri toplu siler; okunmamışlara dokunmaz.
                            text = Localization.t("Okunmuşları Tümünü Sil", lang),
                            fontSize = 13.sp,
                            color = Color(0xFFEF9A9A),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (notifications.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = Localization.t("Yeni bildirim bulunmuyor.", lang),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (unreadNotifs.isNotEmpty()) {
                            item { NotifCategoryHeader("${Localization.t("Okunmamış", lang)} (${unreadNotifs.size})", Color(0xFFC62828)) }
                            if (unreadNotifs.size > NOTIF_SCROLL_THRESHOLD) {
                                item { ScrollableNotifBlock(unreadNotifs, isAdmin, lang, onNotificationClick, onDelete) }
                            } else {
                                items(unreadNotifs, key = { it.id }) { n ->
                                    NotificationRow(n = n, isAdmin = isAdmin, lang = lang,
                                        onClick = { onNotificationClick(n) }, onDelete = { onDelete(n) })
                                }
                            }
                        }
                        if (readNotifs.isNotEmpty()) {
                            item { NotifCategoryHeader("${Localization.t("Okunmuş", lang)} (${readNotifs.size})", Color(0xFF78909C)) }
                            if (readNotifs.size > NOTIF_SCROLL_THRESHOLD) {
                                item { ScrollableNotifBlock(readNotifs, isAdmin, lang, onNotificationClick, onDelete) }
                            } else {
                                items(readNotifs, key = { it.id }) { n ->
                                    NotificationRow(n = n, isAdmin = isAdmin, lang = lang,
                                        onClick = { onNotificationClick(n) }, onDelete = { onDelete(n) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Bir bölümde (okunmamış/okunmuş) NOTIF_SCROLL_THRESHOLD'dan fazla kart varsa, sabit yükseklikte
 * kendi içinde kaydırılan ve sağda ince bir kaydırma çubuğu (thumb) gösteren blok.
 * Canlı Şantiye Akışı kartındaki (ActivityFeedCard) kaydırma deseniyle birebir aynı.
 */
@Composable
private fun ScrollableNotifBlock(
    notifs: List<AppNotification>,
    isAdmin: Boolean,
    lang: String,
    onNotificationClick: (AppNotification) -> Unit,
    onDelete: (AppNotification) -> Unit
) {
    val scrollState = rememberScrollState()
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(NOTIF_SCROLL_HEIGHT_DP.dp)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            notifs.forEach { n ->
                NotificationRow(n = n, isAdmin = isAdmin, lang = lang,
                    onClick = { onNotificationClick(n) }, onDelete = { onDelete(n) })
            }
        }
        val maxScroll = scrollState.maxValue
        if (maxScroll > 0) {
            val density = LocalDensity.current
            val viewportPx = with(density) { maxHeight.toPx() }
            val contentPx = viewportPx + maxScroll
            val minThumb = with(density) { 28.dp.toPx() }
            val thumbPx = (viewportPx * viewportPx / contentPx).coerceAtLeast(minThumb)
            val travel = viewportPx - thumbPx
            val offY = (scrollState.value.toFloat() / maxScroll) * travel
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(y = with(density) { offY.toDp() })
                    .width(4.dp)
                    .height(with(density) { thumbPx.toDp() })
                    .background(
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        RoundedCornerShape(2.dp)
                    )
            )
        }
    }
}

/** Bildirim grubu başlığı ("İzinler" / "Çalışanlar") — renkli nokta + etiket. */
@Composable
private fun NotifCategoryHeader(title: String, accent: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(8.dp).background(accent, CircleShape))
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = accent)
    }
}

@Composable
private fun NotificationRow(
    n: AppNotification,
    isAdmin: Boolean,
    lang: String,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    // Başlık her zaman izni ALAN kişinin adı + rütbesi; alt satır durum + tarih/sebep.
    val nameRank = if (n.workerRole.isNotBlank())
        "${n.workerName} • ${roleNameTr(n.workerRole, lang)}" else n.workerName
    val reasonPart = if (n.message.isNotBlank()) "${Localization.t("Sebep", lang)}: ${n.message}" else n.dateRange
    // Kararı veren kişi (varsa) alt satırda gösterilir: "• Onaylayan/Reddeden: Ad • Rütbe".
    fun actorSuffix(label: String): String =
        if (n.actorName.isNotBlank())
            " • ${Localization.t(label, lang)}: ${n.actorName}" +
                (if (n.actorRole.isNotBlank()) " • ${roleNameTr(n.actorRole, lang)}" else "")
        else ""

    val (dotColor, title, subtitle) = when (n.kind) {
        "request" -> Triple(
            Color(0xFFFFA726),
            nameRank,
            "${Localization.t("Yeni izin talebi", lang)} • ${n.dateRange}"
        )
        "approved" -> Triple(
            Color(0xFF2E7D32),
            nameRank,
            "${Localization.t("Onaylandı", lang)} • ${n.dateRange}" + actorSuffix("Onaylayan")
        )
        "overturned" -> Triple(
            Color(0xFFC62828),
            nameRank,
            "${Localization.t("Onayın reddedildi", lang)} • $reasonPart"
        )
        "worker_new" -> Triple(
            Color(0xFF26C6DA),
            n.workerName,
            Localization.t("Yeni çalışan • onay bekliyor", lang) +
                (if (n.dateRange.isNotBlank()) " • ID: ${n.dateRange}" else "")
        )
        "worker_approved" -> Triple(
            Color(0xFF2E7D32),
            nameRank,
            "${Localization.t("Katıldı", lang)} • ${Localization.t("Onaylayan", lang)}: ${n.actorName}" +
                (if (n.actorRole.isNotBlank()) " • ${roleNameTr(n.actorRole, lang)}" else "")
        )
        "task_new" -> Triple(
            Color(0xFF2196F3),
            n.message,
            "${Localization.t("Yeni görev atandı", lang)} • ${Localization.t("Bitiş", lang)}: ${n.dateRange}"
        )
        "task_in_progress" -> Triple(
            Color(0xFFFFB300),
            n.message,
            "${Localization.t("Görevli", lang)}: ${n.workerName} • ${Localization.t("Bitiş", lang)}: ${n.dateRange}"
        )
        "task_blocked" -> Triple(
            Color(0xFFC62828),
            n.message,
            "${Localization.t("Görevli", lang)}: ${n.workerName} • ${Localization.t("Bitiş", lang)}: ${n.dateRange}"
        )
        "task_review" -> Triple(
            Color(0xFF2E7D32),
            n.message,
            "${Localization.t("Görevli", lang)}: ${n.workerName} • ${Localization.t("Bitiş", lang)}: ${n.dateRange}"
        )
        "worker_removed_by_other" -> Triple(
            Color(0xFFC62828),
            Localization.t("Çakışan Yetki", lang),
            n.message
        )
        "task_message" -> Triple(
            Color(0xFF2196F3),
            n.message,
            "${Localization.t("Gönderen", lang)}: ${n.workerName}" +
                (if (n.workerRole.isNotBlank()) " • ${roleNameTr(n.workerRole, lang)}" else "")
        )
        "hr_direct_message" -> Triple(
            Color(0xFF1E88E5),
            "${Localization.t("İK Mesajı", lang)} • ${n.workerName}",
            n.message
        )
        "broadcast" -> Triple(
            Color(0xFF1E88E5),
            n.workerName,
            n.message
        )
        else -> Triple(
            Color(0xFFC62828),
            nameRank,
            "${Localization.t("Reddedildi", lang)} • $reasonPart" + actorSuffix("Reddeden")
        )
    }

    // Okunmamış bildirim biraz daha belirgin
    val bg = if (n.read) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surface
    val borderCol = if (n.read) MaterialTheme.colorScheme.outline else dotColor.copy(alpha = 0.6f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg, RoundedCornerShape(8.dp))
            .border(1.dp, borderCol, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(dotColor, CircleShape)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(text = subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Default.Delete, contentDescription = "Sil", tint = Color(0xFF888888), modifier = Modifier.size(18.dp))
        }
    }
}
