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
fun rememberReceiptsViewModel(user: User, receipts: List<Receipt>): ReceiptsViewModel {
    val viewModel = remember(user) { ReceiptsViewModel(user) }
    LaunchedEffect(receipts) {
        viewModel.updateReceipts(receipts)
    }
    return viewModel
}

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
    onMonthChange: (Int, Int) -> Unit = { _, _ -> },
    receiptErrors: Map<String, String> = emptyMap()
) {
    val viewModel = rememberReceiptsViewModel(user, receipts)
    val state by viewModel.uiState.collectAsState()
    var errorDetailFor by remember { mutableStateOf<String?>(null) }

    // Dışa aktarma + ÖDEME yalnızca yönetici, İK ve mühendise açık; işçi ve formende yok
    val canExport = user.role == "manager" || user.role == "hr" || user.role == "engineer"
    val canPay = canExport
    // Yönetici fiş YÜKLEYEMEZ (yalnız görür, dışa aktarır, öder). Diğer roller yükleyebilir.
    val canUpload = user.role != "manager"
    // Grafik/analiz fişler ekranında yöneticiye GÖSTERİLMEZ (kendi dashboard'unda tüm şantiyeler için görecek).
    val canSeeChart = canExport && user.role != "manager"

    // Platforma özel dışa aktarıcı (Aç = görüntüle, İndir = konum seç)
    val exporter = rememberReceiptExporter { _, message -> if (message.isNotBlank()) viewModel.setExportMessage(message) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {

        // 1. ÜST PANEL
        ReceiptsHeader(
            selectedCategory = state.selectedCategory,
            lang = lang,
            canExport = canExport,
            canUpload = canUpload,
            chartView = state.showChart,
            onCategorySelected = { viewModel.selectCategory(it) },
            onExcelClick = { viewModel.setExportGeneral(false); viewModel.setShowExportDialog(true) },
            onScanClick = { viewModel.setShowScanDialog(true) }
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
            ReceiptsViewToggle(chartView = state.showChart, lang = lang, onChange = { viewModel.setShowChart(it) })
        }

        if (state.showChart && canSeeChart) {
            // 3a. GRAFİK GÖRÜNÜMÜ — harcama analizi (tüm kategoriler + ay seçici)
            ExpenseAnalyticsView(
                receipts = receipts,
                lang = lang,
                modifier = Modifier.weight(1f)
            )
        } else {
            // 3b. ARAMA + FİŞ LİSTESİ
            ReceiptsSearchBar(query = state.searchQuery, onQueryChange = { viewModel.updateSearchQuery(it) }, lang = lang)

            // Ödeme yetkisi olanlar için Ödenmemiş / Ödenenler geçişi
            if (canPay) {
                PaidFilterToggle(showPaid = state.showPaid, lang = lang, onChange = { viewModel.setShowPaid(it) })
            }

            if (state.filteredReceipts.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (state.showPaid) Localization.t("Bu kategoride ödenmiş fiş yok.", lang)
                        else Localization.t("Seçili kategoriye ait fiş kaydı bulunmamaktadır.", lang),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(state.filteredReceipts, key = { it.id }) { receipt ->
                        ReceiptCard(
                            receipt = receipt,
                            lang = lang,
                            onClick = { viewModel.setSelectedReceipt(receipt) },
                            errorMessage = receiptErrors[receipt.id],
                            onTapError = { errorDetailFor = receiptErrors[receipt.id] }
                        )
                    }
                }
            }
        }
    }

    // 3. OCR TARAMA DİALOGU
    if (state.showScanDialog) {
        ReceiptScanDialog(
            category = state.selectedCategory,
            uploadedBy = "${user.name} ${user.surname}".trim(),
            uploaderEmail = user.email,
            uploaderRole = user.role,
            lang = lang,
            onDismiss = { viewModel.setShowScanDialog(false) },
            onSave = { newReceipt ->
                onAddReceipt(newReceipt)
                viewModel.setShowScanDialog(false)
            }
        )
    }

    // 4. FİŞ DETAY / FOTOĞRAF DİALOGU (karta basınca)
    state.selectedReceipt?.let { receipt ->
        ReceiptDetailDialog(
            receipt = receipt,
            lang = lang,
            canPay = canPay && !receipt.paid,
            onUpdate = { updated ->
                onUpdateReceipt(updated)
                viewModel.setSelectedReceipt(null)
            },
            onDelete = {
                onDeleteReceipt(receipt)
                viewModel.setSelectedReceipt(null)
            },
            onPay = {
                onPayReceipt(receipt)
                viewModel.setSelectedReceipt(null)
            },
            onDismiss = { viewModel.setSelectedReceipt(null) }
        )
    }

    // Dışa aktarma verisi: Genel ise tüm kategoriler, değilse seçili kategori (arama filtresiz).
    // YALNIZ ödenmemiş fişler aktarılır (ödenenler zaten muhasebe izi olarak ayrı). ID artan.
    val exportData = (if (state.exportGeneral) receipts else receipts.filter { it.category == state.selectedCategory })
        .filter { !it.paid }
        .sortedBy { it.id }
    val exportLbl = if (state.exportGeneral) "Genel" else receiptCategoryExportLabel(state.selectedCategory)

    // 5a. DIŞA AKTARMA: kapsam (kategori/genel) + biçim (Excel / PDF)
    if (state.showExportDialog) {
        ReceiptExportDialog(
            lang = lang,
            categoryName = receiptCategoryName(state.selectedCategory),
            general = state.exportGeneral,
            onGeneralChange = { viewModel.setExportGeneral(it) },
            onExcel = { viewModel.setShowExportDialog(false); viewModel.setExportFormat("excel") },
            onPdf = { viewModel.setShowExportDialog(false); viewModel.setExportFormat("pdf") },
            onDismiss = { viewModel.setShowExportDialog(false) }
        )
    }

    // 5b. AÇ (görüntüle, klon yok) / İNDİR (klonlu)
    state.exportFormat?.let { fmt ->
        ReceiptExportActionDialog(
            format = fmt,
            lang = lang,
            onOpen = { exporter.open(exportData, exportLbl, fmt); viewModel.setExportFormat(null) },
            onDownload = { exporter.download(exportData, exportLbl, fmt); viewModel.setExportFormat(null) },
            onDismiss = { viewModel.setExportFormat(null) }
        )
    }

    // 6. DIŞA AKTARMA SONUCU BİLDİRİMİ
    state.exportMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { viewModel.setExportMessage(null) },
            title = {
                Text(Localization.t("Dışa Aktar", lang), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Black)
            },
            text = { Text(msg, fontSize = 13.sp, color = Color(0xFF555555)) },
            confirmButton = {
                Button(onClick = { viewModel.setExportMessage(null) }) {
                    Text(Localization.t("Tamam", lang))
                }
            },
            containerColor = Color.White
        )
    }

    // 7. SENKRON HATASI DETAYI (rozete dokununca)
    errorDetailFor?.let { msg ->
        AlertDialog(
            onDismissRequest = { errorDetailFor = null },
            title = { Text(Localization.t("Senkron Hatası", lang), fontWeight = FontWeight.Bold) },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { errorDetailFor = null }) { Text(Localization.t("Tamam", lang)) }
            }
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
