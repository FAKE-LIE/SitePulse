package com.sitepulse.monitor.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sitepulse.monitor.data.BreakdownItem
import com.sitepulse.monitor.data.MetricPoint
import com.sitepulse.monitor.ui.theme.AmberWarn
import com.sitepulse.monitor.ui.theme.CoralError
import com.sitepulse.monitor.ui.theme.Emerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

object Formatters {
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    private val fullFmt = SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault())

    fun compactNumber(value: Long): String = when {
        value >= 1_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
        value >= 10_000 -> String.format(Locale.US, "%.1fk", value / 1_000.0)
        else -> String.format(Locale.US, "%,d", value)
    }

    fun duration(sec: Double): String {
        val total = sec.roundToInt().coerceAtLeast(0)
        val m = total / 60
        val s = total % 60
        return if (m > 0) "${m}分${s}秒" else "${s}秒"
    }

    fun time(ts: Long): String = if (ts <= 0) "--" else timeFmt.format(Date(ts))
    fun dateTime(ts: Long): String = if (ts <= 0) "--" else fullFmt.format(Date(ts))
}

@Composable
fun LivePulseBadge(
    isLive: Boolean,
    isDemo: Boolean,
    label: String? = null
) {
    val color = when {
        !isLive -> CoralError
        isDemo -> AmberWarn
        else -> Emerald
    }
    val text = label ?: when {
        !isLive -> "异常"
        isDemo -> "演示中"
        else -> "实时监测"
    }
    val transition = rememberInfiniteTransition(label = "pulse")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (isLive) color.copy(alpha = alpha) else color)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = text,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.5.sp
        )
    }
}

@Composable
fun TrafficAreaChart(
    points: List<MetricPoint>,
    valueSelector: (MetricPoint) -> Int,
    accentColor: Color,
    unitLabel: String,
    modifier: Modifier = Modifier
) {
    var selectedIdx by remember(points) { mutableStateOf<Int?>(null) }
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    if (points.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(170.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "正在累积实时趋势点...",
                color = labelColor,
                style = MaterialTheme.typography.bodySmall
            )
        }
        return
    }

    val values = points.map { valueSelector(it).toFloat() }
    val maxVal = max(1f, (values.maxOrNull() ?: 1f) * 1.15f)
    val minVal = (values.minOrNull() ?: 0f).coerceAtLeast(0f) * 0.85f
    val span = max(1f, maxVal - minVal)

    Column(modifier = modifier.fillMaxWidth()) {
        // Hover readout row
        val activePoint = selectedIdx?.let { points.getOrNull(it) }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (activePoint != null) {
                    "${activePoint.label} · ${valueSelector(activePoint)} $unitLabel"
                } else {
                    "峰值 ${values.maxOrNull()?.roundToInt() ?: 0} · 谷值 ${values.minOrNull()?.roundToInt() ?: 0} $unitLabel"
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (activePoint != null) accentColor else labelColor,
                fontWeight = if (activePoint != null) FontWeight.SemiBold else FontWeight.Normal
            )
            Text(
                text = "拖动图表查看点位",
                style = MaterialTheme.typography.labelSmall,
                color = labelColor.copy(alpha = 0.7f)
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp)
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        val step = size.width.toFloat() / (points.size - 1)
                        val idx = (offset.x / step).roundToInt().coerceIn(0, points.lastIndex)
                        selectedIdx = if (selectedIdx == idx) null else idx
                    }
                }
                .pointerInput(points) {
                    detectHorizontalDragGestures(
                        onDragEnd = { selectedIdx = null },
                        onDragCancel = { selectedIdx = null }
                    ) { change, _ ->
                        val step = size.width.toFloat() / (points.size - 1)
                        selectedIdx = (change.position.x / step).roundToInt().coerceIn(0, points.lastIndex)
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            val padTop = 10.dp.toPx()
            val padBottom = 10.dp.toPx()
            val chartH = h - padTop - padBottom

            // Horizontal dashed gridlines
            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            for (i in 0..3) {
                val y = padTop + chartH * (i / 3f)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = if (i < 3) dash else null
                )
            }

            val coords = values.mapIndexed { idx, v ->
                val x = w * idx / (values.size - 1).toFloat()
                val y = padTop + chartH * (1f - ((v - minVal) / span).coerceIn(0f, 1f))
                Offset(x, y)
            }

            val linePath = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 1 until coords.size) {
                    val prev = coords[i - 1]
                    val curr = coords[i]
                    val cx = (prev.x + curr.x) / 2f
                    cubicTo(cx, prev.y, cx, curr.y, curr.x, curr.y)
                }
            }

            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(coords.last().x, padTop + chartH)
                lineTo(coords.first().x, padTop + chartH)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(accentColor.copy(alpha = 0.28f), accentColor.copy(alpha = 0.0f)),
                    startY = padTop,
                    endY = padTop + chartH
                )
            )
            drawPath(
                path = linePath,
                color = accentColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Active or latest point highlight
            val highlightIdx = selectedIdx ?: coords.lastIndex
            val pt = coords[highlightIdx]
            if (selectedIdx != null) {
                drawLine(
                    color = accentColor.copy(alpha = 0.5f),
                    start = Offset(pt.x, padTop),
                    end = Offset(pt.x, padTop + chartH),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dash
                )
            }
            drawCircle(color = accentColor.copy(alpha = 0.24f), radius = 8.dp.toPx(), center = pt)
            drawCircle(color = accentColor, radius = 4.dp.toPx(), center = pt)
        }

        // X-axis edge labels
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(points.first().label, style = MaterialTheme.typography.labelSmall, color = labelColor)
            Text(points[points.size / 2].label, style = MaterialTheme.typography.labelSmall, color = labelColor)
            Text(points.last().label, style = MaterialTheme.typography.labelSmall, color = labelColor)
        }
    }
}

@Composable
fun BreakdownBarList(
    items: List<BreakdownItem>,
    barColor: Color,
    emptyText: String = "暂无该维度数据"
) {
    if (items.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = emptyText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    val total = max(1L, items.sumOf { it.count })
    val maxCount = max(1L, items.maxOf { it.count })

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { item ->
            val ratio = (item.count.toFloat() / maxCount).coerceIn(0.03f, 1f)
            val pct = (item.count.toDouble() / total * 100.0)
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (item.extra.isNotBlank()) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = item.extra,
                                fontSize = 10.sp,
                                color = barColor,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(barColor.copy(alpha = 0.14f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${Formatters.compactNumber(item.count)}  ${"%.0f".format(pct)}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(ratio)
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(barColor.copy(alpha = 0.85f))
                    )
                }
            }
        }
    }
}
