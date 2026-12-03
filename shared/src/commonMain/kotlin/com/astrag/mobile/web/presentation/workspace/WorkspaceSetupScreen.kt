package com.astrag.mobile.web.presentation.workspace

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.User

@Composable
fun WorkspaceSetupScreen(
    user: User,
    workspaceCode: String?,
    onWorkspaceCreated: (String) -> Unit,
    onWorkspaceConfirmed: () -> Unit,
    onJoinRequest: (String, (Boolean, String?) -> Unit) -> Unit,
    onLogout: () -> Unit
) {
    var wsNameInput by remember { mutableStateOf("") }
    var codeInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Şantiye Katılım Paneli", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text("Kullanıcı: ${user.name} (${user.role.uppercase()})", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 32.dp))

        if (workspaceCode != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Tebrikler! 🎉", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text("Şantiye grubunuz başarıyla oluşturuldu.", fontSize = 14.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f), modifier = Modifier.padding(top = 8.dp))
                    
                    Spacer(Modifier.height(16.dp))
                    
                    Text("Şantiye Davet Kodu:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f))
                    Text(
                        text = workspaceCode,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    Text("İşçilerinizin şantiyenize katılması için bu kodu onlarla paylaşın.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f), modifier = Modifier.padding(top = 4.dp))
                    
                    Spacer(Modifier.height(24.dp))
                    
                    Button(
                        onClick = onWorkspaceConfirmed,
                        modifier = Modifier.fillMaxWidth(),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                    ) {
                        Text("Yönetim Paneline Git", fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else if (user.role == "manager") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Yeni Şantiye Grubu Kurun", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = wsNameInput,
                        // "/" ve "\" yol ayıracıdır → şantiye adında yasak.
                        onValueChange = { wsNameInput = it.replace("/", "").replace("\\", "") },
                        label = { Text("Şantiye Adı") },
                        placeholder = { Text("Örn: İstanbul Metro Şantiyesi") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = {
                            if (wsNameInput.isNotEmpty() && !isSubmitting) {
                                isSubmitting = true
                                onWorkspaceCreated(wsNameInput)
                            }
                        },
                        enabled = wsNameInput.isNotEmpty() && !isSubmitting,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White)
                        } else {
                            Text("Şantiye Grubu Oluştur")
                        }
                    }
                }
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Bir Şantiyeye Katılın", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                    Text("Yöneticinizin verdiği davet kodunu girin.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 12.dp))

                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = {
                            codeInput = it
                            errorMsg = ""
                        },
                        label = { Text("Davet Kodu") },
                        placeholder = { Text("Örn: CNST-100G") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        isError = errorMsg.isNotEmpty()
                    )

                    if (errorMsg.isNotEmpty()) {
                        Text(errorMsg, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = {
                            if (codeInput.isNotEmpty() && !isSubmitting) {
                                isSubmitting = true
                                onJoinRequest(codeInput) { success, error ->
                                    isSubmitting = false
                                    if (!success) {
                                        errorMsg = error ?: "Katılım talebi kaydedilemedi. Tekrar deneyin."
                                    }
                                }
                            }
                        },
                        enabled = codeInput.isNotEmpty() && !isSubmitting,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White)
                        } else {
                            Text("Şantiyeye Katılma Talebi Gönder")
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        TextButton(onClick = onLogout) {
            Text("Oturumu Kapat", color = Color.Red)
        }
    }
}
