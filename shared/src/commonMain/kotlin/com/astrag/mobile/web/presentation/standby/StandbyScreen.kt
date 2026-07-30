package com.astrag.mobile.web.presentation.standby

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun StandbyScreen(
    workspaceName: String,
    onCancelRequest: () -> Unit,
    onSimulateApproval: () -> Unit,
    onLogout: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("⏰", fontSize = 64.sp)
        Spacer(modifier = Modifier.height(16.dp))
        Text("Katılım İsteği Beklemede", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "$workspaceName grubuna katılım talebiniz başarıyla gönderildi. Şu an yönetici onayı bekleniyor. Lütfen yöneticinizle iletişime geçin.",
            fontSize = 14.sp,
            color = Color.LightGray,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(32.dp))

        Button(
            onClick = onSimulateApproval,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text("Yönetici Olarak Hızlı Onayla (Simüle Et)")
        }

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = onCancelRequest,
            colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text("Talebi İptal Et / Başka Kod Gir", color = Color.Red)
        }

        Spacer(modifier = Modifier.height(24.dp))
        TextButton(onClick = onLogout) {
            Text("Oturumu Kapat", color = Color.Gray)
        }
    }
}