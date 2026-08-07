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
fun ReceiptsScreen(
    user: User,
    lang: String,
    receipts: List<Receipt>,
    onAddReceipt: (Receipt) -> Unit,
    onUpdateReceipt: (Receipt) -> Unit,
    onDeleteReceipt: (Receipt) -> Unit,
    onPayReceipt: (Receipt) -> Unit = {},
    year: Int = 0,
    month: Int = 0,
    onMonthChange: (Int, Int) -> Unit = { _, _ -> }
) {
    var selectedCategory by remember { mutableStateOf("fuel") } // "fuel" veya "meal"
    var showChart by remember { mutableStateOf(false) } // Liste / Grafik görünümü
    var showPaid by remember { mutableStateOf(false) } // Ödenmemiş (varsayılan) / Ödenenler
    var showScanDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var exportFormat by remember { mutableStateOf<String?>(null) } // seçilen biçim → Aç/İndir adımı
    var exportGeneral by remember { mutableStateOf(false) } // Genel (tüm kategoriler) mı?
    var selectedReceipt by remember { mutableStateOf<Receipt?>(null) } // Karta basınca detay/foto
    var exportMessage by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") } // İsim veya ID ile arama

    // Dışa aktarma + ÖDEME yalnızca yönetici, İK ve mühendise açık; işçi ve formende yok
    val canExport = user.role == "manager" || user.role == "hr" || user.role == "engineer"
    val canPay = canExport
    // Yönetici fiş YÜKLEYEMEZ (yalnız görür, dışa aktarır, öder). Diğer roller yükleyebilir.
    val canUpload = user.role != "manager"
    // Grafik/analiz fişler ekranında yöneticiye GÖSTERİLMEZ (kendi dashboard'unda tüm şantiyeler için görecek).
    val canSeeChart = canExport && user.role != "manager"
    // İşçi ve formen YALNIZ kendi yükledikleri fişleri görür; yetkili roller hepsini görür.
    val seesAllReceipts = canExport
    fun isOwnReceipt(r: Receipt): Boolean =
        if (r.uploaderEmail.isNotBlank()) r.uploaderEmail.equals(user.email, ignoreCase = true)
        else r.uploadedBy == user.name

    // Kategori + ödeme durumu + (yetki) sahiplik + arama (isim veya ID) filtresi
    val filteredReceipts = remember(receipts, selectedCategory, showPaid, seesAllReceipts, searchQuery, user.email, user.name) {
        receipts.filter { r ->
            r.category == selectedCategory && r.paid == showPaid &&
            (seesAllReceipts || isOwnReceipt(r)) && (
                searchQuery.isBlank() ||
                r.vendor.contains(searchQuery, ignoreCase = true) ||
                r.id.contains(searchQuery, ignoreCase = true)
            )
        }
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
            canUpload = canUpload,
            chartView = showChart,
            onCategorySelected = { selectedCategory = it },
            onExcelClick = { exportGeneral = false; showExportDialog = true },
            onScanClick = { showScanDialog = true }
        )

        // 1b. AY SEÇİCİ — yalnız yetkili roller (işçi/formen sadece foto yükler, ay seçmez)
        if (canExport && year > 0 && month in 1..12) {
            MonthSelector(
                year = year,
                month = month,
                lang = lang,
                onPrev = { val (y, m) = shiftMonth(year, month, -1); onMonthChange(y, m) },
                onNext = { val (y, m) = shiftMonth(year, month, 1); onMonthChange(y, m) }
            )
        }

        // 2. LİSTE / GRAFİK GEÇİŞİ — İK/mühendis (yönetici hariç). Yönetici grafiği kendi dashboard'unda görür.
        if (canSeeChart) {
            ReceiptsViewToggle(chartView = showChart, lang = lang, onChange = { showChart = it })
        }

        if (showChart && canSeeChart) {
            // 3a. GRAFİK GÖRÜNÜMÜ — harcama analizi (tüm kategoriler + ay seçici)
            ExpenseAnalyticsView(
                receipts = receipts,
                lang = lang,
                modifier = Modifier.weight(1f)
            )
        } else {
            // 3b. ARAMA + FİŞ LİSTESİ
            ReceiptsSearchBar(query = searchQuery, onQueryChange = { searchQuery = it }, lang = lang)

            // Ödeme yetkisi olanlar için Ödenmemiş / Ödenenler geçişi
            if (canPay) {
                PaidFilterToggle(showPaid = showPaid, lang = lang, onChange = { showPaid = it })
            }

            if (filteredReceipts.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (showPaid) Localization.t("Bu kategoride ödenmiş fiş yok.", lang)
                        else Localization.t("Seçili kategoriye ait fiş kaydı bulunmamaktadır.", lang),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredReceipts, key = { it.id }) { receipt ->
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
            uploaderEmail = user.email,
            lang = lang,
            onDismiss = { showScanDialog = false },
            onSave = { newReceipt ->
                onAddReceipt(newReceipt)
                showScanDialog = false
            }
        )
    }

    // 4. FİŞ DETAY / FOTOĞRAF DİALOGU (karta basınca)
    selectedReceipt?.let { receipt ->
        ReceiptDetailDialog(
            receipt = receipt,
            lang = lang,
            canPay = canPay && !receipt.paid,
            onUpdate = { updated ->
                onUpdateReceipt(updated)
                selectedReceipt = null
            },
            onDelete = {
                onDeleteReceipt(receipt)
                selectedReceipt = null
            },
            onPay = {
                onPayReceipt(receipt)
                selectedReceipt = null
            },
            onDismiss = { selectedReceipt = null }
        )
    }

    // Dışa aktarma verisi: Genel ise tüm kategoriler, değilse seçili kategori (arama filtresiz).
    // YALNIZ ödenmemiş fişler aktarılır (ödenenler zaten muhasebe izi olarak ayrı). ID artan.
    val exportData = (if (exportGeneral) receipts else receipts.filter { it.category == selectedCategory })
        .filter { !it.paid }
        .sortedBy { it.id }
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
            text = { Text(msg, fontSize = 13.sp, color = Color(0xFF555555)) },
            confirmButton = {
                Button(onClick = { exportMessage = null }) {
                    Text(Localization.t("Tamam", lang))
                }
            },
            containerColor = Color.White
        )
    }
}

