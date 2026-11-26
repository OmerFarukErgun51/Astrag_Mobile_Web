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
    val messageableUsers = remember(registeredUsers, currentUser?.approvedWorkspaceIds) {
        val sites = currentUser?.approvedWorkspaceIds.orEmpty().split(',').toSet()
        registeredUsers.filter { it.isActive && it.approvedWorkspaceIds.split(',').any { id -> id.isNotBlank() && id in sites } && it.role in setOf("manager", "engineer", "foreman") }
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

        currentUser?.let { WorkforceSummaryCard(it, allWorkspaces, registeredUsers, personnel, personnelLoaded, personnelError, lang) }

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
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        messageableUsers.forEach { worker ->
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
