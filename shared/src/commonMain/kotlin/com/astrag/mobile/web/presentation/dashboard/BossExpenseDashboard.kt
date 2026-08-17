package com.astrag.mobile.web.presentation.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.Receipt
import com.astrag.mobile.web.domain.model.Workspace
import com.astrag.mobile.web.presentation.components.AppCard
import com.astrag.mobile.web.presentation.navigation.Localization
import com.astrag.mobile.web.presentation.receipts.formatTl
import com.astrag.mobile.web.presentation.receipts.receiptCategories
import com.astrag.mobile.web.presentation.receipts.receiptCategoryColor
import com.astrag.mobile.web.presentation.receipts.receiptCategoryName

private val MONTH_NAMES = listOf(
    "Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran",
    "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık"
)

/**
 * Müdür'e özel gider panosu: kayıtlı şantiyelerin, seçili AYDAKİ fiş giderlerini
 * şantiye bazlı ve kategori bazlı karşılaştıran bar grafikleriyle gösterir.
 */
@Composable
fun BossExpenseDashboard(
    workspaces: List<Workspace>,
    receiptsByWorkspace: Map<String, List<Receipt>>,
    year: Int,
    month: Int, // 1..12
    onMonthChange: (Int, Int) -> Unit,
    lang: String
) {
    val moneyHue = Color(0xFF2E7D32)

    // Şantiye bazlı toplamlar (büyükten küçüğe)
    val perWorkspace = workspaces
        .map { ws -> ws to (receiptsByWorkspace[ws.id]?.sumOf { it.amount } ?: 0.0) }
        .sortedByDescending { it.second }
    val grandTotal = perWorkspace.sumOf { it.second }
    val maxWs = (perWorkspace.maxOfOrNull { it.second } ?: 0.0).coerceAtLeast(1.0)

    // Kategori bazlı toplamlar (tüm şantiyeler)
    val allReceipts = receiptsByWorkspace.values.flatten()
    val perCategory = receiptCategories.map { cat ->
        cat.id to allReceipts.filter { it.category == cat.id }.sumOf { it.amount }
    }
    val maxCat = (perCategory.maxOfOrNull { it.second } ?: 0.0).coerceAtLeast(1.0)
    val receiptCount = allReceipts.size

    // Not: Üst ekranın (DashboardScreen) kendi scroll'u var → burada scroll YOK (iç içe olmasın).
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = Localization.t("Gider Panosu", lang),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        // Ay seçici
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                if (month == 1) onMonthChange(year - 1, 12) else onMonthChange(year, month - 1)
            }) { Icon(Icons.Default.KeyboardArrowLeft, contentDescription = Localization.t("Önceki ay", lang)) }
            Text(
                text = "${Localization.t(MONTH_NAMES[(month - 1).coerceIn(0, 11)], lang)} $year",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            IconButton(onClick = {
                if (month == 12) onMonthChange(year + 1, 1) else onMonthChange(year, month + 1)
            }) { Icon(Icons.Default.KeyboardArrowRight, contentDescription = Localization.t("Sonraki ay", lang)) }
        }

        // Hero: toplam gider
        Spacer(Modifier.height(8.dp))
        AppCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = Localization.t("Toplam Gider", lang),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${formatTl(grandTotal)} ₺",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = moneyHue
                )
                Text(
                    text = "$receiptCount ${Localization.t("fiş", lang)} · ${workspaces.size} ${Localization.t("şantiye", lang)}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        // Şantiye bazlı
        Spacer(Modifier.height(16.dp))
        Text(
            text = Localization.t("Şantiye Bazlı Gider", lang),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(8.dp))
        if (perWorkspace.isEmpty() || grandTotal <= 0.0) {
            EmptyHint(lang)
        } else {
            perWorkspace.forEach { (ws, total) ->
                BarRow(
                    label = ws.name,
                    amount = total,
                    fraction = (total / maxWs).toFloat(),
                    color = moneyHue
                )
            }
        }

        // Kategori bazlı
        Spacer(Modifier.height(16.dp))
        Text(
            text = Localization.t("Kategori Bazlı Gider", lang),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(8.dp))
        if (allReceipts.isEmpty()) {
            EmptyHint(lang)
        } else {
            perCategory.forEach { (catId, total) ->
                BarRow(
                    label = Localization.t(receiptCategoryName(catId), lang),
                    amount = total,
                    fraction = (total / maxCat).toFloat(),
                    color = receiptCategoryColor(catId)
                )
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

/** Tek yatay bar: etiket + oranlı dolgu + tutar (metin ink token'da, bar rengi değil). */
@Composable
private fun BarRow(label: String, amount: Double, fraction: Float, color: Color) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${formatTl(amount)} ₺",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.height(4.dp))
        // Track + dolgu
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .height(12.dp)
                    .background(color, RoundedCornerShape(6.dp))
            )
        }
    }
}

@Composable
private fun EmptyHint(lang: String) {
    Text(
        text = Localization.t("Bu ay için gider kaydı yok.", lang),
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
