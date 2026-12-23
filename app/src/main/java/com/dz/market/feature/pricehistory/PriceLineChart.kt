package com.dz.market.feature.pricehistory

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.dz.market.domain.util.MoneyFormat
import com.dz.market.domain.util.PricePoint
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs

private fun padOf(width: Float) = width * 0.03f

private fun xFor(points: List<PricePoint>, i: Int, width: Float): Float {
    val minT = points.first().timeMs
    val maxT = points.last().timeMs
    val pad = padOf(width)
    return if (maxT == minT) width / 2f else pad + (points[i].timeMs - minT).toFloat() / (maxT - minT) * (width - 2 * pad)
}

private fun nearestIndex(points: List<PricePoint>, x: Float, width: Float): Int? =
    if (points.isEmpty()) null else points.indices.minByOrNull { abs(xFor(points, it, width) - x) }

/** رسم خطي أصلي بـ Canvas (بدون مكتبة خارجية): اضغط أو اسحب لعرض قيمة أي نقطة. */
@Composable
fun PriceLineChart(points: List<PricePoint>, anomalyIdx: Set<Int>, currency: String, modifier: Modifier = Modifier) {
    var selected by remember(points) { mutableStateOf<Int?>(null) }
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val warnColor = MaterialTheme.colorScheme.error
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }

    Column(modifier) {
        Text(
            text = selected?.let { i -> MoneyFormat.format(points[i].priceMinor, currency) + "  •  " + fmt.format(Date(points[i].timeMs)) } ?: " ",
            style = MaterialTheme.typography.labelLarge, modifier = Modifier.height(24.dp)
        )
        Canvas(
            Modifier.fillMaxWidth().height(200.dp)
                .pointerInput(points) { detectTapGestures { o -> selected = nearestIndex(points, o.x, size.width.toFloat()) } }
                .pointerInput(points) {
                    detectHorizontalDragGestures { change, _ ->
                        selected = nearestIndex(points, change.position.x, size.width.toFloat())
                        change.consume()
                    }
                }
        ) {
            if (points.isEmpty()) return@Canvas
            val w = size.width
            val h = size.height
            val padY = h * 0.08f
            val minP = points.minOf { it.priceMinor }
            val maxP = points.maxOf { it.priceMinor }
            fun yOf(p: Long): Float =
                if (maxP == minP) h / 2f else h - padY - (p - minP).toFloat() / (maxP - minP) * (h - 2 * padY)

            for (g in 0..3) {
                val y = padY + g * (h - 2 * padY) / 3f
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
            }
            val path = Path()
            points.forEachIndexed { i, p ->
                val x = xFor(points, i, w)
                val y = yOf(p.priceMinor)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, lineColor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            points.forEachIndexed { i, p ->
                val isAnomaly = i in anomalyIdx
                if (points.size <= 60 || isAnomaly)
                    drawCircle(
                        if (isAnomaly) warnColor else lineColor,
                        radius = (if (isAnomaly) 5 else 3).dp.toPx(),
                        center = Offset(xFor(points, i, w), yOf(p.priceMinor))
                    )
            }
            selected?.let { i ->
                if (i in points.indices) {
                    val x = xFor(points, i, w)
                    drawLine(lineColor.copy(alpha = 0.5f), Offset(x, 0f), Offset(x, h), strokeWidth = 1.dp.toPx())
                    drawCircle(lineColor, 6.dp.toPx(), Offset(x, yOf(points[i].priceMinor)))
                }
            }
        }
    }
}
