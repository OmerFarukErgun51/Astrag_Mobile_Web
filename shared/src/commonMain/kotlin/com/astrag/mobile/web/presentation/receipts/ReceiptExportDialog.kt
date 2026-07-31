package com.astrag.mobile.web.presentation.receipts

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
import com.astrag.mobile.web.presentation.navigation.Localization

/** İndirme butonuna basınca açılır: altta Excel ve PDF için iki buton. */
@Composable
fun ReceiptExportDialog(
    lang: String,
    onExcel: () -> Unit,
    onPdf: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = Localization.t("Dışa Aktar", lang),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black
            )
        },
        text = {
            Text(
                text = Localization.t("Fiş listesini hangi biçimde indirmek istersiniz?", lang),
                fontSize = 13.sp,
                color = Color.DarkGray
            )
        },
        confirmButton = {
            // İki biçim butonu alt alta
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onExcel,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                ) {
                    Text(Localization.t("Excel (İsim / Tarih / Fiyat)", lang), fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onPdf,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F))
                ) {
                    Text(Localization.t("PDF (Fotoğraflı Rapor)", lang), fontWeight = FontWeight.Bold)
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(Localization.t("Vazgeç", lang), color = Color.Gray)
                }
            }
        },
        containerColor = Color.White
    )
}
