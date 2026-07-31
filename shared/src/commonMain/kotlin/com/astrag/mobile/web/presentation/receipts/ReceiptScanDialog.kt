package com.astrag.mobile.web.presentation.receipts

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
import com.astrag.mobile.web.presentation.navigation.Localization

@Composable
fun ReceiptScanDialog(
    category: String, // "fuel" veya "meal"
    uploadedBy: String,
    lang: String,
    onDismiss: () -> Unit,
    onSave: (Receipt) -> Unit
) {
    // 1: Kamera giriş, 2: OCR çalışıyor, 3: Elle giriş/düzeltme, 4: Okunamadı uyarısı
    var scanStep by remember { mutableStateOf(1) }

    var vendor by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var photoPath by remember { mutableStateOf("") }

    // Platforma özel gerçek kamera + ML Kit OCR tarayıcısı
    val startScan = rememberReceiptScanner { result ->
        if (result == null) {
            // Fotoğraf işlenemedi / okunamadı → uyarı ekranı
            photoPath = ""
            scanStep = 4
        } else {
            vendor = result.vendor ?: ""
            date = result.date ?: ""
            amount = result.amount?.let { formatAmount(it) } ?: ""
            photoPath = result.imagePath ?: ""
            if (result.date != null && result.amount != null) {
                // Tarih ve tutar başarıyla okundu → onay ekranı olmadan doğrudan kaydet
                onSave(
                    Receipt(
                        id = nextReceiptId(),
                        category = category,
                        date = result.date,
                        amount = result.amount,
                        uploadedBy = uploadedBy,
                        vendor = result.vendor?.ifBlank { "-" } ?: "-",
                        photoPath = result.imagePath ?: ""
                    )
                )
            } else {
                // Tarih/tutar tam okunamadı → elle tamamlama uyarısı
                scanStep = 4
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (category == "fuel") Localization.t("Yakıt Fişi Tara (OCR)", lang) else Localization.t("Yemek Fişi Tara (OCR)", lang),
                fontSize = 18.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                color = Color.Black,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                when (scanStep) {
                    1 -> {
                        Text(
                            text = Localization.t("Fişinizi düz bir zemine koyup kamerayı yaklaştırın. Sistem fişi otomatik analiz edecektir.", lang),
                            fontSize = 13.sp,
                            color = Color.DarkGray,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Button(
                            onClick = {
                                scanStep = 2
                                startScan()
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(Localization.t("Fotoğraf Çek ve Tara", lang))
                        }
                    }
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
                        OutlinedTextField(
                            value = date,
                            onValueChange = { date = it },
                            label = { Text(Localization.t("Fiş Tarihi (gg.AA.yyyy)", lang)) },
                            singleLine = true,
                            colors = receiptFieldColors(),
                            modifier = Modifier.fillMaxWidth()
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
                }
            }
        },
        confirmButton = {
            if (scanStep == 3) {
                Button(
                    enabled = amount.replace(',', '.').toDoubleOrNull() != null,
                    onClick = {
                        onSave(
                            Receipt(
                                id = nextReceiptId(),
                                category = category,
                                date = date.ifBlank { "-" },
                                amount = amount.replace(',', '.').toDoubleOrNull() ?: 0.0,
                                uploadedBy = uploadedBy,
                                vendor = vendor.ifBlank { "-" },
                                photoPath = photoPath
                            )
                        )
                    }
                ) {
                    Text(Localization.t("Kaydet ve Onayla", lang))
                }
            }
        },
        dismissButton = {
            if (scanStep != 2) {
                TextButton(onClick = onDismiss) {
                    Text(Localization.t("Vazgeç", lang), color = Color.Red)
                }
            }
        },
        containerColor = Color.White
    )
}

/** 1850.0 -> "1850.00" düzenlenebilir metin alanı için sade gösterim */
private fun formatAmount(value: Double): String {
    val rounded = (value * 100).toLong()
    val whole = rounded / 100
    val cents = (rounded % 100).let { if (it < 10) "0$it" else "$it" }
    return "$whole.$cents"
}
