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

@Composable
fun ReceiptsScreen(user: User) {
    // Örnek Fiş Kayıtları Veritabanı
    var receiptsList by remember { mutableStateOf(mutableListOf(
        Receipt("rc_1", "fuel", "2026-07-28", 1250.00, "Veli Demir", "Shell Petrol A.Ş."),
        Receipt("rc_2", "meal", "2026-07-29", 420.00, "Mehmet Kaya", "Köfteci Yusuf Izgara"),
        Receipt("rc_3", "fuel", "2026-07-30", 2100.00, user.name, "Opet Akaryakıt"),
        Receipt("rc_4", "meal", "2026-07-30", 350.00, user.name, "Mado Kafe Restaurant")
    )) }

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
                Text("Seçili kategoriye ait fiş kaydı bulunmamaktadır.", color = Color.Gray, fontSize = 14.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredReceipts) { receipt ->
                    ReceiptCard(receipt = receipt)
                }
            }
        }
    }

    // 3. OCR TARAMA DİALOGU
    if (showScanDialog) {
        ReceiptScanDialog(
            category = selectedCategory,
            uploadedBy = user.name,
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
                Text("Excel Raporu Hazır", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Black)
            },
            text = {
                Text(
                    text = "AstraG Şantiye Grubu '${catName}' tablosu (${filteredReceipts.size} kayıt) başarıyla dışa aktarıldı ve cihazınıza indirildi.",
                    fontSize = 13.sp,
                    color = Color.DarkGray
                )
            },
            confirmButton = {
                Button(onClick = { showExcelDialog = false }) {
                    Text("Tamam")
                }
            },
            containerColor = Color.White
        )
    }
}