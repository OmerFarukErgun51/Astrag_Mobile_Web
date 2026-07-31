package com.astrag.mobile.web.presentation.workers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.Worker

@Composable
fun WorkerCard(
    worker: Worker,
    onAddYevmiye: () -> Unit,
    onPaySalary: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF262626)),
        border = BorderStroke(1.dp, Color(0xFF333333))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // 1. Üst Kısım: İsim, Rol ve Yevmiye Ücreti
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = worker.name,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "Rol: ${worker.role.uppercase()}",
                        fontSize = 11.sp,
                        color = Color.Gray,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Günlük Yevmiye Ücreti Bilgisi
                Text(
                    text = "${worker.dailyWage} TL / Gün",
                    fontSize = 13.sp,
                    color = Color.LightGray,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 2. Orta Kısım: Yevmiye Günü ve Biriken Toplam Maaş (Hak Ediş)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E1E1E), RoundedCornerShape(6.dp))
                    .border(1.dp, Color(0xFF333333), RoundedCornerShape(6.dp))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Puantaj Durumu", fontSize = 11.sp, color = Color.Gray)
                    Text(
                        text = "${worker.workDaysCount} Gün Çalıştı",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text("Toplam Hak Ediş", fontSize = 11.sp, color = Color.Gray)
                    Text(
                        text = "${worker.outstandingBalance} TL",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF81C784) // Yeşil Premium Para Rengi
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 3. Alt Kısım: +1 Yevmiye Ekleme ve Maaşı Sıfırlama Butonları
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Maaş Öde (Sıfırla) Butonu
                Button(
                    onClick = onPaySalary,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)), // Kırmızı
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 10.dp)
                ) {
                    Text("Maaş Öde", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }

                // Yevmiye Ekle (+1 Gün) Butonu
                Button(
                    onClick = onAddYevmiye,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFA726)), // Turuncu/Sarı
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.weight(1.2f),
                    contentPadding = PaddingValues(vertical = 10.dp)
                ) {
                    Text("+1 Yevmiye Yaz", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                }
            }
        }
    }
}