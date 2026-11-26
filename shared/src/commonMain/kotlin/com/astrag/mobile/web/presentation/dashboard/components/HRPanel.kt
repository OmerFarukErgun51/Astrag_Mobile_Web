package com.astrag.mobile.web.presentation.dashboard.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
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
import com.astrag.mobile.web.domain.model.Employee
import com.astrag.mobile.web.domain.model.Workspace
import com.astrag.mobile.web.presentation.navigation.Localization
import com.astrag.mobile.web.presentation.navigation.ScreenTab

@Composable
fun HRPanel(
    lang: String,
    registeredUsers: List<User> = emptyList(),
    currentUser: User? = null,
    allWorkspaces: List<Workspace> = emptyList(),
    personnel: List<Employee> = emptyList(),
    personnelLoaded: Boolean = true,
    personnelError: String? = null,
    onNavigateToTab: (ScreenTab) -> Unit = {},
    // Doğrudan mesaj göndermek için tip-güvenli callback — genel amaçlı onLogActivity'nin
    // (kind, message, actorEmail) imzasını "actorEmail|targetEmail" gibi kırılgan bir string'e
    // sıkıştırmak yerine hedef e-postayı kendi parametresinde taşır.
    onSendHrMessage: (targetEmail: String, message: String) -> Unit = { _, _ -> }
) {
    var selectedUserForMsg by remember { mutableStateOf<User?>(null) }
    var snackbarMessage by remember { mutableStateOf<String?>(null) }

    // Mesaj gönderilebilecek kişiler: yönetici dahil, patron/İK hariç (İK kendine mesaj atmaz,
    // patrona bu panelden ulaşılmaz).
    val messageableUsers = remember(registeredUsers) {
        registeredUsers.filter { it.workspaceStatus == "approved" && it.role in setOf("manager", "engineer", "foreman") }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (snackbarMessage != null) {
            Snackbar(
                action = {
                    TextButton(onClick = { snackbarMessage = null }) {
                        Text(Localization.t("Tamam", lang), color = MaterialTheme.colorScheme.inversePrimary)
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

        // 1. Şantiye başına işçi dağılımı; ortak işçiler her ilgili şantiyede sayılır.
        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = Localization.t("Şantiye Başına Çalışan Dağılımı", lang),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                val workspaceDistribution = remember(personnel, allWorkspaces, currentUser?.approvedWorkspaceIds) {
                    allWorkspaces.filter { it.id in currentUser?.approvedWorkspaceIds.orEmpty().split(',') }.map { ws ->
                        val count = personnel.count { !it.archived && ws.id in it.assignedWorkspaceIds }
                        ws.name to count
                    }.sortedByDescending { it.second }
                }
                val maxCount = (workspaceDistribution.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)

                if (personnelError != null) {
                    Text("İşçi sayıları alınamadı. İşçiler menüsünden erişiminizi kontrol edin.", color = MaterialTheme.colorScheme.error)
                } else if (!personnelLoaded) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else if (workspaceDistribution.isEmpty()) {
                    Text(
                        text = Localization.t("Henüz şantiye bulunmuyor.", lang),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        workspaceDistribution.forEach { (wsName, count) ->
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = wsName,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "$count",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(count.toFloat() / maxCount)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                }
                            }
                        }
                    }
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
                    text = Localization.t("Yetkililere Mesaj Gönder", lang),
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
                    snackbarMessage = Localization.t("Mesaj '${worker.name}' adlı çalışana iletildi.", lang)
                }
                selectedUserForMsg = null
            }
        )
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
