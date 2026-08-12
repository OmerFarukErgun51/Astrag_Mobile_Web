package com.astrag.mobile.web.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box

/**
 * Senkronizasyon durumu rozeti (ADIM 29): yeşil bulut = sunucuya yazıldı, sarı saat = cihazda
 * kuyrukta (internet bekleniyor), kırmızı ünlem = son yazım başarısız (dokununca [onTapError]).
 * Kartların/balonların sağ alt köşesine küçük bir dairesel simge olarak yerleştirilir.
 */
@Composable
fun SyncBadge(
    isPending: Boolean,
    errorMessage: String?,
    onTapError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (icon, color) = when {
        errorMessage != null -> "❗" to Color(0xFFC62828)
        isPending -> "🕐" to Color(0xFFFFA726)
        else -> "☁️" to Color(0xFF2E7D32)
    }
    Box(
        modifier = modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.18f))
            .then(
                if (errorMessage != null) Modifier.clickable { onTapError() } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(text = icon, fontSize = 10.sp)
    }
}
