package com.astrag.mobile.web.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Sahte glassmorphism (buzlu cam) kartı — blur YOK, her Android sürümünde birebir aynı.
 *
 * Cam hissi 4 katmandan gelir:
 *  1) Yarı-saydam beyaz dikey gradyan gövde (üst ~%10 → alt ~%4): koyu zeminde sütlü cam parlaması.
 *  2) Işık gradyanlı 1px kenarlık (sol-üst aydınlık → sağ-alt sönük): cama vuran ışık.
 *  3) 16dp yumuşak köşeler.
 *  4) Yumuşak gölge: kart zeminden yüzüyormuş hissi.
 *
 * Kullanım: mevcut `Card(...) { Column(padding) { ... } }` yapısını `GlassCard(...) { Column(padding) { ... } }`
 * ile değiştir; iç Column/padding olduğu gibi kalır.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    accentColor: Color? = null, // verilirse kenarlık bu renkle vurgulanır (ör. "onay bekliyor")
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val borderBrush = if (accentColor != null) {
        Brush.linearGradient(
            colors = listOf(
                accentColor.copy(alpha = 0.70f),
                accentColor.copy(alpha = 0.20f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.25f),
                Color.White.copy(alpha = 0.05f)
            )
        )
    }
    Column(
        modifier = modifier
            .shadow(elevation = 10.dp, shape = shape, clip = false)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.10f),
                        Color.White.copy(alpha = 0.04f)
                    )
                ),
                shape = shape
            )
            .border(width = 1.dp, brush = borderBrush, shape = shape)
            .clip(shape),
        content = content
    )
}
