package com.astrag.mobile.web.presentation.receipts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.presentation.navigation.Localization

@Composable
fun ReceiptsHeader(
    selectedCategory: String, // "fuel" veya "meal"
    lang: String,
    canExport: Boolean, // İndirme butonu sadece yönetici/İK/mühendiste görünür
    onCategorySelected: (String) -> Unit,
    onExcelClick: () -> Unit,
    onScanClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        // Üst Başlık ve İhracat/Ekleme Butonları
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = Localization.t("Fiş Yönetimi", lang),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // İndirme (Dışa Aktar) Butonu — sadece yönetici / İK / mühendiste görünür
                if (canExport) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(Color(0xFF262626), RoundedCornerShape(10.dp))
                            .clickable { onExcelClick() }
                            .border(1.dp, Color(0xFF333333), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "İndir",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                // Fiş Tara Butonu
                Button(
                    onClick = onScanClick,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E88E5)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(44.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp)
                ) {
                    Icon(Icons.Default.ShoppingCart, contentDescription = "Scan", modifier = Modifier.size(16.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = Localization.t("Fiş Tara", lang),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
        }

        // KATEGORİ TAB'LERİ (YAKIT / YEMEK)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF262626), RoundedCornerShape(8.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val categories = listOf(
                "fuel" to Localization.t("Yakıt Fişleri", lang), 
                "meal" to Localization.t("Yemek Fişleri", lang)
            )
            categories.forEach { (catId, catLabel) ->
                val isSelected = selectedCategory == catId
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(
                            color = if (isSelected) Color(0xFF1E1E1E) else Color.Transparent,
                            shape = RoundedCornerShape(6.dp)
                        )
                        .border(
                            width = if (isSelected) 1.dp else 0.dp,
                            color = if (isSelected) Color(0xFF333333) else Color.Transparent,
                            shape = RoundedCornerShape(6.dp)
                        )
                        .clickable { onCategorySelected(catId) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = catLabel,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) Color.White else Color.Gray
                    )
                }
            }
        }
    }
}