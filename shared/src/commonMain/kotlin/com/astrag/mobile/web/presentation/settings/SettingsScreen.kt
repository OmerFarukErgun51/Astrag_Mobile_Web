package com.astrag.mobile.web.presentation.settings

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.roleDisplayName
import com.astrag.mobile.web.presentation.components.AppCard
import com.astrag.mobile.web.presentation.auth.rememberGoogleAuthClient
import com.astrag.mobile.web.presentation.navigation.Localization

@Composable
fun SettingsScreen(
    user: User,
    currentLanguage: String,
    onLanguageChange: (String) -> Unit,
    // Yeni Google hesabı seçilince çağrılır; App profili taşır, sonucu geri bildirir.
    onSwitchAccount: (newEmail: String, newUid: String, onResult: (Boolean, String?) -> Unit) -> Unit,
    // Yerel test verilerini (fiş + izin + oturum içi bildirimler) siler.
    onClearTestData: () -> Unit
) {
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
        var switching by remember { mutableStateOf(false) }
        var statusMsg by remember { mutableStateOf<String?>(null) }
        var statusIsError by remember { mutableStateOf(false) }

        // Yeni Google hesabı seçilince: App'e taşı, sonucu göster.
        val googleAuth = rememberGoogleAuthClient { authUser, error ->
            when {
                error != null -> {
                    switching = false
                    statusIsError = true
                    statusMsg = error
                }
                authUser != null -> {
                    onSwitchAccount(authUser.email, authUser.uid) { ok, msg ->
                        switching = false
                        statusIsError = !ok
                        statusMsg = if (ok) {
                            if (currentLanguage == "en") "Account switched: ${authUser.email}"
                            else "Hesap değiştirildi: ${authUser.email}"
                        } else {
                            msg ?: (if (currentLanguage == "en") "Could not switch account." else "Hesap değiştirilemedi.")
                        }
                    }
                }
            }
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

                Text(
                    text = if (currentLanguage == "en")
                        "Pick another Google account to move your profile (role and approval are kept). Your old login record is deleted automatically. You stay logged in."
                    else
                        "Profilini taşımak için başka bir Google hesabı seç (rolün ve onayın korunur). Eski giriş kaydın otomatik silinir. Oturumun açık kalır.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (statusMsg != null) {
                    Text(
                        text = statusMsg!!,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (statusIsError) MaterialTheme.colorScheme.error else Color(0xFF66BB6A)
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = {
                        statusMsg = null
                        switching = true
                        googleAuth.signIn()
                    },
                    enabled = !switching,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF37474F))
                ) {
                    if (switching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    Text(
                        if (currentLanguage == "en") "Switch Account" else "Hesap Değiştir",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 4. TEST VERİLERİNİ TEMİZLE KARTI (yerel fiş + izin kayıtları)
        var showClearConfirm by remember { mutableStateOf(false) }
        AppCard(
            modifier = Modifier.fillMaxWidth(),
            accentColor = MaterialTheme.colorScheme.error
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (currentLanguage == "en") "Test Data" else "Test Verileri",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (currentLanguage == "en")
                        "Deletes all receipts and leave requests stored on this device. User accounts are not affected."
                    else
                        "Bu cihazda saklanan tüm fiş ve izin kayıtlarını siler. Kullanıcı hesapları etkilenmez.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = { showClearConfirm = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(
                        if (currentLanguage == "en") "Clear Test Data" else "Test Verilerini Temizle",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (showClearConfirm) {
            AlertDialog(
                onDismissRequest = { showClearConfirm = false },
                title = {
                    Text(
                        if (currentLanguage == "en") "Clear test data?" else "Test verileri silinsin mi?",
                        fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Black
                    )
                },
                text = {
                    Text(
                        if (currentLanguage == "en")
                            "All receipts and leave requests on this device will be permanently deleted. This cannot be undone."
                        else
                            "Bu cihazdaki tüm fiş ve izin kayıtları kalıcı olarak silinecek. Bu işlem geri alınamaz.",
                        fontSize = 13.sp, color = Color(0xFF555555)
                    )
                },
                confirmButton = {
                    TextButton(onClick = { showClearConfirm = false; onClearTestData() }) {
                        Text(
                            if (currentLanguage == "en") "Delete" else "Sil",
                            color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showClearConfirm = false }) {
                        Text(if (currentLanguage == "en") "Cancel" else "İptal", color = Color(0xFF555555))
                    }
                },
                containerColor = Color.White
            )
        }
    }
}