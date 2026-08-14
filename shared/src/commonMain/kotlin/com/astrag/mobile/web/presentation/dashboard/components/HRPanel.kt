package com.astrag.mobile.web.presentation.dashboard.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.Workspace
import com.astrag.mobile.web.presentation.navigation.Localization
import com.astrag.mobile.web.presentation.navigation.ScreenTab

@Composable
fun HRPanel(
    lang: String,
    registeredUsers: List<User> = emptyList(),
    currentUser: User? = null,
    allWorkspaces: List<Workspace> = emptyList(),
    onNavigateToTab: (ScreenTab) -> Unit = {},
    // Doğrudan mesaj göndermek için tip-güvenli callback — genel amaçlı onLogActivity'nin
    // (kind, message, actorEmail) imzasını "actorEmail|targetEmail" gibi kırılgan bir string'e
    // sıkıştırmak yerine hedef e-postayı kendi parametresinde taşır.
    onSendHrMessage: (targetEmail: String, message: String) -> Unit = { _, _ -> }
) {
    var selectedUserForMsg by remember { mutableStateOf<User?>(null) }
    var snackbarMessage by remember { mutableStateOf<String?>(null) }

    val approvedWorkers = remember(registeredUsers) {
        registeredUsers.filter { it.workspaceStatus == "approved" && it.role != "manager" && it.role != "boss" && it.role != "hr" }
    }
    // Mesaj gönderilebilecek kişiler: yönetici dahil, patron/İK hariç (İK kendine mesaj atmaz,
    // patrona bu panelden ulaşılmaz). approvedWorkers'tan AYRI tutulur çünkü o liste yalnız
    // "Aktif Personel" say(m)acı için — yöneticiyi say(m)aya dahil etmemeli.
    val messageableUsers = remember(registeredUsers) {
        registeredUsers.filter { it.workspaceStatus == "approved" && it.role != "boss" && it.role != "hr" }
    }
    val pendingWorkersCount = remember(registeredUsers) {
        registeredUsers.count { it.workspaceStatus == "pending" }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (snackbarMessage != null) {
            Snackbar(
                action = {
                    TextButton(onClick = { snackbarMessage = null }) {
                        Text("Tamam", color = MaterialTheme.colorScheme.inversePrimary)
                    }
                },
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                Text(snackbarMessage!!)
            }
        }

        Text(
            text = Localization.t("İnsan Kaynakları Paneli", lang),
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        // 1. Günlük Katılım & Puantaj Özet Kartı
        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = Localization.t("Günlük Katılım Oranı", lang),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Dairesel Grafiği Temsil Eden Dairesel İlerleme Çubuğu
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(72.dp)
                    ) {
                        CircularProgressIndicator(
                            progress = { 0.92f },
                            modifier = Modifier.fillMaxSize(),
                            color = Color(0xFF10B981), // Canlı Yeşil
                            strokeWidth = 8.dp,
                            trackColor = MaterialTheme.colorScheme.outlineVariant
                        )
                        Text(
                            text = "%92",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.width(20.dp))

                    Column {
                        Text(
                            text = "${Localization.t("Aktif Personel", lang)}: ${approvedWorkers.size}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "• ${Localization.t("Sahada", lang)}: ${(approvedWorkers.size * 0.92).toInt()} " +
                                    "• ${Localization.t("İzinli", lang)}: ${(approvedWorkers.size * 0.08).toInt()}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 2. Aksiyon Kısayol Kartları
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Katılım İstekleri Kısayolu
            Card(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onNavigateToTab(ScreenTab.WORKSPACES) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = Localization.t("Katılım İstekleri", lang),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        if (pendingWorkersCount > 0) {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .background(Color(0xFFEF5350), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$pendingWorkersCount",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (pendingWorkersCount > 0)
                                Localization.t("Onay Bekleyenler Var", lang)
                            else
                                Localization.t("Bekleyen Yok", lang),
                            fontSize = 11.sp,
                            color = if (pendingWorkersCount > 0) Color(0xFFEF5350) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowRight,
                            contentDescription = "Go",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // İzin Talepleri Kısayolu
            Card(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onNavigateToTab(ScreenTab.LEAVES) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = Localization.t("İzin Yönetimi", lang),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = Localization.t("İzin Talepleri & Takvim", lang),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowRight,
                            contentDescription = "Go",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // 3. İSG Evrak Uyumluluk Kartı (Mocked Premium Data)
        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = Localization.t("⚠️ İSG Evrak Uyumluluk Uyarıları", lang),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFFFA726),
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ComplianceRow(
                        name = "Ömer ÖZTÜRK",
                        document = "İSG Eğitimi Katılım Belgesi",
                        status = "Süresi Dolmak Üzere",
                        isWarning = true
                    )
                    ComplianceRow(
                        name = "Ali ARAS",
                        document = "Mesleki Yeterlilik Belgesi",
                        status = "Eksik Evrak",
                        isWarning = false
                    )
                }
            }
        }

        // 4. Personel Mesajlaşma Listesi
        Card(
            modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = Localization.t("Çalışanlara Bildirim / Mesaj Gönder", lang),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                if (messageableUsers.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = Localization.t("Mesaj gönderilecek aktif çalışan bulunamadı.", lang),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(messageableUsers) { worker ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "${worker.name} ${worker.surname}".trim(),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = worker.email,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                IconButton(
                                    onClick = { selectedUserForMsg = worker },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Email,
                                        contentDescription = "Send Message",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Doğrudan mesaj gönderme diyaloğu
    selectedUserForMsg?.let { worker ->
        HRDirectMessageDialog(
            lang = lang,
            worker = worker,
            onDismiss = { selectedUserForMsg = null },
            onSend = { text ->
                if (currentUser != null) {
                    onSendHrMessage(worker.email, text)
                    snackbarMessage = "Mesaj '${worker.name}' adlı çalışana iletildi."
                }
                selectedUserForMsg = null
            }
        )
    }
}

@Composable
private fun ComplianceRow(
    name: String,
    document: String,
    status: String,
    isWarning: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(
                if (isWarning) Color(0xFFFFF3E0) else Color(0xFFFFEBEE)
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isWarning) Icons.Default.Warning else Icons.Default.Info,
            contentDescription = "Warning",
            tint = if (isWarning) Color(0xFFE65100) else Color(0xFFC62828),
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (isWarning) Color(0xFFE65100) else Color(0xFFC62828)
            )
            Text(
                text = "$document • $status",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HRDirectMessageDialog(
    lang: String,
    worker: User,
    onDismiss: () -> Unit,
    onSend: (String) -> Unit
) {
    var messageText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "${Localization.t("İK Mesajı Gönder", lang)}",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${Localization.t("Alıcı", lang)}: ${worker.name} ${worker.surname} (${worker.email})",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = messageText,
                    onValueChange = { messageText = it },
                    placeholder = { Text(Localization.t("Mesajınızı yazın…", lang)) },
                    modifier = Modifier.fillMaxWidth().height(100.dp),
                    maxLines = 4
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (messageText.isNotBlank()) {
                        onSend(messageText)
                    }
                },
                enabled = messageText.isNotBlank()
            ) {
                Text(Localization.t("Gönder", lang))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(Localization.t("İptal", lang))
            }
        }
    )
}
