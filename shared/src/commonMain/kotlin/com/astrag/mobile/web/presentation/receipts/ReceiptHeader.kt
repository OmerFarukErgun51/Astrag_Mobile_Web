package com.astrag.mobile.web.presentation.receipts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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

@Composable
fun ReceiptsHeader(
    selectedCategory: String, // "fuel" veya "meal"
    lang: String,
    canExport: Boolean, // İndirme butonu sadece yönetici/İK/mühendiste görünür
    canUpload: Boolean, // Fiş yükleme (📷) butonu — yönetici için gizli
    chartView: Boolean, // Grafik görünümünde kategori sekmeleri + tara/dışa-aktar gizlenir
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
                color = MaterialTheme.colorScheme.onSurface
            )

            // Grafik görünümünde fiş ekleme/dışa aktarma butonları gizli (bunlar listeye aittir)
            if (!chartView) Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // İndirme (Dışa Aktar) Butonu — sadece yönetici / İK / mühendiste görünür
                if (canExport) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                            .clickable { onExcelClick() }
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "İndir",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                // Fotoğraf butonu — basınca doğrudan kamera açılır. Yönetici yükleyemez → gizli.
                if (canUpload) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(Color(0xFF1E88E5), RoundedCornerShape(10.dp))
                            .clickable { onScanClick() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("📷", fontSize = 22.sp)
                    }
                }
            }
        }

        // KATEGORİ TAB'LERİ — yalnız liste görünümünde. Üst satır: Yakıt/Yemek/Ulaşım/İş Malzemesi.
        // "İş Malzemesi" bir GRUP başlığıdır: seçiliyken altında iki satır (Saf Malzeme / El Aletleri)
        // açılır ve fiş bunlardan birinin kategorisine yazılır (bkz. ReceiptCategory.kt).
        if (!chartView) {
            // Aktif yaprak kategori bir İş Malzemesi alt-kategorisi mi?
            val materialGroupActive = isMaterialSubCategory(selectedCategory)

            // ── Üst sekme satırı ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                receiptTopCategories.forEach { cat ->
                    val catId = cat.id
                    val isGroup = catId == "material"
                    // Grup sekmesi, alt-kategorilerinden biri seçiliyken "seçili" görünür.
                    val isSelected = if (isGroup) materialGroupActive else selectedCategory == catId
                    val catColor = receiptCategoryColor(catId)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(
                                color = if (isSelected) catColor.copy(alpha = 0.22f) else Color.Transparent,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .border(
                                width = if (isSelected) 1.dp else 0.dp,
                                color = if (isSelected) catColor else Color.Transparent,
                                shape = RoundedCornerShape(6.dp)
                            )
                            // Grup sekmesine basınca ilk alt-kategoriye (Saf Malzeme) geçilir; alt satır açılır.
                            .clickable {
                                if (isGroup) {
                                    if (!materialGroupActive) onCategorySelected(materialSubCategories.first().id)
                                } else onCategorySelected(catId)
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = Localization.t(cat.label, lang),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            color = catColor
                        )
                    }
                }
            }

            // ── İş Malzemesi ALT-satırı (yalnız grup aktifken) ──
            if (materialGroupActive) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    materialSubCategories.forEach { sub ->
                        val isSelected = selectedCategory == sub.id
                        val subColor = receiptCategoryColor(sub.id)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    color = if (isSelected) subColor.copy(alpha = 0.22f) else Color.Transparent,
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .border(
                                    width = if (isSelected) 1.dp else 0.dp,
                                    color = if (isSelected) subColor else Color.Transparent,
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .clickable { onCategorySelected(sub.id) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = Localization.t(sub.label, lang),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                color = subColor
                            )
                        }
                    }
                }
            }
        }
    }
}