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
    onWorkspaceCreated: (String, String) -> Unit,
    onJoinRequest: (String) -> Unit,
    onLogout: () -> Unit
) {
    var wsNameInput by remember { mutableStateOf("") }
    var codeInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Şantiye Katılım Paneli", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text("Kullanıcı: ${user.name} (${user.role.uppercase()})", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 32.dp))

        if (user.role == "manager") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Yeni Şantiye Grubu Kurun", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = wsNameInput,
                        onValueChange = { wsNameInput = it },
                        label = { Text("Şantiye Adı") },
                        placeholder = { Text("Örn: İstanbul Metro Şantiyesi") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = {
                            if (wsNameInput.isNotEmpty()) {
                                val code = "CNST-100G"
                                onWorkspaceCreated(wsNameInput, code)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Şantiye Grubu Oluştur")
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
                    Text("Yöneticinizin verdiği 9 haneli davet kodunu girin.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 12.dp))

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
                            if (codeInput.trim().uppercase() == "CNST-100G" || codeInput.trim().uppercase() == workspaceCode) {
                                onJoinRequest(codeInput.trim().uppercase())
                            } else {
                                errorMsg = "Hata: Geçersiz davet kodu girdiniz!"
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Şantiyeye Katılma Talebi Gönder")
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