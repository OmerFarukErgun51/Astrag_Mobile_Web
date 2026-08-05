package com.astrag.mobile.web.presentation.receipts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.Receipt
import com.astrag.mobile.web.presentation.components.AppCard
import com.astrag.mobile.web.presentation.navigation.Localization

private val AstragBlue = Color(0xFF1E88E5)
private val AstragOrange = Color(0xFFFFA726)

/**
 * Fişler ekranının "Grafik" görünümü: ay seçici + kategori dağılımı (halka) + aylık trend (bar).
 * Tüm kategorileri birlikte gösterir; üstteki ay çipleri (ve trend barına dokunma) halkayı süzer.
 * Veriler mevcut oturumun fişlerinden hesaplanır.
 */
@Composable
fun ExpenseAnalyticsView(
    receipts: List<Receipt>,
    lang: String,
    modifier: Modifier = Modifier
) {
    if (receipts.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                Localization.t("Grafik için henüz fiş kaydı yok.", lang),
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp
            )
        }
        return
    }

    val months = remember(receipts) { distinctMonths(receipts) }
    var selectedMonth by remember { mutableStateOf<String?>(null) }
    // Veri değişince (silme vb.) seçili ay artık yoksa "Tümü"e düş.
    LaunchedEffect(months) { if (selectedMonth != null && selectedMonth !in months) selectedMonth = null }

    val slices = categorySlices(receipts, selectedMonth)
    val total = slices.sumOf { it.total }
    val buckets = remember(receipts) { monthlyBuckets(receipts) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. AY SEÇİCİ ÇİPLERİ
        MonthChips(
            months = months,
            selected = selectedMonth,
            lang = lang,
            onSelect = { selectedMonth = it }
        )

        // 2. KATEGORİ DAĞILIMI (HALKA)
        AppCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                SectionTitle(Localization.t("Kategori Dağılımı", lang))
                Spacer(Modifier.height(12.dp))
                if (slices.isEmpty()) {
                    Text(
                        Localization.t("Bu döneme ait fiş yok.", lang),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp
                    )
                } else {
                    DonutChart(slices = slices, total = total, lang = lang)
                    Spacer(Modifier.height(16.dp))
                    slices.forEach { slice ->
                        LegendRow(slice = slice, lang = lang)
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }

        // 3. AYLIK TREND (BAR)
        AppCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                SectionTitle(Localization.t("Aylık Trend", lang))
                Spacer(Modifier.height(4.dp))
                Text(
                    Localization.t("Bir aya dokunarak yukarıdaki dağılımı süzebilirsin.", lang),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp
                )
                Spacer(Modifier.height(16.dp))
                MonthlyBars(
                    buckets = buckets,
                    selected = selectedMonth,
                    lang = lang,
                    onSelect = { key -> selectedMonth = if (selectedMonth == key) null else key }
                )
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text = text, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
}

/** "Tümü" + veride bulunan aylar; yatay kaydırmalı çip şeridi. */
@Composable
private fun MonthChips(
    months: List<String>,
    selected: String?,
    lang: String,
    onSelect: (String?) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Chip(label = Localization.t("Tümü", lang), selected = selected == null) { onSelect(null) }
        months.forEach { key ->
            Chip(label = monthShortLabel(key, lang), selected = selected == key) { onSelect(key) }
        }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .background(
                color = if (selected) AstragBlue.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(20.dp)
            )
            .border(
                width = 1.dp,
                color = if (selected) AstragBlue else MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(20.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) AstragBlue else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Halka grafik + ortada toplam tutar. */
@Composable
private fun DonutChart(slices: List<CategorySlice>, total: Double, lang: String) {
    // MaterialTheme yalnız @Composable bağlamda okunur; Canvas (DrawScope) öncesinde al.
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    Box(
        modifier = Modifier.fillMaxWidth().height(200.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(190.dp)) {
            val stroke = 34.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(inset, inset)
            // Zemin halkası (boşlukları kapatır)
            drawArc(
                color = trackColor,
                startAngle = 0f, sweepAngle = 360f, useCenter = false,
                topLeft = topLeft, size = arcSize,
                style = Stroke(width = stroke)
            )
            var startAngle = -90f
            slices.forEach { slice ->
                val sweep = (slice.fraction * 360f).toFloat()
                drawArc(
                    color = receiptCategoryColor(slice.categoryId),
                    startAngle = startAngle, sweepAngle = sweep, useCenter = false,
                    topLeft = topLeft, size = arcSize,
                    style = Stroke(width = stroke)
                )
                startAngle += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${formatTl(total)} ₺",
                fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = Localization.t("Toplam", lang),
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Legend satırı: renk noktası • kategori adı • tutar • yüzde. */
@Composable
private fun LegendRow(slice: CategorySlice, lang: String) {
    val pct = (slice.fraction * 100).roundToIntCompat()
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier.size(12.dp)
                .background(receiptCategoryColor(slice.categoryId), CircleShape)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = Localization.t(receiptCategoryName(slice.categoryId), lang),
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f)
        )
        Text(
            text = "${formatTl(slice.total)} ₺",
            fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (lang == "en") "$pct%" else "%$pct",
            fontSize = 12.sp, color = receiptCategoryColor(slice.categoryId), fontWeight = FontWeight.Bold
        )
    }
}

/** Aylık dikey barlar; bir bara dokununca o ay seçilir (tekrar dokun → Tümü). */
@Composable
private fun MonthlyBars(
    buckets: List<MonthBucket>,
    selected: String?,
    lang: String,
    onSelect: (String) -> Unit
) {
    if (buckets.isEmpty()) {
        Text(
            Localization.t("Tarihli fiş bulunamadığından trend gösterilemiyor.", lang),
            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp
        )
        return
    }
    val maxTotal = buckets.maxOf { it.total }.coerceAtLeast(1.0)
    val maxBarHeight = 120.dp
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        buckets.forEach { bucket ->
            val isSel = bucket.key == selected
            val fraction = (bucket.total / maxTotal).toFloat().coerceIn(0f, 1f)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable { onSelect(bucket.key) }
            ) {
                Text(
                    text = formatTl(bucket.total),
                    fontSize = 9.sp,
                    color = if (isSel) AstragOrange else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier.height(maxBarHeight),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        modifier = Modifier
                            .width(30.dp)
                            .fillMaxHeight(fraction.coerceAtLeast(0.03f))
                            .background(
                                color = if (isSel) AstragOrange else AstragBlue,
                                shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)
                            )
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = monthShortLabel(bucket.key, lang),
                    fontSize = 10.sp,
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSel) AstragOrange else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Compose bağımsız yuvarlama (yüzde etiketi için). */
private fun Double.roundToIntCompat(): Int = (this + 0.5).toInt()
