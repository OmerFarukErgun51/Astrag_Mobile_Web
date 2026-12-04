package com.astrag.mobile.web.presentation.settings

import com.astrag.mobile.web.presentation.auth.prepareAccountSwitch
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import com.astrag.mobile.web.domain.PRIVACY_POLICY_URL
import com.astrag.mobile.web.domain.SUPPORT_URL
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.roleDisplayName
import com.astrag.mobile.web.presentation.components.AppCard
import com.astrag.mobile.web.presentation.auth.rememberGoogleAuthClient
import com.astrag.mobile.web.presentation.navigation.Localization

@Composable
fun rememberSettingsViewModel(): SettingsViewModel {
    return remember { SettingsViewModel() }
}

@Composable
fun SettingsScreen(
    user: User,
    currentLanguage: String,
    onLanguageChange: (String) -> Unit,
    // Yeni Google hesabı seçilince çağrılır; App profili taşır, sonucu geri bildirir.
    onSwitchAccount: (newEmail: String, newUid: String, onResult: (Boolean, String?) -> Unit) -> Unit,
    onDeleteAccount: (onResult: (Boolean, String?) -> Unit) -> Unit
) {
    val viewModel = rememberSettingsViewModel()
    val uriHandler = LocalUriHandler.current
    val state by viewModel.uiState.collectAsState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = Localization.t("Ayarlar", currentLanguage),
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        // 1. DİL SEÇİM KARTI
        Row {
            TextButton(onClick = { uriHandler.openUri(PRIVACY_POLICY_URL) }) {
                Text(if (currentLanguage == "en") "Privacy Policy" else "Gizlilik Politikası")
            }
            TextButton(onClick = { uriHandler.openUri(SUPPORT_URL) }) {
                Text(if (currentLanguage == "en") "Support" else "Destek")
            }
        }
        AppCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = if (currentLanguage == "en") "Application Language" else "Uygulama Dili",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background, RoundedCornerShape(8.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Türkçe
                    val isTr = currentLanguage == "tr"
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(
                                color = if (isTr) MaterialTheme.colorScheme.surface else Color.Transparent,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .border(
                                width = if (isTr) 1.dp else 0.dp,
                                color = if (isTr) MaterialTheme.colorScheme.outline else Color.Transparent,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .clickable { onLanguageChange("tr") }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isTr) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFFFFA726), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = "Türkçe",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isTr) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // English
                    val isEn = currentLanguage == "en"
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(
                                color = if (isEn) MaterialTheme.colorScheme.surface else Color.Transparent,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .border(
                                width = if (isEn) 1.dp else 0.dp,
                                color = if (isEn) MaterialTheme.colorScheme.outline else Color.Transparent,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .clickable { onLanguageChange("en") }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isEn) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFFFFA726), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = "English",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isEn) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 2. SİSTEM BİLGİ KARTI
        AppCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (currentLanguage == "en") "System Information" else "Sistem Bilgileri",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 4.dp)
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (currentLanguage == "en") "Application Name:" else "Uygulama Adı:", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("AstraG Mobile", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (currentLanguage == "en") "Version:" else "Sürüm:", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("1.0.0 (Production)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (currentLanguage == "en") "User Role:" else "Kullanıcı Rolü:", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(roleDisplayName(user.role, currentLanguage), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFA726))
                }
            }
        }

        // 3. HESAP KARTI (hesap değiştir — oturum kapatmadan profili yeni hesaba taşır)
        // Yeni Google hesabı seçilince: App'e taşı, sonucu göster.
        val googleAuth = rememberGoogleAuthClient { authUser, error ->
            when {
                error != null -> {
                    viewModel.setSwitching(false)
                    viewModel.setStatus(error, true)
                }
                authUser != null -> {
                    onSwitchAccount(authUser.email, authUser.uid) { ok, msg ->
                        viewModel.setSwitching(false)
                        if (ok) {
                            viewModel.setStatus(
                                if (currentLanguage == "en") "Account switched: ${authUser.email}"
                                else "Hesap değiştirildi: ${authUser.email}",
                                false
                            )
                        } else {
                            viewModel.setStatus(
                                msg ?: (if (currentLanguage == "en") "Could not switch account." else "Hesap değiştirilemedi."),
                                true
                            )
                        }
                    }
                }
            }
        }

        if (state.showDeleteConfirm) {
            AlertDialog(
                onDismissRequest = { viewModel.setShowDeleteConfirm(false) },
                title = {
                    Text(
                        if (currentLanguage == "en") "Delete Account" else "Hesabı Sil",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                text = {
                    Text(
                        if (currentLanguage == "en")
                            "Are you sure you want to delete your account? This will erase your user profile from the database."
                        else
                            "Hesabınızın silinmesinden emin misiniz? Bu işlem kullanıcı profilinizi veritabanından tamamen sildikten sonra oturumunuzu kapatacaktır.",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.setShowDeleteConfirm(false)
                            viewModel.setDeleting(true)
                            onDeleteAccount { ok, msg ->
                                viewModel.setDeleting(false)
                                if (!ok) {
                                    viewModel.setStatus(
                                        msg ?: (if (currentLanguage == "en") "Could not delete account." else "Hesap silinemedi."),
                                        true
                                    )
                                }
                            }
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFC62828))
                    ) {
                        Text(
                            if (currentLanguage == "en") "Delete Account" else "Hesabı Sil",
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { viewModel.setShowDeleteConfirm(false) }
                    ) {
                        Text(
                            Localization.t("İptal", currentLanguage),
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                containerColor = MaterialTheme.colorScheme.surface,
                textContentColor = MaterialTheme.colorScheme.onSurface
            )
        }

        AppCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (currentLanguage == "en") "Account" else "Hesap",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (currentLanguage == "en") "Signed in as:" else "Giriş yapılan:", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(user.email, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }

                if (state.statusMsg != null) {
                    Text(
                        text = state.statusMsg!!,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (state.statusIsError) MaterialTheme.colorScheme.error else Color(0xFF66BB6A)
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Hesap Değiştir
                    Button(
                        onClick = {
                            viewModel.setStatus(null)
                            viewModel.setSwitching(true)
                            prepareAccountSwitch { googleAuth.signIn() }
                        },
                        enabled = !state.switching && !state.deleting,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF37474F))
                    ) {
                        if (state.switching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                        Text(
                            if (currentLanguage == "en") "Switch Account" else "Hesap Değiştir",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }

                    // Hesabı Sil
                    Button(
                        onClick = {
                            viewModel.setShowDeleteConfirm(true)
                        },
                        enabled = !state.switching && !state.deleting,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828))
                    ) {
                        if (state.deleting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                        Text(
                            if (currentLanguage == "en") "Delete Account" else "Hesabı Sil",
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }

    }
}
