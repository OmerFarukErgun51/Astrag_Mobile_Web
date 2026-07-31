package com.astrag.mobile.web.presentation.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.astrag.mobile.web.presentation.navigation.Localization

@Composable
fun SettingsScreen(
    user: User,
    currentLanguage: String,
    onLanguageChange: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = Localization.t("Ayarlar", currentLanguage),
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        // 1. DİL SEÇİM KARTI
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF262626)),
            border = BorderStroke(1.dp, Color(0xFF333333))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = if (currentLanguage == "en") "Application Language" else "Uygulama Dili",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1E1E1E), RoundedCornerShape(8.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Türkçe
                    val isTr = currentLanguage == "tr"
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(
                                color = if (isTr) Color(0xFF262626) else Color.Transparent,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .border(
                                width = if (isTr) 1.dp else 0.dp,
                                color = if (isTr) Color(0xFF333333) else Color.Transparent,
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
                                color = if (isTr) Color.White else Color.Gray
                            )
                        }
                    }

                    // English
                    val isEn = currentLanguage == "en"
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(
                                color = if (isEn) Color(0xFF262626) else Color.Transparent,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .border(
                                width = if (isEn) 1.dp else 0.dp,
                                color = if (isEn) Color(0xFF333333) else Color.Transparent,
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
                                color = if (isEn) Color.White else Color.Gray
                            )
                        }
                    }
                }
            }
        }

        // 2. SİSTEM BİLGİ KARTI
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF262626)),
            border = BorderStroke(1.dp, Color(0xFF333333))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (currentLanguage == "en") "System Information" else "Sistem Bilgileri",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(bottom = 4.dp)
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (currentLanguage == "en") "Application Name:" else "Uygulama Adı:", fontSize = 13.sp, color = Color.Gray)
                    Text("AstraG Mobile", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (currentLanguage == "en") "Version:" else "Sürüm:", fontSize = 13.sp, color = Color.Gray)
                    Text("1.0.0 (Production)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (currentLanguage == "en") "User Role:" else "Kullanıcı Rolü:", fontSize = 13.sp, color = Color.Gray)
                    Text(user.role.uppercase(), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFA726))
                }
            }
        }
    }
}