/** Ay seçici: ‹ [Temmuz 2026] › — seçilen ayın fişleri yüklenip gösterilir. */
@Composable
private fun MonthSelector(year: Int, month: Int, lang: String, onPrev: () -> Unit, onNext: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Button(
            onClick = onPrev,
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF37474F)),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
        ) { Text("‹", fontSize = 18.sp, fontWeight = FontWeight.Bold) }

        Text(
            text = receiptMonthLabel(year, month, lang),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        Button(
            onClick = onNext,
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF37474F)),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
        ) { Text("›", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
    }
}

/** Ayı delta kadar kaydırır (yıl taşmasıyla). */
private fun shiftMonth(year: Int, month: Int, delta: Int): Pair<Int, Int> {
    var y = year
    var m = month + delta
    while (m < 1) { m += 12; y -= 1 }
    while (m > 12) { m -= 12; y += 1 }
    return y to m
}

/** Ödenmemiş / Ödenenler geçişi (yalnız ödeme yetkisi olan roller görür). */
@Composable
private fun PaidFilterToggle(showPaid: Boolean, lang: String, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = { onChange(false) },
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (!showPaid) MaterialTheme.colorScheme.primary else Color(0xFF37474F)
            )
        ) {
            Text(
                if (lang == "en") "Unpaid" else "Ödenmemiş",
                fontSize = 13.sp,
                fontWeight = if (!showPaid) FontWeight.Bold else FontWeight.Normal
            )
        }
        Button(
            onClick = { onChange(true) },
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (showPaid) Color(0xFF2E7D32) else Color(0xFF37474F)
            )
        ) {
            Text(
                if (lang == "en") "Paid" else "Ödenenler",
                fontSize = 13.sp,
                fontWeight = if (showPaid) FontWeight.Bold else FontWeight.Normal
            )
        }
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
