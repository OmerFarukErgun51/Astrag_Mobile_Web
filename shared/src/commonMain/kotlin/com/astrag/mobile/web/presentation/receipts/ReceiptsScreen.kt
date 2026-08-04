package com.astrag.mobile.web.presentation.receipts

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
    // Örnek Fiş Kayıtları Veritabanı (bellek içi)
    var receiptsList by remember { mutableStateOf(mutableListOf<Receipt>()) }

    var selectedCategory by remember { mutableStateOf("fuel") } // "fuel" veya "meal"
    var showChart by remember { mutableStateOf(false) } // Liste / Grafik görünümü
    var showScanDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var exportFormat by remember { mutableStateOf<String?>(null) } // seçilen biçim → Aç/İndir adımı
    var exportGeneral by remember { mutableStateOf(false) } // Genel (tüm kategoriler) mı?
    var selectedReceipt by remember { mutableStateOf<Receipt?>(null) } // Karta basınca detay/foto
    var exportMessage by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") } // İsim veya ID ile arama

    // Dışa aktarma yalnızca yönetici, İK ve mühendise açık; işçi ve formende yok
    val canExport = user.role == "manager" || user.role == "hr" || user.role == "engineer"

    // Kategori + arama (isim veya ID) filtresi
    val filteredReceipts = receiptsList.filter { r ->
        r.category == selectedCategory && (
            searchQuery.isBlank() ||
            r.vendor.contains(searchQuery, ignoreCase = true) ||
            r.id.contains(searchQuery, ignoreCase = true)
        )
    }

    // Platforma özel dışa aktarıcı (Aç = görüntüle, İndir = konum seç)
    val exporter = rememberReceiptExporter { _, message -> if (message.isNotBlank()) exportMessage = message }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {

        // 1. ÜST PANEL
        ReceiptsHeader(
            selectedCategory = selectedCategory,
            lang = lang,
            canExport = canExport,
            chartView = showChart,
            onCategorySelected = { selectedCategory = it },
            onExcelClick = { exportGeneral = false; showExportDialog = true },
            onScanClick = { showScanDialog = true }
        )

        // 2. LİSTE / GRAFİK GEÇİŞİ
        ReceiptsViewToggle(chartView = showChart, lang = lang, onChange = { showChart = it })

        if (showChart) {
            // 3a. GRAFİK GÖRÜNÜMÜ — harcama analizi (tüm kategoriler + ay seçici)
            ExpenseAnalyticsView(
                receipts = receiptsList,
                lang = lang,
                modifier = Modifier.weight(1f)
            )
        } else {
            // 3b. ARAMA + FİŞ LİSTESİ
            ReceiptsSearchBar(query = searchQuery, onQueryChange = { searchQuery = it }, lang = lang)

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
                        ReceiptCard(
                            receipt = receipt,
                            lang = lang,
                            onClick = { selectedReceipt = receipt }
                        )
                    }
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
                receiptsList = (mutableListOf(newReceipt) + receiptsList).toMutableList()
                showScanDialog = false
            }
        )
    }

    // 4. FİŞ DETAY / FOTOĞRAF DİALOGU (karta basınca)
    selectedReceipt?.let { receipt ->
        ReceiptDetailDialog(
            receipt = receipt,
            lang = lang,
            onUpdate = { updated ->
                receiptsList = receiptsList.map { if (it.id == updated.id) updated else it }.toMutableList()
                selectedReceipt = null
            },
            onDelete = {
                receiptsList = receiptsList.filter { it.id != receipt.id }.toMutableList()
                selectedReceipt = null
            },
            onDismiss = { selectedReceipt = null }
        )
    }

    // Dışa aktarma verisi: Genel ise tüm kategoriler, değilse seçili kategori (arama filtresiz),
    // ilk yüklenen en üstte (ID artan).
    val exportData = if (exportGeneral) receiptsList.sortedBy { it.id }
        else receiptsList.filter { it.category == selectedCategory }.sortedBy { it.id }
    val exportLbl = if (exportGeneral) "Genel" else receiptCategoryExportLabel(selectedCategory)

    // 5a. DIŞA AKTARMA: kapsam (kategori/genel) + biçim (Excel / PDF)
    if (showExportDialog) {
        ReceiptExportDialog(
            lang = lang,
            categoryName = receiptCategoryName(selectedCategory),
            general = exportGeneral,
            onGeneralChange = { exportGeneral = it },
            onExcel = { showExportDialog = false; exportFormat = "excel" },
            onPdf = { showExportDialog = false; exportFormat = "pdf" },
            onDismiss = { showExportDialog = false }
        )
    }

    // 5b. AÇ (görüntüle, klon yok) / İNDİR (klonlu)
    exportFormat?.let { fmt ->
        ReceiptExportActionDialog(
            format = fmt,
            lang = lang,
            onOpen = { exporter.open(exportData, exportLbl, fmt); exportFormat = null },
            onDownload = { exporter.download(exportData, exportLbl, fmt); exportFormat = null },
            onDismiss = { exportFormat = null }
        )
    }

    // 6. DIŞA AKTARMA SONUCU BİLDİRİMİ
    exportMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { exportMessage = null },
            title = {
                Text(Localization.t("Dışa Aktar", lang), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Black)
            },
            text = { Text(msg, fontSize = 13.sp, color = Color.DarkGray) },
            confirmButton = {
                Button(onClick = { exportMessage = null }) {
                    Text(Localization.t("Tamam", lang))
                }
            },
            containerColor = Color.White
        )
    }
}

/** Fişler ekranında Liste / Grafik görünümü seçici. */
@Composable
private fun ReceiptsViewToggle(
    chartView: Boolean,
    lang: String,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = { onChange(false) },
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (!chartView) MaterialTheme.colorScheme.primary else Color(0xFF37474F)
            )
        ) {
            Text(
                if (lang == "en") "List" else "Liste",
                fontWeight = if (!chartView) FontWeight.Bold else FontWeight.Normal
            )
        }
        Button(
            onClick = { onChange(true) },
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (chartView) MaterialTheme.colorScheme.primary else Color(0xFF37474F)
            )
        ) {
            Text(
                if (lang == "en") "Chart" else "Grafik",
                fontWeight = if (chartView) FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}
