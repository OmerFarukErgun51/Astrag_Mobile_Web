package com.astrag.mobile.web.presentation.receipts

import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Beyaz zeminli fiş dialoglarında okunabilir (koyu yazılı) metin alanı renkleri.
 * Uygulamanın koyu teması varsayılan olarak beyaz yazı verdiğinden beyaz üstünde
 * beyaz yazı oluşuyordu; bu renkler onu düzeltir.
 */
@Composable
fun receiptFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.Black,
    unfocusedTextColor = Color.Black,
    focusedContainerColor = Color.White,
    unfocusedContainerColor = Color.White,
    focusedBorderColor = Color(0xFF1E88E5),
    unfocusedBorderColor = Color(0xFFBDBDBD),
    focusedLabelColor = Color(0xFF1E88E5),
    unfocusedLabelColor = Color.Gray,
    cursorColor = Color(0xFF1E88E5)
)
