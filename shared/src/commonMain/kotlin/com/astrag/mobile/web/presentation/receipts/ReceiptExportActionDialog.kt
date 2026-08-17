package com.astrag.mobile.web.presentation.receipts

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.presentation.navigation.Localization

/**
 * Biçim (Excel/PDF) seçildikten sonra açılır. Dosya İndirilenler klasörüne kaydedilir ve
 * ardından "... ile aç" seçici otomatik açılır (bkz. ReceiptExport.android.kt download).
 * KÖK NEDEN (eski "Aç" düğmesi kaldırıldı): önceki "Aç" akışı uygulama önbelleğinde SABİT
 * isimli bir dosyayı üstüne yazıp doğrudan görüntüleyicide açıyordu — bazı görüntüleyici/Excel
 * uygulamaları aynı dosya yolunu/URI'yi önbellekte tuttuğu için güncellenmiş içerik yerine ESKİ
 * halini gösterebiliyordu. Artık tek yol: gerçek bir indirme + o indirmenin URI'siyle açma.
 */
@Composable
fun ReceiptExportActionDialog(
    format: String, // "excel" veya "pdf"
    lang: String,
    onDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    val formatLabel = if (format == "pdf") "PDF" else "Excel (.xlsx)"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "$formatLabel ${Localization.t("indir", lang)}",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black
            )
        },
        text = {
            Text(
                text = Localization.t("Dosya telefonunuza indirilecek, ardından açacağınız uygulamayı seçebileceksiniz.", lang),
                fontSize = 13.sp,
                color = Color.DarkGray
            )
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onDownload,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                ) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(Localization.t("Telefona İndir", lang), fontWeight = FontWeight.Bold)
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
