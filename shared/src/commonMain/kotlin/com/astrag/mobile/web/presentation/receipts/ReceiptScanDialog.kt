package com.astrag.mobile.web.presentation.receipts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.Receipt
import com.astrag.mobile.web.presentation.dashboard.components.currentDate
import com.astrag.mobile.web.presentation.navigation.Localization

@Composable
fun ReceiptScanDialog(
    category: String, // "fuel" veya "meal"
    uploadedBy: String,
    uploaderEmail: String = "",
    uploaderRole: String = "",
    lang: String,
    onDismiss: () -> Unit,
    onSave: (Receipt) -> Unit
) {
    // 2: Kamera/OCR çalışıyor, 3: Elle giriş/düzeltme, 4: Okunamadı uyarısı
    var scanStep by remember { mutableStateOf(2) }

    // Cihazın bugünü: varsayılan tarih + makul yıl penceresi (2026'ya yakınlık) için
    val today = remember { currentDate() }
    val currentYr = today.first

    var vendor by remember { mutableStateOf("") }
    // Tarih artık ELLE YAZILMAZ; dokunmatik takvimden seçilir. Varsayılan: bugün.
    var date by remember { mutableStateOf(tripleToDdmmyyyy(today)) }
    var amount by remember { mutableStateOf("") }
    var photoPath by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }

    // Platforma özel gerçek kamera + ML Kit OCR tarayıcısı
    val startScan = rememberReceiptScanner { result ->
        if (result == null) {
            // Fotoğraf işlenemedi / okunamadı → uyarı ekranı
            photoPath = ""
            scanStep = 4
        } else {
            vendor = result.vendor ?: ""
            // Makul tarih okunduysa kullan; okunamadıysa varsayılan (bugün) kalır, takvimden değiştirilir.
            date = result.date ?: date
            amount = result.amount?.let { formatAmount(it) } ?: ""
            photoPath = result.imagePath ?: ""
            
            // Fiş okundu, her durumda önce kontrol ekranını göster (otomatik direkt kayıt engellendi)
            scanStep = 5
        }
    }

    // Dialog açılır açılmaz doğrudan kamerayı aç (ara "fotoğraf çek" ekranı yok)
    LaunchedEffect(Unit) { startScan() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Localization.t("${receiptCategoryName(category)} Fişi Tara (OCR)", lang),
                    fontSize = 18.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = Color.Black,
                    modifier = Modifier.weight(1f)
                )
                if (scanStep == 5) {
                    IconButton(onClick = { scanStep = 3 }) {
                        Text("✕", fontSize = 20.sp, color = Color.Gray, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                when (scanStep) {
                    2 -> {
                        CircularProgressIndicator(color = Color(0xFF1E88E5))
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = if (lang == "en") "Processing image, performing OCR..." else "Görüntü işleniyor, OCR okuması yapılıyor...",
                            fontSize = 13.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            color = Color(0xFF1E88E5),
                            textAlign = TextAlign.Center
                        )
                    }
                    3 -> {
                        // Elle giriş / düzeltme
                        Text(
                            text = if (lang == "en") "Enter the receipt details:" else "Fiş bilgilerini girin:",
                            fontSize = 12.sp,
                            color = Color.Gray,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                        OutlinedTextField(
                            value = vendor,
                            onValueChange = { vendor = it },
                            label = { Text(Localization.t("İşletme / Bayi", lang)) },
                            singleLine = true,
                            colors = receiptFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        // TARİH: elle yazılmaz — dokununca takvim açılır (yıl/ay gezinme + güne dokun)
                        Text(
                            text = Localization.t("Fiş Tarihi", lang),
                            fontSize = 11.sp,
                            color = Color.Gray,
                            modifier = Modifier.padding(bottom = 4.dp).align(Alignment.Start)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, Color(0xFFBDBDBD), RoundedCornerShape(4.dp))
                                .background(Color.White, RoundedCornerShape(4.dp))
                                .clickable { showDatePicker = true }
                                .padding(horizontal = 14.dp, vertical = 16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = date.ifBlank { "gg.AA.yyyy" },
                                    fontSize = 15.sp,
                                    color = if (date.isBlank()) Color.Gray else Color.Black
                                )
                                Text("📅", fontSize = 18.sp)
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (lang == "en") "Tap to pick the date from the calendar."
                                else "Tarihi takvimden seçmek için dokun.",
                            fontSize = 11.sp,
                            color = Color.Gray
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = amount,
                            onValueChange = { amount = it },
                            label = { Text(Localization.t("Tutar (TL)", lang)) },
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            colors = receiptFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    4 -> {
                        // Okunamadı / eksik okundu uyarısı — elle gir ya da tekrar çek
                        Text(
                            text = if (lang == "en")
                                "The receipt could not be read fully. Enter the details manually, or retake the photo in better light."
                            else
                                "Fiş tam okunamadı. Bilgileri elle girebilir ya da daha iyi ışıkta fotoğrafı yeniden çekebilirsiniz.",
                            fontSize = 13.sp,
                            color = Color(0xFFD32F2F),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Button(
                            onClick = { scanStep = 3 },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E88E5))
                        ) {
                            Text(Localization.t("Elle Gir", lang), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                scanStep = 2
                                startScan()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                        ) {
                            Text(Localization.t("Fotoğrafı Tekrar Çek", lang), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        }
                    }
                    5 -> {
                        // Fiş kontrol uyarısı
                        Text(
                            text = if (lang == "en")
                                "Please check the receipt details! Make sure the details are correct."
                            else
                                "Lütfen fiş bilgilerini kontrol edin, bilgileri doğru girdiniz mi?",
                            fontSize = 15.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                            color = Color(0xFF10222F),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            // scanStep 5 (OCR kontrol ekranı) daha önce hiçbir buton göstermiyordu — kullanıcı
            // ne kaydedebiliyor ne vazgeçebiliyordu (yalnız başlıktaki küçük ✕ ile düzenlemeye
            // dönebiliyordu). Artık 3 (elle giriş) ile aynı Kaydet eylemini burada da sunuyor.
            if (scanStep == 3 || scanStep == 5) {
                // Tutar geçerli sayı VE tarih makul (gg.AA.yyyy) olmadan kaydettirilmez.
                val normalizedDate = normalizeReceiptDate(date, currentYr)
                val amountValid = amount.replace(',', '.').toDoubleOrNull() != null
                Button(
                    enabled = amountValid && normalizedDate != null,
                    onClick = {
                        onSave(
                            Receipt(
                                id = "", // gerçek benzersiz ID App.onAddReceipt'te atanır
                                category = category,
                                date = normalizedDate ?: date, // buton yalnız geçerliyken aktif
                                amount = amount.replace(',', '.').toDoubleOrNull() ?: 0.0,
                                uploadedBy = uploadedBy,
                                uploaderEmail = uploaderEmail,
                                uploaderRole = uploaderRole,
                                vendor = vendor.ifBlank { "-" },
                                photoPath = photoPath
                            )
                        )
                    }
                ) {
                    Text(Localization.t("Kaydet", lang))
                }
            }
        },
        dismissButton = {
            if (scanStep == 5) {
                // Kaydetmeden önce bilgileri düzenlemek isteyen kullanıcı için elle giriş ekranına döner.
                TextButton(onClick = { scanStep = 3 }) {
                    Text(Localization.t("Düzenle", lang), color = Color.Red)
                }
            } else if (scanStep != 2) {
                TextButton(onClick = onDismiss) {
                    Text(Localization.t("Vazgeç", lang), color = Color.Red)
                }
            }
        },
        containerColor = Color.White
    )

    // Dokunmatik takvim (fiş tarihi) — yıl [currentYr-1..currentYr+1] aralığında
    if (showDatePicker) {
        ReceiptDatePickerDialog(
            lang = lang,
            initial = ddmmyyyyToTriple(date) ?: today,
            minYear = currentYr - 1,
            maxYear = currentYr + 1,
            onPick = { picked -> date = tripleToDdmmyyyy(picked); showDatePicker = false },
            onDismiss = { showDatePicker = false }
        )
    }
}

/** Triple(yıl, ay, gün) -> "gg.AA.yyyy" */
private fun tripleToDdmmyyyy(t: Triple<Int, Int, Int>): String {
    val dd = t.third.toString().padStart(2, '0')
    val mm = t.second.toString().padStart(2, '0')
    return "$dd.$mm.${t.first}"
}

/** "gg.AA.yyyy" -> Triple(yıl, ay, gün); ayrıştırılamazsa null. */
private fun ddmmyyyyToTriple(s: String): Triple<Int, Int, Int>? {
    val p = s.split(".")
    if (p.size != 3) return null
    val d = p[0].toIntOrNull() ?: return null
    val m = p[1].toIntOrNull() ?: return null
    val y = p[2].toIntOrNull() ?: return null
    return Triple(y, m, d)
}

/** 1850.0 -> "1850.00" düzenlenebilir metin alanı için sade gösterim */
private fun formatAmount(value: Double): String {
    val rounded = (value * 100).toLong()
    val whole = rounded / 100
    val cents = (rounded % 100).let { if (it < 10) "0$it" else "$it" }
    return "$whole.$cents"
}
