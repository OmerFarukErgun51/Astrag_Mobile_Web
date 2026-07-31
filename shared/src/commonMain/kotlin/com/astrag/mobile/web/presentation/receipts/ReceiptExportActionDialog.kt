package com.astrag.mobile.web.presentation.receipts

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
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
 * Biçim (Excel/PDF) seçildikten sonra açılır. "Aç" dosyayı görüntüler (indirmez, klon üretmez);
 * "Telefona İndir" İndirilenler klasörüne kaydeder (aynı gün tekrarında klonlar).
 */
@Composable
fun ReceiptExportActionDialog(
    format: String, // "excel" veya "pdf"
    lang: String,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    val formatLabel = if (format == "pdf") "PDF" else "Excel (.xlsx)"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "$formatLabel — ${Localization.t("Ne yapmak istersiniz?", lang)}",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black
            )
        },
        text = {
            Text(
                text = Localization.t("Dosyayı görüntüleyebilir ya da telefonunuza indirebilirsiniz.", lang),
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
                    onClick = onOpen,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E88E5))
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(Localization.t("Aç (Görüntüle)", lang), fontWeight = FontWeight.Bold)
                }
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
