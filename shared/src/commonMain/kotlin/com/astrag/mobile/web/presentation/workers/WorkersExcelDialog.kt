package com.astrag.mobile.web.presentation.workers

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.presentation.navigation.Localization

@Composable
fun WorkersExcelDialog(
    recordCount: Int,
    lang: String,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(Localization.t("Puantaj Raporu Hazır", lang), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Black)
        },
        text = {
            Text(
                text = "${Localization.t("Şantiye puantaj tablosu başarıyla dışa aktarıldı.", lang)} ($recordCount)",
                fontSize = 13.sp,
                color = Color.DarkGray
            )
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(Localization.t("Tamam", lang))
            }
        },
        containerColor = Color.White
    )
}