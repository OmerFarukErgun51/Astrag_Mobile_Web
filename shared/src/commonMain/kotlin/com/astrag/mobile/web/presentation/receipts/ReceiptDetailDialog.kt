package com.astrag.mobile.web.presentation.receipts

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.Receipt
import com.astrag.mobile.web.presentation.navigation.Localization

/** Fiş kartına basınca açılır: fişin fotoğrafını ve bilgilerini gösterir. */
@Composable
fun ReceiptDetailDialog(receipt: Receipt, lang: String, onDismiss: () -> Unit) {
    val image = remember(receipt.photoPath) { loadReceiptImage(receipt.photoPath) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = receipt.vendor,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Fiş fotoğrafı
                if (image != null) {
                    Image(
                        bitmap = image,
                        contentDescription = Localization.t("Fiş Fotoğrafı", lang),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .background(Color(0xFFEDEDED), RoundedCornerShape(8.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .background(Color(0xFFEDEDED), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = Localization.t("Bu fiş için fotoğraf bulunmuyor.", lang),
                            fontSize = 13.sp,
                            color = Color.Gray
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                DetailRow(Localization.t("Fiş No:", lang), receipt.id)
                DetailRow(Localization.t("Fiş Tarihi:", lang), receipt.date)
                DetailRow(Localization.t("Tutar (KDV Dahil):", lang), "${receipt.amount} TL")
                DetailRow(Localization.t("Yükleyen:", lang), receipt.uploadedBy)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(Localization.t("Kapat", lang))
            }
        },
        containerColor = Color.White
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 13.sp, color = Color.Gray)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.Black)
    }
}
