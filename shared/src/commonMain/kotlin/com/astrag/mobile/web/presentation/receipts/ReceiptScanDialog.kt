package com.astrag.mobile.web.presentation.receipts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.Receipt
import com.astrag.mobile.web.presentation.navigation.Localization
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ReceiptScanDialog(
    category: String, // "fuel" veya "meal"
    uploadedBy: String,
    lang: String,
    onDismiss: () -> Unit,
    onSave: (Receipt) -> Unit
) {
    var scanStep by remember { mutableStateOf(1) } // 1: Kamera Giriş, 2: Tarama/OCR, 3: Sonuç Göster
    val coroutineScope = rememberCoroutineScope()

    // OCR Taramasından elde edilen sahte veri simülasyonu
    val parsedVendor = if (category == "fuel") "Shell Petrol A.Ş." else "Köfteci Yusuf Izgara"
    val parsedAmount = if (category == "fuel") 1850.00 else 640.00
    val parsedDate = "2026-07-30"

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
                        // Kamera Açma Ekranı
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
                                coroutineScope.launch {
                                    delay(2000) // 2 saniye sahte OCR tarama süresi
                                    scanStep = 3
                                }
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(Localization.t("Fotoğraf Çek ve Tara", lang))
                        }
                    }
                    2 -> {
                        // Tarama/OCR Yapay Zeka Animasyonu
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
                        // Tarama Sonuçlarının Doğrulanması (Klavyesiz)
                        Text(
                            text = if (lang == "en") "OCR Completed! Please check details:" else "OCR Başarıyla Tamamlandı! Lütfen bilgileri kontrol edin:",
                            fontSize = 12.sp,
                            color = Color.Gray,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFF5F5F5), RoundedCornerShape(8.dp))
                                .padding(16.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(Localization.t("İşletme / Bayi:", lang), fontSize = 12.sp, color = Color.Gray)
                                    Text(parsedVendor, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(Localization.t("Fiş Tarihi:", lang), fontSize = 12.sp, color = Color.Gray)
                                    Text(parsedDate, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(Localization.t("Miktar (KDV Dahil):", lang), fontSize = 12.sp, color = Color.Gray)
                                    Text("$parsedAmount TL", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF2E7D32))
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(Localization.t("Yükleyen:", lang), fontSize = 12.sp, color = Color.Gray)
                                    Text(uploadedBy, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.Black)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (scanStep == 3) {
                Button(
                    onClick = {
                        onSave(
                            Receipt(
                                id = "rc_${(1000..9999).random()}",
                                category = category,
                                date = parsedDate,
                                amount = parsedAmount,
                                uploadedBy = uploadedBy,
                                vendor = parsedVendor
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