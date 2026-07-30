package com.astrag.mobile.web.presentation.leaves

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.User

// İzin Talebi Veri Modeli
data class LeaveRequest(
    val id: String,
    val workerName: String,
    val role: String,
    val startDate: String,
    val durationDays: Int,
    val reason: String,
    var status: String // "pending", "approved", "rejected"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeavesScreen(user: User) {
    // Örnek İzin Talebi Veritabanı
    var leaveRequests by remember { mutableStateOf(mutableListOf(
        LeaveRequest("lv_1", "Veli Demir", "İşçi", "2026-08-01", 5, "Memleket ziyareti", "approved"),
        LeaveRequest("lv_2", "Mehmet Kaya", "Formen", "2026-08-10", 3, "Diş tedavisi", "pending"),
        LeaveRequest("lv_3", "Can Öz", "Mühendis", "2026-08-15", 2, "Resmi daire işlemleri", "pending")
    )) }

    // Yeni İzin Giriş Alanları
    var showAddDialog by remember { mutableStateOf(false) }
    var inputReason by remember { mutableStateOf("") }
    var inputDuration by remember { mutableStateOf(3) } // Varsayılan 3 gün
    var inputStartDate by remember { mutableStateOf("2026-08-05") } // Varsayılan tarih

    // İK veya Yönetici mi Kontrolü
    val isAdmin = user.role == "manager" || user.role == "hr"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Üst Bilgilendirme Kartı
        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF262626))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = if (isAdmin) "İzin Yönetim Merkezi" else "İzin Durumum",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = if (isAdmin) "Gelen personel izin taleplerini buradan inceleyebilirsiniz." else "Kalan Yıllık İzin Hakkınız: ${user.remainingLeaveDays} Gün",
                    fontSize = 13.sp,
                    color = Color.LightGray,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        // BAŞLIK
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isAdmin) "Bekleyen Talepler" else "İzin Taleplerim",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Gray
            )

            // Çalışanlar için "İzin İste" Butonu
            if (!isAdmin) {
                Button(
                    onClick = {
                        inputReason = ""
                        inputDuration = 3
                        showAddDialog = true
                    },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Ekle", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("İzin İste", fontSize = 12.sp)
                }
            }
        }

        // İZİN LİSTESİ
        val filteredList = if (isAdmin) {
            // Yöneticiler bekleyenleri en üstte görecek şekilde hepsini görür
            leaveRequests.sortedBy { it.status != "pending" }
        } else {
            // Çalışan sadece kendi izinlerini görür
            leaveRequests.filter { it.workerName == user.name }
        }

        if (filteredList.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text("Herhangi bir izin kaydı bulunamadı.", color = Color.Gray, fontSize = 14.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredList) { request ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF262626)),
                        border = BorderStroke(1.dp, Color(0xFF333333))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = request.workerName,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Rol: ${request.role.uppercase()}",
                                        fontSize = 11.sp,
                                        color = Color.Gray
                                    )
                                }

                                // Durum Rozeti
                                val (statusText, statusBg, statusTextCol) = when (request.status) {
                                    "approved" -> Triple("Onaylandı", Color(0xFFE8F5E9), Color(0xFF2E7D32))
                                    "rejected" -> Triple("Reddedildi", Color(0xFFFFEBEE), Color(0xFFC62828))
                                    else -> Triple("Onay Bekliyor", Color(0xFFFFF9C4), Color(0xFFF57F17))
                                }

                                Box(
                                    modifier = Modifier
                                        .background(statusBg, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = statusText,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = statusTextCol
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = "Tarih: ${request.startDate} (${request.durationDays} Gün)",
                                fontSize = 13.sp,
                                color = Color.LightGray
                            )
                            Text(
                                text = "Açıklama: ${request.reason}",
                                fontSize = 13.sp,
                                color = Color.Gray,
                                modifier = Modifier.padding(top = 2.dp)
                            )

                            // YÖNETİCİ/İK ONAY BUTONLARI (Sadece bekleyen izinler için)
                            if (isAdmin && request.status == "pending") {
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // REDDET
                                    Button(
                                        onClick = {
                                            leaveRequests = leaveRequests.map {
                                                if (it.id == request.id) it.copy(status = "rejected") else it
                                            }.toMutableList()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Red", modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Reddet", fontSize = 12.sp)
                                    }

                                    // ONAYLA
                                    Button(
                                        onClick = {
                                            leaveRequests = leaveRequests.map {
                                                if (it.id == request.id) it.copy(status = "approved") else it
                                            }.toMutableList()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = "Onay", modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Onayla", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // İZİN TALEP OLUŞTURMA PENCERESİ (Çalışanlar İçin)
    if (showAddDialog) {
        var tempDuration by remember { mutableStateOf(inputDuration) }
        var tempReason by remember { mutableStateOf(inputReason) }
        var tempStartDate by remember { mutableStateOf(inputStartDate) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = {
                Text(
                    text = "İzin Talebi Oluştur",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    
                    // 1. Başlangıç Tarihi Seçimi (Pratik butonlu picker)
                    Column {
                        Text("İzin Başlangıç Tarihi", fontSize = 11.sp, color = Color.Gray)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val dates = listOf("2026-08-01", "2026-08-05", "2026-08-10")
                            dates.forEach { date ->
                                val isSelected = date == tempStartDate
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                            shape = RoundedCornerShape(6.dp)
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (isSelected) Color.Transparent else Color(0xFFE0E0E0),
                                            shape = RoundedCornerShape(6.dp)
                                        )
                                        .clickable { tempStartDate = date }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = date.substring(5), // Ay-Gün
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) Color.White else Color.Black
                                    )
                                }
                            }
                        }
                    }

                    // 2. İzin Süresi Seçimi (- GÜN + şeklinde pratik butonlarla)
                    Column {
                        Text("İzin Süresi (Gün)", fontSize = 11.sp, color = Color.Gray)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                        ) {
                            IconButton(onClick = { if (tempDuration > 1) tempDuration -= 1 }) {
                                Text("-", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                            }
                            Text(
                                text = "$tempDuration Gün",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.Black,
                                modifier = Modifier.padding(horizontal = 24.dp)
                            )
                            IconButton(onClick = { tempDuration += 1 }) {
                                Text("+", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                            }
                        }
                    }

                    // 3. İzin Gerekçesi (Yazı kutusu)
                    OutlinedTextField(
                        value = tempReason,
                        onValueChange = { tempReason = it },
                        label = { Text("İzin Nedeni / Gerekçesi") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.Black,
                            unfocusedTextColor = Color.Black,
                            focusedLabelColor = Color(0xFF1E88E5),
                            unfocusedLabelColor = Color.Gray,
                            focusedBorderColor = Color(0xFF1E88E5),
                            unfocusedBorderColor = Color.LightGray
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (tempReason.isNotEmpty()) {
                            val newRequest = LeaveRequest(
                                id = "lv_${DateNowSimulated()}",
                                workerName = user.name,
                                role = user.role,
                                startDate = tempStartDate,
                                durationDays = tempDuration,
                                reason = tempReason,
                                status = "pending"
                            )
                            leaveRequests.add(0, newRequest) // En başa ekle
                            showAddDialog = false
                        }
                    }
                ) {
                    Text("Talebi Gönder")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Vazgeç", color = Color.Red)
                }
            },
            containerColor = Color.White
        )
    }
}

// Multiplatform uyumlu benzersiz ID üretimi simülasyonu
fun DateNowSimulated(): String {
    return (100000..999999).random().toString()
}
