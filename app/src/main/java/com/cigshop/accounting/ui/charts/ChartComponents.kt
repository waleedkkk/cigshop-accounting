package com.cigshop.accounting.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal

/**
 * Grouped bar chart: two bars per group (e.g. sales vs purchases by day).
 * entries: List of Triple(label, value1, value2)
 */
@Composable
fun GroupedBarChart(
    entries: List<Triple<String, BigDecimal, BigDecimal>>,
    color1: Color,
    color2: Color,
    label1: String,
    label2: String,
    modifier: Modifier = Modifier
) {
    if (entries.isEmpty()) return
    val maxVal = entries.maxOf { maxOf(it.second, it.third) }
        .coerceAtLeast(BigDecimal.ONE).toFloat()

    // Force LTR so Canvas bars and Row labels align correctly
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier = modifier) {
            // Legend
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Canvas(modifier = Modifier.size(12.dp)) { drawRoundRect(color2, cornerRadius = CornerRadius(3f)) }
                Spacer(Modifier.width(4.dp))
                Text(label2, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.width(12.dp))
                Canvas(modifier = Modifier.size(12.dp)) { drawRoundRect(color1, cornerRadius = CornerRadius(3f)) }
                Spacer(Modifier.width(4.dp))
                Text(label1, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
            }

            Canvas(
                modifier = Modifier.fillMaxWidth().height(140.dp)
            ) {
                val n = entries.size
                val groupWidth = size.width / n
                val barGap = 2.dp.toPx()
                val barWidth = (groupWidth / 2f) - barGap * 2
                val chartHeight = size.height - 24.dp.toPx()

                entries.forEachIndexed { i, (_, v1, v2) ->
                    val groupLeft = i * groupWidth
                    val h1 = if (maxVal > 0) (v1.toFloat() / maxVal) * chartHeight else 0f
                    val h2 = if (maxVal > 0) (v2.toFloat() / maxVal) * chartHeight else 0f

                    drawRoundRect(
                        color = color1,
                        topLeft = Offset(groupLeft + barGap, chartHeight - h1),
                        size = Size(barWidth, h1.coerceAtLeast(2f)),
                        cornerRadius = CornerRadius(4f)
                    )
                    drawRoundRect(
                        color = color2,
                        topLeft = Offset(groupLeft + barGap + barWidth + barGap, chartHeight - h2),
                        size = Size(barWidth, h2.coerceAtLeast(2f)),
                        cornerRadius = CornerRadius(4f)
                    )
                }
            }

            // X-axis labels
            Row(modifier = Modifier.fillMaxWidth()) {
                entries.forEach { (label, _, _) ->
                    Text(
                        label,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * Horizontal bar chart for category breakdown.
 * entries: List of Pair(label, value)
 */
@Composable
fun HorizontalBarChart(
    entries: List<Pair<String, BigDecimal>>,
    barColor: Color,
    modifier: Modifier = Modifier
) {
    if (entries.isEmpty()) return
    val maxVal = entries.maxOf { it.second }.coerceAtLeast(BigDecimal.ONE).toFloat()

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        entries.take(6).forEach { (label, value) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    label,
                    modifier = Modifier.width(64.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Start,
                    maxLines = 1
                )
                Spacer(Modifier.width(8.dp))
                val fraction = (value.toFloat() / maxVal).coerceIn(0f, 1f)
                Canvas(modifier = Modifier.weight(1f).height(16.dp)) {
                    val barW = size.width * fraction
                    drawRoundRect(
                        color = barColor.copy(alpha = 0.2f),
                        size = Size(size.width, size.height),
                        cornerRadius = CornerRadius(8f)
                    )
                    if (barW > 0f) {
                        drawRoundRect(
                            color = barColor,
                            size = Size(barW, size.height),
                            cornerRadius = CornerRadius(8f)
                        )
                    }
                }
            }
        }
    }
}
