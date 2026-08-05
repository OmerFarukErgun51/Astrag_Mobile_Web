package com.astrag.mobile.web.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Düz (solid) kart — cam/glassmorphism YOK. Uygulamanın geri kalanıyla aynı stil:
 * koyu kart zemini (0xFF262626) + ince gri kenarlık. `ReceiptCard`/`WorkerCard` ile birebir.
 *
 * GlassCard'ın yerine geçer; imzası aynı (modifier, cornerRadius, accentColor, content)
 * olduğundan çağrı yerlerinde yalnız isim değişir. `accentColor` verilirse (ör. "onay
 * bekliyor" turuncusu) kenarlık o renkle vurgulanır.
 */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    accentColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF262626)),
        border = BorderStroke(1.dp, accentColor ?: Color(0xFF333333)),
        content = content
    )
}
