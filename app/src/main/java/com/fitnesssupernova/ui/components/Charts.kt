package com.fitnesssupernova.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fitnesssupernova.engine.fmt1
import com.fitnesssupernova.ui.LocalPalette
import com.fitnesssupernova.util.fmtShort

data class Series(val label: String, val points: List<Pair<Long, Double>>, val color: Color)

/**
 * Time-based line chart. Optional horizontal band (e.g. the 10–20 set target).
 */
@Composable
fun LineChart(
    series: List<Series>,
    modifier: Modifier = Modifier,
    height: Dp = 170.dp,
    unit: String = "",
    bandLow: Double? = null,
    bandHigh: Double? = null,
    xMin: Long? = null,
    xMax: Long? = null,
    emptyText: String = "No data in this range yet",
) {
    val p = LocalPalette.current
    val all = series.flatMap { it.points }
    val reveal = remember(series) { Animatable(0f) }
    LaunchedEffect(series) { reveal.animateTo(1f, tween(600)) }
    Column(modifier) {
        if (all.isEmpty()) {
            Box(Modifier.fillMaxWidth().height(height * 0.5f).clip(RoundedCornerShape(12.dp)).background(p.surfaceHigh.copy(alpha = 0.4f)),
                contentAlignment = Alignment.Center) { Dim(emptyText) }
            return@Column
        }
        val x0 = xMin ?: all.minOf { it.first }
        val x1 = (xMax ?: all.maxOf { it.first }).let { if (it == x0) x0 + 1 else it }
        var y0 = minOf(all.minOf { it.second }, bandLow ?: Double.MAX_VALUE)
        var y1 = maxOf(all.maxOf { it.second }, bandHigh ?: -Double.MAX_VALUE)
        if (y0 > 0 && y0 < (y1 - y0) * 0.6) y0 = 0.0
        if (y1 == y0) { y1 += 1; y0 = maxOf(0.0, y0 - 1) }
        val pad = (y1 - y0) * 0.08
        y1 += pad; if (y0 != 0.0) y0 -= pad
        val textColor = p.textDim.toArgb()
        val gridColor = p.outline
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val left = 44.dp.toPx(); val bottom = 20.dp.toPx(); val top = 6.dp.toPx(); val right = 8.dp.toPx()
            val w = size.width - left - right; val h = size.height - bottom - top
            fun X(t: Long) = left + w * ((t - x0).toFloat() / (x1 - x0).toFloat())
            fun Y(v: Double) = top + h * (1f - ((v - y0) / (y1 - y0)).toFloat())
            val paint = android.graphics.Paint().apply { color = textColor; textSize = 10.dp.toPx(); isAntiAlias = true }
            if (bandLow != null && bandHigh != null) {
                drawRect(Color(0xFF3B82F6).copy(alpha = 0.12f), Offset(left, Y(bandHigh)), Size(w, Y(bandLow) - Y(bandHigh)))
            }
            for (i in 0..3) {
                val v = y0 + (y1 - y0) * i / 3
                val y = Y(v)
                drawLine(gridColor, Offset(left, y), Offset(left + w, y), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                drawContext.canvas.nativeCanvas.drawText(fmt1(Math.round(v * 10) / 10.0) + unit, 2f, y + 4.dp.toPx(), paint)
            }
            drawContext.canvas.nativeCanvas.drawText(fmtShort(x0), left, size.height - 4.dp.toPx(), paint)
            val endLbl = fmtShort(x1)
            drawContext.canvas.nativeCanvas.drawText(endLbl, left + w - paint.measureText(endLbl), size.height - 4.dp.toPx(), paint)
            series.forEach { s ->
                val pts = s.points.sortedBy { it.first }
                if (pts.isEmpty()) return@forEach
                val path = Path()
                val n = ((pts.size - 1) * reveal.value).toInt()
                pts.take(n + 1).forEachIndexed { i, (t, v) -> if (i == 0) path.moveTo(X(t), Y(v)) else path.lineTo(X(t), Y(v)) }
                drawPath(path, s.color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
                pts.take(n + 1).forEach { (t, v) -> drawCircle(s.color, 3.dp.toPx(), Offset(X(t), Y(v))) }
            }
        }
        if (series.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
            series.forEach { s -> Row(verticalAlignment = Alignment.CenterVertically) { Dot(s.color, 8.dp); Text("  " + s.label, color = p.textDim, style = MaterialTheme.typography.bodySmall) } }
        }
    }
}

/** Horizontal bars with an optional target band shaded behind them. */
@Composable
fun BarChart(bars: List<Pair<String, Double>>, modifier: Modifier = Modifier, bandLow: Double? = null, bandHigh: Double? = null, colorFor: (Double) -> Color) {
    val p = LocalPalette.current
    val max = maxOf(bars.maxOfOrNull { it.second } ?: 0.0, (bandHigh ?: 0.0) * 1.15, 1.0)
    val reveal = remember(bars) { Animatable(0f) }
    LaunchedEffect(bars) { reveal.animateTo(1f, tween(500)) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        bars.forEach { (label, v) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = p.text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(110.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Box(Modifier.weight(1f).height(18.dp)) {
                    Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
                        val w = size.width
                        drawRoundRect(p.surfaceHigh, cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f))
                        if (bandLow != null && bandHigh != null) {
                            val a = (bandLow / max * w).toFloat(); val b = (bandHigh / max * w).toFloat()
                            drawRect(Color(0xFF3B82F6).copy(alpha = 0.18f), Offset(a, 0f), Size(b - a, size.height))
                        }
                        val bw = (v / max * w).toFloat() * reveal.value
                        drawRoundRect(colorFor(v), size = Size(bw, size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f))
                    }
                }
                Text(fmt1(Math.round(v * 10) / 10.0), color = p.textDim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(40.dp).padding(start = 6.dp))
            }
        }
    }
}
