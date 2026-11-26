package com.astrag.mobile.web.presentation.receipts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.Receipt
import com.astrag.mobile.web.presentation.dashboard.components.formatTimestamp
import com.astrag.mobile.web.presentation.navigation.Localization

@Composable
fun ReceiptCard(
    receipt: Receipt,
    lang: String,
    onClick: () -> Unit = {},
    errorMessage: String? = null,
    onTapError: () -> Unit = {},
    // Yalniz "Odenenler" listesinde dolu gecilir: kart uzerinde direkt (detay diyalogunu
    // acmadan) silme butonu gosterir.
    onDelete: (() -> Unit)? = null
) {
    Box(modifier = Modifier.fillMaxWidth()) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Üst Satır: İşletme Adı ve Miktar (TL)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // İsim uzunsa esner ve … ile kısalır; fiyatın üstüne taşmaz
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.ShoppingCart,
                        contentDescription = "İşletme",
                        tint = receiptCategoryColor(receipt.category),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = receipt.vendor,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Fiyat Göstergesi (sabit, her zaman görünür)
                Text(
                    text = "${receipt.amount} TL",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    color = receiptCategoryColor(receipt.category)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Detaylar (Tarih ve Kimin yüklediği)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Tarih
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.DateRange, contentDescription = "Tarih", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = receipt.date, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                // Yükleyen Personel
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Person, contentDescription = "Personel", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = "${Localization.t("Yükleyen", lang)}: ${receipt.uploadedBy}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Fişin kendi tarihinden AYRI olarak, bu kaydın sisteme gerçekten yüklendiği an.
            if (receipt.employeeId.isNotBlank()) Text("İşçi: ${receipt.employeeName} · ${receipt.employeeId}", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
            if (receipt.createdAt > 0L) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.DateRange, contentDescription = "Yüklenme zamanı", tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${Localization.t("Yüklendi", lang)}: ${formatTimestamp(receipt.createdAt)}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }
    if (onDelete != null) {
        IconButton(
            onClick = onDelete,
            modifier = Modifier.align(Alignment.TopEnd).size(32.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = "Sil",
                tint = Color(0xFFD32F2F),
                modifier = Modifier.size(18.dp)
            )
        }
    }
    }
}
