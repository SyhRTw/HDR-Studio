package com.hdrstudio.app.ui.components

import android.graphics.Paint as AndroidPaint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hdrstudio.app.image.HistogramData
import com.hdrstudio.app.image.HistogramMath
import com.hdrstudio.app.image.HistogramUnit
import com.hdrstudio.app.ui.theme.Palette
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln

private val ScopeRed = Color(0xFFFF5C7A)
private val ScopeGreen = Color(0xFF2EE59D)
private val ScopeBlue = Color(0xFF4DA3FF)
private val ScopeLuma = Color(0xFFDCEBFF)
private val ScopeBackgroundTop = Color(0xFF06111F)
private val ScopeBackgroundBottom = Color(0xFF0D2139)

/**
 * Real-time photo scope. The data follows the preview's SDR/HDR switch and is
 * always computed in the currently selected ICC output color space. HDR scopes
 * use a stop/EV axis with 0 EV = SDR white; SDR scopes use 0–100 %.
 */
@Composable
fun HistogramCard(
    isHdrMode: Boolean,
    sdr: HistogramData?,
    hdr: HistogramData?,
    updating: Boolean,
    onModeChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val data = if (isHdrMode) hdr else sdr
    var logScale by rememberSaveable { mutableStateOf(true) }

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        corner = 26.dp,
        elevation = 14.dp,
    ) {
        Column {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (data == null) Palette.Faint else Palette.Mint),
                        )
                        Spacer(Modifier.size(7.dp))
                        Text("实时直方图", style = MaterialTheme.typography.titleLarge, color = Palette.Ink)
                        if (updating) {
                            Spacer(Modifier.size(8.dp))
                            CircularProgressIndicator(
                                color = Palette.Blue,
                                strokeWidth = 1.6.dp,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        when {
                            data == null -> "等待预览数据…"
                            data.isHdr -> "HDR · 满增益 · 输出色彩空间：${data.colorSpaceLabel}"
                            else -> "SDR 基准 · 输出色彩空间：${data.colorSpaceLabel}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.Muted,
                        maxLines = 2,
                    )
                    if (data?.colorSpaceNote != null) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            data.colorSpaceNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9A5B00),
                            maxLines = 2,
                        )
                    }
                }
                Spacer(Modifier.size(8.dp))
                LightToggle(
                    left = "SDR",
                    right = "HDR",
                    rightSelected = isHdrMode,
                    onSelect = onModeChange,
                )
            }

            if (data != null) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                        LegendDot(ScopeRed, "R")
                        LegendDot(ScopeGreen, "G")
                        LegendDot(ScopeBlue, "B")
                        LegendDot(ScopeLuma, "Y")
                    }
                    Spacer(Modifier.weight(1f))
                    LightToggle(
                        left = "线性",
                        right = "对数",
                        rightSelected = logScale,
                        onSelect = { logScale = it },
                    )
                }
                Spacer(Modifier.height(8.dp))
                HistogramPlot(
                    data = data,
                    logScale = logScale,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp),
                )
                if (data.isHdr) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "横轴 EV，0 EV = SDR 白点；HDR 分布按当前标签满增益重建。",
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.Faint,
                    )
                }
                Spacer(Modifier.height(8.dp))
                HistogramStats(data)
            } else {
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Brush.verticalGradient(listOf(ScopeBackgroundTop, ScopeBackgroundBottom))),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("正在生成直方图…", color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.size(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Palette.Muted)
    }
}

