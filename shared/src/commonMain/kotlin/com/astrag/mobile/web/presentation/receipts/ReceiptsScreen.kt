package com.astrag.mobile.web.presentation.receipts

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.Receipt
import com.astrag.mobile.web.presentation.navigation.Localization

@Composable
fun ReceiptsScreen(user: User, lang: String) {
    // Örnek Fiş Kayıtları Veritabanı
    var receiptsList by remember { mutableStateOf(mutableListOf<Receipt>()) }

    var selectedCategory by remember { mutableStateOf("fuel") } // "fuel" veya "meal"
    var showScanDialog by remember { mutableStateOf(false) }
    var showExcelDialog by remember { mutableStateOf(false) }

    // Seçilen kategoriye göre fişleri filtrele
    val filteredReceipts = receiptsList.filter { it.category == selectedCategory }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {

        // 1. ÜST PANEL
        ReceiptsHeader(
            selectedCategory = selectedCategory,
            lang = lang,
            onCategorySelected = { selectedCategory = it },
            onExcelClick = { showExcelDialog = true },
            onScanClick = { showScanDialog = true }
        )

        // 2. FİŞ LİSTESİ
        if (filteredReceipts.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(Localization.t("Seçili kategoriye ait fiş kaydı bulunmamaktadır.", lang), color = Color.Gray, fontSize = 14.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredReceipts) { receipt ->
                    ReceiptCard(receipt = receipt, lang = lang)
                }
            }
        }
    }

    // 3. OCR TARAMA DİALOGU
    if (showScanDialog) {
        ReceiptScanDialog(
            category = selectedCategory,
            uploadedBy = user.name,
            lang = lang,
            onDismiss = { showScanDialog = false },
            onSave = { newReceipt ->
                receiptsList.add(0, newReceipt)
                showScanDialog = false
            }
        )
    }

    // 4. EXCEL İNDİRME BİLDİRİMİ
    if (showExcelDialog) {
        val catName = if (selectedCategory == "fuel") "Yakit_Fisleri" else "Yemek_Fisleri"
        AlertDialog(
            onDismissRequest = { showExcelDialog = false },
            title = {
                Text(Localization.t("Excel Raporu Hazır", lang), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Black)
            },
            text = {
                val desc = if (lang == "en") {
                    "AstraG Construction Site Group '${catName}' sheet (${filteredReceipts.size} records) was successfully exported as Excel and downloaded to your device."
                } else {
                    "AstraG Şantiye Grubu '${catName}' tablosu (${filteredReceipts.size} kayıt) başarıyla dışa aktarıldı ve cihazınıza indirildi."
                }
                Text(
                    text = desc,
                    fontSize = 13.sp,
                    color = Color.DarkGray
                )
            },
            confirmButton = {
                Button(onClick = { showExcelDialog = false }) {
                    Text(Localization.t("Tamam", lang))
                }
            },
            containerColor = Color.White
        )
    }
}