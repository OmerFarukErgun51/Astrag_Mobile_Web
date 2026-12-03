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
import com.astrag.mobile.web.domain.*
import com.astrag.mobile.web.domain.model.Employee
import com.astrag.mobile.web.presentation.workers.*

@Composable
fun rememberReceiptsViewModel(user: User, receipts: List<Receipt>, crew: List<Employee>): ReceiptsViewModel {
    val viewModel = remember(user) { ReceiptsViewModel(user) }
    LaunchedEffect(receipts, crew) {
        viewModel.updateReceipts(receipts, crew)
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
    onBulkDeleteReceipts: (List<Receipt>) -> Unit = {},
    year: Int = 0,
    month: Int = 0,
    onMonthChange: (Int, Int) -> Unit = { _, _ -> },
    receiptErrors: Map<String, String> = emptyMap(),
    // "Genel" dışa aktarma yalnız o an yüklü (tek ay) fişlerle sınırlı kalmasın diye — tüm
    // ayları tek seferlik tarayıp getirir (bkz. ReceiptsRepository.fetchAllReceiptsAllTime).
    onFetchAllReceipts: (onResult: (List<Receipt>) -> Unit) -> Unit = { it(emptyList()) }
) {
    val crew = rememberWorkerRecords(user)
    val viewModel = rememberReceiptsViewModel(user, receipts, crew.employees)
    var chooseWorker by remember(user.email, user.workspaceId) { mutableStateOf(false) }
    var workerId by remember(user.email, user.workspaceId) { mutableStateOf<String?>(null) }
    val state by viewModel.uiState.collectAsState()
    var errorDetailFor by remember { mutableStateOf<String?>(null) }
    // "Odenenler" listesindeki kart-uzeri sil butonu ve toplu sil butonu icin onay diyaloglari.
    var receiptPendingDelete by remember { mutableStateOf<Receipt?>(null) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }

    // Dışa aktarma + ÖDEME yalnızca yönetici, İK ve mühendise açık; işçi ve formende yok
    val canExport = user.role == "manager" || user.role == "hr" || user.role == "engineer"
    val canPay = user.role in setOf("boss", "manager") || user.isAdmin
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
            onScanClick = { workerId = null; viewModel.setShowScanDialog(true) }
        )
        if (user.role in setOf("foreman", "engineer", "hr")) {
            OutlinedButton(onClick = { chooseWorker = true }, modifier = Modifier.fillMaxWidth()) { Text("İşçi Fişi Ekle") }
            crew.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }

        // 1b. AY SEÇİCİ — herkese açık. Fiş listesi Firestore'dan tek seferde tek ayın verisini
        // çeker (bkz. App.kt observeReceiptsForMonth); bir fişin "date" alanı o an görüntülenen
        // aydan farklıysa (ör. geçmiş tarihli bir fiş) o kişi ay değiştiremezse KENDİ fişini bile
        // hiç göremez. Önceden yalnız canExport rollerine (yönetici/İK/mühendis) gösteriliyordu —
        // işçi/formen kendi geçmiş tarihli fişlerine asla ulaşamıyordu.
        if (year > 0 && month in 1..12) {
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

            OutlinedButton(onClick = viewModel::showAllReceipts, modifier = Modifier.fillMaxWidth()) {
                Text(Localization.t(if (state.showAll) "Tüm Fişler Gösteriliyor" else "Tüm Fişleri Göster", lang))
            }

            // Ödeme yetkisi olanlar için Ödenmemiş / Ödenenler geçişi
            if (canPay) {
                PaidFilterToggle(showPaid = state.showPaid, lang = lang, onChange = { viewModel.setShowPaid(it) })
            }

            // "Ödenenler" listesinde, 1000+ fişi tek tek silmek yerine toplu silme butonu.
            if (canPay && !state.showAll && state.showPaid && state.filteredReceipts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showBulkDeleteConfirm = true },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFD32F2F))
                ) {
                    Text("${Localization.t("Tümünü Sil", lang)} (${state.filteredReceipts.size})", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            if (state.filteredReceipts.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (state.showAll) Localization.t("Bu ay için fiş bulunamadı.", lang)
                        else if (state.showPaid) Localization.t("Bu kategoride ödenmiş fiş yok.", lang)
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
                            onTapError = { errorDetailFor = receiptErrors[receipt.id] },
                            onDelete = if (receipt.paid && canPay) { { receiptPendingDelete = receipt } } else null
                        )
                    }
                }
            }
        }
    }

    if (chooseWorker) CrewEmployeePicker("Fiş için işçi seçin", crew, { workerId = it.id; chooseWorker = false; viewModel.setShowScanDialog(true) }, { chooseWorker = false })

    // 3. OCR TARAMA DİALOGU
    if (state.showScanDialog) {
        val employee = crew.employees.firstOrNull { it.id == workerId }
        ReceiptScanDialog(
            category = state.selectedCategory,
            uploadedBy = "${user.name} ${user.surname}".trim(),
            uploaderEmail = user.email,
            uploaderRole = user.role,
            lang = lang,
            employeeName = if (workerId != null) employee?.fullName ?: "İşçi" else null,
            validationError = if (workerId != null && (employee == null || !canRecordForEmployee(user, employee))) "İşçi ataması değişti veya kayıt arşivlendi. Ekibinizi kontrol edin." else null,
            onDismiss = { viewModel.setShowScanDialog(false) },
            onSave = { newReceipt ->
                if (workerId == null) onAddReceipt(newReceipt)
                else if (employee != null && canRecordForEmployee(user, employee)) onAddReceipt(newReceipt.copy(employeeId = employee.id, employeeName = employee.fullName))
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
            canEdit = canEditCrewReceipt(user, receipt, crew.employees),
            canDelete = canPay || canEditCrewReceipt(user, receipt, crew.employees),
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

    // 4b. TEK FİŞ SİLME ONAYI (kart üzerindeki "Sil" ikonuna basınca — "Ödenenler" listesi)
    receiptPendingDelete?.let { receipt ->
        AlertDialog(
            onDismissRequest = { receiptPendingDelete = null },
            title = { Text(Localization.t("Fişi Sil", lang), fontWeight = FontWeight.Bold) },
            text = { Text(Localization.t("Bu fiş kalıcı olarak silinecek (fotoğrafı dahil). Emin misiniz?", lang)) },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteReceipt(receipt)
                    receiptPendingDelete = null
                }) { Text(Localization.t("Sil", lang), color = Color(0xFFD32F2F), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { receiptPendingDelete = null }) { Text(Localization.t("İptal", lang)) }
            }
        )
    }

    // 4c. TOPLU SİLME ONAYI ("Ödenenler" listesindeki "Tümünü Sil" butonu)
    if (showBulkDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showBulkDeleteConfirm = false },
            title = { Text(Localization.t("Tümünü Sil", lang), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "${Localization.t("Listedeki", lang)} ${state.filteredReceipts.size} ${Localization.t("fiş kalıcı olarak silinecek (fotoğrafları dahil). Emin misiniz?", lang)}"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onBulkDeleteReceipts(state.filteredReceipts)
                    showBulkDeleteConfirm = false
                }) { Text(Localization.t("Tümünü Sil", lang), color = Color(0xFFD32F2F), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDeleteConfirm = false } ) { Text(Localization.t("İptal", lang)) }
            }
        )
    }

    // Dışa aktarma verisi: Genel ise tüm kategoriler, değilse seçili kategori (arama filtresiz).
    // YALNIZ ödenmemiş fişler aktarılır (ödenenler zaten muhasebe izi olarak ayrı). ID artan.
    val exportData = (if (state.exportGeneral) receipts else receipts.filter { it.category == state.selectedCategory })
        .filter { !it.paid }
        .sortedBy { it.id }
    val exportLbl = if (state.exportGeneral) "Genel" else receiptCategoryExportLabel(state.selectedCategory)

    // 5. DIŞA AKTARMA: kapsam (kategori/genel) + biçim (Excel / PDF) seçilir seçilmez doğrudan
    // indirilir — ayrı bir "İndir"i onayla" ara ekranı YOK (tek eylem kaldığı için gereksiz bir
    // ekstra tıklamaydı, bkz. exporter.download artık indirdikten hemen sonra "... ile aç"
    // seçicisini kendisi açıyor).
    // "Genel" seçiliyse yalnız o an yüklü ay değil, TÜM aylar taranıp getirilir (bkz.
    // onFetchAllReceipts) — aksi halde "Genel" adı yanıltıcı olurdu (yalnız görüntülenen ayı verir).
    fun downloadReceipts(fmt: String) {
        if (state.exportGeneral) {
            onFetchAllReceipts { all ->
                exporter.download(all.filter { !it.paid }.sortedBy { it.id }, exportLbl, fmt)
            }
        } else {
            exporter.download(exportData, exportLbl, fmt)
        }
    }

    if (state.showExportDialog) {
        ReceiptExportDialog(
            lang = lang,
            categoryName = receiptCategoryName(state.selectedCategory),
            general = state.exportGeneral,
            onGeneralChange = { viewModel.setExportGeneral(it) },
            onExcel = { viewModel.setShowExportDialog(false); downloadReceipts("excel") },
            onPdf = { viewModel.setShowExportDialog(false); downloadReceipts("pdf") },
            onDismiss = { viewModel.setShowExportDialog(false) }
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
