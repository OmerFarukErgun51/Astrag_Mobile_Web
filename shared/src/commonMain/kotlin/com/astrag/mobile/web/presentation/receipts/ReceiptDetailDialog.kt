package com.astrag.mobile.web.presentation.receipts

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.astrag.mobile.web.domain.model.Receipt
import com.astrag.mobile.web.presentation.components.ZoomableBitmapDialog
import com.astrag.mobile.web.presentation.dashboard.components.currentDate
import com.astrag.mobile.web.presentation.navigation.Localization

/**
 * Fiş kartına basınca açılır: fişin fotoğrafını gösterir; tarih/tutar/işletme elle
 * düzeltilebilir. Altta eşit genişlikte "Fişi Sil" ve "Kaydet" butonları yer alır.
 */
@Composable
fun ReceiptDetailDialog(
    receipt: Receipt,
    lang: String,
    canPay: Boolean = false,
    onUpdate: (Receipt) -> Unit,
    onDelete: () -> Unit,
    onPay: () -> Unit = {},
    onDismiss: () -> Unit,
    canEdit: Boolean = true,
    canDelete: Boolean = true
) {
    var showPayConfirm by remember { mutableStateOf(false) }
    if (showPayConfirm) {
        AlertDialog(
            onDismissRequest = { showPayConfirm = false },
            title = { Text(Localization.t("Fişi öde", lang), fontWeight = FontWeight.Bold, color = Color.Black) },
            text = {
                Text(
                    Localization.t("Bu fiş ödendi olarak işaretlenecek ve fotoğrafıyla birlikte 'Ödenenler'e taşınacak. Onaylıyor musun?", lang),
                    fontSize = 13.sp, color = Color(0xFF555555)
                )
            },
            confirmButton = {
                TextButton(onClick = { showPayConfirm = false; onPay() }) {
                    Text(Localization.t("Öde", lang), color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPayConfirm = false }) {
                    Text(Localization.t("İptal", lang), color = Color(0xFF555555))
                }
            },
            containerColor = Color.White
        )
    }
    var image by remember(receipt.photoPath) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(receipt.photoPath) {
        if (receipt.photoPath.isNotBlank()) {
            withContext(Dispatchers.Default) {
                val loaded = loadReceiptImage(receipt.photoPath)
                withContext(Dispatchers.Main) {
                    image = loaded
                }
            }
        }
    }

    var showFullScreenPhoto by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    val currentYr = remember { currentDate().first }

    var vendor by remember(receipt.id) { mutableStateOf(receipt.vendor) }
    var date by remember(receipt.id) { mutableStateOf(receipt.date) }
    var amount by remember(receipt.id) { mutableStateOf(receipt.amount.toString()) }

    val amountValid = amount.replace(',', '.').toDoubleOrNull() != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "${Localization.t("Fiş No", lang)}: ${receipt.id}",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Fiş fotoğrafı (dik)
                val img = image
                if (img != null) {
                    Image(
                        bitmap = img,
                        contentDescription = Localization.t("Fiş Fotoğrafı", lang),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .background(Color(0xFFEDEDED), RoundedCornerShape(8.dp))
                            .clickable { showFullScreenPhoto = true }
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                            .background(Color(0xFFEDEDED), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        val message = if (receipt.photoPath.isBlank()) "Bu fiş için fotoğraf bulunmuyor." else "Fotoğraf önizlemesi kullanılamıyor."
                        Text(Localization.t(message, lang), fontSize = 13.sp, color = Color.Gray)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Düzenlenebilir alanlar
                OutlinedTextField(
                    value = vendor,
                    enabled = canEdit,
                    onValueChange = { vendor = it },
                    label = { Text(Localization.t("İşletme / Bayi", lang)) },
                    singleLine = true,
                    colors = receiptFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                // TARİH: KÖK NEDEN — bu alan eskiden elle yazılan bir metin kutusuydu; "gg.AA.yyyy"
                // dışında bir şey yazılırsa (ör. boş bırakılıp "-" olarak kaydedilirse) fiş
                // receiptMonthFolder() tarafından "Bilinmeyen_..." klasörüne yazılıyor, uygulama
                // hiçbir zaman o klasörü sorgulamadığı için fiş Firestore'da kalıp uygulamada
                // hiç görünmez oluyordu. ReceiptScanDialog (yeni fiş ekleme) aynı sorunu zaten
                // dokunmatik takvime geçerek çözmüştü — burada da aynı çözüm uygulanıyor.
                Text(
                    text = Localization.t("Fiş Tarihi", lang),
                    fontSize = 11.sp,
                    color = Color.Gray,
                    modifier = Modifier.padding(bottom = 4.dp).align(Alignment.Start)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFEDEDED), RoundedCornerShape(4.dp))
                        .clickable(enabled = canEdit) { showDatePicker = true }
                        .padding(horizontal = 14.dp, vertical = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = date.ifBlank { "gg.AA.yyyy" }, fontSize = 15.sp, color = Color.Black)
                        Text("📅", fontSize = 18.sp)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = amount,
                    enabled = canEdit,
                    onValueChange = { amount = it },
                    label = { Text(Localization.t("Tutar (TL)", lang)) },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = receiptFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                if (receipt.employeeId.isNotBlank()) Text("İşçi: ${receipt.employeeName} · ${receipt.employeeId}", fontSize = 12.sp, color = Color.Black, modifier = Modifier.fillMaxWidth())
                Text(
                    text = "${Localization.t("Yükleyen", lang)}: ${receipt.uploadedBy}",
                    fontSize = 12.sp,
                    color = Color.Gray,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(16.dp))

                // ÖDEME: ödenmişse yeşil "Ödendi" rozeti; değilse yetkili için tam genişlik "Öde" butonu.
                if (receipt.paid) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF2E7D32).copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("✓ ${Localization.t("Ödendi", lang)}", color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                } else if (canPay) {
                    Button(
                        onClick = { showPayConfirm = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                    ) {
                        Text("💳 ${Localization.t("Öde", lang)}", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Eşit genişlikte yan yana: Fişi Sil | Kaydet
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onDelete,
                        enabled = canDelete,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F))
                    ) {
                        Text(Localization.t("Fişi Sil", lang), fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            onUpdate(
                                receipt.copy(
                                    vendor = vendor.ifBlank { "-" },
                                    date = date.ifBlank { "-" },
                                    amount = amount.replace(',', '.').toDoubleOrNull() ?: receipt.amount
                                )
                            )
                        },
                        enabled = canEdit && amountValid,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                    ) {
                        Text(Localization.t("Kaydet", lang), fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp, maxLines = 1)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(Localization.t("Kapat", lang), color = Color.Gray)
            }
        },
        containerColor = Color.White
    )

    val fullScreenImage = image
    if (showFullScreenPhoto && fullScreenImage != null) {
        ZoomableBitmapDialog(
            image = fullScreenImage,
            onDismiss = { showFullScreenPhoto = false }
        )
    }

    if (showDatePicker) {
        ReceiptDatePickerDialog(
            lang = lang,
            initial = ddmmyyyyToTriple(date) ?: currentDate(),
            minYear = currentYr - 1,
            maxYear = currentYr + 1,
            onPick = { picked -> date = tripleToDdmmyyyy(picked); showDatePicker = false },
            onDismiss = { showDatePicker = false }
        )
    }
}
