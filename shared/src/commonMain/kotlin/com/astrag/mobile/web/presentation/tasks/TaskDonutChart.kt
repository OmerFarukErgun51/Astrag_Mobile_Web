package com.astrag.mobile.web.presentation.tasks

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Dairesel (donut) ilerleme grafiği.
 *
 * @param current Mevcut değer
 * @param target  Hedef değer
 * @param unit    Ölçü birimi (ör. "m²", "adet")
 * @param size    Grafiğin dış boyutu
 */
@Composable
fun DonutProgressChart(
    current: Double,
    target: Double,
    unit: String,
    modifier: Modifier = Modifier,
    size: Dp = 180.dp
) {
    val progress      = if (target > 0.0) (current / target).toFloat().coerceIn(0f, 1f) else 0f
    val isComplete    = progress >= 1f
    val progressColor = if (isComplete) Color(0xFF4CAF50) else Color(0xFFD32F2F)
    val trackColor    = Color(0xFFE0E0E0)
    val percent       = (progress * 100).toInt()

    Box(
        modifier         = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = this.size.width * 0.13f
            val sweepAngle  = 360f * progress

            // Arka plan halkası
            drawArc(
                color      = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter  = false,
                style      = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // İlerleme yayı
            if (sweepAngle > 0f) {
                drawArc(
                    color      = progressColor,
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter  = false,
                    style      = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }
        }

        // Merkez metin
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text       = "%$percent",
                fontSize   = (size.value * 0.19f).sp,
                fontWeight = FontWeight.ExtraBold,
                color      = progressColor
            )
            Text(
                text       = "${donutFmt(current)} / ${donutFmt(target)}",
                fontSize   = (size.value * 0.09f).sp,
                fontWeight = FontWeight.Medium,
                color      = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (unit.isNotBlank()) {
                Text(
                    text     = unit,
                    fontSize = (size.value * 0.08f).sp,
                    color    = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Ondalıklıysa 1 basamak, tam sayıysa basamak göstermez. */
private fun donutFmt(v: Double): String =
    if (v == kotlin.math.floor(v)) v.toInt().toString()
    else {
        val i = v.toInt()
        val d = ((v - i) * 10).toInt()
        "$i.$d"
    }
