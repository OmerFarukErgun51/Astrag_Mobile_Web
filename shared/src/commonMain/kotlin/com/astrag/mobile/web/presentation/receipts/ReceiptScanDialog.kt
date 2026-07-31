package com.astrag.mobile.web.presentation.receipts

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
    // 1: Kamera giriş, 2: OCR çalışıyor, 3: Sonucu doğrula/düzelt
    var scanStep by remember { mutableStateOf(1) }
    var errorMsg by remember { mutableStateOf("") }

    // OCR'dan gelen ve kullanıcının düzeltebileceği alanlar
    var vendor by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var photoPath by remember { mutableStateOf("") }

    // Platforma özel gerçek kamera + ML Kit OCR tarayıcısı
    val startScan = rememberReceiptScanner { result ->
        if (result != null) {
            vendor = result.vendor ?: ""
            date = result.date ?: ""
            amount = result.amount?.let { formatAmount(it) } ?: ""
            photoPath = result.imagePath ?: ""
            errorMsg = ""
            scanStep = 3
        } else {
            // İptal veya OCR başarısız → giriş adımına dön
            scanStep = 1
            errorMsg = if (lang == "en")
                "Photo could not be read. Please try again in good light."
            else
                "Fotoğraf okunamadı. Lütfen iyi ışıkta tekrar deneyin."
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (category == "fuel") Localization.t("Yakıt Fişi Tara (OCR)", lang) else Localization.t("Yemek Fişi Tara (OCR)", lang),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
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
                        // Kamera açma ekranı
                        Text(
                            text = Localization.t("Fişinizi düz bir zemine koyup kamerayı yaklaştırın. Sistem fişi otomatik analiz edecektir.", lang),
                            fontSize = 13.sp,
                            color = Color.DarkGray,
                            textAlign = TextAlign.Center
                        )
                        if (errorMsg.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(errorMsg, fontSize = 12.sp, color = Color.Red, textAlign = TextAlign.Center)
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                        Button(
                            onClick = {
                                errorMsg = ""
                                scanStep = 2
                                startScan() // Gerçek kamerayı açar
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(Localization.t("Fotoğraf Çek ve Tara", lang))
                        }
                    }
                    2 -> {
                        // OCR işleniyor
                        CircularProgressIndicator(color = Color(0xFF1E88E5))
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = if (lang == "en") "Processing image, performing OCR..." else "Görüntü işleniyor, OCR okuması yapılıyor...",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1E88E5),
                            textAlign = TextAlign.Center
                        )
                    }
                    3 -> {
                        // Sonuçları doğrula / düzelt
                        Text(
                            text = if (lang == "en") "OCR completed. Please check and correct if needed:" else "OCR tamamlandı. Lütfen bilgileri kontrol edin ve gerekirse düzeltin:",
                            fontSize = 12.sp,
                            color = Color.Gray,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )

                        OutlinedTextField(
                            value = vendor,
                            onValueChange = { vendor = it },
                            label = { Text(Localization.t("İşletme / Bayi", lang)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = date,
                            onValueChange = { date = it },
                            label = { Text(Localization.t("Fiş Tarihi (yyyy-AA-gg)", lang)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = amount,
                            onValueChange = { amount = it },
                            label = { Text(Localization.t("Tutar (TL)", lang)) },
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(Localization.t("Yükleyen:", lang), fontSize = 12.sp, color = Color.Gray)
                            Text(uploadedBy, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.Black)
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
                                id = "rc_${(1000..9999).random()}",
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