@Composable
private fun HistogramPlot(
    data: HistogramData,
    logScale: Boolean,
    modifier: Modifier = Modifier,
) {
    val ticks = remember(data.axisMin, data.axisMax, data.unit) { HistogramMath.ticks(data) }
    val textPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            textAlign = AndroidPaint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
    }
    val description = remember(data, logScale) {
        buildString {
            append(if (data.isHdr) "HDR 直方图" else "SDR 直方图")
            append("，色彩空间 ${data.colorSpaceLabel}，")
            if (data.isHdr) {
                append("高于 SDR 白点 ${formatPercent(data.aboveSdrWhitePercent ?: 0f)}，")
                append("峰值 ${formatEv(data.peakValue)}，P99 ${formatEv(data.p99Value)}")
            } else {
                append("P50 ${formatPercent(data.medianValue)}，P99 ${formatPercent(data.p99Value)}，")
                append("高光溢出 ${formatPercent(data.highlightClipPercent ?: 0f)}，")
                append("阴影溢出 ${formatPercent(data.shadowClipPercent)}")
            }
        }
    }

    Box(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(ScopeBackgroundTop, ScopeBackgroundBottom)))
            .semantics { contentDescription = description },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val left = 12.dp.toPx()
            val right = size.width - 12.dp.toPx()
            val top = 10.dp.toPx()
            val bottom = size.height - 24.dp.toPx()
            val plotWidth = (right - left).coerceAtLeast(1f)
            val plotHeight = (bottom - top).coerceAtLeast(1f)
            val range = (data.axisMax - data.axisMin).coerceAtLeast(0.001f)
            fun xFor(value: Float): Float =
                left + ((value - data.axisMin) / range).coerceIn(0f, 1f) * plotWidth

            // Grid
            for (fraction in listOf(0.25f, 0.5f, 0.75f)) {
                val y = bottom - plotHeight * fraction
                drawLine(
                    color = Color.White.copy(alpha = 0.075f),
                    start = Offset(left, y),
                    end = Offset(right, y),
                    strokeWidth = 1f,
                )
            }
            for (tick in ticks) {
                val x = xFor(tick)
                drawLine(
                    color = Color.White.copy(alpha = 0.065f),
                    start = Offset(x, top),
                    end = Offset(x, bottom),
                    strokeWidth = 1f,
                )
            }
            drawLine(
                color = Color.White.copy(alpha = 0.16f),
                start = Offset(left, bottom),
                end = Offset(right, bottom),
                strokeWidth = 1f,
            )
            if (data.isHdr && data.axisMin < 0f && data.axisMax > 0f) {
                val zeroX = xFor(0f)
                drawLine(
                    color = Color.White.copy(alpha = 0.30f),
                    start = Offset(zeroX, top),
                    end = Offset(zeroX, bottom),
                    strokeWidth = 1.1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(
                        floatArrayOf(4.dp.toPx(), 4.dp.toPx()),
                    ),
                )
            }

            val maxCount = maxOf(
                data.red.maxOrNull() ?: 0,
                data.green.maxOrNull() ?: 0,
                data.blue.maxOrNull() ?: 0,
                data.luma.maxOrNull() ?: 0,
            )
            if (maxCount > 0 && data.sampleCount > 0) {
                val logDenominator = ln(1f + maxCount)
                fun norm(count: Int): Float {
                    if (count <= 0) return 0f
                    return if (logScale) ln(1f + count) / logDenominator else count.toFloat() / maxCount
                }

                fun buildLine(counts: IntArray): Path {
                    val path = Path()
                    val n = counts.size
                    for (i in 0 until n) {
                        val x = left + (i.toFloat() / (n - 1)) * plotWidth
                        val y = bottom - norm(counts[i]) * plotHeight
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    return path
                }

                fun buildArea(counts: IntArray): Path {
                    val path = Path()
                    val n = counts.size
                    path.moveTo(left, bottom)
                    for (i in 0 until n) {
                        val x = left + (i.toFloat() / (n - 1)) * plotWidth
                        val y = bottom - norm(counts[i]) * plotHeight
                        path.lineTo(x, y)
                    }
                    path.lineTo(right, bottom)
                    path.close()
                    return path
                }

                val channels = listOf(
                    Triple(data.red, ScopeRed, 0.18f),
                    Triple(data.green, ScopeGreen, 0.18f),
                    Triple(data.blue, ScopeBlue, 0.18f),
                )
                for ((counts, color, alpha) in channels) {
                    drawPath(
                        path = buildArea(counts),
                        color = color.copy(alpha = alpha),
                        blendMode = BlendMode.Screen,
                    )
                }
                val lumaLine = buildLine(data.luma)
                drawPath(
                    path = lumaLine,
                    color = ScopeLuma.copy(alpha = 0.62f),
                    style = Stroke(width = 1.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                for ((counts, color, _) in channels) {
                    drawPath(
                        path = buildLine(counts),
                        color = color.copy(alpha = 0.92f),
                        style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }

            // Axis labels are drawn on the native canvas so they align exactly
            // with the grid positions, including the dynamic HDR EV range.
            textPaint.textSize = 9.sp.toPx()
            for (tick in ticks) {
                val label = when (data.unit) {
                    HistogramUnit.EV -> if (tick > 0.01f) "+${tick.toInt()}" else tick.toInt().toString()
                    HistogramUnit.PERCENT -> "${tick.toInt()}%"
                }
                val isZero = data.unit == HistogramUnit.EV && abs(tick) < 0.01f
                textPaint.color = Color.White.copy(alpha = if (isZero) 0.90f else 0.50f).toArgb()
                drawContext.canvas.nativeCanvas.drawText(
                    label,
                    xFor(tick),
                    size.height - 7.dp.toPx(),
                    textPaint,
                )
            }
        }
        Text(
            if (logScale) "LOG" else "LINEAR",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.42f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 9.dp, end = 11.dp),
        )
    }
}

@Composable
private fun HistogramStats(data: HistogramData) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        if (data.isHdr) {
            StatCell(
                value = formatPercent(data.aboveSdrWhitePercent ?: 0f),
                label = "超 SDR 白点",
                color = if ((data.aboveSdrWhitePercent ?: 0f) > 0.01f) Palette.Cyan else Palette.Muted,
                modifier = Modifier.weight(1f),
            )
            StatCell(
                value = formatEv(data.peakValue),
                label = "峰值",
                color = if (data.peakValue > 0.01f) Palette.Blue else Palette.Ink,
                modifier = Modifier.weight(1f),
            )
            StatCell(value = formatEv(data.medianValue), label = "P50", color = Palette.Ink, modifier = Modifier.weight(1f))
            StatCell(value = formatEv(data.p99Value), label = "P99", color = Palette.Ink, modifier = Modifier.weight(1f))
        } else {
            StatCell(
                value = formatPercent(data.shadowClipPercent),
                label = "阴影溢出",
                color = clipColor(data.shadowClipPercent),
                modifier = Modifier.weight(1f),
            )
            StatCell(
                value = formatPercent(data.highlightClipPercent ?: 0f),
                label = "高光溢出",
                color = clipColor(data.highlightClipPercent ?: 0f),
                modifier = Modifier.weight(1f),
            )
            StatCell(value = formatPercent(data.medianValue), label = "P50", color = Palette.Ink, modifier = Modifier.weight(1f))
            StatCell(value = formatPercent(data.p99Value), label = "P99", color = Palette.Ink, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatCell(value: String, label: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.labelLarge,
            color = color,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Spacer(Modifier.height(1.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Palette.Faint, maxLines = 1)
    }
}

private fun clipColor(percent: Float): Color = when {
    percent >= 1f -> Palette.Red
    percent >= 0.05f -> Palette.Amber
    else -> Palette.Muted
}

private fun formatPercent(value: Float): String = String.format(Locale.US, "%.1f%%", value)

private fun formatEv(value: Float): String = String.format(Locale.US, "%+.2f EV", value)
