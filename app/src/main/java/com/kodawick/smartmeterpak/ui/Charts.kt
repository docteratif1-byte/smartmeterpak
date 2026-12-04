package com.kodawick.smartmeterpak.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

data class ChartBar(val label: String, val value: Double, val text: String, val highlight: Boolean = false, val warn: Boolean = false)

/** Bars in reading order (right to left in Urdu), value above each bar, label under it. */
@Composable
fun SimpleBarChart(
    bars: List<ChartBar>,
    height: Dp = 170.dp,
    refLine: Double? = null,
    refLabel: String? = null,
) {
    if (bars.isEmpty()) return
    val max = maxOf(bars.maxOf { it.value }, (refLine ?: 0.0) * 1.15, 1.0) * 1.1
    val primary = MaterialTheme.colorScheme.primary
    val hi = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
    BoxWithConstraints(Modifier.fillMaxWidth().height(height)) {
        val h = maxHeight
        Row(Modifier.fillMaxWidth().fillMaxHeight(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (b in bars) {
                val c = when {
                    b.highlight -> hi
                    b.warn -> Brand.Danger
                    else -> primary
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    Text(b.text, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    Box(
                        Modifier.fillMaxWidth().height(h * (b.value / max).toFloat().coerceIn(0.01f, 1f) * 0.85f)
                            .background(c, RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)),
                    )
                }
            }
        }
        if (refLine != null) {
            val y = h - h * (refLine / max).toFloat() * 0.85f
            Box(Modifier.fillMaxWidth().offset(y = y).height(1.5.dp).background(Brand.Amber))
            if (refLabel != null) {
                Text(refLabel, style = MaterialTheme.typography.labelSmall, color = Brand.Amber, modifier = Modifier.offset(y = y - 16.dp))
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (b in bars) {
            Text(
                b.label,
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                maxLines = 1,
                color = if (b.highlight) MaterialTheme.colorScheme.tertiary else Color.Unspecified,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Line with dots, for rates such as cost per unit. Follows the reading direction like the bar chart. */
@Composable
fun SimpleLineChart(points: List<ChartBar>, height: Dp = 140.dp) {
    if (points.size < 2) return
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val lo = points.minOf { it.value }
    val hiV = points.maxOf { it.value }
    val span = (hiV - lo).takeIf { it > 0 } ?: 1.0
    val color = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (p in points) Text(p.text, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f))
    }
    Canvas(Modifier.fillMaxWidth().height(height).padding(vertical = 8.dp)) {
        val n = points.size
        val slot = size.width / n
        fun x(i: Int): Float = if (rtl) size.width - (slot * i + slot / 2) else slot * i + slot / 2
        fun y(v: Double): Float = (size.height - ((v - lo) / span * size.height)).toFloat()
        drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 2f)
        val path = Path()
        points.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(i), y(p.value)) else path.lineTo(x(i), y(p.value)) }
        drawPath(path, color, style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        points.forEachIndexed { i, p -> drawCircle(if (p.warn) Brand.Danger else color, radius = 9f, center = Offset(x(i), y(p.value))) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (p in points) Text(p.label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f))
    }
}
