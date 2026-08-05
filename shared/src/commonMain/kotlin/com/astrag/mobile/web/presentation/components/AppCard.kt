package com.astrag.mobile.web.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Düz (solid) kart — cam/glassmorphism YOK. Uygulamanın geri kalanıyla aynı stil:
 * tema yüzeyi (koyu modda 0xFF262626, açık modda beyaz) + ince kenarlık.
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accentColor ?: MaterialTheme.colorScheme.outline),
        content = content
    )
}
