package com.astrag.mobile.web.presentation.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * AstraG tema renkleri — aydınlık (beyaz) ve karanlık (siyah) mod.
 *
 * Ekranlardaki metin/zemin renkleri MaterialTheme.colorScheme üzerinden gelir:
 *  - background : ekranın ana zemini
 *  - surface    : kart / panel / üst bar zemini
 *  - onSurface  : kart üzerindeki ANA metin (koyu modda beyaz, açık modda siyah)
 *  - onSurfaceVariant : ikincil / soluk metin (gri tonların karşılığı)
 *  - outline    : kart kenarlıkları / ayraçlar
 *  - primary    : AstraG mavisi
 *
 * Turuncu vurgu (0xFFFFA726) ve kırmızı (0xFFD32F2F) ekranlarda doğrudan
 * kullanılır; her iki modda aynı kalır.
 */

val AstragBlue = Color(0xFF1E88E5)
val AstragAccent = Color(0xFFFFA726) // turuncu vurgu (temadan bağımsız)

/** Karanlık mod — mevcut görünümü korur (siyah zemin, beyaz yazı). */
val AstragDarkColors: ColorScheme = darkColorScheme(
    primary = AstragBlue,
    onPrimary = Color.White,
    secondary = AstragAccent,
    onSecondary = Color.Black,
    surface = Color(0xFF262626),          // kart / üst bar rengi
    onSurface = Color.White,              // kart üzeri ana metin
    surfaceVariant = Color(0xFF1A1A1A),   // koyu paneller (drawer / topbar zemini)
    onSurfaceVariant = Color(0xFFB0B0B0), // ikincil metin (eski LightGray/Gray)
    background = Color(0xFF1E1E1E),
    onBackground = Color.White,
    outline = Color(0xFF333333),
    error = Color(0xFFD32F2F),
    onError = Color.White
)

/** Aydınlık mod — beyaz zemin, koyu yazı. */
val AstragLightColors: ColorScheme = lightColorScheme(
    primary = AstragBlue,
    onPrimary = Color.White,
    secondary = AstragAccent,
    onSecondary = Color.Black,
    surface = Color.White,                // kart / üst bar rengi
    onSurface = Color(0xFF1A1A1A),        // kart üzeri ana metin (koyu)
    surfaceVariant = Color(0xFFECECEC),   // açık gri paneller
    onSurfaceVariant = Color(0xFF6B6B6B), // ikincil metin
    background = Color(0xFFF4F4F4),       // ekran zemini (çok açık gri)
    onBackground = Color(0xFF1A1A1A),
    outline = Color(0xFFDADADA),
    error = Color(0xFFD32F2F),
    onError = Color.White
)
