package com.astrag.mobile.web.presentation.workers

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Composable
fun WorkersExcelDialog(
    recordCount: Int,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Puantaj Raporu Hazır", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Black)
        },
        text = {
            Text(
                text = "AstraG Şantiye Puantaj Tablosu ($recordCount çalışan) başarıyla 'puantaj_yevmiye_raporu.xlsx' formatında dışa aktarıldı ve cihazınıza indirildi.",
                fontSize = 13.sp,
                color = Color.DarkGray
            )
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Tamam")
            }
        },
        containerColor = Color.White
    )
}